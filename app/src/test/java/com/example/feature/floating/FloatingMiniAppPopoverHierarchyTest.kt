package com.example.feature.floating

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import com.example.core.WindowBounds
import com.example.core.ipc.HeavyProcessConnectionManager
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * View-hierarchy assertions must run with Robolectric. The ordinary Android JVM
 * mockable jar leaves ViewGroup.addView/getChildAt as stubs and cannot validate
 * real widget parent/child relationships.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FloatingMiniAppPopoverHierarchyTest {

    @Test
    fun noteEditPopoverKeepsHeaderFixedAndControlsVerticallyScrollable() {
        DurableMiniAppStore.resetForTesting()
        HeavyFloatingHost.resetForTesting()
        FloatingMiniAppBridge.resetForTesting()
        HeavyProcessConnectionManager.resetForTesting()
        NotePersistenceCoordinator.TEST_DISPATCH_IMMEDIATELY = true

        val context = RuntimeEnvironment.getApplication()
        val manager = com.example.core.FloatingWindowManager.getInstance(context)
        val window = FloatingMiniAppWindow(
            "note_edit_popover_robolectric_test",
            context,
            "note"
        )
        window.setWindowBounds(WindowBounds(80, 100, 280, 220))
        manager.registerWindow(window)

        try {
            val root = window.createContentView(context)
            assertNotNull("Note content view must be created", root)

            val popover = window.getEditPopoverForTesting() as? android.widget.LinearLayout
            assertNotNull("Note Edit popover must exist", popover)
            val scroll = window.getEditPopoverScrollViewForTesting()
            assertNotNull("Editing controls must use a vertical ScrollView", scroll)
            val header = window.getEditPopoverHeaderForTesting()
            assertNotNull("Editor title/close header must exist", header)

            assertTrue(
                "ScrollView must be a direct child of the popover",
                popover!!.indexOfChild(scroll!!) >= 0
            )
            assertTrue(
                "Header must remain a direct popover child outside the ScrollView",
                popover.indexOfChild(header!!) >= 0
            )
            assertEquals(
                "ScrollView must contain exactly one controls column",
                1,
                scroll.childCount
            )

            val controls = scroll.getChildAt(0) as? android.widget.LinearLayout
            assertNotNull("ScrollView must contain the vertical controls column", controls)
            assertEquals(
                "Controls column must be vertical",
                android.widget.LinearLayout.VERTICAL,
                controls!!.orientation
            )

            val horizontalRows = (0 until controls.childCount)
                .map { controls.getChildAt(it) }
                .filterIsInstance<android.widget.HorizontalScrollView>()
            assertEquals(
                "Font, style, wrap/spacing, actions and accent rows must scroll horizontally",
                5,
                horizontalRows.size
            )
            assertTrue(
                "Custom color editor must remain inside the vertical scrolling content",
                controls.getChildAt(controls.childCount - 1) is android.widget.LinearLayout
            )
            assertTrue("Vertical scrolling indicator must be enabled", scroll.isVerticalScrollBarEnabled)

            // The Edit popover is GONE until the user opens it. Make it visible here so
            // the hierarchy/measurement test exercises the actual open-editor state.
            popover!!.visibility = android.view.View.VISIBLE

            // Measure the actual card at its compact bounds. The content must exceed
            // the capped viewport and the ScrollView must be able to move independently
            // of the fixed header.
            root!!.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(280, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(220, android.view.View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, 280, 220)

            assertTrue(
                "Controls must extend beyond the compact viewport " +
                    "(content=${controls.measuredHeight}px, viewport=${scroll.height}px)",
                controls.measuredHeight > scroll.height
            )
            val headerTopBeforeScroll = header.top
            scroll.scrollTo(0, controls.measuredHeight)
            assertTrue("Lower controls must be reachable by vertical scrolling", scroll.scrollY > 0)
            assertEquals(
                "The editor header must stay fixed while controls scroll",
                headerTopBeforeScroll,
                header.top
            )
        } finally {
            manager.unregisterWindow(window.windowId)
        }
    }
}
