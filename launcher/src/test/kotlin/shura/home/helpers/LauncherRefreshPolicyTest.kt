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
