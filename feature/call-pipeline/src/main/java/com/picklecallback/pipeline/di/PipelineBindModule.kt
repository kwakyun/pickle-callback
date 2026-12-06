package com.picklecallback.pipeline.di

import com.picklecallback.domain.handoff.CallbackHandoffStrategy
import com.picklecallback.domain.port.InstalledAppProvider
import com.picklecallback.domain.port.SmsSender
import com.picklecallback.pipeline.apps.AndroidInstalledAppProvider
import com.picklecallback.pipeline.handoff.NotificationClipboardHandoff
import com.picklecallback.pipeline.sms.AutoSmsSender
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt DI module binding Android call/SMS/handoff pipeline implementations to `:core:domain` ports.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class PipelineBindModule {

    @Binds
    @Singleton
    abstract fun bindSmsSender(impl: AutoSmsSender): SmsSender

    @Binds
    @Singleton
    abstract fun bindCallbackHandoffStrategy(
        impl: NotificationClipboardHandoff,
    ): CallbackHandoffStrategy

    @Binds
    @Singleton
    abstract fun bindInstalledAppProvider(
        impl: AndroidInstalledAppProvider,
    ): InstalledAppProvider
}
