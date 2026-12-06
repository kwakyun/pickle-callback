package com.picklecallback.domain.usecase

import com.picklecallback.domain.handoff.CallbackHandoffStrategy
import com.picklecallback.domain.port.ContactLookup
import com.picklecallback.domain.port.LocalSaltProvider
import com.picklecallback.domain.port.SmsSender
import com.picklecallback.domain.port.TimeProvider
import com.picklecallback.domain.repository.CallbackLogRepository
import com.picklecallback.domain.repository.CooldownRepository
import com.picklecallback.domain.repository.ExclusionRepository
import com.picklecallback.domain.repository.ScheduleRepository
import com.picklecallback.domain.repository.SettingsRepository
import com.picklecallback.domain.rules.PhoneHasher
import com.picklecallback.domain.rules.PhoneMasker
import com.picklecallback.domain.rules.PhoneNormalizer
import com.picklecallback.domain.rules.ScheduleEvaluator
import com.picklecallback.model.CallbackLog
import com.picklecallback.model.CallbackStatus
import com.picklecallback.model.DefaultTemplates
import com.picklecallback.model.MissedCallCandidate
import com.picklecallback.model.SkipReason
import com.picklecallback.model.SmsSendResult
import javax.inject.Inject

/**
 * Outcome of evaluating and handling a single [MissedCallCandidate].
 */
sealed interface HandleMissedCallResult {
    /** Ignored without writing a callback log (disabled, rejected-off, outside schedule, or duplicate CallLog ID). */
    data object Ignored : HandleMissedCallResult

    /** Filtered out by caller rules or 10-minute cooldown; recorded as [CallbackStatus.SKIPPED]. */
    data class Skipped(val reason: SkipReason) : HandleMissedCallResult

    /** Auto-reply SMS was dispatched and Pickle handoff was triggered. */
    data class Dispatched(val logId: Long) : HandleMissedCallResult

    /** Auto-reply SMS failed immediately during dispatch; log status updated to [CallbackStatus.FAILED]. */
    data class Failed(val logId: Long, val reason: String) : HandleMissedCallResult
}

/**
 * Orchestrates the end-to-end missed-call evaluation, privacy-preserving logging, 10-minute cooldown,
 * automatic SMS dispatch, and Pickle AI handoff.
 */
class HandleMissedCallUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val scheduleRepository: ScheduleRepository,
    private val callbackLogRepository: CallbackLogRepository,
    private val exclusionRepository: ExclusionRepository,
    private val cooldownRepository: CooldownRepository,
    private val contactLookup: ContactLookup,
    private val localSaltProvider: LocalSaltProvider,
    private val smsSender: SmsSender,
    private val callbackHandoffStrategy: CallbackHandoffStrategy,
    private val timeProvider: TimeProvider,
    private val phoneNormalizer: PhoneNormalizer,
    private val phoneMasker: PhoneMasker,
    private val phoneHasher: PhoneHasher,
    private val scheduleEvaluator: ScheduleEvaluator,
    private val buildPicklePromptUseCase: BuildPicklePromptUseCase,
) {
    suspend operator fun invoke(candidate: MissedCallCandidate): HandleMissedCallResult {
        val settings = settingsRepository.getSettings()

        // (1) Master switch OFF -> ignore
        if (!settings.autoReplyEnabled) {
            return HandleMissedCallResult.Ignored
        }

        // (2) Directly rejected call while option OFF -> ignore
        if (candidate.isRejected && !settings.includeRejectedCalls) {
            return HandleMissedCallResult.Ignored
        }

        val nowMillis = timeProvider.nowMillis()

        // (3) Schedule mode enabled and outside all enabled schedules -> ignore
        if (settings.scheduleModeEnabled) {
            val enabledSchedules = scheduleRepository.getEnabledSchedules()
            val isoDayOfWeek = timeProvider.currentDayOfWeekIso(nowMillis)
            val minuteOfDay = timeProvider.currentMinuteOfDay(nowMillis)
            if (!scheduleEvaluator.isActive(enabledSchedules, isoDayOfWeek, minuteOfDay)) {
                return HandleMissedCallResult.Ignored
            }
        }

        // (4) Duplicate CallLog._ID -> ignore
        if (callbackLogRepository.existsByCallLogId(candidate.callLogId)) {
            return HandleMissedCallResult.Ignored
        }

        val normalizedNumber = phoneNormalizer.normalize(candidate.rawNumber)
        val maskedNumber = phoneMasker.mask(normalizedNumber)

        // (5) Non-Korean 010 mobile -> SKIPPED(NON_MOBILE)
        if (!phoneNormalizer.isKoreanMobile010(normalizedNumber)) {
            return recordSkipped(candidate, maskedNumber, SkipReason.NON_MOBILE, nowMillis)
        }

        // (6) Explicitly excluded number -> SKIPPED(EXCLUDED_NUMBER)
        if (exclusionRepository.isExcluded(normalizedNumber)) {
            return recordSkipped(candidate, maskedNumber, SkipReason.EXCLUDED_NUMBER, nowMillis)
        }

        // (7) Saved contact when contact exclusion is enabled -> SKIPPED(SAVED_CONTACT)
        if (settings.excludeSavedContacts && contactLookup.isSavedInContacts(normalizedNumber)) {
            return recordSkipped(candidate, maskedNumber, SkipReason.SAVED_CONTACT, nowMillis)
        }

        // (8) Within 10-minute cooldown (hashed with local salt) -> SKIPPED(COOLDOWN)
        val salt = localSaltProvider.getOrCreateSalt()
        val numberHash = phoneHasher.hash(salt, normalizedNumber)
        if (cooldownRepository.isInCooldown(numberHash, nowMillis)) {
            return recordSkipped(candidate, maskedNumber, SkipReason.COOLDOWN, nowMillis)
        }

        // (9) Record SENDING log + 10-minute cooldown + dispatch SMS + trigger Pickle handoff
        val logId = callbackLogRepository.insert(
            CallbackLog(
                callLogId = candidate.callLogId,
                maskedNumber = maskedNumber,
                occurredAt = candidate.occurredAt,
                status = CallbackStatus.SENDING,
                reason = null,
                createdAt = nowMillis,
            ),
        )
        if (logId == DUPLICATE_INSERT_ID) {
            return HandleMissedCallResult.Ignored
        }

        cooldownRepository.recordSent(
            numberHash = numberHash,
            sentAtMillis = nowMillis,
            expiresAtMillis = nowMillis + DefaultTemplates.COOLDOWN_DURATION_MILLIS,
        )

        val smsMessage = settings.smsTemplate.ifBlank { DefaultTemplates.DEFAULT_SMS_TEMPLATE }
        return when (val sendResult = smsSender.send(logId, normalizedNumber, smsMessage)) {
            is SmsSendResult.Failed -> {
                callbackLogRepository.updateStatus(
                    logId = logId,
                    status = CallbackStatus.FAILED,
                    reason = sendResult.reason,
                )
                HandleMissedCallResult.Failed(logId = logId, reason = sendResult.reason)
            }
            SmsSendResult.Dispatched -> {
                val promptTemplate = settings.promptTemplate.ifBlank { DefaultTemplates.DEFAULT_PROMPT_TEMPLATE }
                val prompt = buildPicklePromptUseCase(
                    template = promptTemplate,
                    rawOrNormalizedPhone = normalizedNumber,
                    occurredAtMillis = candidate.occurredAt,
                )
                callbackHandoffStrategy.trigger(
                    prompt = prompt,
                    maskedNumber = maskedNumber,
                    occurredAtMillis = candidate.occurredAt,
                    isTest = false,
                )
                HandleMissedCallResult.Dispatched(logId = logId)
            }
        }
    }

    private suspend fun recordSkipped(
        candidate: MissedCallCandidate,
        maskedNumber: String,
        reason: SkipReason,
        nowMillis: Long,
    ): HandleMissedCallResult {
        val logId = callbackLogRepository.insert(
            CallbackLog(
                callLogId = candidate.callLogId,
                maskedNumber = maskedNumber,
                occurredAt = candidate.occurredAt,
                status = CallbackStatus.SKIPPED,
                reason = reason.name,
                createdAt = nowMillis,
            ),
        )
        return if (logId == DUPLICATE_INSERT_ID) {
            HandleMissedCallResult.Ignored
        } else {
            HandleMissedCallResult.Skipped(reason)
        }
    }

    companion object {
        private const val DUPLICATE_INSERT_ID = -1L
    }
}
