package com.picklecallback.data.repository

import com.picklecallback.data.local.db.dao.ExcludedNumberDao
import com.picklecallback.data.local.db.entity.ExcludedNumberEntity
import com.picklecallback.data.local.db.mapper.toDomain
import com.picklecallback.domain.port.TimeProvider
import com.picklecallback.domain.repository.ExclusionRepository
import com.picklecallback.model.ExcludedNumber
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class ExclusionRepositoryImpl @Inject constructor(
    private val excludedNumberDao: ExcludedNumberDao,
    private val timeProvider: TimeProvider,
) : ExclusionRepository {

    override fun observeExcludedNumbers(): Flow<List<ExcludedNumber>> =
        excludedNumberDao.observeExcludedNumbers().map { entities ->
            entities.map { it.toDomain() }
        }

    override suspend fun isExcluded(normalizedNumber: String): Boolean =
        excludedNumberDao.isExcluded(normalizedNumber)

    override suspend fun add(normalizedNumber: String, memo: String): Long {
        val existing = excludedNumberDao.findByNormalizedNumber(normalizedNumber)
        val entity = if (existing != null) {
            existing.copy(memo = memo)
        } else {
            ExcludedNumberEntity(
                normalizedNumber = normalizedNumber,
                memo = memo,
                createdAt = timeProvider.nowMillis(),
            )
        }
        return excludedNumberDao.insertOrReplace(entity)
    }

    override suspend fun delete(id: Long) {
        excludedNumberDao.delete(id)
    }
}
