package shura.home.adapters

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import shura.home.models.AppLauncher

class LaunchersAdapterDiffTest {
    @Test
    fun unchangedItemsWithTwoMissingDrawableReferencesAreStillTheSame() {
        val oldItem = AppLauncher(null, "Example", "com.example", "com.example.Main", 0, 0, null)
        val newItem = AppLauncher(null, "Example", "com.example", "com.example.Main", 0, 0, null)

        assertTrue(areAppLauncherContentsSame(oldItem, newItem))
    }

    @Test
    fun archivedStateChangesInvalidateTheDrawerItem() {
        val oldItem = AppLauncher(null, "Example", "com.example", "com.example.Main", 0, 0, null)
        val newItem = AppLauncher(null, "Example", "com.example", "com.example.Main", 0, 0, null).apply {
            isArchived = true
        }

        assertFalse(areAppLauncherContentsSame(oldItem, newItem))
    }
}
