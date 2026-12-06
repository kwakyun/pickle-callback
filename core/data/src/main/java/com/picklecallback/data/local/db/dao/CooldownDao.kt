package com.picklecallback.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.picklecallback.data.local.db.entity.CooldownEntryEntity

@Dao
interface CooldownDao {
    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM cooldown_entries
            WHERE number_hash = :hash AND expires_at > :nowMillis
        )
        """,
    )
    suspend fun isInCooldown(hash: String, nowMillis: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: CooldownEntryEntity)

    @Query("DELETE FROM cooldown_entries WHERE expires_at <= :nowMillis")
    suspend fun deleteExpired(nowMillis: Long): Int
}
