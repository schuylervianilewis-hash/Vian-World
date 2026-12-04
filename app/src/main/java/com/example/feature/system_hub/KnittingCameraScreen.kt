package com.example.feature.system_hub

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.camera.view.PreviewView
import kotlinx.coroutines.Dispatchers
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
    var guidanceExpanded by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = !ui.showExitReview) { onExit() }

    Surface(modifier = Modifier.fillMaxSize(), color = KnittingBackground) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().background(KnittingPanel).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onExit) { Text("Close", color = KnittingText) }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Knitting Camera", color = KnittingText, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                    Text("Photo only · original JPEG", color = KnittingMuted, fontSize = 11.sp)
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
                modifier = Modifier.fillMaxWidth().background(KnittingBackground).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = ui.wholePieceConfirmed,
                        onCheckedChange = onFrameConfirmation
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Whole piece + complete border visible", color = KnittingText, fontSize = 12.sp)
                        Text("Confirm framing manually before Auto Capture", color = KnittingMuted, fontSize = 10.sp)
                    }
                }

                if (ui.advisor.isNotBlank()) {
                    Text(ui.advisor, color = KnittingText, fontSize = 11.sp, maxLines = 2)
                }
                if (ui.autoActive || ui.autoStatus.isNotBlank()) {
                    Text(ui.autoStatus, color = if (ui.autoActive) KnittingText else KnittingMuted, fontSize = 10.sp, maxLines = 2)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onCapture,
                        enabled = !ui.isCapturing,
                        modifier = Modifier.weight(1.25f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFD5D5D5),
                            contentColor = Color(0xFF171717)
                        )
                    ) {
                        Text(if (ui.isCapturing) "Capturing…" else "Capture")
                    }
                    OutlinedButton(
                        onClick = { controlsExpanded = !controlsExpanded },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (controlsExpanded) "Hide controls" else "Controls", color = KnittingText)
                    }
                }

                if (controlsExpanded) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onFocus,
                            enabled = !ui.isFocusing,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (ui.isFocusing) "Focusing…" else "Focus", color = KnittingText, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { if (ui.autoActive) onStopAutoCapture() else onAutoCapture() },
                            enabled = if (ui.autoActive) true else ui.analysisAvailable && ui.wholePieceConfirmed && !ui.isCapturing,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (ui.autoActive) "Stop Auto" else "Auto Capture", color = KnittingText, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { onTorch(!ui.torchOn) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (ui.torchOn) "Torch on" else "Torch", color = KnittingText, fontSize = 12.sp)
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { guidanceExpanded = !guidanceExpanded }) {
                        Text(if (guidanceExpanded) "Hide guidance" else "Show guidance", color = KnittingMuted)
                    }
                    Spacer(Modifier.weight(1f))
                    if (ui.sessionFiles.isNotEmpty()) {
                        TextButton(onClick = onExit) {
                            Text("Review " + ui.sessionFiles.size.toString(), color = KnittingText)
                        }
                    }
                }

                if (guidanceExpanded) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill("Focus", ui.focusStatus, Modifier.weight(1f))
                        StatusPill("Detail", ui.sharpnessStatus, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill("Light", ui.lightingStatus, Modifier.weight(1f))
                        StatusPill("Stability", ui.stabilityStatus, Modifier.weight(1f))
                    }
                    StatusPill("Level / tilt", ui.levelStatus, Modifier.fillMaxWidth())
                    Text(
                        "Auto checks are estimates. A successful focus result does not guarantee sharp stitches. Manual capture remains available.",
                        color = KnittingMuted,
                        fontSize = 10.sp
                    )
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
