package com.picklecallback.data.repository

import com.picklecallback.data.local.db.dao.CooldownDao
import com.picklecallback.data.local.db.entity.CooldownEntryEntity
import com.picklecallback.domain.repository.CooldownRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CooldownRepositoryImpl @Inject constructor(
    private val cooldownDao: CooldownDao,
) : CooldownRepository {

    override suspend fun isInCooldown(numberHash: String, nowMillis: Long): Boolean =
        cooldownDao.isInCooldown(hash = numberHash, nowMillis = nowMillis)

    override suspend fun recordSent(
        numberHash: String,
        sentAtMillis: Long,
        expiresAtMillis: Long,
    ) {
        cooldownDao.upsert(
            CooldownEntryEntity(
                numberHash = numberHash,
                lastSentAt = sentAtMillis,
                expiresAt = expiresAtMillis,
            ),
        )
    }

    override suspend fun deleteExpired(nowMillis: Long): Int =
        cooldownDao.deleteExpired(nowMillis)
}
