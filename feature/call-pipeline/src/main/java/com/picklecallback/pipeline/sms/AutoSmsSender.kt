package com.picklecallback.pipeline.sms

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.picklecallback.domain.port.SmsSender
import com.picklecallback.model.SmsSendResult
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Android [SmsSender] implementation backed by [SmsManager].
 *
 * Uses the device's default SMS subscription when available, splits long messages via
 * [SmsManager.divideMessage], and attaches an explicit immutable [PendingIntent] targeting
 * [SmsSentReceiver] so delivery status updates are recorded asynchronously.
 *
 * Privacy invariant: destination phone numbers and SMS body text are NEVER logged to Logcat.
 */
@Singleton
class AutoSmsSender @Inject constructor(
    @ApplicationContext private val context: Context,
) : SmsSender {

    override suspend fun send(
        logId: Long,
        destinationNumber: String,
        message: String,
    ): SmsSendResult = withContext(Dispatchers.IO) {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS,
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            return@withContext SmsSendResult.Failed(ERROR_PERMISSION_DENIED)
        }

        if (destinationNumber.isBlank() || message.isBlank()) {
            return@withContext SmsSendResult.Failed(ERROR_INVALID_INPUT)
        }

        val smsManager = resolveSmsManager()
            ?: return@withContext SmsSendResult.Failed(ERROR_SMS_MANAGER_UNAVAILABLE)

        try {
            val parts: ArrayList<String>? = smsManager.divideMessage(message)
            if (parts.isNullOrEmpty() || parts.size == 1) {
                val singleMessage = parts?.firstOrNull() ?: message
                val sentIntent = createSentPendingIntent(logId = logId, partIndex = 0)
                smsManager.sendTextMessage(
                    destinationNumber,
                    null,
                    singleMessage,
                    sentIntent,
                    null,
                )
            } else {
                val sentIntents = ArrayList<PendingIntent>(parts.size)
                for (index in parts.indices) {
                    sentIntents.add(createSentPendingIntent(logId = logId, partIndex = index))
                }
                smsManager.sendMultipartTextMessage(
                    destinationNumber,
                    null,
                    parts,
                    sentIntents,
                    null,
                )
            }
            SmsSendResult.Dispatched
        } catch (e: SecurityException) {
            Log.w(TAG, "SEND_SMS permission rejected for logId=$logId")
            SmsSendResult.Failed(ERROR_PERMISSION_DENIED)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Invalid SMS argument for logId=$logId")
            SmsSendResult.Failed(ERROR_INVALID_INPUT)
        } catch (e: Exception) {
            Log.w(TAG, "SMS dispatch failed for logId=$logId: ${e.javaClass.simpleName}")
            SmsSendResult.Failed("${ERROR_DISPATCH_EXCEPTION}_${e.javaClass.simpleName}")
        }
    }

    private fun resolveSmsManager(): SmsManager? {
        val defaultSubId = SubscriptionManager.getDefaultSmsSubscriptionId()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val baseManager = context.getSystemService(SmsManager::class.java) ?: return null
            if (defaultSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                baseManager.createForSubscriptionId(defaultSubId)
            } else {
                baseManager
            }
        } else {
            @Suppress("DEPRECATION")
            if (defaultSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                SmsManager.getSmsManagerForSubscriptionId(defaultSubId)
            } else {
                SmsManager.getDefault()
            }
        }
    }

    private fun createSentPendingIntent(logId: Long, partIndex: Int): PendingIntent {
        val intent = Intent(context, SmsSentReceiver::class.java).apply {
            action = SmsSentReceiver.ACTION_SMS_SENT
            putExtra(SmsSentReceiver.EXTRA_LOG_ID, logId)
        }
        val requestCode = (((logId xor (logId ushr 32)).toInt() * 31) + partIndex) and 0x7FFFFFFF
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        private const val TAG = "AutoSmsSender"
        const val ERROR_PERMISSION_DENIED: String = "SMS_ERROR_PERMISSION_DENIED"
        const val ERROR_INVALID_INPUT: String = "SMS_ERROR_INVALID_INPUT"
        const val ERROR_SMS_MANAGER_UNAVAILABLE: String = "SMS_ERROR_MANAGER_UNAVAILABLE"
        const val ERROR_DISPATCH_EXCEPTION: String = "SMS_ERROR_DISPATCH"
    }
}
