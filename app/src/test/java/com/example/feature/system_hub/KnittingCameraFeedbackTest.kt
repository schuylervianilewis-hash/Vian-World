package com.example.feature.system_hub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KnittingCameraFeedbackTest {
    private fun resolve(
        analysisAvailable: Boolean = true,
        advisor: String = "Frame the complete piece, including its border.",
        wholePieceConfirmed: Boolean = true,
        isFocusing: Boolean = false,
        focusReady: Boolean = true,
        isCapturing: Boolean = false,
        autoActive: Boolean = false,
        autoStatus: String = "",
        levelStatus: String = "Level within about 3°",
        lightingStatus: String = "Light level looks usable (estimate)",
        sharpnessStatus: String = "Preview detail looks reasonably clear (estimate)",
        stabilityStatus: String = "Phone appears steady (sensor estimate)"
    ) = KnittingCameraFeedbackResolver.resolve(
        analysisAvailable = analysisAvailable,
        advisor = advisor,
        wholePieceConfirmed = wholePieceConfirmed,
        isFocusing = isFocusing,
        focusReady = focusReady,
        isCapturing = isCapturing,
        autoActive = autoActive,
        autoStatus = autoStatus,
        levelStatus = levelStatus,
        lightingStatus = lightingStatus,
        sharpnessStatus = sharpnessStatus,
        stabilityStatus = stabilityStatus
    )

    @Test
    fun asksForWholePieceConfirmationBeforeFocus() {
        val feedback = resolve(wholePieceConfirmed = false, focusReady = false)
        assertEquals("Confirm whole piece + border", feedback.message)
        assertFalse(feedback.isReady)
    }

    @Test
    fun asksUserToTapWorkpieceWhenFocusIsNotReady() {
        val feedback = resolve(focusReady = false)
        assertEquals("Tap workpiece to focus", feedback.message)
        assertFalse(feedback.isReady)
    }

    @Test
    fun mapsTiltToLevelPhoneInstruction() {
        val feedback = resolve(levelStatus = "Tilt 7° / 2°")
        assertEquals("Level phone", feedback.message)
        assertFalse(feedback.isReady)
    }

    @Test
    fun mapsLightingConditionsToActionableInstructions() {
        assertEquals("Add diffuse light", resolve(lightingStatus = "Too dark; add diffuse light").message)
        assertEquals("Reduce glare", resolve(lightingStatus = "Highlights may be clipped; reduce glare").message)
    }

    @Test
    fun mapsMotionToHoldStillInstruction() {
        val feedback = resolve(stabilityStatus = "Phone is moving; pause briefly")
        assertEquals("Hold still", feedback.message)
        assertFalse(feedback.isReady)
    }

    @Test
    fun reportsUnavailableAnalysisWithoutClaimingReadiness() {
        val feedback = resolve(
            analysisAvailable = false,
            advisor = "Live analysis is unavailable on this camera configuration. Manual capture remains available."
        )
        assertEquals("Live analysis unavailable · manual capture works", feedback.message)
        assertFalse(feedback.isReady)
    }

    @Test
    fun condensesAutoCaptureWaitingReason() {
        val feedback = resolve(
            autoActive = true,
            autoStatus = "Waiting for a recent usable focus result."
        )
        assertEquals("Tap workpiece to focus", feedback.message)
        assertFalse(feedback.isReady)
    }

    @Test
    fun unavailableLevelMeasurementIsNotPassedAsReady() {
        val feedback = resolve(levelStatus = "Level estimate unavailable")
        assertEquals("Level estimate unavailable", feedback.message)
        assertFalse(feedback.isReady)
    }

    @Test
    fun pendingSensorChecksAreNotReportedAsUnavailable() {
        assertEquals("Checking phone level…", resolve(levelStatus = "Waiting for level sensor…").message)
        assertEquals("Checking phone stability…", resolve(stabilityStatus = "Checking phone movement…").message)
    }

    @Test
    fun unavailableMotionMeasurementIsNotPassedAsStable() {
        val feedback = resolve(stabilityStatus = "Motion estimate unavailable")
        assertEquals("Motion estimate unavailable", feedback.message)
        assertFalse(feedback.isReady)
    }

    @Test
    fun unavailableLevelRemainsVisibleWhileAutoCaptureIsArmed() {
        val feedback = resolve(
            autoActive = true,
            autoStatus = "Auto Capture active for about 4.5 seconds.",
            levelStatus = "Level estimate unavailable"
        )
        assertEquals("Level estimate unavailable", feedback.message)
        assertFalse(feedback.isReady)
    }

    @Test
    fun activeCaptureOverridesPreviousCaptureMessage() {
        val feedback = resolve(
            advisor = "Photo captured. Review it before saving to your device.",
            isCapturing = true
        )
        assertEquals("Capturing…", feedback.message)
        assertFalse(feedback.isReady)
    }

    @Test
    fun successfulCapturePromptsForReview() {
        val feedback = resolve(advisor = "Photo captured. Review it before saving to your device.")
        assertEquals("Photo captured — review below", feedback.message)
        assertTrue(feedback.isReady)
    }

    @Test
    fun reportsReadyOnlyWhenSupportedChecksAreUsable() {
        val feedback = resolve()
        assertEquals("Ready to capture", feedback.message)
        assertTrue(feedback.isReady)
    }
}
