package com.example.feature.sidebar

import androidx.recyclerview.widget.RecyclerView
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SidebarPageSelectionPolicyTest {
    @Test
    fun attachedCurrentHolderIsSelected() {
        assertTrue(shouldSelectSidebarPageHolder(true, 3, 3))
    }

    @Test
    fun lateAttachedHolderCanBeSelectedAfterPagerCallback() {
        // Binding can happen before selection callback delivery. Once attached, the
        // holder reconciles directly against the current ViewPager2 position.
        assertTrue(shouldSelectSidebarPageHolder(true, 5, 5))
    }

    @Test
    fun detachedOrOffscreenHolderIsNotSelected() {
        assertFalse(shouldSelectSidebarPageHolder(false, 3, 3))
        assertFalse(shouldSelectSidebarPageHolder(true, 2, 3))
        assertFalse(shouldSelectSidebarPageHolder(true, RecyclerView.NO_POSITION, 3))
    }
}
