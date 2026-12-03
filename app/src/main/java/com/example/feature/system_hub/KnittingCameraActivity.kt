package com.example.feature.system_hub

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.core.LogKeeper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

private val KnittingBackground = Color(0xFF171717)
private val KnittingPanel = Color(0xFF242424)
private val KnittingLine = Color(0xFF555555)
private val KnittingText = Color(0xFFE8E8E8)
private val KnittingMuted = Color(0xFFB0B0B0)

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

private class KnittingCameraUiState {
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

class KnittingCameraActivity : ComponentActivity(), SensorEventListener {
    private val ui = KnittingCameraUiState()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val autoGate = KnittingAutoCaptureGate()
    private val cameraExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var previewView: PreviewView? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var sessionDirectory: File? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var focusReadyUntilMs = 0L
    private var autoWindowEndMs = 0L
    private var pendingSaveAfterPermission = false
    private var gyroSensor: Sensor? = null
    private var linearAccelerationSensor: Sensor? = null
    private var gravitySensor: Sensor? = null
    private var accelerometerSensor: Sensor? = null
    private var estimatedGravity = floatArrayOf(0f, 0f, 0f)
    private var hasEstimatedGravity = false
    @Volatile private var latestMotionMagnitude = Float.MAX_VALUE
    @Volatile private var latestMotionStable = false
    private var pendingExitAfterCapture = false
    private var reviewWhenCaptureFinishes = false

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) previewView?.let(::bindCameraUseCases)
        else {
            Toast.makeText(this, "Camera permission is required for Knitting Camera.", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && pendingSaveAfterPermission) {
            pendingSaveAfterPermission = false
            saveSelectedPhotos()
        } else if (!granted) {
            pendingSaveAfterPermission = false
            ui.saveError = "Storage permission was denied. Your temporary photos are still here; you can keep working or discard them."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cleanAbandonedSessions()
        val restoredDirectory = savedInstanceState?.getString("KNITTING_SESSION_DIRECTORY")?.let(::File)?.takeIf { it.exists() }
        sessionDirectory = restoredDirectory ?: File(cacheDir, "knitting_session_" + UUID.randomUUID().toString()).apply { mkdirs() }
        savedInstanceState?.getStringArrayList("KNITTING_SESSION_FILES")?.map(::File)?.filter { it.exists() }?.let { ui.sessionFiles = it }
        savedInstanceState?.getStringArrayList("KNITTING_SELECTED_PATHS")?.let { ui.selectedPaths = it.toSet() }

        val sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        gyroSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        linearAccelerationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        gravitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        accelerometerSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        ui.stabilityAvailable = gyroSensor != null || linearAccelerationSensor != null || accelerometerSensor != null

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = KnittingBackground,
                    surface = KnittingPanel,
                    primary = Color(0xFFD0D0D0),
                    onPrimary = Color(0xFF171717),
                    onBackground = KnittingText,
                    onSurface = KnittingText
                )
            ) {
                KnittingCameraScreen(
                    ui = ui,
                    onPreviewReady = ::onPreviewReady,
                    onFocus = { focusAtCenter() },
                    onCapture = ::captureManually,
                    onAutoCapture = ::startAutoCapture,
                    onStopAutoCapture = { stopAutoCapture("Auto Capture stopped by user.") },
                    onTorch = ::toggleTorch,
                    onExit = ::requestExit,
                    onFrameConfirmation = { ui.wholePieceConfirmed = it },
                    onTapToFocus = ::focusAtPoint,
                    onSave = ::saveSelectedPhotos,
                    onDiscard = ::discardAndExit,
                    onKeepWorking = { ui.showExitReview = false; ui.saveError = null },
                    onTogglePhoto = { path ->
                        ui.selectedPaths = if (path in ui.selectedPaths) ui.selectedPaths - path else ui.selectedPaths + path
                    }
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("KNITTING_SESSION_DIRECTORY", sessionDirectory?.absolutePath)
        outState.putStringArrayList("KNITTING_SESSION_FILES", ArrayList(ui.sessionFiles.map { it.absolutePath }))
        outState.putStringArrayList("KNITTING_SELECTED_PATHS", ArrayList(ui.selectedPaths))
        super.onSaveInstanceState(outState)
    }

    private fun cleanAbandonedSessions() {
        val staleBefore = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(12)
        cacheDir.listFiles()?.filter {
            it.isDirectory && it.name.startsWith("knitting_session_") && it.lastModified() < staleBefore
        }?.forEach {
            try { it.deleteRecursively() } catch (_: Exception) { }
        }
    }

    private fun onPreviewReady(view: PreviewView) {
        previewView = view
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            bindCameraUseCases(view)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun bindCameraUseCases(view: PreviewView) {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                cameraProvider = provider
                val preview = Preview.Builder()
                    .setTargetAspectRatio(AspectRatio.RATIO_4_3)
                    .setTargetRotation(view.display?.rotation ?: android.view.Surface.ROTATION_0)
                    .build()
                    .also { it.setSurfaceProvider(view.surfaceProvider) }

                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setTargetAspectRatio(AspectRatio.RATIO_4_3)
                    .setTargetRotation(view.display?.rotation ?: android.view.Surface.ROTATION_0)
                    .build()

                val analysis = ImageAnalysis.Builder()
                    .setTargetResolution(Size(640, 480))
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                analysis.setAnalyzer(cameraExecutor) { proxy ->
                    try {
                        val metrics = calculateFrameMetrics(proxy.planes.first().buffer, proxy.width, proxy.height,
                            proxy.planes.first().rowStride, proxy.planes.first().pixelStride)
                        mainHandler.post { onFrameAnalyzed(metrics) }
                    } catch (error: Exception) {
                        Log.w("KnittingCamera", "Preview analysis frame failed", error)
                    } finally {
                        proxy.close()
                    }
                }

                provider.unbindAll()
                try {
                    camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture, analysis)
                    imageCapture = capture
                    imageAnalysis = analysis
                    ui.analysisAvailable = true
                    ui.advisor = "Analysis is active. Keep the complete border inside the guide."
                    LogKeeper.log(this, "KnittingCamera", "CAMERA_BOUND analysis=available")
                } catch (threeUseCaseError: Exception) {
                    Log.w("KnittingCamera", "Three-use-case binding unavailable; falling back to preview and capture.", threeUseCaseError)
                    provider.unbindAll()
                    camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                    imageCapture = capture
                    imageAnalysis = null
                    ui.analysisAvailable = false
                    ui.advisor = "Live analysis is unavailable on this camera configuration. Manual focus and capture remain available."
                    LogKeeper.log(this, "KnittingCamera", "CAMERA_BOUND analysis=unavailable manual_capture=available")
                }
            } catch (error: Exception) {
                Log.e("KnittingCamera", "Camera binding failed", error)
                ui.advisor = "Camera could not start. Close and reopen Knitting Camera."
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun calculateFrameMetrics(bufferSource: ByteBuffer, width: Int, height: Int, rowStride: Int, pixelStride: Int): KnittingFrameMetrics {
        val buffer = bufferSource.duplicate()
        val sampleWidth = min(160, width)
        val sampleHeight = min(120, height)
        val stepX = max(1, width / sampleWidth)
        val stepY = max(1, height / sampleHeight)
        val values = IntArray(sampleWidth * sampleHeight)
        var total = 0L
        var clipped = 0
        var index = 0
        for (sampleY in 0 until sampleHeight) {
            val y = min(height - 1, sampleY * stepY)
            for (sampleX in 0 until sampleWidth) {
                val x = min(width - 1, sampleX * stepX)
                val offset = y * rowStride + x * pixelStride
                val value = buffer.get(offset).toInt() and 0xFF
                values[index++] = value
                total += value
                if (value <= 7 || value >= 248) clipped++
            }
        }

        val count = values.size.coerceAtLeast(1)
        var laplacianTotal = 0.0
        var laplacianSquared = 0.0
        var laplacianCount = 0
        for (y in 1 until sampleHeight - 1) {
            for (x in 1 until sampleWidth - 1) {
                val center = values[y * sampleWidth + x]
                val lap = (4 * center) -
                    values[y * sampleWidth + x - 1] -
                    values[y * sampleWidth + x + 1] -
                    values[(y - 1) * sampleWidth + x] -
                    values[(y + 1) * sampleWidth + x]
                laplacianTotal += lap
                laplacianSquared += lap.toDouble() * lap.toDouble()
                laplacianCount++
            }
        }
        val meanLap = if (laplacianCount == 0) 0.0 else laplacianTotal / laplacianCount
        val variance = if (laplacianCount == 0) 0.0 else (laplacianSquared / laplacianCount) - meanLap * meanLap
        return KnittingFrameMetrics(
            meanLuma = total.toFloat() / count,
            clippedFraction = clipped.toFloat() / count,
            sharpness = variance.toFloat()
        )
    }

    private fun onFrameAnalyzed(metrics: KnittingFrameMetrics) {
        ui.sharpnessStatus = if (metrics.sharpnessAcceptable) {
            "Preview detail looks reasonably clear (estimate)"
        } else {
            "Possible softness; refocus or steady the phone"
        }
        ui.lightingStatus = when {
            metrics.clippedFraction >= 0.14f -> "Highlights may be clipped; reduce glare"
            metrics.meanLuma < 42f -> "Too dark; add diffuse light"
            metrics.meanLuma > 218f -> "Very bright; check glare"
            else -> "Light level looks usable (estimate)"
        }
        if (!ui.autoActive) return
        if (SystemClock.elapsedRealtime() >= autoWindowEndMs) {
            finishAutoCaptureWindow()
            return
        }
        val focusFresh = SystemClock.elapsedRealtime() <= focusReadyUntilMs && ui.focusReady
        val ready = ui.wholePieceConfirmed &&
            focusFresh &&
            metrics.sharpnessAcceptable &&
            metrics.exposureAcceptable &&
            latestMotionStable
        if (autoGate.evaluate(ready)) {
            ui.autoStatus = "Good moment detected. Capturing…"
            takePhoto(isAuto = true)
        } else if (!ui.wholePieceConfirmed) {
            ui.autoStatus = "Confirm that the whole piece and border are visible first."
        } else if (!focusFresh) {
            ui.autoStatus = "Waiting for a recent usable focus result."
        } else if (!metrics.sharpnessAcceptable) {
            ui.autoStatus = "Waiting for a clearer preview."
        } else if (!metrics.exposureAcceptable) {
            ui.autoStatus = "Waiting for more suitable lighting."
        } else if (latestMotionMagnitude >= 0.12f) {
            ui.autoStatus = "Waiting for a brief steady moment."
        } else {
            ui.autoStatus = "Waiting for conditions to change and become ready again."
        }
    }

    private fun focusAtCenter() {
        focusAtPointInternal(null, null)
    }

    private fun focusAtPoint(x: Float, y: Float) {
        focusAtPointInternal(x, y)
    }

    private fun focusAtPointInternal(x: Float?, y: Float?) {
        val activeCamera = camera
        val view = previewView
        if (activeCamera == null || view == null) {
            ui.focusStatus = "Focus unavailable"
            return
        }
        if (ui.isFocusing) return
        ui.isFocusing = true
        ui.focusReady = false
        ui.focusStatus = "Focusing…"
        val point = if (x == null || y == null) {
            view.meteringPointFactory.createPoint(view.width / 2f, view.height / 2f)
        } else {
            view.meteringPointFactory.createPoint(x, y)
        }
        val action = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
        ).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
        try {
            val future = activeCamera.cameraControl.startFocusAndMetering(action)
            future.addListener({
                try {
                    val result = future.get()
                    ui.focusReady = result.isFocusSuccessful
                    focusReadyUntilMs = if (result.isFocusSuccessful) SystemClock.elapsedRealtime() + 5000L else 0L
                    ui.focusStatus = if (result.isFocusSuccessful) "Focus confirmed (not a sharpness guarantee)" else "Focus uncertain; manual capture still works"
                    LogKeeper.log(this@KnittingCameraActivity, "KnittingCamera", "FOCUS_RESULT successful=" + result.isFocusSuccessful)
                } catch (error: Exception) {
                    ui.focusReady = false
                    focusReadyUntilMs = 0L
                    ui.focusStatus = "Focus failed or unavailable; manual capture still works"
                    Log.w("KnittingCamera", "Focus operation failed", error)
                } finally {
                    ui.isFocusing = false
                }
            }, ContextCompat.getMainExecutor(this))
        } catch (error: Exception) {
            ui.isFocusing = false
            ui.focusReady = false
            ui.focusStatus = "Focus unavailable; manual capture still works"
            Log.w("KnittingCamera", "Unable to start focus metering", error)
        }
    }

    private fun captureManually() {
        if (ui.isCapturing) return
        if (!ui.focusReady || SystemClock.elapsedRealtime() > focusReadyUntilMs) {
            focusAtPointInternal(null, null)
            val startedAt = SystemClock.elapsedRealtime()
            val check = object : Runnable {
                override fun run() {
                    if (isFinishing || isDestroyed) return
                    if (!ui.isFocusing || SystemClock.elapsedRealtime() - startedAt > 2200L) {
                        takePhoto(isAuto = false)
                    } else {
                        mainHandler.postDelayed(this, 100L)
                    }
                }
            }
            mainHandler.postDelayed(check, 100L)
        } else {
            takePhoto(isAuto = false)
        }
    }

    private fun takePhoto(isAuto: Boolean) {
        val capture = imageCapture
        val directory = sessionDirectory
        if (capture == null || directory == null || ui.isCapturing) {
            if (isAuto) autoGate.complete(false)
            return
        }
        ui.isCapturing = true
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val file = File(directory, "KNIT_" + timestamp + ".jpg")
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        capture.takePicture(
            options,
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    ui.isCapturing = false
                    ui.sessionFiles = ui.sessionFiles + file
                    ui.selectedPaths = ui.selectedPaths + file.absolutePath
                    ui.advisor = "Photo captured. Review it before saving to your device."
                    LogKeeper.log(this@KnittingCameraActivity, "KnittingCamera", "CAPTURE_SAVED_TO_TEMP count=" + ui.sessionFiles.size)
                    if (isAuto) {
                        autoGate.complete(true)
                        ui.autoStatus = "Captured " + autoGate.count() + " of up to 3."
                    }
                    if (reviewWhenCaptureFinishes) {
                        reviewWhenCaptureFinishes = false
                        ui.showExitReview = true
                    }
                    if (pendingExitAfterCapture) {
                        pendingExitAfterCapture = false
                        requestExit()
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    ui.isCapturing = false
                    file.delete()
                    if (isAuto) {
                        autoGate.complete(false)
                        ui.autoStatus = "Capture failed; waiting for another suitable moment."
                    } else {
                        ui.advisor = "Capture failed. You can try again."
                    }
                    Log.e("KnittingCamera", "Photo capture failed", exception)
                    if (reviewWhenCaptureFinishes) {
                        reviewWhenCaptureFinishes = false
                        if (ui.sessionFiles.isNotEmpty()) ui.showExitReview = true
                    }
                    if (pendingExitAfterCapture) {
                        pendingExitAfterCapture = false
                        requestExit()
                    }
                }
            }
        )
    }

    private fun startAutoCapture() {
        if (!ui.analysisAvailable) {
            ui.autoStatus = "Auto Capture needs live preview analysis, which this camera configuration did not provide."
            return
        }
        if (!ui.wholePieceConfirmed) {
            ui.autoStatus = "First confirm that the complete piece and border are visible."
            return
        }
        if (ui.autoActive || ui.isCapturing) return
        autoGate.reset()
        ui.autoActive = true
        ui.autoStatus = "Auto Capture active for about 4.5 seconds. Reposition naturally."
        autoWindowEndMs = SystemClock.elapsedRealtime() + 4500L
        focusAtCenter()
        mainHandler.postDelayed({
            finishAutoCaptureWindow()
        }, 4500L)
    }

    private fun finishAutoCaptureWindow() {
        if (!ui.autoActive) return
        stopAutoCapture("Auto Capture window ended. No fixed interval or burst.")
        if (ui.sessionFiles.isNotEmpty()) {
            ui.showExitReview = true
        } else if (ui.isCapturing) {
            reviewWhenCaptureFinishes = true
        }
    }

    private fun stopAutoCapture(message: String) {
        ui.autoActive = false
        ui.autoStatus = message + " Captured " + autoGate.count() + " photo(s)."
    }

    private fun toggleTorch(enabled: Boolean) {
        val activeCamera = camera
        if (activeCamera == null || !activeCamera.cameraInfo.hasFlashUnit()) {
            ui.advisor = "Torch is not available on this camera."
            return
        }
        activeCamera.cameraControl.enableTorch(enabled)
            .addListener({
                ui.torchOn = enabled
            }, ContextCompat.getMainExecutor(this))
    }

    override fun onResume() {
        super.onResume()
        val manager = getSystemService(SENSOR_SERVICE) as SensorManager
        gyroSensor?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        linearAccelerationSensor?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        gravitySensor?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        if (gravitySensor == null || (gyroSensor == null && linearAccelerationSensor == null)) {
            accelerometerSensor?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        }
    }

    override fun onPause() {
        if (ui.autoActive) stopAutoCapture("Auto Capture stopped because the camera left the foreground.")
        super.onPause()
        (getSystemService(SENSOR_SERVICE) as SensorManager).unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        when (event.sensor.type) {
            Sensor.TYPE_GYROSCOPE -> {
                latestMotionMagnitude = sqrt(
                    event.values[0] * event.values[0] +
                        event.values[1] * event.values[1] +
                        event.values[2] * event.values[2]
                )
                latestMotionStable = latestMotionMagnitude < 0.12f
            }
            Sensor.TYPE_LINEAR_ACCELERATION -> {
                latestMotionMagnitude = sqrt(
                    event.values[0] * event.values[0] +
                        event.values[1] * event.values[1] +
                        event.values[2] * event.values[2]
                )
                latestMotionStable = latestMotionMagnitude < 0.65f
            }
            Sensor.TYPE_GRAVITY -> {
                updateLevel(event.values[0], event.values[1], event.values[2])
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (!hasEstimatedGravity) {
                    estimatedGravity = event.values.clone()
                    hasEstimatedGravity = true
                } else {
                    val alpha = 0.82f
                    for (i in 0..2) {
                        estimatedGravity[i] = alpha * estimatedGravity[i] + (1f - alpha) * event.values[i]
                    }
                    if (gyroSensor == null && linearAccelerationSensor == null) {
                        val lx = event.values[0] - estimatedGravity[0]
                        val ly = event.values[1] - estimatedGravity[1]
                        val lz = event.values[2] - estimatedGravity[2]
                        latestMotionMagnitude = sqrt(lx * lx + ly * ly + lz * lz)
                        latestMotionStable = latestMotionMagnitude < 0.65f
                    }
                }
                if (gravitySensor == null && hasEstimatedGravity) {
                    updateLevel(estimatedGravity[0], estimatedGravity[1], estimatedGravity[2])
                }
            }
        }
        runOnUiThread {
            ui.stabilityStatus = if (latestMotionStable) {
                "Phone appears steady (sensor estimate)"
            } else if (latestMotionMagnitude == Float.MAX_VALUE) {
                "Motion estimate unavailable"
            } else {
                "Phone is moving; pause briefly"
            }
        }
    }

    private fun updateLevel(x: Float, y: Float, z: Float) {
        val pitch = Math.toDegrees(atan2(y.toDouble(), sqrt((x * x + z * z).toDouble())))
        val roll = Math.toDegrees(atan2(-x.toDouble(), z.toDouble()))
        ui.levelStatus = if (abs(pitch) < 3.0 && abs(roll) < 3.0) {
            "Level within about 3°"
        } else {
            String.format(Locale.US, "Tilt %.0f° / %.0f°", pitch, roll)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun requestExit() {
        stopAutoCapture("Auto Capture stopped.")
        if (ui.isCapturing) {
            pendingExitAfterCapture = true
            ui.advisor = "Finishing the current photo before showing save options…"
            return
        }
        if (ui.sessionFiles.isNotEmpty()) {
            ui.showExitReview = true
        } else {
            sessionDirectory?.deleteRecursively()
            finish()
        }
    }

    private fun discardAndExit() {
        ui.showExitReview = false
        sessionDirectory?.deleteRecursively()
        ui.sessionFiles = emptyList()
        finish()
    }

    private fun saveSelectedPhotos() {
        val selected = ui.sessionFiles.filter { it.absolutePath in ui.selectedPaths && it.exists() }
        if (selected.isEmpty()) {
            ui.saveError = "Select at least one photo to save, or choose Discard."
            return
        }
        if (Build.VERSION.SDK_INT < 29 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingSaveAfterPermission = true
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }

        ui.saveError = null
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { savePhotosToGallery(selected) }
                ui.showExitReview = false
                sessionDirectory?.deleteRecursively()
                ui.sessionFiles = emptyList()
                LogKeeper.log(this@KnittingCameraActivity, "KnittingCamera", "SAVED_TO_DEVICE count=" + selected.size)
                Toast.makeText(this@KnittingCameraActivity, "Saved " + selected.size + " photo(s) to Pictures/Knitting Camera.", Toast.LENGTH_LONG).show()
                finish()
            } catch (error: Exception) {
                Log.e("KnittingCamera", "Saving photos to device failed", error)
                ui.saveError = "Could not save every selected photo. Your temporary originals are retained; try again."
            }
        }
    }

    private fun savePhotosToGallery(files: List<File>) {
        if (Build.VERSION.SDK_INT >= 29) {
            val resolver = contentResolver
            val inserted = mutableListOf<Uri>()
            try {
                files.forEachIndexed { index, file ->
                    val displayName = file.nameWithoutExtension + "_" + (index + 1) + ".jpg"
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Knitting Camera")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: throw IllegalStateException("MediaStore did not create an image entry")
                    inserted.add(uri)
                    resolver.openOutputStream(uri, "w")?.use { output ->
                        file.inputStream().use { input -> input.copyTo(output) }
                    } ?: throw IllegalStateException("Unable to open the destination image")
                    val published = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                    resolver.update(uri, published, null, null)
                }
            } catch (error: Exception) {
                inserted.forEach { try { resolver.delete(it, null, null) } catch (_: Exception) { } }
                throw error
            }
        } else {
            @Suppress("DEPRECATION")
            val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val directory = File(pictures, "Knitting Camera")
            if (!directory.exists() && !directory.mkdirs()) throw IllegalStateException("Cannot create Pictures/Knitting Camera")
            val written = mutableListOf<File>()
            try {
                files.forEach { source ->
                    val target = File(directory, source.name)
                    FileOutputStream(target).use { output ->
                        source.inputStream().use { input -> input.copyTo(output) }
                    }
                    written.add(target)
                }
                MediaScannerConnection.scanFile(
                    this,
                    written.map { it.absolutePath }.toTypedArray(),
                    Array(written.size) { "image/jpeg" },
                    null
                )
            } catch (error: Exception) {
                written.forEach { it.delete() }
                throw error
            }
        }
    }

    private fun cleanUpAfterSuccessfulExit() {
        sessionDirectory?.deleteRecursively()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (ui.sessionFiles.isEmpty()) cleanUpAfterSuccessfulExit()
        cameraExecutor.shutdown()
    }
}

@Composable
private fun KnittingCameraScreen(
    ui: KnittingCameraUiState,
    onPreviewReady: (PreviewView) -> Unit,
    onFocus: () -> Unit,
    onCapture: () -> Unit,
    onAutoCapture: () -> Unit,
    onStopAutoCapture: () -> Unit,
    onTorch: (Boolean) -> Unit,
    onExit: () -> Unit,
    onFrameConfirmation: (Boolean) -> Unit,
    onTapToFocus: (Float, Float) -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
    onKeepWorking: () -> Unit,
    onTogglePhoto: (String) -> Unit
) {
    BackHandler { onExit() }

    Surface(modifier = Modifier.fillMaxSize(), color = KnittingBackground) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().background(KnittingPanel).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onExit) { Text("Close", color = KnittingText) }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Knitting Camera", color = KnittingText, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                    Text("Photo only · original JPEG", color = KnittingMuted, fontSize = 11.sp)
                }
                TextButton(onClick = { onTorch(!ui.torchOn) }) {
                    Text(if (ui.torchOn) "Torch on" else "Torch", color = KnittingText)
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth().background(Color.Black)) {
                AndroidView(
                    factory = { context ->
                        PreviewView(context).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            onPreviewReady(this)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radius = min(size.width, size.height) * 0.405f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(Color.White.copy(alpha = 0.72f), radius, center, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.4.dp.toPx()))
                    drawCircle(Color.White.copy(alpha = 0.25f), radius * 0.91f, center, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.8.dp.toPx()))
                    drawLine(Color.White.copy(alpha = 0.45f), Offset(center.x - 12.dp.toPx(), center.y), Offset(center.x + 12.dp.toPx(), center.y), 1.dp.toPx())
                    drawLine(Color.White.copy(alpha = 0.45f), Offset(center.x, center.y - 12.dp.toPx()), Offset(center.x, center.y + 12.dp.toPx()), 1.dp.toPx())
                    val tick = 12.dp.toPx()
                    val points = listOf(
                        Offset(center.x, center.y - radius),
                        Offset(center.x + radius, center.y),
                        Offset(center.x, center.y + radius),
                        Offset(center.x - radius, center.y)
                    )
                    points.forEach { point ->
                        drawLine(Color.White.copy(alpha = 0.7f), Offset(point.x - tick / 2, point.y), Offset(point.x + tick / 2, point.y), 1.2.dp.toPx())
                    }
                }
                Box(
                    modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                        detectTapGestures { point -> onTapToFocus(point.x, point.y) }
                    }
                )
                Column(
                    modifier = Modifier.align(Alignment.TopCenter).padding(10.dp).clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Composition guide · 20 in design target", color = Color.White, fontSize = 11.sp)
                    Text("Guide only — not a calibrated scale or edge detector", color = Color.LightGray, fontSize = 9.sp)
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth().background(KnittingBackground).verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(ui.advisor, color = KnittingText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill("Focus", ui.focusStatus, Modifier.weight(1f))
                    StatusPill("Detail", ui.sharpnessStatus, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill("Light", ui.lightingStatus, Modifier.weight(1f))
                    StatusPill("Stability", ui.stabilityStatus, Modifier.weight(1f))
                }
                StatusPill("Level / tilt", ui.levelStatus, Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = ui.wholePieceConfirmed, onCheckedChange = onFrameConfirmation)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Whole piece and complete border are visible", color = KnittingText, fontSize = 12.sp)
                        Text("Manual confirmation; the app does not identify the knitted outline.", color = KnittingMuted, fontSize = 10.sp)
                    }
                }
                Text(ui.autoStatus, color = if (ui.autoActive) KnittingText else KnittingMuted, fontSize = 10.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onFocus,
                        enabled = !ui.isFocusing,
                        modifier = Modifier.weight(1f)
                    ) { Text(if (ui.isFocusing) "Focusing…" else "Focus") }
                    Button(
                        onClick = onCapture,
                        enabled = !ui.isCapturing,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD5D5D5), contentColor = Color(0xFF171717))
                    ) { Text(if (ui.isCapturing) "Capturing…" else "Capture") }
                }
                if (ui.autoActive) {
                    OutlinedButton(onClick = onStopAutoCapture, modifier = Modifier.fillMaxWidth()) {
                        Text("Stop Auto Capture", color = KnittingText)
                    }
                } else {
                    OutlinedButton(
                        onClick = onAutoCapture,
                        enabled = ui.analysisAvailable && ui.wholePieceConfirmed && !ui.isCapturing,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Start handheld Auto Capture · 4.5 sec", color = KnittingText) }
                }
                if (ui.sessionFiles.isNotEmpty()) {
                    Text(ui.sessionFiles.size.toString() + " temporary photo(s) · not saved yet", color = KnittingMuted, fontSize = 11.sp)
                    TextButton(onClick = onExit) { Text("Review · Save to device or Discard", color = KnittingText) }
                }
                Text(
                    "Auto checks are estimates. A successful focus result does not guarantee sharp stitches. Manual capture is always available.",
                    color = KnittingMuted,
                    fontSize = 10.sp
                )
            }
        }
    }

    if (ui.showExitReview) {
        AlertDialog(
            onDismissRequest = onKeepWorking,
            title = { Text("Save photos before closing?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choose the photos to keep on your device. Unselected photos will be discarded when you save.")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ui.sessionFiles, key = { it.absolutePath }) { file ->
                            PhotoReviewTile(
                                file = file,
                                selected = file.absolutePath in ui.selectedPaths,
                                onClick = { onTogglePhoto(file.absolutePath) }
                            )
                        }
                    }
                    Text("Saved originals go to Pictures/Knitting Camera. Vian World keeps no copy after this session closes.")
                    ui.saveError?.let { Text(it, color = Color(0xFFFFB7B7), fontSize = 12.sp) }
                }
            },
            confirmButton = {
                TextButton(onClick = onSave) { Text("Save to device") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = onDiscard) { Text("Discard") }
                    TextButton(onClick = onKeepWorking) { Text("Keep working") }
                }
            },
            containerColor = KnittingPanel
        )
    }
}

@Composable
private fun StatusPill(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(10.dp)).background(KnittingPanel).padding(8.dp)
    ) {
        Text(label, color = KnittingMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        Text(value, color = KnittingText, fontSize = 10.sp, lineHeight = 13.sp)
    }
}

@Composable
private fun PhotoReviewTile(file: File, selected: Boolean, onClick: () -> Unit) {
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, key1 = file.absolutePath) {
        value = withContext(Dispatchers.IO) {
            val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 }
            android.graphics.BitmapFactory.decodeFile(file.absolutePath, options)
        }
    }
    Card(
        modifier = Modifier.width(112.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.background(if (selected) Color(0xFF3A3A3A) else KnittingBackground).padding(6.dp)) {
            if (bitmap != null) {
                Image(bitmap = bitmap!!.asImageBitmap(), contentDescription = "Captured knitting photo", modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(6.dp)))
            } else {
                Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f).background(KnittingPanel))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = selected, onCheckedChange = { onClick() })
                Text(if (selected) "Save" else "Discard", color = KnittingText, fontSize = 10.sp)
            }
        }
    }
}
