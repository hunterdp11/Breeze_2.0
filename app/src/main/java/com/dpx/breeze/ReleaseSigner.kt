package com.dpx.breeze

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import java.security.MessageDigest

// SHA-256 of the public signing certificate. Revisit before changing signing
// keys or adopting Play App Signing with a different distribution certificate.
private const val RELEASE_CERT = "BMO7qeE+kzn4xGPC589Pe6DcKOv4TwxlNUBYJMvccUg="

@Suppress("DEPRECATION")
internal fun Context.hasReleaseSigner(): Boolean {
    if (packageName != BuildConfig.APPLICATION_ID) return false
    val expected = Base64.decode(RELEASE_CERT, Base64.NO_WRAP)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        packageManager.hasSigningCertificate(packageName, expected, PackageManager.CERT_INPUT_SHA256)
    } else {
        val signature = packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            .signatures?.singleOrNull() ?: return false
        MessageDigest.isEqual(expected, MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()))
    }
}
