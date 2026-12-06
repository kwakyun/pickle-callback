package com.picklecallback.domain.rules

import javax.inject.Inject

/**
 * Masks phone numbers before persistence or display in logs/notifications so raw caller numbers
 * are never stored or exposed.
 */
class PhoneMasker @Inject constructor() {

    /**
     * Masks [normalized] into a privacy-preserving representation:
     * - Standard 11-digit numbers (e.g., `01012345678`) -> `010-****-5678`
     * - Non-standard, short, or blank inputs are safely masked without throwing or exposing all digits.
     */
    fun mask(normalized: String): String {
        val digits = normalized.filter { it.isDigit() }
        if (digits.isEmpty()) {
            return FALLBACK_MASK
        }

        return when {
            digits.length >= 11 -> {
                "${digits.take(3)}-****-${digits.takeLast(4)}"
            }
            digits.length == 10 && digits.startsWith("02") -> {
                "02-****-${digits.takeLast(4)}"
            }
            digits.length == 10 -> {
                "${digits.take(3)}-***-${digits.takeLast(4)}"
            }
            digits.length == 9 && digits.startsWith("02") -> {
                "02-***-${digits.takeLast(4)}"
            }
            digits.length in 5..9 -> {
                "${digits.take(2)}${"*".repeat(digits.length - 4)}${digits.takeLast(2)}"
            }
            digits.length in 3..4 -> {
                "${digits.first()}${"*".repeat(digits.length - 2)}${digits.last()}"
            }
            else -> {
                "*".repeat(digits.length)
            }
        }
    }

    companion object {
        private const val FALLBACK_MASK = "****"
    }
}
