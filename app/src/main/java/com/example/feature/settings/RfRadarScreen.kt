package com.example.feature.settings

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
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
    onBack: () -> Unit
) {
    var includeWifi by rememberSaveable { mutableStateOf(true) }
    var includeBluetooth by rememberSaveable { mutableStateOf(true) }
    val scanning = wifiScanning || bluetoothScanning
    val devices = (wifiDevices + bluetoothDevices).distinctBy { it.id }
        .sortedByDescending { it.rssi }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("RF Radar") },
                navigationIcon = {
                    androidx.compose.material3.IconButton(onClick = onBack) {
                        androidx.compose.material3.Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Scan sources", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = includeWifi, onCheckedChange = { includeWifi = it })
                        Text("Wi-Fi", modifier = Modifier.weight(1f))
                        Checkbox(checked = includeBluetooth, onCheckedChange = { includeBluetooth = it })
                        Text("Bluetooth", modifier = Modifier.weight(1f))
                    }
                    Button(
                        onClick = { onStartScan(includeWifi, includeBluetooth) },
                        enabled = !scanning && (includeWifi || includeBluetooth),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (scanning) "Scanning…" else "Start Scan")
                    }
                    Text(
                        "Scans are user-started and foreground-only. Wi-Fi results may be cached or throttled by Android; Bluetooth scans discover BLE broadcasts only.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Signal radar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        Text(devices.size.toString() + " found", style = MaterialTheme.typography.labelMedium)
                    }
                    RadarPlot(devices = devices, onDeviceSelected = onDeviceSelected)
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFF1DB954)))
                            Text("  Wi-Fi", style = MaterialTheme.typography.labelSmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(9.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary))
                            Text("  Bluetooth", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Text(
                        "The rotating sweep is visual only. Dots show relative signal strength, not physical direction or distance. Tap a dot or result for details.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("Wi-Fi: " + wifiStatus, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Bluetooth: " + bluetoothStatus, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (devices.isNotEmpty()) {
                Text("Detected devices", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                devices.take(24).forEach { device ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onDeviceSelected(device) }
                            .padding(vertical = 5.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (device.kind == RadarKind.WIFI) "Wi-Fi" else "BLE",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (device.kind == RadarKind.WIFI) Color(0xFF1DB954) else MaterialTheme.colorScheme.tertiary
                            )
                            Spacer(Modifier.weight(1f))
                            Text(device.rssi.toString() + " dBm", style = MaterialTheme.typography.labelMedium)
                        }
                        Text(device.name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (device.isFresh) "Fresh result · tap for details" else "Possibly cached · tap for details",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HorizontalDivider()
                }
            } else {
                Text(
                    "No results yet. Start a scan to populate the radar. An empty result does not prove that no nearby devices are present.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                "RF Radar is not a full-spectrum analyser or a reliable hidden-camera detector. Wi-Fi scans list access points, not devices connected to a router. Offline, wired, non-broadcasting, or otherwise undiscoverable devices may not appear.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (selectedDevice != null) {
        AlertDialog(
            onDismissRequest = onDismissDevice,
            title = { Text(selectedDevice.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (selectedDevice.kind == RadarKind.WIFI) "Wi-Fi access point" else "Bluetooth Low Energy device")
                    Text("Signal strength: " + selectedDevice.rssi + " dBm")
                    Text(selectedDevice.details, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissDevice) { Text("Close") }
            }
        )
    }
}

@Composable
private fun RadarPlot(devices: List<RadarDevice>, onDeviceSelected: (RadarDevice) -> Unit) {
    val transition = rememberInfiniteTransition()
    val sweepRotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 2400, easing = LinearEasing))
    )

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .padding(8.dp)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = minOf(size.width, size.height) * 0.46f
            val lineColor = Color(0xFF1DB954).copy(alpha = 0.55f)
            for (ring in 1..4) {
                drawCircle(
                    color = lineColor,
                    radius = radius * ring / 4f,
                    center = center,
                    style = Stroke(width = 1.dp.toPx())
                )
            }
            drawLine(lineColor.copy(alpha = 0.35f), Offset(center.x - radius, center.y), Offset(center.x + radius, center.y), 1.dp.toPx())
            drawLine(lineColor.copy(alpha = 0.35f), Offset(center.x, center.y - radius), Offset(center.x, center.y + radius), 1.dp.toPx())
            drawCircle(Color(0xFF1DB954), radius = 3.dp.toPx(), center = center)

            val sweepRadians = sweepRotation * PI / 180.0
            val sweepEnd = Offset(
                center.x + cos(sweepRadians).toFloat() * radius,
                center.y + sin(sweepRadians).toFloat() * radius
            )
            drawArc(
                color = Color(0xFF1DB954).copy(alpha = 0.12f),
                startAngle = sweepRotation - 42f,
                sweepAngle = 42f,
                useCenter = true,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f)
            )
            drawLine(Color(0xFF1DB954).copy(alpha = 0.9f), center, sweepEnd, 2.dp.toPx())
        }

        if (devices.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Start a scan", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        devices.take(32).forEachIndexed { index, device ->
            val position = RfRadarMath.position(device.id, device.rssi, index)
            val dotSize = 14.dp
            val dotColor = if (device.kind == RadarKind.WIFI) Color(0xFF1DB954) else MaterialTheme.colorScheme.tertiary
            Box(
                Modifier
                    .offset(
                        x = maxWidth * position.first - (dotSize / 2),
                        y = maxHeight * position.second - (dotSize / 2)
                    )
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(dotColor)
                    .clickable { onDeviceSelected(device) }
            )
        }
    }
}
