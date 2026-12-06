package com.picklecallback.domain.usecase

import com.picklecallback.domain.port.TimeProvider
import com.picklecallback.domain.rules.PhoneNormalizer
import com.picklecallback.model.DefaultTemplates
import javax.inject.Inject

/**
 * Populates a Pickle AI agent callback prompt template by replacing `{phone}` and `{missed_time}`.
 */
class BuildPicklePromptUseCase @Inject constructor(
    private val phoneNormalizer: PhoneNormalizer,
    private val timeProvider: TimeProvider,
) {
    operator fun invoke(
        template: String,
        rawOrNormalizedPhone: String,
        occurredAtMillis: Long,
    ): String {
        val normalized = phoneNormalizer.normalize(rawOrNormalizedPhone)
        val formattedPhone = if (phoneNormalizer.isKoreanMobile010(normalized)) {
            phoneNormalizer.formatForDisplay(normalized)
        } else {
            rawOrNormalizedPhone.trim()
        }
        val formattedTime = timeProvider.formatTimeHHmm(occurredAtMillis)

        return template
            .replace(DefaultTemplates.PLACEHOLDER_PHONE, formattedPhone)
            .replace(DefaultTemplates.PLACEHOLDER_MISSED_TIME, formattedTime)
    }
}
