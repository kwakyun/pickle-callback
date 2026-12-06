package com.picklecallback.domain.rules

import javax.inject.Inject

/**
 * Normalizes raw phone numbers from call logs or user input into digits-only Korean format
 * and validates Korean 010 mobile numbers.
 */
class PhoneNormalizer @Inject constructor() {

    /**
     * Strips all non-digit characters (spaces, hyphens, parentheses, plus signs, etc.)
     * and converts Korean international prefixes (`+8210...`, `8210...`, `+82010...`, `82010...`)
     * into domestic `010...` format.
     */
    fun normalize(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.startsWith("8210") && digits.length == 12 -> "0" + digits.substring(2)
            digits.startsWith("82010") && digits.length == 13 -> digits.substring(2)
            else -> digits
        }
    }

    /**
     * Returns true only when [normalized] matches the Korean 010 mobile pattern `^010\d{8}$`.
     */
    fun isKoreanMobile010(normalized: String): Boolean =
        KOREAN_MOBILE_010_REGEX.matches(normalized)

    /**
     * Formats a normalized Korean 010 mobile number (`01012345678`) as `010-1234-5678`.
     * Returns [normalized] unchanged for any non-standard input.
     */
    fun formatForDisplay(normalized: String): String {
        if (!isKoreanMobile010(normalized)) {
            return normalized
        }
        return "${normalized.substring(0, 3)}-${normalized.substring(3, 7)}-${normalized.substring(7, 11)}"
    }

    companion object {
        private val KOREAN_MOBILE_010_REGEX = Regex("^010\\d{8}$")
    }
}
