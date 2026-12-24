package shura.home.helpers

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.fossify.commons.activities.BaseSimpleActivity
import org.fossify.commons.dialogs.SecurityDialog
import org.fossify.commons.extensions.baseConfig
import org.fossify.commons.extensions.toast
import org.fossify.commons.helpers.ensureBackgroundThread
import shura.home.R
import shura.home.extensions.config
import shura.home.extensions.lockedAppsDB
import shura.home.models.LockedApp
import shura.home.models.HomeScreenGridItem

internal object SidebarElementLockPolicy {
    const val PREFIX = "sidebar-element:"

    fun canonicalElementId(elementId: String): String {
        val parts = elementId.split(":", limit = 3)
        val stableId = parts.getOrNull(1)?.takeIf { it.isNotBlank() }
        return when (parts.firstOrNull()) {
            "folder", "link", "spacer", "widget", "popup_widget" ->
                stableId?.let { parts[0] + ":" + it } ?: elementId
            "app" -> elementId.substringAfter("app:").substringBefore(":")
                .takeIf { it.isNotBlank() }?.let { "app:" + it } ?: elementId
            "pwa" -> elementId.substringAfter("pwa:").substringBefore(":")
                .takeIf { it.isNotBlank() }?.let { "pwa:" + it } ?: elementId
            "quick_call" -> stableId?.let { "quick_call:" + it } ?: elementId
            else -> elementId
        }
    }

    fun getLockKey(elementId: String): String = PREFIX + canonicalElementId(elementId)
    fun isLockKey(lockKey: String): Boolean = lockKey.startsWith(PREFIX)

    fun shouldRequireFreshAuthentication(
        lockKey: String,
        isLocked: Boolean,
        appLockEnabled: Boolean,
        hasReusableSession: Boolean
    ): Boolean {
        if (!isLocked) return false
        if (isLockKey(lockKey)) return true
        return appLockEnabled && !hasReusableSession
    }
}

object AppLockManager {

    const val SIDEBAR_ELEMENT_LOCK_PREFIX = SidebarElementLockPolicy.PREFIX
    const val ACTION_LOCK_STATE_CHANGED = "shura.home.action.SIDEBAR_ELEMENT_LOCKS_CHANGED"

    fun canonicalSidebarElementId(elementId: String): String =
        SidebarElementLockPolicy.canonicalElementId(elementId)

    fun getSidebarElementLockKey(elementId: String): String =
        SidebarElementLockPolicy.getLockKey(elementId)

    fun isSidebarElementLockKey(lockKey: String): Boolean =
        SidebarElementLockPolicy.isLockKey(lockKey)

    fun containsLockedSidebarElement(elementId: String): Boolean =
        containsLockedSidebarElement(elementId, lockedPackages.toSet())

    internal fun containsLockedSidebarElement(elementId: String, lockedKeys: Set<String>): Boolean {
        fun containsLocked(id: String, visited: MutableSet<String>): Boolean {
            if (!visited.add(id)) return false
            if (getSidebarElementLockKey(id) in lockedKeys) return true
            val canonicalId = if (id.startsWith("instance:")) id.split(":", limit = 3).getOrNull(2) ?: id else id
            if (!canonicalId.startsWith("folder:")) return false
            val json = canonicalId.split(":", limit = 3).getOrNull(2) ?: return false
            val children = try {
                val array = org.json.JSONObject(json).optJSONArray("items") ?: return false
                (0 until array.length()).mapNotNull { index ->
                    array.optString(index).takeIf { it.isNotBlank() }
                }
            } catch (_: Exception) {
                emptyList()
            }
            return children.any { containsLocked(it, visited) }
        }
        return containsLocked(elementId, mutableSetOf())
    }

    internal fun shouldRequireFreshAuthentication(
        lockKey: String,
        isLocked: Boolean,
        appLockEnabled: Boolean,
        hasReusableSession: Boolean
    ): Boolean = SidebarElementLockPolicy.shouldRequireFreshAuthentication(
        lockKey, isLocked, appLockEnabled, hasReusableSession
    )

    fun notifyLockStateChanged(context: Context) {
        try {
            context.applicationContext.sendBroadcast(
                android.content.Intent(ACTION_LOCK_STATE_CHANGED).setPackage(context.packageName)
            )
        } catch (e: Exception) {
            LogCatcher.log("AppLock", "Unable to broadcast lock-state change", e)
        }
    }

    private val lockedPackages = ConcurrentHashMap.newKeySet<String>()
    private val unlockedSessions = ConcurrentHashMap<String, Long>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isInitialized = false

    fun init(context: Context) {
        if (isInitialized) return
        ensureBackgroundThread {
            try {
                val packages = context.lockedAppsDB.getAllLockedPackages()
                lockedPackages.addAll(packages)
                isInitialized = true
            } catch (e: Exception) {
                // Ignore initial error, will retry on next operation
            }
        }
    }

    fun reload(context: Context) {
        ensureBackgroundThread { reloadNow(context) }
    }

    /** Must be called from a worker thread. Reads the shared Room table, not another process's cache. */
    fun reloadNow(context: Context) {
        try {
            val packages = context.lockedAppsDB.getAllLockedPackages()
            lockedPackages.clear()
            lockedPackages.addAll(packages)
            isInitialized = true
            LogCatcher.log("AppLock", "Reloaded " + packages.size + " locked packages into cache")
        } catch (e: Exception) {
            LogCatcher.log("AppLock", "Failed to reload locked packages", e)
        }
    }

    /** Stable lock identity for a home-grid item. Sidebar elements share the app package,
     * so use their element ID rather than accidentally locking every Sidebar entry together. */
    fun getLockKey(item: HomeScreenGridItem): String {
        return if (item.className == SIDEBAR_ELEMENT_CLASS_NAME && item.shortcutId.isNotBlank()) {
            getSidebarElementLockKey(item.shortcutId)
        } else {
            item.packageName
        }
    }

    fun isAppLocked(packageName: String): Boolean {
        return lockedPackages.contains(packageName)
    }

    private fun setCachedLockState(lockKey: String, locked: Boolean) {
        if (locked) lockedPackages.add(lockKey) else lockedPackages.remove(lockKey)
    }

    /** Read per-element state from Room, not a potentially stale process-local snapshot. */
    fun isSidebarElementLocked(context: Context, elementId: String): Boolean {
        val key = getSidebarElementLockKey(elementId)
        return try {
            val persisted = runBlocking(Dispatchers.IO) { context.lockedAppsDB.isAppLocked(key) }
            val locked = persisted || lockedPackages.contains(key)
            setCachedLockState(key, locked)
            locked
        } catch (_: Exception) {
            true
        }
    }

    /** Authoritative lock snapshot shared by the Launcher and Sidebar processes. */
    fun getLockedSidebarElementKeys(context: Context): Set<String>? {
        return try {
            val persisted = runBlocking(Dispatchers.IO) {
                context.lockedAppsDB.getAllLockedPackages()
                    .filter(::isSidebarElementLockKey)
                    .toSet()
            }
            // Include a just-requested lock that is cached locally but whose asynchronous
            // Room insert has not committed yet. A later authoritative reload clears stale rows.
            val keys = persisted + lockedPackages.filter(::isSidebarElementLockKey)
            lockedPackages.addAll(keys)
            keys
        } catch (_: Exception) {
            null
        }
    }

    fun containsLockedSidebarElement(context: Context, elementId: String): Boolean {
        val keys = getLockedSidebarElementKeys(context) ?: return true
        return containsLockedSidebarElement(elementId, keys)
    }

    fun isAppUnlockedSessionActive(packageName: String, timeoutSec: Int): Boolean {
        val lastUnlocked = unlockedSessions[packageName] ?: return false
        if (timeoutSec == APP_LOCK_TIMEOUT_IMMEDIATELY) {
            // Immediate relock: single use
            unlockedSessions.remove(packageName)
            return false
        }
        if (timeoutSec == APP_LOCK_TIMEOUT_SCREEN_OFF) {
            return true
        }
        val elapsedMs = System.currentTimeMillis() - lastUnlocked
        val timeoutMs = timeoutSec * 1000L
        return elapsedMs < timeoutMs
    }

    fun recordUnlock(packageName: String) {
        unlockedSessions[packageName] = System.currentTimeMillis()
    }

    fun clearSessions() {
        unlockedSessions.clear()
    }

    fun lockApp(
        context: Context,
        packageName: String,
        title: String,
        callback: (() -> Unit)? = null
    ) {
        lockedPackages.add(packageName)
        ensureBackgroundThread {
            context.lockedAppsDB.insertLockedApp(
                LockedApp(
                    packageName = packageName,
                    title = title,
                    lockedAt = System.currentTimeMillis()
                )
            )
            notifyLockStateChanged(context)
            mainHandler.post { callback?.invoke() }
        }
    }

    fun unlockApp(
        context: Context,
        packageName: String,
        callback: (() -> Unit)? = null
    ) {
        lockedPackages.remove(packageName)
        unlockedSessions.remove(packageName)
        ensureBackgroundThread {
            context.lockedAppsDB.deleteLockedApp(packageName)
            notifyLockStateChanged(context)
            mainHandler.post { callback?.invoke() }
        }
    }

    fun canLaunchWithoutAuth(context: Context, packageName: String): Boolean {
        val locked = if (isSidebarElementLockKey(packageName)) {
            try {
                val persisted = runBlocking(Dispatchers.IO) { context.lockedAppsDB.isAppLocked(packageName) }
                val locked = persisted || lockedPackages.contains(packageName)
                setCachedLockState(packageName, locked)
                locked
            } catch (_: Exception) {
                true
            }
        } else {
            isAppLocked(packageName)
        }
        val sessionActive = if (isSidebarElementLockKey(packageName)) false
            else isAppUnlockedSessionActive(packageName, context.config.appLockTimeout)
        return !shouldRequireFreshAuthentication(
            packageName, locked, context.config.isAppLockEnabled, sessionActive
        )
    }

    fun authenticateAndLaunch(
        activity: FragmentActivity,
        packageName: String,
        appTitle: String,
        onError: (() -> Unit)? = null,
        recordSession: Boolean = true,
        onSuccess: () -> Unit
    ) {
        val config = activity.config
        val customPasswordHash = activity.baseConfig.appPasswordHash

        // If user set up a custom password/PIN in Fossify settings, use SecurityDialog
        if (customPasswordHash.isNotEmpty() && activity is BaseSimpleActivity) {
            SecurityDialog(
                activity = activity,
                requiredHash = customPasswordHash,
                showTabIndex = activity.baseConfig.appProtectionType
            ) { _, _, success ->
                if (success) {
                    if (recordSession) recordUnlock(packageName)

                    onSuccess()
                } else {
                    onError?.invoke()
                }
            }
            return
        }

        // Otherwise, use AndroidX BiometricPrompt supporting Biometrics + Device Lock (PIN / Pattern / Password)
        val executor = ContextCompat.getMainExecutor(activity)
        val biometricPrompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    LogCatcher.log("AppLock", "Authentication succeeded for a protected item")
                    if (recordSession) recordUnlock(packageName)

                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    LogCatcher.log("AppLock", "Authentication error ($errorCode) for a protected item")
                    onError?.invoke()
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    LogCatcher.log("AppLock", "Authentication failed for a protected item")
                }
            }
        )

        val promptTitle = activity.getString(R.string.unlock_app_title, appTitle)
        val promptSubtitle = activity.getString(R.string.unlock_app_subtitle)

        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(promptTitle)
            .setSubtitle(promptSubtitle)
            .setAllowedAuthenticators(authenticators)
            .build()

        try {
            biometricPrompt.authenticate(promptInfo)
        } catch (e: Exception) {
            // Fallback for devices where BiometricPrompt encounters configuration mismatch
            if (activity is BaseSimpleActivity && customPasswordHash.isNotEmpty()) {
                SecurityDialog(
                    activity = activity,
                    requiredHash = customPasswordHash,
                    showTabIndex = activity.baseConfig.appProtectionType
                ) { _, _, success ->
                    if (success) {
                        if (recordSession) recordUnlock(packageName)

                        onSuccess()
                    } else {
                        onError?.invoke()
                    }
                }
            } else {
                // Never bypass a requested lock when the device cannot present an
                // approved biometric or device-credential prompt.
                LogCatcher.log("AppLock", "Authentication prompt unavailable; denying protected launch", e)
                activity.toast("Set up biometrics or a device screen lock to use this protection")
                onError?.invoke()
            }
        }
    }
}
