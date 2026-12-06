package com.picklecallback.domain.usecase

import com.picklecallback.domain.port.TimeProvider
import com.picklecallback.domain.rules.PhoneNormalizer
import com.picklecallback.model.DefaultTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildPicklePromptUseCaseTest {

    private val fakeTimeProvider = object : TimeProvider {
        override fun nowMillis(): Long = 1_700_000_000_000L
        override fun currentDayOfWeekIso(nowMillis: Long): Int = 1
        override fun currentMinuteOfDay(nowMillis: Long): Int = 14 * 60 + 25
        override fun formatTimeHHmm(epochMillis: Long): String = "14:25"
    }

    private val useCase = BuildPicklePromptUseCase(
        phoneNormalizer = PhoneNormalizer(),
        timeProvider = fakeTimeProvider,
    )

    @Test
    fun `replaces phone and missed_time placeholders in default template`() {
        val result = useCase(
            template = DefaultTemplates.DEFAULT_PROMPT_TEMPLATE,
            rawOrNormalizedPhone = "01012345678",
            occurredAtMillis = 1_700_000_000_000L,
        )

        assertTrue(result.contains("- 대상 번호: 010-1234-5678"))
        assertTrue(result.contains("- 부재중 시각: 14:25"))
        assertFalse(result.contains(DefaultTemplates.PLACEHOLDER_PHONE))
        assertFalse(result.contains(DefaultTemplates.PLACEHOLDER_MISSED_TIME))
    }

    @Test
    fun `normalizes international +82 number before formatting`() {
        val result = useCase(
            template = "번호={phone}, 시각={missed_time}, 재확인={phone}",
            rawOrNormalizedPhone = "+82 10-9876-5432",
            occurredAtMillis = 1_700_000_000_000L,
        )

        assertEquals("번호=010-9876-5432, 시각=14:25, 재확인=010-9876-5432", result)
    }

    @Test
    fun `preserves trimmed non-010 phone input safely`() {
        val result = useCase(
            template = "{phone} @ {missed_time}",
            rawOrNormalizedPhone = " 02-1234-5678 ",
            occurredAtMillis = 1_700_000_000_000L,
        )

        assertEquals("02-1234-5678 @ 14:25", result)
    }
}
