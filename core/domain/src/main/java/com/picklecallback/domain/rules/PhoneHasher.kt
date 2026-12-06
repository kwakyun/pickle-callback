package com.picklecallback.domain.rules

import java.security.MessageDigest
import javax.inject.Inject

/**
 * Computes one-way salted SHA-256 hashes of normalized phone numbers for 10-minute cooldown storage.
 */
class PhoneHasher @Inject constructor() {

    /**
     * Returns the lowercase 64-character hex SHA-256 digest of `"$salt:$normalizedNumber"`.
     */
    fun hash(salt: String, normalizedNumber: String): String {
        val digest = MessageDigest.getInstance(ALGORITHM)
            .digest("$salt:$normalizedNumber".toByteArray(Charsets.UTF_8))
        val hexChars = CharArray(digest.size * 2)
        for (i in digest.indices) {
            val value = digest[i].toInt() and 0xFF
            hexChars[i * 2] = HEX_DIGITS[value ushr 4]
            hexChars[i * 2 + 1] = HEX_DIGITS[value and 0x0F]
        }
        return String(hexChars)
    }

    companion object {
        private const val ALGORITHM = "SHA-256"
        private const val HEX_DIGITS = "0123456789abcdef"
    }
}
