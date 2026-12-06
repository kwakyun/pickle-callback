package com.picklecallback.model

/**
 * Default templates and policy constants shared across all modules.
 */
object DefaultTemplates {
    /**
     * Default polite auto-reply SMS text (68 characters, fits in a single 70-char Korean SMS segment).
     */
    const val DEFAULT_SMS_TEMPLATE: String =
        "지금 전화를 받을 수 없어 죄송합니다. 곧 제 AI 비서 피클 에이전트가 02 번호로 전화드리니 받아주시면 감사하겠습니다."

    /**
     * Default structured Pickle AI agent callback prompt template.
     * Supports placeholders [PLACEHOLDER_PHONE] and [PLACEHOLDER_MISSED_TIME].
     */
    val DEFAULT_PROMPT_TEMPLATE: String =
        """
        [부재중 콜백 요청]
        - 대상 번호: {phone}
        - 부재중 시각: {missed_time}
        - 참고: 상대방에게 이미 안내 문자를 발송함

        [수행 지침]
        1. 위 번호로 전화해, 초반 상황 설명은 길게 하지 말고 정중하고 간결하게 인사 및 부재중 사과만 짧게 전할 것.
        2. 바로 용건, 회신 필요 여부, 긴급 사항을 깔끔하게 확인할 것.
        3. 임의의 확답이나 일정 약속은 하지 말고, 내용을 전달한 뒤 직접 연락드리겠다고 안내할 것.

        [결과 보고]
        - 통화 종료 후 상대방의 핵심 용건과 회신 필요 여부를 간결하게 요약해 보고할 것.
        """.trimIndent()

    const val PLACEHOLDER_PHONE: String = "{phone}"
    const val PLACEHOLDER_MISSED_TIME: String = "{missed_time}"

    /** Standard Korean UCS-2 single SMS segment character limit. */
    const val SMS_MAX_SINGLE_LENGTH: Int = 70

    /** Duplicate send cooldown duration per hashed phone number (10 minutes). */
    const val COOLDOWN_DURATION_MILLIS: Long = 10L * 60L * 1000L

    /** Retention window for masked callback logs (24 hours). */
    const val LOG_RETENTION_MILLIS: Long = 24L * 60L * 60L * 1000L

    /** Sample phone number used for prompt preview and test handoff notifications. */
    const val SAMPLE_TEST_PHONE: String = "010-0000-0000"
}
