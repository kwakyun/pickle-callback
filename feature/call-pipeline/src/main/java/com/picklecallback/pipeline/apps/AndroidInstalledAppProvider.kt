package com.picklecallback.pipeline.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.picklecallback.domain.port.InstalledAppProvider
import com.picklecallback.model.InstalledAppInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Queries installed launcher apps via `ACTION_MAIN` + `CATEGORY_LAUNCHER`, backed by the
 * `<queries>` intent declaration in `AndroidManifest.xml` (never requiring `QUERY_ALL_PACKAGES`).
 */
@Singleton
class AndroidInstalledAppProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : InstalledAppProvider {

    override suspend fun getLaunchableApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val packageManager = context.packageManager
        val selfPackageName = context.packageName
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(0L),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(launcherIntent, 0)
        }

        val uniqueByPackage = LinkedHashMap<String, InstalledAppInfo>()
        for (resolveInfo in resolveInfos) {
            val packageName = resolveInfo.activityInfo?.packageName ?: continue
            if (packageName.isBlank() || packageName == selfPackageName) {
                continue
            }
            if (uniqueByPackage.containsKey(packageName)) {
                continue
            }
            val label = resolveInfo.loadLabel(packageManager)
                ?.toString()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: packageName

            uniqueByPackage[packageName] = InstalledAppInfo(
                packageName = packageName,
                label = label,
            )
        }

        uniqueByPackage.values.sortedWith(
            compareBy<InstalledAppInfo> { it.label.lowercase(Locale.getDefault()) }
                .thenBy { it.packageName },
        )
    }
}
