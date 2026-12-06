package com.picklecallback.pipeline.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import android.util.Log
import androidx.core.content.ContextCompat
import com.picklecallback.domain.port.TimeProvider
import com.picklecallback.model.MissedCallCandidate
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Queries the device [CallLog.Calls] provider to confirm the latest missed or rejected call
 * within a short lookback window after `PHONE_STATE` transitions to `IDLE`.
 *
 * Privacy invariant: raw phone numbers are returned only inside ephemeral [MissedCallCandidate]
 * instances and are NEVER written to Logcat.
 */
@Singleton
class CallLogVerifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val timeProvider: TimeProvider,
) {

    /**
     * Returns the most recent `MISSED_TYPE` or `REJECTED_TYPE` call recorded within
     * [windowMillis] of the current time, or `null` if permission is missing or none match.
     */
    fun findLatestMissedOrRejectedCall(
        windowMillis: Long = DEFAULT_LOOKBACK_WINDOW_MILLIS,
    ): MissedCallCandidate? {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG,
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            return null
        }

        val cutoffMillis = timeProvider.nowMillis() - windowMillis
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.DATE,
            CallLog.Calls.TYPE,
        )
        val selection = "${CallLog.Calls.DATE} >= ? AND (${CallLog.Calls.TYPE} = ? OR ${CallLog.Calls.TYPE} = ?)"
        val selectionArgs = arrayOf(
            cutoffMillis.toString(),
            CallLog.Calls.MISSED_TYPE.toString(),
            CallLog.Calls.REJECTED_TYPE.toString(),
        )
        val sortOrder = "${CallLog.Calls.DATE} DESC"

        return try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) {
                    return@use null
                }

                val idIndex = cursor.getColumnIndex(CallLog.Calls._ID)
                val numberIndex = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val dateIndex = cursor.getColumnIndex(CallLog.Calls.DATE)
                val typeIndex = cursor.getColumnIndex(CallLog.Calls.TYPE)

                if (idIndex < 0 || numberIndex < 0 || dateIndex < 0 || typeIndex < 0) {
                    return@use null
                }

                val callLogId = cursor.getLong(idIndex)
                val rawNumber = cursor.getString(numberIndex).orEmpty().trim()
                val occurredAt = cursor.getLong(dateIndex)
                val callType = cursor.getInt(typeIndex)

                if (rawNumber.isEmpty()) {
                    return@use null
                }

                MissedCallCandidate(
                    callLogId = callLogId,
                    rawNumber = rawNumber,
                    occurredAt = occurredAt,
                    isRejected = callType == CallLog.Calls.REJECTED_TYPE,
                )
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Missing READ_CALL_LOG permission while querying CallLog")
            null
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query CallLog: ${e.javaClass.simpleName}")
            null
        }
    }

    companion object {
        private const val TAG = "CallLogVerifier"
        const val DEFAULT_LOOKBACK_WINDOW_MILLIS: Long = 15_000L
    }
}
