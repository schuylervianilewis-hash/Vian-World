package com.example.feature.system_hub

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.Size
import android.widget.Toast
import androidx.activity.ComponentActivity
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.core.LogKeeper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class KnittingCameraActivity : ComponentActivity() {
    private val ui = KnittingCameraUiState()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val autoGate = KnittingAutoCaptureGate()
    private val cameraExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var previewView: PreviewView? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var cameraBindingInProgress = false
    private var cameraBound = false
    private var sessionDirectory: File? = null
    private var focusReadyUntilMs = 0L
    private var autoWindowEndMs = 0L
    private var pendingSaveAfterPermission = false
    private lateinit var sensorTracker: KnittingCameraSensorTracker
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
            ui.isSaving = false
            saveSelectedPhotos()
        } else if (!granted) {
            pendingSaveAfterPermission = false
            ui.isSaving = false
            ui.saveError = "Storage permission was denied. Your temporary photos are still here; you can keep working or discard them."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        KnittingPhotoGalleryStore.cleanAbandonedSessions(cacheDir)
        sessionDirectory = KnittingCameraSessionState.restore(savedInstanceState, cacheDir, ui)

        sensorTracker = KnittingCameraSensorTracker(
            context = this,
            onMotion = { magnitude, stable ->
                latestMotionStable = stable
                ui.stabilityStatus = when {
                    magnitude == Float.MAX_VALUE -> "Motion estimate unavailable"
                    stable -> "Phone appears steady (sensor estimate)"
                    else -> "Phone is moving; pause briefly"
                }
            },
            onLevel = { ui.levelStatus = it }
        )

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
        KnittingCameraSessionState.save(outState, sessionDirectory, ui); super.onSaveInstanceState(outState)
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
        if (cameraBindingInProgress || cameraBound || isFinishing || isDestroyed) return
        cameraBindingInProgress = true
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            try {
                if (isFinishing || isDestroyed) return@addListener
                val provider = providerFuture.get()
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
                        val metrics = KnittingCameraAnalysis.calculateFrameMetrics(proxy.planes.first().buffer, proxy.width, proxy.height,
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
                    cameraBound = true
                    ui.analysisAvailable = true
                    ui.advisor = "Analysis is active. Keep the complete border inside the guide."
                    LogKeeper.log(this, "KnittingCamera", "CAMERA_BOUND analysis=available")
                } catch (threeUseCaseError: Exception) {
                    Log.w("KnittingCamera", "Three-use-case binding unavailable; falling back to preview and capture.", threeUseCaseError)
                    provider.unbindAll()
                    camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                    imageCapture = capture
                    cameraBound = true
                    ui.analysisAvailable = false
                    ui.advisor = "Live analysis is unavailable on this camera configuration. Manual focus and capture remain available."
                    LogKeeper.log(this, "KnittingCamera", "CAMERA_BOUND analysis=unavailable manual_capture=available")
                }
            } catch (error: Exception) {
                Log.e("KnittingCamera", "Camera binding failed", error)
                ui.advisor = "Camera could not start. Close and reopen Knitting Camera."
            } finally {
                cameraBindingInProgress = false
            }
        }, ContextCompat.getMainExecutor(this))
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
        } else if (ui.stabilityStatus.contains("unavailable", ignoreCase = true)) {
            ui.autoStatus = "Motion estimate unavailable; Auto Capture cannot verify stability."
        } else if (!latestMotionStable) {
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
        if (view.width <= 0 || view.height <= 0) {
            ui.focusStatus = "Preview is still starting"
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
        if (ui.isCapturing) {
            reviewWhenCaptureFinishes = true
        } else if (ui.sessionFiles.isNotEmpty()) {
            ui.showExitReview = true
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
        sensorTracker.start()
    }

    override fun onPause() {
        if (ui.autoActive) stopAutoCapture("Auto Capture stopped because the camera left the foreground.")
        LogKeeper.log(this, "KnittingCamera", "ACTIVITY_PAUSED finishing=$isFinishing changingConfig=$isChangingConfigurations")
        sensorTracker.stop()
        super.onPause()
    }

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
        if (ui.isSaving) return
        val selected = ui.sessionFiles.filter { it.absolutePath in ui.selectedPaths && it.exists() }
        if (selected.isEmpty()) {
            ui.saveError = "Select at least one photo to save, or choose Discard."
            return
        }
        if (Build.VERSION.SDK_INT < 29 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingSaveAfterPermission = true
            ui.isSaving = true
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }

        ui.saveError = null
        ui.isSaving = true
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { KnittingPhotoGalleryStore(this@KnittingCameraActivity).save(selected) }
                ui.showExitReview = false
                sessionDirectory?.deleteRecursively()
                ui.sessionFiles = emptyList()
                LogKeeper.log(this@KnittingCameraActivity, "KnittingCamera", "SAVED_TO_DEVICE count=" + selected.size)
                Toast.makeText(this@KnittingCameraActivity, "Saved " + selected.size + " photo(s) to Pictures/Knitting Camera.", Toast.LENGTH_LONG).show()
                finish()
            } catch (error: Exception) {
                ui.isSaving = false
                Log.e("KnittingCamera", "Saving photos to device failed", error)
                ui.saveError = "Could not save every selected photo. Your temporary originals are retained; try again."
            }
        }
    }

    override fun onDestroy() {
        LogKeeper.log(this, "KnittingCamera", "ACTIVITY_DESTROYED finishing=$isFinishing changingConfig=$isChangingConfigurations cameraBound=$cameraBound")
        sensorTracker.stop()
        super.onDestroy()
        if (ui.sessionFiles.isEmpty()) sessionDirectory?.deleteRecursively()
        cameraExecutor.shutdown()
    }
}

