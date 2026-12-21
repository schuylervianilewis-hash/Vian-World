package shura.home.helpers

/**
 * Classifies only package lifecycle events that change the install/archive state.
 * Component changes and version replacements are intentionally ignored.
 */
object LauncherRefreshPolicy {
    enum class PackageChange {
        INSTALLED,
        UNINSTALLED,
        ARCHIVED,
        UNARCHIVED,
        NONE
    }

    fun shouldRefreshAfterBackupRestore(
        hiddenAppsChanged: Boolean,
        lockedAppsChanged: Boolean
    ): Boolean = hiddenAppsChanged || lockedAppsChanged

    /**
     * UI_HIDDEN is normally delivered when another app is opened; clearing here makes every
     * return to the drawer reload all icons. Keep the bounded drawable cache through RUNNING_LOW
     * and evict only at critical or background memory pressure.
     */
    fun shouldClearDrawableCacheOnTrim(level: Int): Boolean =
        level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL &&
            level != android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN

    fun classifyPackageEvent(
        action: String,
        replacing: Boolean,
        archivedAfterRemoval: Boolean,
        wasArchived: Boolean
    ): PackageChange {
        // Archive and unarchive transitions are delivered through package removed/added.
        if (action == "android.intent.action.PACKAGE_REMOVED" && archivedAfterRemoval) {
            return PackageChange.ARCHIVED
        }
        if (action == "android.intent.action.PACKAGE_ADDED" && wasArchived) {
            return PackageChange.UNARCHIVED
        }
        if (replacing) return PackageChange.NONE

        return when (action) {
            "android.intent.action.PACKAGE_ADDED" -> PackageChange.INSTALLED
            "android.intent.action.PACKAGE_REMOVED" -> PackageChange.UNINSTALLED
            else -> PackageChange.NONE
        }
    }
}
