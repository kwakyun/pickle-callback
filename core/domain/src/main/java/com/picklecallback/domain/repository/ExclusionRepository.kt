package com.picklecallback.domain.repository

import com.picklecallback.model.ExcludedNumber
import kotlinx.coroutines.flow.Flow

/**
 * Persistence contract for user-specified numbers excluded from automatic SMS replies.
 */
interface ExclusionRepository {
    /** Observes all excluded numbers ordered by creation time descending. */
    fun observeExcludedNumbers(): Flow<List<ExcludedNumber>>

    /** Returns true if [normalizedNumber] is registered in the exclusion list. */
    suspend fun isExcluded(normalizedNumber: String): Boolean

    /**
     * Adds or updates an excluded [normalizedNumber] with an optional [memo].
     *
     * @return Row ID of the stored exclusion record.
     */
    suspend fun add(normalizedNumber: String, memo: String = ""): Long

    /** Removes the exclusion entry identified by [id]. */
    suspend fun delete(id: Long)
}
