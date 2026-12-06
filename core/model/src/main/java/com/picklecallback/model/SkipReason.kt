package com.picklecallback.model

/**
 * Standardized reasons explaining why a missed call did not trigger an auto-reply SMS.
 */
enum class SkipReason {
    /** Normalized number does not match Korean 010 mobile pattern (^010\d{8}$). */
    NON_MOBILE,

    /** Normalized number is on the user-defined exclusion list. */
    EXCLUDED_NUMBER,

    /** Number is saved in device contacts and excludeSavedContacts is enabled. */
    SAVED_CONTACT,

    /** Same hashed number already received an auto-reply SMS within the last 10 minutes. */
    COOLDOWN,

    /** Master auto-reply switch is turned off. */
    AUTO_REPLY_DISABLED,

    /** Schedule mode is enabled and current time is outside all enabled schedules. */
    OUTSIDE_SCHEDULE,
}
