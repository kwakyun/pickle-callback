package com.picklecallback.data.repository

import com.picklecallback.data.local.db.dao.ScheduleDao
import com.picklecallback.data.local.db.mapper.toDomain
import com.picklecallback.data.local.db.mapper.toEntity
import com.picklecallback.domain.repository.ScheduleRepository
import com.picklecallback.model.ActiveSchedule
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class ScheduleRepositoryImpl @Inject constructor(
    private val scheduleDao: ScheduleDao,
) : ScheduleRepository {

    override fun observeSchedules(): Flow<List<ActiveSchedule>> =
        scheduleDao.observeSchedules().map { entities ->
            entities.map { it.toDomain() }
        }

    override suspend fun getEnabledSchedules(): List<ActiveSchedule> =
        scheduleDao.getEnabledSchedules().map { it.toDomain() }

    override suspend fun upsert(schedule: ActiveSchedule): Long {
        val rowId = scheduleDao.upsert(schedule.toEntity())
        return if (rowId == -1L) schedule.id else rowId
    }

    override suspend fun setEnabled(id: Long, enabled: Boolean) {
        scheduleDao.setEnabled(id = id, enabled = enabled)
    }

    override suspend fun delete(id: Long) {
        scheduleDao.delete(id)
    }
}
