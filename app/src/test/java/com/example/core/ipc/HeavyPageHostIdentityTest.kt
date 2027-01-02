package com.example.core.ipc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class HeavyPageHostIdentityTest {
    @Test
    fun samePageInDifferentContainersGetsDifferentHostIdentity() {
        assertNotEquals(
            HeavyPageHostIdentity.key("handle_1_swipe_left", "apps"),
            HeavyPageHostIdentity.key("handle_2_tap", "apps")
        )
    }

    @Test
    fun sameContainerAndPageGetsStableIdentity() {
        assertEquals(
            HeavyPageHostIdentity.key("handle_1_swipe_left", "apps"),
            HeavyPageHostIdentity.key("handle_1_swipe_left", "apps")
        )
    }

    @Test
    fun lengthPrefixPreventsAmbiguousConcatenation() {
        assertNotEquals(
            HeavyPageHostIdentity.key("a", "bc"),
            HeavyPageHostIdentity.key("ab", "c")
        )
    }
}
