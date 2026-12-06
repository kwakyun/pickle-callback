package com.picklecallback.domain.port

import com.picklecallback.model.InstalledAppInfo

/**
 * Port for querying launchable apps installed on the device so the user can choose the Pickle app.
 *
 * Privacy invariant: implementations must rely on `<queries>` for ACTION_MAIN / CATEGORY_LAUNCHER
 * and must NEVER require `QUERY_ALL_PACKAGES`.
 */
interface InstalledAppProvider {
    /**
     * Returns all launchable apps installed on the device, sorted alphabetically by [InstalledAppInfo.label].
     */
    suspend fun getLaunchableApps(): List<InstalledAppInfo>
}
