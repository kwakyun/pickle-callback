package com.picklecallback.domain.port

/**
 * Port for scheduling periodic background deletion of expired callback logs (>24h) and cooldown entries.
 */
interface CleanupScheduler {
    /**
     * Enqueues or ensures the periodic background cleanup job (6-hour interval) is registered.
     */
    fun schedulePeriodicCleanup()
}
