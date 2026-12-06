package com.picklecallback.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.picklecallback.data.local.db.entity.ExcludedNumberEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExcludedNumberDao {
    @Query("SELECT * FROM excluded_numbers ORDER BY created_at DESC, id DESC")
    fun observeExcludedNumbers(): Flow<List<ExcludedNumberEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM excluded_numbers WHERE normalized_number = :normalizedNumber)")
    suspend fun isExcluded(normalizedNumber: String): Boolean

    @Query("SELECT * FROM excluded_numbers WHERE normalized_number = :normalizedNumber LIMIT 1")
    suspend fun findByNormalizedNumber(normalizedNumber: String): ExcludedNumberEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplace(entity: ExcludedNumberEntity): Long

    @Query("DELETE FROM excluded_numbers WHERE id = :id")
    suspend fun delete(id: Long)
}
