package com.picklecallback.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.picklecallback.data.local.db.dao.CallbackLogDao
import com.picklecallback.data.local.db.dao.CooldownDao
import com.picklecallback.data.local.db.dao.ExcludedNumberDao
import com.picklecallback.data.local.db.dao.ScheduleDao
import com.picklecallback.data.local.db.entity.ActiveScheduleEntity
import com.picklecallback.data.local.db.entity.CallbackLogEntity
import com.picklecallback.data.local.db.entity.CooldownEntryEntity
import com.picklecallback.data.local.db.entity.ExcludedNumberEntity

@Database(
    entities = [
        CallbackLogEntity::class,
        ActiveScheduleEntity::class,
        ExcludedNumberEntity::class,
        CooldownEntryEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class PickleDatabase : RoomDatabase() {
    abstract fun callbackLogDao(): CallbackLogDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun excludedNumberDao(): ExcludedNumberDao
    abstract fun cooldownDao(): CooldownDao

    companion object {
        const val DATABASE_NAME: String = "pickle_callback.db"
    }
}
