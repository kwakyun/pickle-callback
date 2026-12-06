package com.picklecallback.model

/**
 * Minimal metadata for a launchable app installed on the device, used for selecting the Pickle app.
 */
data class InstalledAppInfo(
    val packageName: String,
    val label: String,
)
