package com.picklecallback.data.whitebox

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.picklecallback.data.contacts.AndroidContactLookup
import com.picklecallback.data.worker.LogCleanupWorker
import com.picklecallback.data.worker.WorkManagerCleanupScheduler
import com.picklecallback.domain.port.TimeProvider
import com.picklecallback.domain.repository.CallbackLogRepository
import com.picklecallback.domain.repository.CooldownRepository
import com.picklecallback.model.CallbackLog
import com.picklecallback.model.CallbackStatus
import com.picklecallback.model.DefaultTemplates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * White-box tests covering all internal branches of:
 * - [LogCleanupWorker] (success, DB exception retry, CancellationException propagation)
 * - [WorkManagerCleanupScheduler] (unique periodic work registration with KEEP policy)
 * - [AndroidContactLookup] (blank input, permission denied, match, empty cursor, SecurityException, IllegalArgumentException)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE], application = Application::class)
class WorkerAndContactWhiteBoxTest {

    @Test
    fun `LogCleanupWorker deletes expired records on success, retries on failure, and rethrows CancellationException`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        var logCutoffCaptured = -1L
        var cooldownNowCaptured = -1L
        var failureToThrow: Throwable? = null

        val workerFactory = object : WorkerFactory() {
            override fun createWorker(
                appContext: android.content.Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker {
                return LogCleanupWorker(
                    appContext = appContext,
                    workerParams = workerParameters,
                    callbackLogRepository = object : CallbackLogRepository {
                        override fun observeRecentLogs(cutoffMillis: Long): Flow<List<CallbackLog>> = emptyFlow()
                        override suspend fun existsByCallLogId(callLogId: Long): Boolean = false
                        override suspend fun insert(log: CallbackLog): Long = 1L
                        override suspend fun updateStatus(logId: Long, status: CallbackStatus, reason: String?) = Unit
                        override suspend fun deleteExpired(cutoffMillis: Long): Int {
                            failureToThrow?.let { throw it }
                            logCutoffCaptured = cutoffMillis
                            return 2
                        }
                    },
                    cooldownRepository = object : CooldownRepository {
                        override suspend fun isInCooldown(numberHash: String, nowMillis: Long): Boolean = false
                        override suspend fun recordSent(numberHash: String, sentAtMillis: Long, expiresAtMillis: Long) = Unit
                        override suspend fun deleteExpired(nowMillis: Long): Int {
                            cooldownNowCaptured = nowMillis
                            return 1
                        }
                    },
                    timeProvider = object : TimeProvider {
                        override fun nowMillis(): Long = 100_000_000L
                        override fun currentDayOfWeekIso(nowMillis: Long): Int = 1
                        override fun currentMinuteOfDay(nowMillis: Long): Int = 0
                        override fun formatTimeHHmm(epochMillis: Long): String = "00:00"
                    },
                )
            }
        }

        // 1) Normal success branch
        val successWorker = TestListenableWorkerBuilder<LogCleanupWorker>(context)
            .setWorkerFactory(workerFactory)
            .build()
        assertEquals(ListenableWorker.Result.success(), successWorker.doWork())
        assertEquals(100_000_000L - DefaultTemplates.LOG_RETENTION_MILLIS, logCutoffCaptured)
        assertEquals(100_000_000L, cooldownNowCaptured)

        // 2) Exception -> Result.retry() branch
        failureToThrow = IllegalStateException("disk I/O error")
        val retryWorker = TestListenableWorkerBuilder<LogCleanupWorker>(context)
            .setWorkerFactory(workerFactory)
            .build()
        assertEquals(ListenableWorker.Result.retry(), retryWorker.doWork())

        // 3) CancellationException -> rethrown (never swallowed)
        failureToThrow = CancellationException("cancelled")
        val cancelledWorker = TestListenableWorkerBuilder<LogCleanupWorker>(context)
            .setWorkerFactory(workerFactory)
            .build()
        assertThrows(CancellationException::class.java) {
            kotlinx.coroutines.runBlocking { cancelledWorker.doWork() }
        }
    }

    @Test
    fun `WorkManagerCleanupScheduler enqueues unique periodic cleanup job with KEEP policy`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val config = androidx.work.Configuration.Builder()
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker = LogCleanupWorker(
                        appContext = appContext,
                        workerParams = workerParameters,
                        callbackLogRepository = object : CallbackLogRepository {
                            override fun observeRecentLogs(cutoffMillis: Long): Flow<List<CallbackLog>> = emptyFlow()
                            override suspend fun existsByCallLogId(callLogId: Long): Boolean = false
                            override suspend fun insert(log: CallbackLog): Long = 1L
                            override suspend fun updateStatus(logId: Long, status: CallbackStatus, reason: String?) = Unit
                            override suspend fun deleteExpired(cutoffMillis: Long): Int = 0
                        },
                        cooldownRepository = object : CooldownRepository {
                            override suspend fun isInCooldown(numberHash: String, nowMillis: Long): Boolean = false
                            override suspend fun recordSent(numberHash: String, sentAtMillis: Long, expiresAtMillis: Long) = Unit
                            override suspend fun deleteExpired(nowMillis: Long): Int = 0
                        },
                        timeProvider = object : TimeProvider {
                            override fun nowMillis(): Long = 100_000_000L
                            override fun currentDayOfWeekIso(nowMillis: Long): Int = 1
                            override fun currentMinuteOfDay(nowMillis: Long): Int = 0
                            override fun formatTimeHHmm(epochMillis: Long): String = "00:00"
                        },
                    )
                },
            )
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)

        val scheduler = WorkManagerCleanupScheduler(context)
        scheduler.schedulePeriodicCleanup()
        val firstId = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(LogCleanupWorker.UNIQUE_WORK_NAME)
            .get()
            .single()
            .id

        scheduler.schedulePeriodicCleanup() // idempotent KEEP check preserves same work ID
        shadowOf(android.os.Looper.getMainLooper()).idle()

        val workInfos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(LogCleanupWorker.UNIQUE_WORK_NAME)
            .get()
        assertEquals(1, workInfos.size)
        assertEquals(firstId, workInfos.single().id)
        assertEquals(WorkInfo.State.ENQUEUED, workInfos.single().state)
    }

    @Test
    fun `AndroidContactLookup covers blank, missing permission, match, miss, null cursor, and exception branches`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val lookup = AndroidContactLookup(context)

        // 1) Blank input branch
        assertFalse(lookup.isSavedInContacts("   "))

        // 2) Missing READ_CONTACTS permission branch
        shadowOf(context).denyPermissions(Manifest.permission.READ_CONTACTS)
        assertFalse(lookup.isSavedInContacts("01012345678"))

        // Grant permission & attach controllable Contacts ContentProvider
        shadowOf(context).grantPermissions(Manifest.permission.READ_CONTACTS)
        val providerInfo = ProviderInfo().apply {
            authority = ContactsContract.AUTHORITY
        }
        val provider = ControllableContactsProvider()
        Robolectric.buildContentProvider(ControllableContactsProvider::class.java)
        shadowOf(context.contentResolver).let { _ -> }
        provider.attachInfo(context, providerInfo)
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal(
            ContactsContract.AUTHORITY,
            provider,
        )

        // 3) Matching contact row -> true
        provider.mode = ControllableContactsProvider.Mode.MATCH
        assertTrue(lookup.isSavedInContacts("01012345678"))

        // 4) Empty cursor -> false
        provider.mode = ControllableContactsProvider.Mode.EMPTY
        assertFalse(lookup.isSavedInContacts("01012345678"))

        // 5) Null cursor -> false
        provider.mode = ControllableContactsProvider.Mode.NULL_CURSOR
        assertFalse(lookup.isSavedInContacts("01012345678"))

        // 6) SecurityException -> false
        provider.mode = ControllableContactsProvider.Mode.THROW_SECURITY
        assertFalse(lookup.isSavedInContacts("01012345678"))

        // 7) IllegalArgumentException -> false
        provider.mode = ControllableContactsProvider.Mode.THROW_ILLEGAL_ARG
        assertFalse(lookup.isSavedInContacts("01012345678"))
    }

    class ControllableContactsProvider : ContentProvider() {
        enum class Mode { MATCH, EMPTY, NULL_CURSOR, THROW_SECURITY, THROW_ILLEGAL_ARG }
        var mode: Mode = Mode.EMPTY

        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? = when (mode) {
            Mode.MATCH -> MatrixCursor(arrayOf(ContactsContract.PhoneLookup._ID)).apply { addRow(arrayOf(1L)) }
            Mode.EMPTY -> MatrixCursor(arrayOf(ContactsContract.PhoneLookup._ID))
            Mode.NULL_CURSOR -> null
            Mode.THROW_SECURITY -> throw SecurityException("denied")
            Mode.THROW_ILLEGAL_ARG -> throw IllegalArgumentException("bad uri")
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }
}
