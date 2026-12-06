package com.example.feature.system_hub

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.camera.view.PreviewView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min

internal val KnittingBackground = Color(0xFF171717)
internal val KnittingPanel = Color(0xFF242424)
internal val KnittingText = Color(0xFFE8E8E8)
private val KnittingMuted = Color(0xFFB0B0B0)

@Composable
internal fun KnittingCameraScreen(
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
    var controlsExpanded by rememberSaveable { mutableStateOf(false) }
    var focusTapPoint by remember { mutableStateOf<Offset?>(null) }
    var focusTapSequence by remember { mutableStateOf(0) }
    var focusTargetVisible by remember { mutableStateOf(false) }
    var lastFeedbackReady by remember { mutableStateOf<Boolean?>(null) }
    var feedbackFlash by remember { mutableStateOf<Color?>(null) }

    val feedback = KnittingCameraFeedbackResolver.resolve(
        analysisAvailable = ui.analysisAvailable,
        advisor = ui.advisor,
        wholePieceConfirmed = ui.wholePieceConfirmed,
        isFocusing = ui.isFocusing,
        focusReady = ui.focusReady,
        isCapturing = ui.isCapturing,
        autoActive = ui.autoActive,
        autoStatus = ui.autoStatus,
        levelStatus = ui.levelStatus,
        lightingStatus = ui.lightingStatus,
        sharpnessStatus = ui.sharpnessStatus,
        stabilityStatus = ui.stabilityStatus
    )
    val feedbackBorder = when {
        feedback.message.contains("failed", ignoreCase = true) ||
            feedback.message.contains("could not start", ignoreCase = true) -> Color(0xFFFF7777)
        feedback.isReady -> Color(0xFF62C88A)
        else -> Color(0xFFE0B35B)
    }

    LaunchedEffect(focusTapSequence) {
        if (focusTapSequence == 0) return@LaunchedEffect
        focusTargetVisible = true
        delay(700L)
        focusTargetVisible = false
    }
    LaunchedEffect(feedback.isReady) {
        val previous = lastFeedbackReady
        lastFeedbackReady = feedback.isReady
        if (previous != null && previous != feedback.isReady) {
            feedbackFlash = if (feedback.isReady) Color(0xFF2F9B5D) else Color(0xFFB33D3D)
            delay(180L)
            feedbackFlash = null
        }
    }

    BackHandler(enabled = !ui.showExitReview) { onExit() }

    Surface(modifier = Modifier.fillMaxSize(), color = KnittingBackground) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().background(KnittingPanel).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onExit) { Text("Close", color = KnittingText) }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Knitting Camera", color = KnittingText, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth().background(Color.Black)) {
                AndroidView(
                    factory = { context ->
                        PreviewView(context).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            post { onPreviewReady(this) }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                        detectTapGestures { point ->
                            focusTapPoint = point
                            focusTapSequence += 1
                            onTapToFocus(point.x, point.y)
                        }
                    }
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Static document-scanner-style framing references. These are not
                    // detected workpiece edges or autofocus regions.
                    val insetX = size.width * 0.085f
                    val insetY = size.height * 0.085f
                    val right = size.width - insetX
                    val bottom = size.height - insetY
                    val corner = min(size.width, size.height) * 0.095f
                    val guide = Color.White.copy(alpha = 0.82f)
                    val stroke = 2.2.dp.toPx()

                    drawLine(guide, Offset(insetX, insetY), Offset(insetX + corner, insetY), stroke)
                    drawLine(guide, Offset(insetX, insetY), Offset(insetX, insetY + corner), stroke)
                    drawLine(guide, Offset(right - corner, insetY), Offset(right, insetY), stroke)
                    drawLine(guide, Offset(right, insetY), Offset(right, insetY + corner), stroke)
                    drawLine(guide, Offset(insetX, bottom - corner), Offset(insetX, bottom), stroke)
                    drawLine(guide, Offset(insetX, bottom), Offset(insetX + corner, bottom), stroke)
                    drawLine(guide, Offset(right - corner, bottom), Offset(right, bottom), stroke)
                    drawLine(guide, Offset(right, bottom - corner), Offset(right, bottom), stroke)

                    val target = focusTapPoint
                    if (focusTargetVisible && target != null) {
                        drawCircle(
                            color = Color(0xFFB9E5FF),
                            radius = 27.dp.toPx(),
                            center = target,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.8.dp.toPx())
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 15.dp.toPx(),
                            center = target,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                        )
                        val arm = 8.dp.toPx()
                        drawLine(Color.White, Offset(target.x - arm, target.y), Offset(target.x + arm, target.y), 1.dp.toPx())
                        drawLine(Color.White, Offset(target.x, target.y - arm), Offset(target.x, target.y + arm), 1.dp.toPx())
                    }
                }
                Surface(
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp).fillMaxWidth(0.88f),
                    shape = RoundedCornerShape(50),
                    color = feedbackFlash ?: if (feedback.isReady) Color(0xCC173D2A) else Color(0xCC332B1F),
                    border = BorderStroke(1.dp, feedbackFlash ?: feedbackBorder)
                ) {
                    Text(
                        feedback.message,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }

            }

            Column(
                modifier = Modifier.fillMaxWidth().background(KnittingBackground).padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onCapture,
                        enabled = !ui.isCapturing,
                        modifier = Modifier.weight(1.2f).height(44.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFD5D5D5),
                            contentColor = Color(0xFF171717)
                        )
                    ) {
                        Text(if (ui.isCapturing) "Capturing…" else "Capture")
                    }
                    OutlinedButton(
                        onClick = { controlsExpanded = !controlsExpanded },
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                        Text(if (controlsExpanded) "Hide controls" else "Controls", color = KnittingText)
                    }
                    if (ui.sessionFiles.isNotEmpty()) {
                        TextButton(onClick = onExit) {
                            Text("Review " + ui.sessionFiles.size.toString(), color = KnittingText)
                        }
                    }
                }

                if (controlsExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = ui.wholePieceConfirmed,
                                onCheckedChange = onFrameConfirmation
                            )
                            Text("Whole piece + complete border visible", color = KnittingText, fontSize = 11.sp)
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = onFocus,
                                enabled = !ui.isFocusing,
                                modifier = Modifier.weight(1f).height(40.dp)
                            ) {
                                Text(if (ui.isFocusing) "Focusing…" else "Focus", color = KnittingText)
                            }
                            OutlinedButton(
                                onClick = { if (ui.autoActive) onStopAutoCapture() else onAutoCapture() },
                                enabled = if (ui.autoActive) true else ui.analysisAvailable && ui.wholePieceConfirmed && !ui.isCapturing,
                                modifier = Modifier.weight(1.25f).height(40.dp)
                            ) {
                                Text(if (ui.autoActive) "Stop Auto" else "Auto Capture", color = KnittingText)
                            }
                            OutlinedButton(
                                onClick = { onTorch(!ui.torchOn) },
                                modifier = Modifier.weight(1f).height(40.dp)
                            ) {
                                Text(if (ui.torchOn) "Torch on" else "Torch", color = KnittingText)
                            }
                        }

                    }
                }
            }
        }
    }

    if (ui.showExitReview) {
        AlertDialog(
            onDismissRequest = { if (!ui.isSaving) onKeepWorking() },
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
                TextButton(onClick = onSave, enabled = !ui.isSaving) { Text(if (ui.isSaving) "Saving…" else "Save to device") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = onDiscard, enabled = !ui.isSaving) { Text("Discard") }
                    TextButton(onClick = onKeepWorking, enabled = !ui.isSaving) { Text("Keep working") }
                }
            },
            containerColor = KnittingPanel
        )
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
