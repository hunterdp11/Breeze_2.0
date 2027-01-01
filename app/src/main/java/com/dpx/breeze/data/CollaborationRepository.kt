package com.dpx.breeze.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

data class Collaboration(val owner: String, val members: Map<String, String>, val viewer: String) {
    val isOwner get() = owner == viewer
}

data class CollaborationFeed(val playlists: List<UserPlaylist> = emptyList(), val error: String? = null)

internal data class SharedMove(val id: String, val anchor: String, val after: Boolean) {
    fun applyTo(tracks: MutableList<MediaItem>): Boolean {
        val from = tracks.indexOfFirst { it.id == id }
        val to = tracks.indexOfFirst { it.id == anchor }
        if (from < 0 || to < 0 || from == to) return false
        val song = tracks.removeAt(from)
        tracks.add(to - (if (from < to) 1 else 0) + (if (after) 1 else 0), song)
        return true
    }
}

private const val PREFIX = "collab:"
private val codeFormat = Regex("[A-Za-z0-9]{20}-[A-Za-z0-9]{20}")
private val idFormat = Regex("[A-Za-z0-9]{20}")

class CollaborationProblem(message: String) : Exception(message)

fun collaborationError(error: Throwable): String = when (error) {
    is CancellationException -> throw error
    is CollaborationProblem -> error.message.orEmpty()
    is FirebaseFirestoreException -> when (error.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> "Access denied. Check the invitation or your playlist permissions."
        FirebaseFirestoreException.Code.NOT_FOUND -> "This playlist or invite is no longer available."
        FirebaseFirestoreException.Code.INVALID_ARGUMENT -> "This playlist is too large or contains unsupported data."
        else -> "Could not sync changes. Check your connection and try again."
    }
    else -> "Could not update this playlist. Please try again."
}

@Singleton
class CollaborationRepository @Inject constructor() {
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val lists get() = db.collection("collabPlaylists")
    private val auth get() = FirebaseAuth.getInstance()

    private fun checkUser(profile: CloudUserProfile) {
        if (profile.uid != auth.currentUser?.uid) throw CollaborationProblem("Sign in again to continue.")
    }

    private fun name(profile: CloudUserProfile) = profile.displayName.trim().take(60).ifEmpty { "Listener" }

    private fun ref(id: String) = lists.document(id.removePrefix(PREFIX).also {
        require(id.startsWith(PREFIX) && idFormat.matches(it))
    })

    fun observe(uid: String) = callbackFlow<QuerySnapshot> {
        val registration = lists.whereArrayContains("members", uid).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (auth.currentUser?.uid != uid) return@addSnapshotListener
            if (error != null) {
                close(error)
            } else if (snapshot != null && !snapshot.metadata.isFromCache) {
                trySend(snapshot)
            }
        }
        awaitClose { registration.remove() }
    }.conflate().map { snapshot ->
        withContext(Dispatchers.Default) {
            CollaborationFeed(snapshot.documents.mapNotNull { decode(it, uid) })
        }
    }

    // Shared artwork may come from another client. Never load local files or arbitrary hosts.
    private fun sharedTrack(song: MediaItem): MediaItem? {
        if (!TrackMetadata.isValidVideoId(song.id)) return null
        val art = song.artUri?.takeIf {
            val uri = android.net.Uri.parse(it)
            val host = uri.host.orEmpty().lowercase()
            uri.scheme == "https" && (host.endsWith(".ytimg.com") || host.endsWith(".googleusercontent.com") ||
                host.endsWith(".ggpht.com"))
        } ?: "https://i.ytimg.com/vi/" + song.id + "/hqdefault.jpg"
        return song.copy(title = song.title.take(240), artist = song.artist.take(180), artUri = art,
            duration = song.duration?.takeIf { it > 0L })
    }

    private fun decode(doc: DocumentSnapshot, uid: String): UserPlaylist? {
        val owner = doc.getString("owner") ?: return null
        val ids = (doc.get("members") as? List<*>)?.filterIsInstance<String>() ?: return null
        if (uid !in ids || owner !in ids || !idFormat.matches(doc.id)) return null
        val names = doc.get("names") as? Map<*, *> ?: return null
        val members = ids.associateWith { (names[it] as? String)?.take(60) ?: "Listener" }
        val songs = (doc.get("songs") as? List<*>)?.mapNotNull {
            CloudSyncCodec.decodeSongMap(it as? Map<*, *> ?: return@mapNotNull null)?.let(::sharedTrack)
        }?.distinctBy { it.id } ?: return null
        return UserPlaylist(PREFIX + doc.id, doc.getString("name") ?: return null,
            doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L, songs, Collaboration(owner, members, uid))
    }

    suspend fun create(user: CloudUserProfile, title: String): String {
        checkUser(user)
        val doc = lists.document()
        doc.set(mapOf("owner" to user.uid, "members" to listOf(user.uid),
            "names" to mapOf(user.uid to name(user)), "name" to title.trim().take(80),
            "songs" to emptyList<Any>(), "createdAt" to FieldValue.serverTimestamp(),
            "generation" to 0L, "lastJoin" to "")).await()
        return PREFIX + doc.id
    }

    suspend fun invite(user: CloudUserProfile, id: String): String {
        checkUser(user)
        val playlist = ref(id)
        val invite = playlist.collection("invites").document()
        db.runTransaction { tx ->
            val current = tx.get(playlist)
            if (current.getString("owner") != user.uid) throw CollaborationProblem("Only the owner can invite friends.")
            tx.set(invite, mapOf("generation" to current.getLong("generation"), "createdAt" to FieldValue.serverTimestamp()))
            Unit
        }.await()
        return playlist.id + "-" + invite.id
    }

    suspend fun join(user: CloudUserProfile, code: String): String {
        checkUser(user)
        val clean = code.trim()
        if (!codeFormat.matches(clean)) throw CollaborationProblem("Paste the complete invitation code.")
        val playlist = lists.document(clean.substringBefore('-'))
        val token = clean.substringAfter('-')
        val batch = db.batch()
        batch.update(playlist, FieldPath.of("members"), FieldValue.arrayUnion(user.uid),
            FieldPath.of("names", user.uid), name(user), FieldPath.of("lastJoin"), token)
        batch.delete(playlist.collection("invites").document(token))
        batch.commit().await()
        return PREFIX + playlist.id
    }

    suspend fun removeMember(user: CloudUserProfile, id: String, member: String) {
        checkUser(user)
        ref(id).update(FieldPath.of("members"), FieldValue.arrayRemove(member),
            FieldPath.of("names", member), FieldValue.delete()).await()
    }

    suspend fun revokeInvites(user: CloudUserProfile, id: String) {
        checkUser(user)
        ref(id).update("generation", FieldValue.increment(1)).await()
    }

    suspend fun rename(user: CloudUserProfile, id: String, title: String) {
        checkUser(user)
        ref(id).update("name", title.trim().take(80)).await()
    }

    suspend fun delete(user: CloudUserProfile, id: String) {
        checkUser(user)
        ref(id).delete().await()
    }

    // Re-read on conflict so two friends adding different songs retain both edits.
    suspend fun edit(user: CloudUserProfile, id: String, change: (MutableList<MediaItem>) -> Unit) {
        checkUser(user)
        val playlist = ref(id)
        db.runTransaction { tx ->
            val doc = tx.get(playlist)
            val before = decode(doc, user.uid) ?: throw CollaborationProblem("Playlist unavailable.")
            val tracks = before.songs.toMutableList()
            change(tracks)
            if (tracks.size > 500) throw CollaborationProblem("Collaborative playlists hold up to 500 tracks.")
            if (tracks != before.songs) tx.update(playlist, "songs", tracks.map {
                val song = sharedTrack(it) ?: throw CollaborationProblem("This track cannot be shared.")
                CloudSyncCodec.encodeSongMap(song)
            })
            Unit
        }.await()
    }
}
