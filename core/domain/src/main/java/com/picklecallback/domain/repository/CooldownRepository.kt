package com.picklecallback.domain.repository

/**
 * Persistence contract for 10-minute duplicate SMS suppression (cooldown) entries.
 *
 * Privacy invariant: keys must ONLY be salted SHA-256 hashes of normalized phone numbers,
 * never raw phone numbers.
 */
interface CooldownRepository {
    /**
     * Returns true if [numberHash] has an active cooldown entry whose expiration is still in the future
     * (`expiresAt > nowMillis`).
     */
    suspend fun isInCooldown(numberHash: String, nowMillis: Long): Boolean

    /**
     * Records or replaces a cooldown entry for [numberHash].
     */
    suspend fun recordSent(
        numberHash: String,
        sentAtMillis: Long,
        expiresAtMillis: Long,
    )

    /**
     * Permanently deletes all cooldown entries expired at or before [nowMillis] (`expiresAt <= nowMillis`).
     *
     * @return Number of deleted rows.
     */
    suspend fun deleteExpired(nowMillis: Long): Int
}
