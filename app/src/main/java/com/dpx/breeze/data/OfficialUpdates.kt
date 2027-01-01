package com.dpx.breeze.data

import java.security.MessageDigest
import java.util.Base64

internal object OfficialUpdates {
    // Independent of the app startup pin, which downstream maintainers replace.
    private const val OTA_CERT = "BMO7qeE+kzn4xGPC589Pe6DcKOv4TwxlNUBYJMvccUg="

    fun allows(packageName: String, debug: Boolean, currentSigner: () -> ByteArray?): Boolean {
        if (debug || packageName != "com.dpx.breeze") return false
        return try {
            val certificate = currentSigner() ?: return false
            val digest = MessageDigest.getInstance("SHA-256").digest(certificate)
            MessageDigest.isEqual(Base64.getDecoder().decode(OTA_CERT), digest)
        } catch (_: Exception) {
            false
        }
    }
}
