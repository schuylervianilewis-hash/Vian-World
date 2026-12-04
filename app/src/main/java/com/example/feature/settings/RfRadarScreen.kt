package com.example.feature.settings

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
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
    onBack: () -> Unit
) {
    var includeWifi by rememberSaveable { mutableStateOf(true) }
    var includeBluetooth by rememberSaveable { mutableStateOf(true) }
    val scanning = wifiScanning || bluetoothScanning
    val devices = (wifiDevices + bluetoothDevices).distinctBy { it.id }
        .sortedByDescending { it.rssi }

    Column(
        Modifier.fillMaxSize().background(RadarBackground)
    ) {
        Row(
            Modifier.fillMaxWidth().background(Color(0xFF03110A)).padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = RadarGreen)
            }
            Text("RF RADAR", color = RadarGreen, fontSize = 17.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Spacer(Modifier.weight(1f))
            Text("${devices.size} FOUND", color = RadarGreen, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
                Text(if (scanning) "SCANNING" else "SCAN", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
        }

        RadarPlot(
            devices = devices,
            onDeviceSelected = onDeviceSelected,
            modifier = Modifier.fillMaxWidth().weight(1f)
        )

        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text(
                "WI-FI  •  ${wifiStatus}",
                color = RadarDimGreen,
                fontSize = 10.sp,
                maxLines = 1
            )
            Text(
                "BLE  •  ${bluetoothStatus}",
                color = RadarDimGreen,
                fontSize = 10.sp,
                maxLines = 1
            )
        }

        Column(
            Modifier.fillMaxWidth().weight(0.34f, fill = true)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            devices.take(16).forEach { device ->
                Row(
                    Modifier.fillMaxWidth().clickable { onDeviceSelected(device) }.padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(7.dp).clip(CircleShape)
                            .background(if (device.kind == RadarKind.WIFI) RadarGreen else RadarDimGreen)
                    )
                    Spacer(Modifier.size(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text(device.name, color = Color(0xFFD9FFE5), fontSize = 12.sp, maxLines = 1)
                        Text(if (device.kind == RadarKind.WIFI) "WI-FI" else "BLUETOOTH LE", color = RadarDimGreen, fontSize = 9.sp)
                    }
                    Text("${device.rssi} dBm", color = RadarGreen, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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

@Composable
private fun RadarPlot(
    devices: List<RadarDevice>,
    onDeviceSelected: (RadarDevice) -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "radar-sweep")
    val sweepRotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing)
        ),
        label = "radar-angle"
    )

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
            drawCircle(RadarGreen.copy(alpha = 0.9f), radius = 3.dp.toPx(), center = center)
        }

        if (devices.isEmpty()) {
            Text("STANDBY", color = RadarDimGreen, fontSize = 10.sp, letterSpacing = 2.sp)
        }

        devices.take(32).forEachIndexed { index, device ->
            val position = RfRadarMath.position(device.id, device.rssi, index)
            val dotSize = 13.dp
            val dotColor = if (device.kind == RadarKind.WIFI) RadarGreen else Color(0xFF7CFFAA)
            Box(
                Modifier
                    .offset(
                        x = maxWidth * position.first - (dotSize / 2),
                        y = maxHeight * position.second - (dotSize / 2)
                    )
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(dotColor.copy(alpha = 0.22f))
                    .border(1.5.dp, dotColor, CircleShape)
                    .clickable { onDeviceSelected(device) }
            )
        }
    }
}
