package shura.home.helpers

import org.junit.Assert.assertEquals
import org.junit.Test

class LauncherRefreshPolicyTest {
    @Test
    fun recognizesInstallUninstallArchiveAndUnarchive() {
        assertEquals(
            LauncherRefreshPolicy.PackageChange.INSTALLED,
            LauncherRefreshPolicy.classifyPackageEvent(
                "android.intent.action.PACKAGE_ADDED", false, false, false
            )
        )
        assertEquals(
            LauncherRefreshPolicy.PackageChange.UNINSTALLED,
            LauncherRefreshPolicy.classifyPackageEvent(
                "android.intent.action.PACKAGE_REMOVED", false, false, false
            )
        )
        assertEquals(
            LauncherRefreshPolicy.PackageChange.ARCHIVED,
            LauncherRefreshPolicy.classifyPackageEvent(
                "android.intent.action.PACKAGE_REMOVED", false, true, false
            )
        )
        assertEquals(
            LauncherRefreshPolicy.PackageChange.UNARCHIVED,
            LauncherRefreshPolicy.classifyPackageEvent(
                "android.intent.action.PACKAGE_ADDED", false, false, true
            )
        )
    }

    @Test
    fun backupRestoreRefreshesOnlyWhenHiddenOrLockedAppSetsChange() {
        assertEquals(false, LauncherRefreshPolicy.shouldRefreshAfterBackupRestore(false, false))
        assertEquals(true, LauncherRefreshPolicy.shouldRefreshAfterBackupRestore(true, false))
        assertEquals(true, LauncherRefreshPolicy.shouldRefreshAfterBackupRestore(false, true))
        assertEquals(true, LauncherRefreshPolicy.shouldRefreshAfterBackupRestore(true, true))
    }

    @Test
    fun ordinaryAppSwitchDoesNotEvictLauncherIconsButMemoryPressureDoes() {
        assertEquals(
            false,
            LauncherRefreshPolicy.shouldClearDrawableCacheOnTrim(
                android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
            )
        )
        assertEquals(
            false,
            LauncherRefreshPolicy.shouldClearDrawableCacheOnTrim(
                android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
            )
        )
        assertEquals(
            true,
            LauncherRefreshPolicy.shouldClearDrawableCacheOnTrim(
                android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
            )
        )
        assertEquals(
            true,
            LauncherRefreshPolicy.shouldClearDrawableCacheOnTrim(
                android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
            )
        )
    }

    @Test
    fun ignoresUpdatesComponentChangesAndUnrelatedBroadcasts() {
        assertEquals(
            LauncherRefreshPolicy.PackageChange.NONE,
            LauncherRefreshPolicy.classifyPackageEvent(
                "android.intent.action.PACKAGE_REMOVED", true, false, false
            )
        )
        assertEquals(
            LauncherRefreshPolicy.PackageChange.NONE,
            LauncherRefreshPolicy.classifyPackageEvent(
                "android.intent.action.PACKAGE_ADDED", true, false, false
            )
        )
        assertEquals(
            LauncherRefreshPolicy.PackageChange.NONE,
            LauncherRefreshPolicy.classifyPackageEvent(
                "android.intent.action.PACKAGE_CHANGED", false, false, false
            )
        )
        assertEquals(
            LauncherRefreshPolicy.PackageChange.NONE,
            LauncherRefreshPolicy.classifyPackageEvent(
                "android.intent.action.PACKAGE_REPLACED", false, false, false
            )
        )
    }
}
