package com.picklecallback.data.di

import com.picklecallback.data.contacts.AndroidContactLookup
import com.picklecallback.data.local.prefs.SettingsDataStore
import com.picklecallback.data.repository.CallbackLogRepositoryImpl
import com.picklecallback.data.repository.CooldownRepositoryImpl
import com.picklecallback.data.repository.ExclusionRepositoryImpl
import com.picklecallback.data.repository.ScheduleRepositoryImpl
import com.picklecallback.data.repository.SettingsRepositoryImpl
import com.picklecallback.data.system.SystemTimeProvider
import com.picklecallback.data.worker.WorkManagerCleanupScheduler
import com.picklecallback.domain.port.CleanupScheduler
import com.picklecallback.domain.port.ContactLookup
import com.picklecallback.domain.port.LocalSaltProvider
import com.picklecallback.domain.port.TimeProvider
import com.picklecallback.domain.repository.CallbackLogRepository
import com.picklecallback.domain.repository.CooldownRepository
import com.picklecallback.domain.repository.ExclusionRepository
import com.picklecallback.domain.repository.ScheduleRepository
import com.picklecallback.domain.repository.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindModule {

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindCallbackLogRepository(impl: CallbackLogRepositoryImpl): CallbackLogRepository

    @Binds
    @Singleton
    abstract fun bindScheduleRepository(impl: ScheduleRepositoryImpl): ScheduleRepository

    @Binds
    @Singleton
    abstract fun bindExclusionRepository(impl: ExclusionRepositoryImpl): ExclusionRepository

    @Binds
    @Singleton
    abstract fun bindCooldownRepository(impl: CooldownRepositoryImpl): CooldownRepository

    @Binds
    @Singleton
    abstract fun bindContactLookup(impl: AndroidContactLookup): ContactLookup

    @Binds
    @Singleton
    abstract fun bindLocalSaltProvider(impl: SettingsDataStore): LocalSaltProvider

    @Binds
    @Singleton
    abstract fun bindTimeProvider(impl: SystemTimeProvider): TimeProvider

    @Binds
    @Singleton
    abstract fun bindCleanupScheduler(impl: WorkManagerCleanupScheduler): CleanupScheduler
}
