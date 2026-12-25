package com.example.feature.reader

import android.content.Context
import com.example.feature.reader.ReaderReadingView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReaderUndoBannerLayoutTest {

    @Test
    fun chapterNavigationControlsUseTheReducedThirtySixDpRowHeight() {
        val context: Context = RuntimeEnvironment.getApplication()
        val view = ReaderReadingView(context, onBackToLibrary = {})
        try {
            assertEquals(view.getDpForTesting(36), view.getChapterNavTouchTargetPxForTesting())
        } finally {
            view.releaseResources()
        }
    }

    @Test
    fun undoBannerIsPlacedInOverlayFrameInsteadOfReflowingReadingContent() {
        val context: Context = RuntimeEnvironment.getApplication()
        val view = ReaderReadingView(context, onBackToLibrary = {})

        try {
            assertTrue(
                "Tracker Undo banner must be a child of the overlay FrameLayout",
                view.isUndoBannerOverlayForTesting()
            )
        } finally {
            view.releaseResources()
        }
    }
}
