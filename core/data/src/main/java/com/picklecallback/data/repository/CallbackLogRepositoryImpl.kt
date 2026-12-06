package com.picklecallback.data.repository

import com.picklecallback.data.local.db.dao.CallbackLogDao
import com.picklecallback.data.local.db.mapper.toDomain
import com.picklecallback.data.local.db.mapper.toEntity
import com.picklecallback.domain.repository.CallbackLogRepository
import com.picklecallback.model.CallbackLog
import com.picklecallback.model.CallbackStatus
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class CallbackLogRepositoryImpl @Inject constructor(
    private val callbackLogDao: CallbackLogDao,
) : CallbackLogRepository {

    override fun observeRecentLogs(cutoffMillis: Long): Flow<List<CallbackLog>> =
        callbackLogDao.observeRecentLogs(cutoffMillis).map { entities ->
            entities.map { it.toDomain() }
        }

    override suspend fun existsByCallLogId(callLogId: Long): Boolean =
        callbackLogDao.existsByCallLogId(callLogId)

    override suspend fun insert(log: CallbackLog): Long =
        callbackLogDao.insert(log.toEntity())

    override suspend fun updateStatus(
        logId: Long,
        status: CallbackStatus,
        reason: String?,
    ) {
        callbackLogDao.updateStatus(
            logId = logId,
            status = status.name,
            reason = reason,
        )
    }

    override suspend fun deleteExpired(cutoffMillis: Long): Int =
        callbackLogDao.deleteExpired(cutoffMillis)
}
