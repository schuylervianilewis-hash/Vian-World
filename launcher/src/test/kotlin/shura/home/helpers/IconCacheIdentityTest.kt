package shura.home.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IconCacheIdentityTest {
    private fun key(
        activity: String = "com.example.app.MainActivity",
        user: Long = 0L,
        version: Long = 1L,
        updated: Long = 100L,
        density: Int = 420
    ) = SystemIconCacheIdentity.buildFileName(
        "com.example.app", activity, user, version, updated, density
    )

    @Test
    fun identicalSystemIconIdentityProducesStableFileName() {
        assertEquals(key(), key())
        assertTrue(key().startsWith("com.example.app-"))
    }

    @Test
    fun componentProfileVersionUpdateAndDensityChangeInvalidateIdentity() {
        val baseline = key()
        assertNotEquals(baseline, key(activity = "com.example.app.SettingsActivity"))
        assertNotEquals(baseline, key(user = 10L))
        assertNotEquals(baseline, key(version = 2L))
        assertNotEquals(baseline, key(updated = 101L))
        assertNotEquals(baseline, key(density = 320))
    }
}
