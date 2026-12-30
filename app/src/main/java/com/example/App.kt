package com.example

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import com.example.core.FloatingWindowManager
import com.example.feature.sidebar.SidebarWindowCoordinator
import com.example.feature.language.LanguageFeatureSettings
import com.example.core.LogKeeper
import com.example.core.OverlayAccessPolicy
import com.example.core.OverlayWindowRegistry
import org.fossify.commons.FossifyApp
import shura.home.helpers.AddElementBridge
import shura.home.helpers.Config
import shura.home.helpers.LogCatcher

/**
 * Single Vian World Application entry point.
 *
 * Sidebar keeps its resident runtime in the default process. The Android-managed launcher
 * Home Activity lives in :home, while Settings and other heavyweight UI live in :heavy.
 */
class App : FossifyApp() {

    override fun onCreate() {
        super.onCreate()

        // One crash/logging foundation is installed by Sidebar in each process.
        LogKeeper.init(this)
        // Keep Android text-selection actions synchronized with durable feature switches in every process.
        LanguageFeatureSettings.getInstance(this).syncProcessTextComponents()
        OverlayAccessPolicy.registerProcessReceiver(this) { suppressed ->
            OverlayWindowRegistry.setSuppressed(suppressed)
            if (getProcessNameCompat() == packageName) {
                FloatingWindowManager.setOverlaySuppressedIfInitialized(suppressed)
            }
        }
        LogCatcher.setBackend(object : LogCatcher.Backend {
            override fun log(tag: String, message: String, throwable: Throwable?) {
                if (throwable == null) {
                    LogKeeper.log(this@App, tag, message)
                } else {
                    LogKeeper.logError(this@App, tag, message, throwable)
                }
            }

            override fun logCrash(threadName: String, throwable: Throwable) {
                LogKeeper.logCrash(this@App, threadName, throwable)
            }

            override fun readLogs(): String {
                return LogKeeper.getDiagnosticLogs(this@App) +
                    "\n\n" + LogKeeper.getCrashLogs(this@App)
            }

            override fun clearLogs() {
                LogKeeper.clearLogs(this@App)
            }

            override fun setEnabled(enabled: Boolean) {
                LogKeeper.setMasterEnabled(enabled)
            }
        })
        LogCatcher.init(this)

        when {
            isProcess(":home") -> {
                initializeLauncherTheme()
                installSidebarAddElementDelegate()
            }
            isProcess(":heavy") -> {
                // Launcher Settings uses the same Fossify-backed preference/theme layer,
                // but Home-only integrations are deliberately not installed here.
                initializeLauncherTheme()
            }
            else -> {
                if (getProcessNameCompat() == packageName) {
                    eu.faircode.netguard.ShieldDiagnostics.setSink { component, message, error ->
                        LogKeeper.recordWorkSample(this@App, "Firewall", "diagnostic_event", failed = error != null)
                        val command = Regex("Command=([A-Za-z0-9_]+)").find(message)?.groupValues?.getOrNull(1) ?: "event"
                        val safeSummary = "component=$component command=$command"
                        if (error == null) {
                            LogKeeper.log(this@App, "Firewall", safeSummary)
                        } else {
                            LogKeeper.logError(this@App, "Firewall", safeSummary, error)
                        }
                    }
                    LogKeeper.log(this, "Firewall", "Host diagnostics bridge registered")
                    // Restore persisted standalone Floating Triggers in the authoritative Main
                    // process; :heavy must never create duplicate overlay windows.
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)) {
                        try {
                            val restored = com.example.feature.floating.trigger.FloatingTriggerManager
                                .getInstance(this)
                                .restoreActiveTriggers()
                            LogKeeper.log(this, "FloatingTrigger", "Startup restore completed count=$restored")
                        } catch (t: Throwable) {
                            LogKeeper.logError(this, "FloatingTrigger", "Startup restore failed", t)
                        }
                    }
                    // Firewall's ApplicationEx is not the host Application class.
                    eu.faircode.netguard.ApplicationEx.initializeHostRuntime(this)
                }
            }
        }
    }

    private fun initializeLauncherTheme() {
        try {
            val config = Config(this)
            if (!config.sharedPrefs.getBoolean("vian_home_light_theme_applied", false)) {
                config.backgroundColor = Color.parseColor("#FAFAFA")
                config.textColor = Color.parseColor("#212121")
                val skyBlue = Color.parseColor("#0288D1")
                config.primaryColor = skyBlue
                config.accentColor = skyBlue
                config.appIconColor = skyBlue
                config.sharedPrefs.edit()
                    .putBoolean("vian_home_light_theme_applied", true)
                    .apply()
            }
        } catch (_: Exception) {
            // Theme defaults must never prevent Sidebar or the Home Activity from starting.
        }
    }

    private fun installSidebarAddElementDelegate() {
        AddElementBridge.setDelegate(object : AddElementBridge.Delegate {
            override fun openAddElementUi(
                activity: shura.home.activities.MainActivity,
                targetX: Float?,
                targetY: Float?
            ) {
                // Preserve the target cell before opening Sidebar's picker.
                // This method owns pending placement state and the result callback.
                activity.showAddSidebarElementPicker(targetX, targetY)
            }
        })
    }

    private fun isProcess(suffix: String): Boolean =
        getProcessNameCompat()?.endsWith(suffix) == true

    private fun getProcessNameCompat(): String? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            android.app.Application.getProcessName()
        } else {
            try {
                val pid = Process.myPid()
                val am = getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
                am?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
            } catch (_: Exception) {
                null
            }
        }
    }

    private inline fun measureTrimCleanup(component: String, cleanup: () -> Unit) {
        val startedAt = SystemClock.elapsedRealtime()
        var failed = false
        try {
            cleanup()
        } catch (t: Throwable) {
            failed = true
            LogKeeper.logError(this, "MemoryTrim", "cleanup failed component=$component", t)
            throw t
        } finally {
            LogKeeper.recordWorkSample(
                this,
                "MemoryTrim",
                component,
                SystemClock.elapsedRealtime() - startedAt,
                failed
            )
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        LogKeeper.log(this, "Memory", "ON_LOW_MEMORY callback")
        LogKeeper.logMemorySnapshot(this, "on-low-memory")
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        LogKeeper.logMemoryTrim(this, level)
        when {
            isProcess(":home") -> {
                // The launcher owns its own Home lifecycle/cache cleanup.
            }
            isProcess(":heavy") -> {
                measureTrimCleanup("HeavyPageHost") {
                    com.example.feature.heavy.page.HeavyPageHostManager.getInstance(this).onTrimMemory(level)
                }
                measureTrimCleanup("HeavyFloatingHost") {
                    com.example.feature.floating.HeavyFloatingHost.getInstance(this).onTrimMemory(level)
                }
            }
            else -> {
                if (getProcessNameCompat() == packageName) {
                    measureTrimCleanup("SidebarWindowCoordinator") {
                        SidebarWindowCoordinator.getInstance(this).onTrimMemory(level)
                    }
                }
                measureTrimCleanup("FloatingWindowManager") {
                    FloatingWindowManager.getInstance(this).onTrimMemory(level)
                }
            }
        }
    }
}
