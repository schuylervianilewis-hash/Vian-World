package com.example.feature.system_hub

import android.media.AudioManager
import com.example.feature.sidebar.ALL_VOLUME_ACTIONS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class MediaVolumeHandlerTest {

    @Test
    fun ringerSliderActionIsAvailableAndUsesNonMutatingNativeShowRequest() {
        val item = ALL_VOLUME_ACTIONS.single { it.stream == "ringer" && it.action == "show" }
        assertEquals("Ringer Slider", item.label)

        val request = MediaVolumeHandler.resolveDisplayOnlyAdjustment(item.action)
        assertNotNull(request)
        assertEquals(AudioManager.ADJUST_SAME, request!!.direction)
        assertEquals(AudioManager.FLAG_SHOW_UI, request.flags)
    }

    @Test
    fun combinedSliderActionRequestsOnlyMediaAndRingerStreams() {
        val item = ALL_VOLUME_ACTIONS.single {
            it.stream == "media_ringer" && it.action == "show_both"
        }
        assertEquals("Media + Ringer Sliders", item.label)

        val streams = MediaVolumeHandler.resolveDisplayOnlyStreams(item.stream, item.action)
        assertEquals(listOf(AudioManager.STREAM_MUSIC, AudioManager.STREAM_RING), streams)

        val request = MediaVolumeHandler.resolveDisplayOnlyAdjustment("show")
        assertNotNull(request)
        assertEquals(AudioManager.ADJUST_SAME, request!!.direction)
        assertEquals(AudioManager.FLAG_SHOW_UI, request.flags)
    }
}
