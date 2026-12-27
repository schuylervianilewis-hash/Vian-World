package com.example.feature.reader

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderTtsMediaButtonPolicyTest {

    @Test
    fun headsetHookSinglePressTogglesPlaybackAndKeyUpIsConsumed() {
        assertEquals(
            ReaderTtsMediaButtonCommand.TOGGLE,
            ReaderTtsMediaButtonPolicy.command(
                KeyEvent.KEYCODE_HEADSETHOOK,
                KeyEvent.ACTION_DOWN,
                0
            )
        )
        assertEquals(
            ReaderTtsMediaButtonCommand.IGNORE,
            ReaderTtsMediaButtonPolicy.command(
                KeyEvent.KEYCODE_HEADSETHOOK,
                KeyEvent.ACTION_UP,
                0
            )
        )
    }

    @Test
    fun explicitPlayAndPauseKeysMapWithoutToggleAmbiguity() {
        assertEquals(
            ReaderTtsMediaButtonCommand.PLAY,
            ReaderTtsMediaButtonPolicy.command(
                KeyEvent.KEYCODE_MEDIA_PLAY,
                KeyEvent.ACTION_DOWN,
                0
            )
        )
        assertEquals(
            ReaderTtsMediaButtonCommand.PAUSE,
            ReaderTtsMediaButtonPolicy.command(
                KeyEvent.KEYCODE_MEDIA_PAUSE,
                KeyEvent.ACTION_DOWN,
                0
            )
        )
        assertEquals(
            ReaderTtsMediaButtonCommand.TOGGLE,
            ReaderTtsMediaButtonPolicy.command(
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                KeyEvent.ACTION_DOWN,
                0
            )
        )
    }

    @Test
    fun longPressRepeatsAreConsumedAndSkipKeysAreNotHandled() {
        assertEquals(
            ReaderTtsMediaButtonCommand.IGNORE,
            ReaderTtsMediaButtonPolicy.command(
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                KeyEvent.ACTION_DOWN,
                1
            )
        )
        assertNull(
            ReaderTtsMediaButtonPolicy.command(
                KeyEvent.KEYCODE_MEDIA_NEXT,
                KeyEvent.ACTION_DOWN,
                0
            )
        )
        assertNull(
            ReaderTtsMediaButtonPolicy.command(
                KeyEvent.KEYCODE_MEDIA_PREVIOUS,
                KeyEvent.ACTION_DOWN,
                0
            )
        )
    }
}
