package com.picklecallback.pipeline.sms

import android.telephony.SmsManager
import org.junit.Assert.assertEquals
import org.junit.Test

class SmsSentReceiverErrorMappingTest {

    @Test
    fun `maps standard SmsManager failure codes to descriptive reasons`() {
        assertEquals(
            "SMS_ERROR_GENERIC",
            SmsSentReceiver.mapResultCodeToErrorReason(SmsManager.RESULT_ERROR_GENERIC_FAILURE),
        )
        assertEquals(
            "SMS_ERROR_NO_SERVICE",
            SmsSentReceiver.mapResultCodeToErrorReason(SmsManager.RESULT_ERROR_NO_SERVICE),
        )
        assertEquals(
            "SMS_ERROR_NULL_PDU",
            SmsSentReceiver.mapResultCodeToErrorReason(SmsManager.RESULT_ERROR_NULL_PDU),
        )
        assertEquals(
            "SMS_ERROR_RADIO_OFF",
            SmsSentReceiver.mapResultCodeToErrorReason(SmsManager.RESULT_ERROR_RADIO_OFF),
        )
    }

    @Test
    fun `maps unrecognized result code to fallback error code string`() {
        assertEquals(
            "SMS_ERROR_CODE_999",
            SmsSentReceiver.mapResultCodeToErrorReason(999),
        )
    }
}
