package com.example.utils

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import com.example.AppTrackerOpenerActivity
import com.example.feature.sidebar.TrackedAppInfo

object AppTrackerHelper {

    fun isAppTrackerConfigured(context: Context): Boolean {
        val prefs = context.getSharedPreferences("FloatingReaderPrefs", Context.MODE_PRIVATE)
        if (com.example.core.PageManager.isPageTypePresentInPrefs(prefs, "app_tracker")) return true
        val appPrefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        return com.example.core.PageManager.isPageTypePresentInPrefs(appPrefs, "app_tracker")
    }

    /**
     * Checks if the specific container currently hosts an App Tracker page.
     * Container isolation: only sync within the same container.
     */
    fun hasAppTrackerInContainer(context: Context, containerId: String): Boolean {
        return try {
            val pageManager = com.example.core.PageManager.getInstance(context)
            val pages = pageManager.getPageStack(containerId)
            pages.any { it.pageType == "app_tracker" }
        } catch (e: Exception) {
            false
        }
    }

    fun checkUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Returns installed apps that are not currently marked force-stopped.
     *
     * FLAG_STOPPED excludes packages Android currently marks force-stopped. It does not prove
     * that another app has a live process or service. This is a one-shot PackageManager scan.
     */
    fun getForceStopCandidates(context: Context, containerId: String = "sidebar"): List<TrackedAppInfo> {
        val packageManager = context.packageManager
        val excludedPackages = getForceStopWhitelist(context, containerId)
        val installedApplications = try {
            packageManager.getInstalledApplications(0)
        } catch (error: SecurityException) {
            com.example.core.LogKeeper.logError(context, "AppTrackerHelper", "Installed-app discovery was denied", error)
            return emptyList()
        } catch (error: RuntimeException) {
            com.example.core.LogKeeper.logError(context, "AppTrackerHelper", "Installed-app discovery failed", error)
            return emptyList()
        }

        return installedApplications.mapNotNull { appInfo ->
            if (!shouldIncludeForceStopCandidate(
                    packageName = appInfo.packageName,
                    ownPackageName = context.packageName,
                    excludedPackages = excludedPackages,
                    isStopped = { (appInfo.flags and ApplicationInfo.FLAG_STOPPED) != 0 }
                )
            ) return@mapNotNull null

            try {
                TrackedAppInfo(
                    packageName = appInfo.packageName,
                    appName = packageManager.getApplicationLabel(appInfo).toString(),
                    lastUsedTime = 0L,
                    isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                )
            } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
                null
            } catch (_: SecurityException) {
                null
            } catch (_: RuntimeException) {
                null
            }
        }.sortedWith(
            compareBy<TrackedAppInfo> { it.appName.lowercase(java.util.Locale.ROOT) }
                .thenBy { it.packageName }
        )
    }

    /** Compatibility wrapper for existing callers of the former recent-app scan. */
    fun getRecentApps(context: Context, containerId: String = "sidebar"): List<TrackedAppInfo> =
        getForceStopCandidates(context, containerId)

    internal fun shouldIncludeForceStopCandidate(
        packageName: String,
        ownPackageName: String,
        excludedPackages: Set<String>,
        isStopped: () -> Boolean
    ): Boolean = packageName.isNotBlank() &&
        packageName != ownPackageName &&
        packageName !in excludedPackages &&
        !isStopped()
    fun getContainerWhitelistKey(containerId: String): String =
        if (containerId.isNotBlank() && containerId != "sidebar") "handle_${containerId}_app_tracker_whitelist" else "app_tracker_whitelist_current"

    fun getForceStopWhitelistKey(containerId: String): String =
        if (containerId.isNotBlank() && containerId != "sidebar") "handle_${containerId}_force_stop_whitelist" else "force_stop_whitelist_current"

    fun syncOnDemand(context: Context, containerId: String) {
        // Clean sync without merging to prevent zombie whitelisted apps
        val prefs = context.getSharedPreferences("FloatingReaderPrefs", Context.MODE_PRIVATE)
        val forceStopKey = getForceStopWhitelistKey(containerId)
        val trackerKey = getContainerWhitelistKey(containerId)

        val trackerSet = prefs.getStringSet(trackerKey, null)
        val forceStopSet = prefs.getStringSet(forceStopKey, null)

        if (trackerSet != null && forceStopSet == null) {
            prefs.edit().putStringSet(forceStopKey, trackerSet).commit()
            com.example.core.OverlaySyncManager.syncStringSet(context, forceStopKey, trackerSet)
        } else if (forceStopSet != null && trackerSet == null) {
            prefs.edit().putStringSet(trackerKey, forceStopSet).commit()
            com.example.core.OverlaySyncManager.syncStringSet(context, trackerKey, forceStopSet)
        }
    }

    fun getForceStopWhitelist(context: Context, containerId: String = "sidebar"): Set<String> {
        val prefs = context.getSharedPreferences("FloatingReaderPrefs", Context.MODE_PRIVATE)
        val forceStopKey = getForceStopWhitelistKey(containerId)
        val forceStopSet = prefs.getStringSet(forceStopKey, null)
        if (forceStopSet != null) return forceStopSet
        return getWhitelist(context, containerId)
    }

    fun saveForceStopWhitelist(context: Context, containerId: String = "sidebar", whitelist: Set<String>) {
        val prefs = context.getSharedPreferences("FloatingReaderPrefs", Context.MODE_PRIVATE)
        val forceStopKey = getForceStopWhitelistKey(containerId)
        val editor = prefs.edit().putStringSet(forceStopKey, whitelist)
        if (containerId == "sidebar" || containerId == "handle_1_swipe_left" || containerId == "handle_1") {
            editor.putStringSet("force_stop_whitelist_current", whitelist)
        }
        if (hasAppTrackerInContainer(context, containerId)) {
            val trackerKey = getContainerWhitelistKey(containerId)
            editor.putStringSet(trackerKey, whitelist)
            if (containerId == "sidebar" || containerId == "handle_1_swipe_left" || containerId == "handle_1") {
                editor.putStringSet("app_tracker_whitelist_current", whitelist)
            }
            com.example.core.OverlaySyncManager.syncStringSet(context, trackerKey, whitelist)
        }
        editor.commit()
        com.example.core.OverlaySyncManager.syncStringSet(context, forceStopKey, whitelist)
    }

    fun getWhitelist(context: Context, containerId: String = "sidebar"): Set<String> {
        val prefs = context.getSharedPreferences("FloatingReaderPrefs", Context.MODE_PRIVATE)
        val containerKey = getContainerWhitelistKey(containerId)
        val containerSet = prefs.getStringSet(containerKey, null)
        if (containerSet != null) return containerSet

        val forceStopKey = getForceStopWhitelistKey(containerId)
        val forceStopSet = prefs.getStringSet(forceStopKey, null)
        if (forceStopSet != null) return forceStopSet

        // Backward compatibility fallback for primary/legacy container
        if (containerId == "sidebar" || containerId == "handle_1_swipe_left" || containerId == "handle_1") {
            val legacy = prefs.getStringSet("app_tracker_whitelist_current", null)
                ?: prefs.getStringSet("force_stop_whitelist_current", null)
            if (legacy != null) {
                return legacy
            }
        }

        return emptySet()
    }

    fun saveWhitelist(context: Context, containerId: String = "sidebar", whitelist: Set<String>) {
        val prefs = context.getSharedPreferences("FloatingReaderPrefs", Context.MODE_PRIVATE)
        val containerKey = getContainerWhitelistKey(containerId)
        val forceStopKey = getForceStopWhitelistKey(containerId)
        val editor = prefs.edit()
            .putStringSet(containerKey, whitelist)
            .putStringSet(forceStopKey, whitelist)
        if (containerId == "sidebar" || containerId == "handle_1_swipe_left" || containerId == "handle_1") {
            editor.putStringSet("app_tracker_whitelist_current", whitelist)
            editor.putStringSet("force_stop_whitelist_current", whitelist)
        }
        editor.commit()
        com.example.core.OverlaySyncManager.syncStringSet(context, containerKey, whitelist)
        com.example.core.OverlaySyncManager.syncStringSet(context, forceStopKey, whitelist)
    }

    fun getRunningPackagesToStop(context: Context, containerId: String = "sidebar"): List<String> {
        return getForceStopCandidates(context, containerId).map { it.packageName }
    }

    fun startForceStopSequence(context: Context, containerId: String = "sidebar"): Boolean {
        val packagesToStop = getRunningPackagesToStop(context, containerId)
        if (packagesToStop.isEmpty()) {
            Toast.makeText(context, "No apps available to force stop", Toast.LENGTH_SHORT).show()
            return false
        }

        val intent = Intent(context, AppTrackerOpenerActivity::class.java).apply {
            putStringArrayListExtra("packages", ArrayList(packagesToStop))
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to open the app sequence", Toast.LENGTH_SHORT).show()
            false
        }
    }
}
