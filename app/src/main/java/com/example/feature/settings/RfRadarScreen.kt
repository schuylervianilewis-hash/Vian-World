package com.example.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val RadarBackground = Color(0xFF010704)
private val RadarGreen = Color(0xFF00FF66)
private val RadarDimGreen = Color(0xFF00B84A)

@Composable
internal fun RfRadarScreen(
    wifiDevices: List<RadarDevice>,
    bluetoothDevices: List<RadarDevice>,
    wifiStatus: String,
    bluetoothStatus: String,
    wifiScanning: Boolean,
    bluetoothScanning: Boolean,
    onStartScan: (Boolean, Boolean) -> Unit,
    onDeviceSelected: (RadarDevice) -> Unit,
    selectedDevice: RadarDevice?,
    onDismissDevice: () -> Unit,
    onCopyNotedPoints: () -> Unit,
    onBack: () -> Unit
) {
    var includeWifi by rememberSaveable { mutableStateOf(true) }
    var includeBluetooth by rememberSaveable { mutableStateOf(true) }
    val scanning = wifiScanning || bluetoothScanning
    val devices = (wifiDevices + bluetoothDevices).distinctBy { it.id }
        .sortedWith(compareByDescending<RadarDevice> { it.isFresh }.thenByDescending { it.rssi })

    Column(
        Modifier.fillMaxSize().background(RadarBackground)
    ) {
        Row(
            Modifier.fillMaxWidth().background(Color(0xFF03110A)).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = RadarGreen)
            }
            Text("RF RADAR", color = RadarGreen, fontSize = 17.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Spacer(Modifier.weight(1f))
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = includeWifi,
                onCheckedChange = { includeWifi = it },
                colors = CheckboxDefaults.colors(checkedColor = RadarGreen, uncheckedColor = RadarDimGreen, checkmarkColor = RadarBackground)
            )
            Text("Wi-Fi", color = RadarGreen, fontSize = 12.sp)
            Spacer(Modifier.size(12.dp))
            Checkbox(
                checked = includeBluetooth,
                onCheckedChange = { includeBluetooth = it },
                colors = CheckboxDefaults.colors(checkedColor = RadarGreen, uncheckedColor = RadarDimGreen, checkmarkColor = RadarBackground)
            )
            Text("BLE", color = RadarGreen, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Button(
                onClick = { onStartScan(includeWifi, includeBluetooth) },
                enabled = !scanning && (includeWifi || includeBluetooth),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RadarGreen,
                    contentColor = RadarBackground,
                    disabledContainerColor = RadarDimGreen.copy(alpha = 0.35f),
                    disabledContentColor = RadarGreen.copy(alpha = 0.55f)
                )
            ) {
                Text(if (scanning) "Scanning…" else "Start Scan", fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth().weight(0.64f),
            contentAlignment = Alignment.Center
        ) {
            RadarPlot(
                devices = devices,
                onDeviceSelected = onDeviceSelected,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth().weight(0.36f).padding(horizontal = 14.dp, vertical = 3.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "NOTED POINTS",
                    color = RadarGreen,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(Modifier.weight(1f))
                Text("${devices.size}", color = RadarDimGreen, fontSize = 11.sp)
                TextButton(onClick = onCopyNotedPoints, enabled = devices.isNotEmpty()) {
                    Text("COPY", color = if (devices.isNotEmpty()) RadarGreen else RadarDimGreen)
                }
            }
            if (devices.isEmpty()) {
                Text(
                    "No devices noted yet. Start a scan to discover nearby Wi-Fi and BLE broadcasts.",
                    color = RadarDimGreen,
                    fontSize = 11.sp,
                    maxLines = 2
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    items(devices.take(80), key = { it.id }) { device ->
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clickable { onDeviceSelected(device) }
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    device.name,
                                    color = RadarGreen,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Text(
                                    (if (device.kind == RadarKind.WIFI) "Wi-Fi" else "BLE") + " · " +
                                        if (device.isFresh) "Seen in latest scan" else "Retained from earlier scan",
                                    color = RadarDimGreen,
                                    fontSize = 9.sp,
                                    maxLines = 1
                                )
                            }
                            Text(
                                "${RfRadarSession.proximityLabel(device.rssi)} · ${device.rssi} dBm",
                                color = RadarGreen,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }

    }

    if (selectedDevice != null) {
        AlertDialog(
            onDismissRequest = onDismissDevice,
            containerColor = Color(0xFF06150B),
            titleContentColor = RadarGreen,
            textContentColor = Color(0xFFD9FFE5),
            title = { Text(selectedDevice.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(if (selectedDevice.kind == RadarKind.WIFI) "Wi-Fi access point" else "Bluetooth Low Energy device")
                    Text("Signal: ${selectedDevice.rssi} dBm")
                    Text(
                        if (selectedDevice.isFresh) "Seen in latest scan for this radio"
                        else "Retained from an earlier scan; not confirmed currently",
                        color = RadarDimGreen,
                        fontSize = 11.sp
                    )
                    Text(selectedDevice.details, style = MaterialTheme.typography.bodySmall)
                    Text("Radar position is illustrative; Android does not provide bearing or distance.", color = RadarDimGreen, fontSize = 10.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissDevice) { Text("CLOSE", color = RadarGreen) }
            }
        )
    }
}

private const val RF_RADAR_SWEEP_DURATION_NANOS = 2_600_000_000L

internal fun rfRadarSweepAngle(elapsedNanos: Long): Float {
    val phaseNanos = elapsedNanos.coerceAtLeast(0L) % RF_RADAR_SWEEP_DURATION_NANOS
    return phaseNanos.toFloat() / RF_RADAR_SWEEP_DURATION_NANOS.toFloat() * 360f
}

@Composable
private fun rememberRadarSweepRotation(): Float {
    var sweepRotation by remember { mutableStateOf(0f) }

    LaunchedEffect(Unit) {
        var elapsedNanos = 0L
        var previousFrameNanos: Long? = null
        while (true) {
            withFrameNanos { frameTimeNanos ->
                previousFrameNanos?.let { previous ->
                    elapsedNanos += (frameTimeNanos - previous).coerceAtLeast(0L)
                }
                previousFrameNanos = frameTimeNanos
                sweepRotation = rfRadarSweepAngle(elapsedNanos)
            }
        }
    }

    return sweepRotation
}

@Composable
private fun RadarPlot(
    devices: List<RadarDevice>,
    onDeviceSelected: (RadarDevice) -> Unit,
    modifier: Modifier = Modifier
) {
    val sweepRotation = rememberRadarSweepRotation()

    BoxWithConstraints(
        modifier = modifier.aspectRatio(1f).padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = minOf(size.width, size.height) * 0.47f

            drawCircle(RadarGreen.copy(alpha = 0.05f), radius = radius, center = center)
            drawCircle(RadarGreen.copy(alpha = 0.13f), radius = radius, center = center, style = Stroke(width = 5.dp.toPx()))
            for (ring in 1..4) {
                val ringRadius = radius * ring / 4f
                drawCircle(
                    color = RadarGreen.copy(alpha = if (ring == 4) 0.68f else 0.36f),
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = if (ring == 4) 1.5.dp.toPx() else 1.dp.toPx())
                )
            }
            val axis = RadarGreen.copy(alpha = 0.35f)
            drawLine(axis, Offset(center.x - radius, center.y), Offset(center.x + radius, center.y), 1.dp.toPx())
            drawLine(axis, Offset(center.x, center.y - radius), Offset(center.x, center.y + radius), 1.dp.toPx())
            drawLine(axis.copy(alpha = 0.2f), Offset(center.x - radius * 0.71f, center.y - radius * 0.71f), Offset(center.x + radius * 0.71f, center.y + radius * 0.71f), 1.dp.toPx())
            drawLine(axis.copy(alpha = 0.2f), Offset(center.x + radius * 0.71f, center.y - radius * 0.71f), Offset(center.x - radius * 0.71f, center.y + radius * 0.71f), 1.dp.toPx())

            val sweepRadians = sweepRotation * PI / 180.0
            val sweepEnd = Offset(
                center.x + cos(sweepRadians).toFloat() * radius,
                center.y + sin(sweepRadians).toFloat() * radius
            )
            drawArc(
                color = RadarGreen.copy(alpha = 0.10f),
                startAngle = sweepRotation - 38f,
                sweepAngle = 38f,
                useCenter = true,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f)
            )
            drawLine(RadarGreen.copy(alpha = 0.18f), center, sweepEnd, 7.dp.toPx())
            drawLine(RadarGreen.copy(alpha = 0.95f), center, sweepEnd, 1.8.dp.toPx())
            val phoneWidth = 16.dp.toPx()
            val phoneHeight = 25.dp.toPx()
            val phoneTopLeft = Offset(center.x - phoneWidth / 2f, center.y - phoneHeight / 2f)
            val phoneSize = androidx.compose.ui.geometry.Size(phoneWidth, phoneHeight)
            val phoneCorner = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())
            drawRoundRect(
                color = RadarBackground,
                topLeft = phoneTopLeft,
                size = phoneSize,
                cornerRadius = phoneCorner
            )
            drawRoundRect(
                color = RadarGreen,
                topLeft = phoneTopLeft,
                size = phoneSize,
                cornerRadius = phoneCorner,
                style = Stroke(width = 1.4.dp.toPx())
            )
            drawRoundRect(
                color = RadarGreen.copy(alpha = 0.55f),
                topLeft = Offset(center.x - phoneWidth * 0.30f, center.y - phoneHeight * 0.25f),
                size = androidx.compose.ui.geometry.Size(phoneWidth * 0.60f, phoneHeight * 0.43f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx())
            )
            drawCircle(
                color = RadarGreen,
                radius = 0.9.dp.toPx(),
                center = Offset(center.x, center.y + phoneHeight * 0.36f)
            )
        }

        devices.take(32).forEachIndexed { index, device ->
            val position = RfRadarMath.position(device.id, device.rssi, index)
            val dotSize = 13.dp
            val dotColor = if (device.kind == RadarKind.WIFI) RadarGreen else Color(0xFF7CFFAA)
            val dotAlpha = if (device.isFresh) 1f else 0.32f
            Box(
                Modifier
                    .offset(
                        x = maxWidth * position.first - (dotSize / 2),
                        y = maxHeight * position.second - (dotSize / 2)
                    )
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(dotColor.copy(alpha = 0.22f * dotAlpha))
                    .border(1.5.dp, dotColor.copy(alpha = dotAlpha), CircleShape)
                    .clickable { onDeviceSelected(device) }
            )
        }
    }
}
