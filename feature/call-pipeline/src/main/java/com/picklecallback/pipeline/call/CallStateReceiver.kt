package com.picklecallback.pipeline.call

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import android.util.Log
import com.picklecallback.domain.usecase.HandleMissedCallUseCase
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Listens for [TelephonyManager.ACTION_PHONE_STATE_CHANGED] broadcasts and triggers the
 * missed-call pipeline when a `RINGING -> IDLE` (without `OFFHOOK`) transition is detected.
 *
 * Waits [CALL_LOG_QUERY_DELAY_MILLIS] via [goAsync] so Android has time to flush the new
 * entry to `CallLog.Calls` before [CallLogVerifier] queries it.
 */
@AndroidEntryPoint
class CallStateReceiver : BroadcastReceiver() {

    @Inject
    lateinit var callStateTracker: CallStateTracker

    @Inject
    lateinit var callLogVerifier: CallLogVerifier

    @Inject
    lateinit var handleMissedCallUseCase: HandleMissedCallUseCase

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
        if (!callStateTracker.onPhoneStateChanged(state)) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                delay(CALL_LOG_QUERY_DELAY_MILLIS)
                val candidate = callLogVerifier.findLatestMissedOrRejectedCall()
                if (candidate != null) {
                    handleMissedCallUseCase(candidate)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Missed call handling failed: ${e.javaClass.simpleName}")
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "CallStateReceiver"
        const val CALL_LOG_QUERY_DELAY_MILLIS: Long = 1_200L
    }
}
