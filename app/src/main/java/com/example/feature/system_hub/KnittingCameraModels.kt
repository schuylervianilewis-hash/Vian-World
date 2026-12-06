package com.example.feature.system_hub

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

data class KnittingFrameMetrics(
    val meanLuma: Float,
    val clippedFraction: Float,
    val sharpness: Float
) {
    val exposureAcceptable: Boolean
        get() = meanLuma in 42f..218f && clippedFraction < 0.14f

    val sharpnessAcceptable: Boolean
        get() = sharpness >= 48f
}

/**
 * Condition gate for handheld assisted capture. It deliberately does not use an interval:
 * one capture is emitted when conditions become ready, then it must observe an unacceptable
 * state before it can arm for another ready transition.
 */
internal class KnittingAutoCaptureGate {
    private var armed = true
    private var sawUnacceptableAfterCapture = false
    private var completedCaptures = 0
    private var captureInFlight = false

    fun reset() {
        armed = true
        sawUnacceptableAfterCapture = false
        completedCaptures = 0
        captureInFlight = false
    }

    fun evaluate(ready: Boolean): Boolean {
        if (completedCaptures + (if (captureInFlight) 1 else 0) >= 3) return false
        if (!ready) {
            if (!armed) sawUnacceptableAfterCapture = true
            return false
        }
        if (!armed && sawUnacceptableAfterCapture) {
            armed = true
            sawUnacceptableAfterCapture = false
            return false
        }
        if (armed && !captureInFlight) {
            armed = false
            captureInFlight = true
            return true
        }
        return false
    }

    fun complete(success: Boolean) {
        if (captureInFlight) {
            captureInFlight = false
            if (success) completedCaptures++
        }
    }

    fun count(): Int = completedCaptures
}

internal class KnittingCameraUiState {
    var advisor by mutableStateOf("Frame the complete piece, including its border.")
    var focusStatus by mutableStateOf("Focus not checked")
    var sharpnessStatus by mutableStateOf("Checking preview detail…")
    var lightingStatus by mutableStateOf("Checking light…")
    var stabilityStatus by mutableStateOf("Checking phone movement…")
    var levelStatus by mutableStateOf("Waiting for level sensor…")
    var focusReady by mutableStateOf(false)
    var isFocusing by mutableStateOf(false)
    var isCapturing by mutableStateOf(false)
    var torchOn by mutableStateOf(false)
    var analysisAvailable by mutableStateOf(false)
    var wholePieceConfirmed by mutableStateOf(false)
    var autoActive by mutableStateOf(false)
    var autoStatus by mutableStateOf("Auto Capture is condition-driven, not a burst.")
    var showExitReview by mutableStateOf(false)
    var isSaving by mutableStateOf(false)
    var sessionFiles by mutableStateOf<List<File>>(emptyList())
    var selectedPaths by mutableStateOf<Set<String>>(emptySet())
    var saveError by mutableStateOf<String?>(null)
}



internal data class KnittingCameraFeedback(
    val message: String,
    val isReady: Boolean
)

/** Resolves one short, actionable preview hint without inventing camera measurements. */
internal object KnittingCameraFeedbackResolver {
    fun resolve(
        analysisAvailable: Boolean,
        advisor: String,
        wholePieceConfirmed: Boolean,
        isFocusing: Boolean,
        focusReady: Boolean,
        isCapturing: Boolean,
        autoActive: Boolean,
        autoStatus: String,
        levelStatus: String,
        lightingStatus: String,
        sharpnessStatus: String,
        stabilityStatus: String
    ): KnittingCameraFeedback {
        if (advisor.startsWith("Camera could not start", ignoreCase = true)) {
            return KnittingCameraFeedback("Camera could not start", false)
        }
        if (isCapturing) return KnittingCameraFeedback("Capturing…", false)
        if (advisor.startsWith("Photo captured", ignoreCase = true)) {
            return KnittingCameraFeedback("Photo captured — review below", true)
        }
        if (advisor.startsWith("Capture failed", ignoreCase = true)) {
            return KnittingCameraFeedback("Capture failed — try again", false)
        }
        if (advisor.startsWith("Torch is not available", ignoreCase = true)) {
            return KnittingCameraFeedback("Torch unavailable", false)
        }

        if (autoActive) {
            val shortStatus = when {
                autoStatus.contains("Good moment", ignoreCase = true) -> "Capturing a good moment"
                autoStatus.contains("Confirm", ignoreCase = true) -> "Confirm whole piece + border"
                autoStatus.contains("focus", ignoreCase = true) -> "Tap workpiece to focus"
                autoStatus.contains("clearer", ignoreCase = true) -> "Refocus or steady phone"
                autoStatus.contains("lighting", ignoreCase = true) -> "Add diffuse light"
                autoStatus.contains("Motion estimate unavailable", ignoreCase = true) ->
                    "Motion estimate unavailable; Auto Capture cannot verify stability"
                autoStatus.contains("steady", ignoreCase = true) -> "Hold still"
                autoStatus.contains("Captured", ignoreCase = true) -> autoStatus
                else -> "Auto Capture active"
            }
            val ready = autoStatus.contains("Good moment", ignoreCase = true) ||
                autoStatus.contains("Captured", ignoreCase = true)
            return KnittingCameraFeedback(shortStatus, ready)
        }

        if (!analysisAvailable) {
            return if (advisor.contains("unavailable", ignoreCase = true)) {
                KnittingCameraFeedback("Live analysis unavailable · manual capture works", false)
            } else {
                KnittingCameraFeedback("Preparing camera…", false)
            }
        }
        if (!wholePieceConfirmed) return KnittingCameraFeedback("Confirm whole piece + border", false)
        if (isFocusing) return KnittingCameraFeedback("Focusing…", false)
        if (!focusReady) return KnittingCameraFeedback("Tap workpiece to focus", false)
        if (levelStatus.startsWith("Tilt", ignoreCase = true)) {
            return KnittingCameraFeedback("Level phone", false)
        }
        if (lightingStatus.contains("clipped", ignoreCase = true) ||
            lightingStatus.contains("Very bright", ignoreCase = true)
        ) {
            return KnittingCameraFeedback("Reduce glare", false)
        }
        if (lightingStatus.contains("Too dark", ignoreCase = true)) {
            return KnittingCameraFeedback("Add diffuse light", false)
        }
        if (sharpnessStatus.contains("Possible softness", ignoreCase = true)) {
            return KnittingCameraFeedback("Refocus or steady phone", false)
        }
        if (stabilityStatus.contains("moving", ignoreCase = true)) {
            return KnittingCameraFeedback("Hold still", false)
        }
        if (levelStatus.contains("Waiting", ignoreCase = true)) {
            return KnittingCameraFeedback("Checking phone level…", false)
        }
        if (levelStatus.contains("unavailable", ignoreCase = true)) {
            return KnittingCameraFeedback("Level estimate unavailable", false)
        }
        if (stabilityStatus.contains("Checking", ignoreCase = true)) {
            return KnittingCameraFeedback("Checking phone stability…", false)
        }
        if (stabilityStatus.contains("unavailable", ignoreCase = true)) {
            return KnittingCameraFeedback("Motion estimate unavailable", false)
        }
        if (lightingStatus.contains("Checking", ignoreCase = true) ||
            sharpnessStatus.contains("Checking", ignoreCase = true)
        ) {
            return KnittingCameraFeedback("Checking preview…", false)
        }
        return KnittingCameraFeedback("Ready to capture", true)
    }
}
