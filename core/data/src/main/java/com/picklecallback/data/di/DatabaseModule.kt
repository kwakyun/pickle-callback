package com.picklecallback.data.di

import android.content.Context
import androidx.room.Room
import com.picklecallback.data.local.db.PickleDatabase
import com.picklecallback.data.local.db.dao.CallbackLogDao
import com.picklecallback.data.local.db.dao.CooldownDao
import com.picklecallback.data.local.db.dao.ExcludedNumberDao
import com.picklecallback.data.local.db.dao.ScheduleDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun providePickleDatabase(
        @ApplicationContext context: Context,
    ): PickleDatabase =
        Room.databaseBuilder(
            context,
            PickleDatabase::class.java,
            PickleDatabase.DATABASE_NAME,
        ).build()

    @Provides
    fun provideCallbackLogDao(database: PickleDatabase): CallbackLogDao =
        database.callbackLogDao()

    @Provides
    fun provideScheduleDao(database: PickleDatabase): ScheduleDao =
        database.scheduleDao()

    @Provides
    fun provideExcludedNumberDao(database: PickleDatabase): ExcludedNumberDao =
        database.excludedNumberDao()

    @Provides
    fun provideCooldownDao(database: PickleDatabase): CooldownDao =
        database.cooldownDao()
}
