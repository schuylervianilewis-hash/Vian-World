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
    var stabilityAvailable by mutableStateOf(false)
    var wholePieceConfirmed by mutableStateOf(false)
    var autoActive by mutableStateOf(false)
    var autoStatus by mutableStateOf("Auto Capture is condition-driven, not a burst.")
    var showExitReview by mutableStateOf(false)
    var sessionFiles by mutableStateOf<List<File>>(emptyList())
    var selectedPaths by mutableStateOf<Set<String>>(emptySet())
    var saveError by mutableStateOf<String?>(null)
}

