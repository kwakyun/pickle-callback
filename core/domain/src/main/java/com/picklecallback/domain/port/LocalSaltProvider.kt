package com.picklecallback.domain.port

/**
 * Port providing a persistent, device-local cryptographic salt for hashing phone numbers in cooldown storage.
 *
 * Privacy invariant: the salt must be generated on-device using a cryptographically secure RNG,
 * kept local (excluded from cloud backup), and never logged.
 */
interface LocalSaltProvider {
    /**
     * Returns the existing local hex salt, or generates and persists a new 32-byte random hex salt on first call.
     */
    suspend fun getOrCreateSalt(): String
}
