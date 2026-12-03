package com.example.feature.settings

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RfRadarScreen(
    wifiDevices: List<RadarDevice>,
    bluetoothDevices: List<RadarDevice>,
    wifiStatus: String,
    bluetoothStatus: String,
    wifiScanning: Boolean,
    bluetoothScanning: Boolean,
    onWifiScan: () -> Unit,
    onBluetoothScan: () -> Unit,
    onDeviceSelected: (RadarDevice) -> Unit,
    selectedDevice: RadarDevice?,
    onDismissDevice: () -> Unit,
    onBack: () -> Unit
) {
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
            Text("Nearby radio discovery", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "Scans use only this phone's Wi-Fi and Bluetooth Low Energy radios. Nothing is uploaded.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Wi-Fi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(wifiStatus, style = MaterialTheme.typography.bodySmall)
                    Button(onClick = onWifiScan, enabled = !wifiScanning, modifier = Modifier.fillMaxWidth()) {
                        Text(if (wifiScanning) "Scanning…" else "Scan Wi-Fi")
                    }
                }
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Bluetooth / BLE", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(bluetoothStatus, style = MaterialTheme.typography.bodySmall)
                    Button(onClick = onBluetoothScan, enabled = !bluetoothScanning, modifier = Modifier.fillMaxWidth()) {
                        Text(if (bluetoothScanning) "Scanning…" else "Scan Bluetooth")
                    }
                    Text(
                        "BLE advertisement discovery only; this does not perform classic Bluetooth discovery or connect to devices. Android's privacy-safe scan permission can filter some BLE beacon advertisements.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Signal radar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        Text("${devices.size} found", style = MaterialTheme.typography.labelMedium)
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
                        "Dots are arranged for signal-strength visualization only. They do not show physical direction or distance; stronger signals appear nearer the centre.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }

            Text("Detected devices (${devices.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (devices.isEmpty()) {
                Text(
                    "No results yet. Run either scan to populate the radar. An empty result does not prove that no nearby devices are present.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                devices.take(30).forEach { device ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onDeviceSelected(device) }
                            .padding(vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (device.kind == RadarKind.WIFI) "Wi-Fi" else "BLE",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (device.kind == RadarKind.WIFI) Color(0xFF1DB954) else MaterialTheme.colorScheme.tertiary
                            )
                            Spacer(Modifier.weight(1f))
                            Text("${device.rssi} dBm", style = MaterialTheme.typography.labelMedium)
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
            }

            Text("What this scanner cannot do", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "This is not a full RF-spectrum analyser or a reliable hidden-camera detector. It only finds Wi-Fi access points that the Android scan API exposes and Bluetooth Low Energy devices that are actively broadcasting. Wi-Fi scan results list access points, not the devices connected to a router; cameras connected to an existing router may not be identifiable as cameras. Wired, offline, non-broadcasting, SD-card, or otherwise undiscoverable cameras may not appear. Unknown devices do not prove surveillance.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Android may throttle Wi-Fi scans. Each scan is user-started and one-shot; there is no continuous or background scanning.",
                style = MaterialTheme.typography.bodySmall,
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
                    Text("Signal strength: ${selectedDevice.rssi} dBm")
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
