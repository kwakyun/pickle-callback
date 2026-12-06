package com.picklecallback.domain.rules

import com.picklecallback.model.DefaultTemplates
import javax.inject.Inject

/**
 * Character count and SMS segmentation breakdown for an auto-reply message.
 */
data class SmsLengthInfo(
    val length: Int,
    val maxSingleLength: Int,
    val isOverLimit: Boolean,
    val segmentCount: Int,
)

/**
 * Inspects Korean UCS-2 SMS length against the 70-character single-segment limit
 * and calculates expected multipart segment count.
 */
class SmsLengthChecker @Inject constructor() {

    fun inspect(message: String): SmsLengthInfo {
        val length = message.length
        val maxSingleLength = DefaultTemplates.SMS_MAX_SINGLE_LENGTH
        val isOverLimit = length > maxSingleLength
        val segmentCount = when {
            length == 0 -> 0
            length <= maxSingleLength -> 1
            else -> (length + UCS2_MULTIPART_SEGMENT_LENGTH - 1) / UCS2_MULTIPART_SEGMENT_LENGTH
        }
        return SmsLengthInfo(
            length = length,
            maxSingleLength = maxSingleLength,
            isOverLimit = isOverLimit,
            segmentCount = segmentCount,
        )
    }

    companion object {
        private const val UCS2_MULTIPART_SEGMENT_LENGTH = 67
    }
}
