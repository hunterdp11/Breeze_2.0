package com.dpx.breeze.data

import android.content.Context
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

class AuthCancelledException : Exception("Sign in cancelled")

/**
 * Handles Google Sign-In via Credential Manager + Firebase Auth, managing account lifecycle, sign-out, and deletion flows.
 */
@Singleton
class AuthRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: UserLibraryStore,
    private val cloudSync: CloudSyncRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val credentialManager: CredentialManager by lazy { CredentialManager.create(context) }

    private val _userProfile = MutableStateFlow<CloudUserProfile?>(resolveInitialProfile())
    val userProfile = _userProfile.asStateFlow()

    private val _isAuthBusy = MutableStateFlow(false)
    val isAuthBusy = _isAuthBusy.asStateFlow()

    private val _accountDeletedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val accountDeletedEvents = _accountDeletedEvents.asSharedFlow()

    @Volatile
    private var suppressListenerSync = false
    private var syncedUidThisSession: String? = null

    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val user = firebaseAuth.currentUser
        if (user == null) {
            syncedUidThisSession = null
            _userProfile.value = null
            return@AuthStateListener
        }
        val profile = user.toProfile()
        store.cacheUserProfile(profile)
        _userProfile.value = profile
        if (!suppressListenerSync && syncedUidThisSession != user.uid) {
            syncedUidThisSession = user.uid
            // Skip automatic cloud merge on cold launches once an initial sync has succeeded;
            // explicit sign-ins, Sync Now, and debounced edits handle updates without startup lag.
            if (store.getLastSyncedAt() <= 0L) {
                scope.launch {
                    cloudSync.syncAfterSignIn()
                }
            }
        }
    }

    init {
        auth.addAuthStateListener(authListener)
    }

    private fun resolveInitialProfile(): CloudUserProfile? {
        return runCatching { auth.currentUser?.toProfile() }.getOrNull()
            ?: store.getCachedUserProfile()
    }

    suspend fun signInWithGoogle(
        activity: ComponentActivity,
        onCredentialsReady: () -> Unit
    ): Result<CloudUserProfile> {
        _isAuthBusy.value = true
        suppressListenerSync = true
        return try {
            val idToken = acquireGoogleIdToken(activity)
            onCredentialsReady()
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            val result = auth.signInWithCredential(credential).await()
            val firebaseUser = result.user
                ?: return Result.failure(IllegalStateException("Google Sign-In succeeded but no user was returned."))

            val profile = firebaseUser.toProfile()
            store.cacheUserProfile(profile)
            _userProfile.value = profile
            syncedUidThisSession = firebaseUser.uid
            // The interactive caller awaits the merge and publishes the refreshed library.
            Result.success(profile)
        } catch (e: AuthCancelledException) {
            Result.failure(e)
        } catch (e: GetCredentialCancellationException) {
            Result.failure(AuthCancelledException())
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            Result.failure(e)
        } finally {
            suppressListenerSync = false
            _isAuthBusy.value = false
        }
    }

    suspend fun signOut(): Result<Unit> {
        _isAuthBusy.value = true
        return try {
            cloudSync.flushPendingPush()
            runCatching {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            }
            auth.signOut()
            store.clearCachedUserProfile()
            syncedUidThisSession = null
            _userProfile.value = null
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Sign out failed", e)
            Result.failure(e)
        } finally {
            _isAuthBusy.value = false
        }
    }

    suspend fun deleteAccount(activity: ComponentActivity): Result<Unit> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("No signed-in account found."))
        _isAuthBusy.value = true
        suppressListenerSync = true
        return try {
            try {
                // Delete user record + cloud backup cleanly
                cloudSync.deleteCloudData(user.uid)
                user.delete().await()
            } catch (_: FirebaseAuthRecentLoginRequiredException) {
                // Re-authenticate with Google and retry deletion
                val idToken = acquireGoogleIdToken(activity)
                val cred = GoogleAuthProvider.getCredential(idToken, null)
                user.reauthenticate(cred).await()
                cloudSync.deleteCloudData(user.uid)
                user.delete().await()
            }

            runCatching {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            }
            auth.signOut()
            store.clearAllData()
            cloudSync.refreshCachedTimestamp()
            syncedUidThisSession = null
            _userProfile.value = null
            _accountDeletedEvents.tryEmit(Unit)
            Result.success(Unit)
        } catch (e: AuthCancelledException) {
            Result.failure(e)
        } catch (e: GetCredentialCancellationException) {
            Result.failure(AuthCancelledException())
        } catch (e: Exception) {
            Log.e(TAG, "Account deletion failed", e)
            Result.failure(e)
        } finally {
            suppressListenerSync = false
            _isAuthBusy.value = false
        }
    }

    private suspend fun acquireGoogleIdToken(activity: ComponentActivity): String {
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(context.getString(com.dpx.breeze.R.string.default_web_client_id))
            .setAutoSelectEnabled(false)
            .build()

        val primaryRequest = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        val response = try {
            credentialManager.getCredential(
                request = primaryRequest,
                context = activity
            )
        } catch (_: NoCredentialException) {
            val fallbackOption = GetSignInWithGoogleOption.Builder(context.getString(com.dpx.breeze.R.string.default_web_client_id))
                .build()
            val fallbackRequest = GetCredentialRequest.Builder()
                .addCredentialOption(fallbackOption)
                .build()
            try {
                credentialManager.getCredential(
                    request = fallbackRequest,
                    context = activity
                )
            } catch (cancel: GetCredentialCancellationException) {
                throw AuthCancelledException().initCause(cancel)
            }
        } catch (cancel: GetCredentialCancellationException) {
            throw AuthCancelledException().initCause(cancel)
        } catch (credEx: GetCredentialException) {
            throw credEx
        }

        val credential = response.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
            return googleCred.idToken
        }
        throw IllegalStateException("Unexpected credential type received from Credential Manager.")
    }

    private fun FirebaseUser.toProfile(): CloudUserProfile {
        val safeName = displayName?.takeIf { it.isNotBlank() }
            ?: email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "Breeze Listener"
        return CloudUserProfile(
            uid = uid,
            displayName = safeName,
            email = email.orEmpty(),
            photoUrl = photoUrl?.toString()
        )
    }

    companion object {
        private const val TAG = "BreezeAuth"
    }
}
