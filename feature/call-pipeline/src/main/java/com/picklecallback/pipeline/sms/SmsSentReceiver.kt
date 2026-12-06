package com.picklecallback.pipeline.sms

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.SmsManager
import android.util.Log
import com.picklecallback.domain.repository.CallbackLogRepository
import com.picklecallback.model.CallbackStatus
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives asynchronous SMS send completion callbacks dispatched via [AutoSmsSender]'s
 * explicit `PendingIntent` and updates the corresponding [CallbackLogRepository] record.
 */
@AndroidEntryPoint
class SmsSentReceiver : BroadcastReceiver() {

    @Inject
    lateinit var callbackLogRepository: CallbackLogRepository

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent == null) return
        if (intent.action != ACTION_SMS_SENT) return

        val logId = intent.getLongExtra(EXTRA_LOG_ID, INVALID_LOG_ID)
        if (logId <= 0L) return

        val currentResultCode = resultCode
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                if (currentResultCode == Activity.RESULT_OK) {
                    callbackLogRepository.updateStatus(
                        logId = logId,
                        status = CallbackStatus.SENT,
                        reason = null,
                    )
                } else {
                    callbackLogRepository.updateStatus(
                        logId = logId,
                        status = CallbackStatus.FAILED,
                        reason = mapResultCodeToErrorReason(currentResultCode),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to update SMS status for logId=$logId: ${e.javaClass.simpleName}")
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "SmsSentReceiver"
        private const val INVALID_LOG_ID: Long = -1L

        const val ACTION_SMS_SENT: String = "com.picklecallback.pipeline.action.SMS_SENT"
        const val EXTRA_LOG_ID: String = "com.picklecallback.pipeline.extra.LOG_ID"

        internal fun mapResultCodeToErrorReason(resultCode: Int): String =
            when (resultCode) {
                SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "SMS_ERROR_GENERIC"
                SmsManager.RESULT_ERROR_NO_SERVICE -> "SMS_ERROR_NO_SERVICE"
                SmsManager.RESULT_ERROR_NULL_PDU -> "SMS_ERROR_NULL_PDU"
                SmsManager.RESULT_ERROR_RADIO_OFF -> "SMS_ERROR_RADIO_OFF"
                else -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                        resultCode == SmsManager.RESULT_ERROR_LIMIT_EXCEEDED
                    ) {
                        "SMS_ERROR_LIMIT_EXCEEDED"
                    } else {
                        "SMS_ERROR_CODE_$resultCode"
                    }
                }
            }
    }
}
