package com.example.feature.settings

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private enum class RadarKind { WIFI, BLUETOOTH }

private data class RadarDevice(
    val id: String,
    val name: String,
    val kind: RadarKind,
    val rssi: Int,
    val details: String,
    val isFresh: Boolean
)

internal object RfRadarMath {
    fun radiusForRssi(rssi: Int): Float {
        val strength = ((rssi + 100f) / 70f).coerceIn(0f, 1f)
        return 0.88f - (strength * 0.58f)
    }

    fun position(identifier: String, rssi: Int, index: Int): Pair<Float, Float> {
        val angleDegrees = Math.floorMod(identifier.hashCode() + (index * 37), 360)
        val angle = angleDegrees * PI / 180.0
        val radius = radiusForRssi(rssi) * 0.42f
        val x = 0.5f + (cos(angle) * radius).toFloat()
        val y = 0.5f + (sin(angle) * radius).toFloat()
        return x to y
    }
}

private enum class PendingScan { WIFI, BLUETOOTH }

class RfRadarActivity : ComponentActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var wifiManager: WifiManager
    private lateinit var locationPermissionLauncher: ActivityResultLauncher<String>
    private lateinit var bluetoothPermissionLauncher: ActivityResultLauncher<String>
    private var pendingScan: PendingScan? = null
    private var receiverRegistered = false
    private var wifiTimeout: Runnable? = null
    private var bluetoothScanner: BluetoothLeScanner? = null
    private var bluetoothCallback: ScanCallback? = null
    private var bluetoothStopRunnable: Runnable? = null
    private val bluetoothResults = linkedMapOf<String, RadarDevice>()

    private var wifiDevices by mutableStateOf<List<RadarDevice>>(emptyList())
    private var bluetoothDevices by mutableStateOf<List<RadarDevice>>(emptyList())
    private var wifiStatus by mutableStateOf("Ready. Start a scan when you want to look for nearby access points.")
    private var bluetoothStatus by mutableStateOf("Ready. Bluetooth scanning is off until you start it.")
    private var wifiScanning by mutableStateOf(false)
    private var bluetoothScanning by mutableStateOf(false)
    private var selectedDevice by mutableStateOf<RadarDevice?>(null)

    private val wifiReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != WifiManager.SCAN_RESULTS_AVAILABLE_ACTION || !wifiScanning) return
            wifiTimeout?.let(handler::removeCallbacks)
            wifiTimeout = null
            val updated = intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false)
            wifiDevices = readWifiResults(updated)
            wifiScanning = false
            wifiStatus = when {
                updated && wifiDevices.isNotEmpty() -> "Fresh Wi-Fi scan results"
                updated -> "Scan completed. No Wi-Fi access points were returned."
                wifiDevices.isNotEmpty() -> "Android did not update this scan; showing cached results."
                else -> "No updated results. The scan may have been throttled or unavailable."
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

        locationPermissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            val action = pendingScan
            pendingScan = null
            if (granted) {
                when (action) {
                    PendingScan.WIFI -> startWifiScanNow()
                    PendingScan.BLUETOOTH -> startBluetoothScanNow()
                    null -> Unit
                }
            } else {
                if (action == PendingScan.WIFI) {
                    wifiStatus = "Location permission is required for Wi-Fi scan results."
                } else if (action == PendingScan.BLUETOOTH) {
                    bluetoothStatus = "Location permission is required for Bluetooth scanning on this Android version."
                }
            }
        }

        bluetoothPermissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) startBluetoothScanNow()
            else bluetoothStatus = "Nearby Devices permission was denied. You can grant it in World Settings → Permissions."
        }

        setContent {
            MaterialTheme {
                RfRadarScreen(
                    wifiDevices = wifiDevices,
                    bluetoothDevices = bluetoothDevices,
                    wifiStatus = wifiStatus,
                    bluetoothStatus = bluetoothStatus,
                    wifiScanning = wifiScanning,
                    bluetoothScanning = bluetoothScanning,
                    onWifiScan = ::startWifiScan,
                    onBluetoothScan = ::startBluetoothScan,
                    onDeviceSelected = { selectedDevice = it },
                    selectedDevice = selectedDevice,
                    onDismissDevice = { selectedDevice = null },
                    onBack = { finish() }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                this,
                wifiReceiver,
                IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
    }

    override fun onStop() {
        wifiTimeout?.let(handler::removeCallbacks)
        wifiTimeout = null
        if (wifiScanning) {
            wifiScanning = false
            wifiStatus = "Wi-Fi scan paused when the scanner left the foreground. Start a new scan when it is open."
        }
        stopBluetoothScan(completed = false)
        if (receiverRegistered) {
            try { unregisterReceiver(wifiReceiver) } catch (_: IllegalArgumentException) { }
            receiverRegistered = false
        }
        super.onStop()
    }

    override fun onDestroy() {
        wifiTimeout?.let(handler::removeCallbacks)
        bluetoothStopRunnable?.let(handler::removeCallbacks)
        stopBluetoothScan(completed = false)
        super.onDestroy()
    }

    private fun startWifiScan() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pendingScan = PendingScan.WIFI
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            return
        }
        startWifiScanNow()
    }

    @Suppress("DEPRECATION")
    private fun startWifiScanNow() {
        if (!isLocationServicesEnabled()) {
            wifiStatus = "Turn on Location Services in Android settings before scanning Wi-Fi."
            return
        }
        if (!wifiManager.isWifiEnabled) {
            wifiStatus = "Wi-Fi is turned off. Turn it on, then start the scan again."
            return
        }
        if (!receiverRegistered) {
            wifiStatus = "Scanner is not in the foreground. Return to RF Radar and try again."
            return
        }

        wifiScanning = true
        wifiStatus = "Requesting a Wi-Fi scan…"
        val accepted = try {
            wifiManager.startScan()
        } catch (_: SecurityException) {
            wifiScanning = false
            wifiStatus = "Android denied the Wi-Fi scan. Check Location and Wi-Fi permissions."
            return
        } catch (_: RuntimeException) {
            wifiScanning = false
            wifiStatus = "The Wi-Fi radio could not start a scan."
            return
        }

        if (!accepted) {
            wifiScanning = false
            wifiDevices = readWifiResults(updated = false)
            wifiStatus = if (wifiDevices.isEmpty()) {
                "Android declined the request. Wi-Fi scans are throttled by the system; try again later."
            } else {
                "New scan not accepted, possibly due to Android scan throttling. Showing cached results."
            }
            return
        }

        wifiTimeout?.let(handler::removeCallbacks)
        wifiTimeout = Runnable {
            if (wifiScanning) {
                wifiScanning = false
                wifiDevices = readWifiResults(updated = false)
                wifiStatus = if (wifiDevices.isEmpty()) {
                    "No scan completion was received. Try again later."
                } else {
                    "Scan timed out; showing cached results, not a confirmed fresh scan."
                }
            }
        }.also { handler.postDelayed(it, 12_000L) }
    }

    private fun readWifiResults(updated: Boolean): List<RadarDevice> {
        return try {
            val nowMicros = SystemClock.elapsedRealtimeNanos() / 1_000L
            wifiManager.scanResults.orEmpty()
                .distinctBy { it.BSSID ?: it.SSID }
                .map { result ->
                    val ageSeconds = ((nowMicros - result.timestamp).coerceAtLeast(0L) / 1_000_000L)
                    val name = result.SSID.takeIf { it.isNotBlank() } ?: "Hidden Wi-Fi network"
                    val bssid = result.BSSID ?: "Unavailable"
                    val details = buildString {
                        append("Network: ").append(name)
                        append("\nBSSID: ").append(bssid)
                        append("\nFrequency: ").append(result.frequency).append(" MHz")
                        append("\nSecurity: ").append(result.capabilities.orEmpty().ifBlank { "Unknown" })
                        append("\nLast seen: ").append(ageSeconds).append(" seconds ago")
                    }
                    RadarDevice(
                        id = "wifi:$bssid",
                        name = name,
                        kind = RadarKind.WIFI,
                        rssi = result.level,
                        details = details,
                        isFresh = updated && ageSeconds <= 30L
                    )
                }
                .sortedByDescending { it.rssi }
        } catch (_: SecurityException) {
            wifiStatus = "Wi-Fi scan results are unavailable. Check Location and Wi-Fi permissions."
            emptyList()
        } catch (_: RuntimeException) {
            wifiStatus = "Android could not read Wi-Fi scan results."
            emptyList()
        }
    }

    private fun isLocationServicesEnabled(): Boolean {
        return try {
            val manager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                manager.isLocationEnabled
            } else {
                manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                    manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun startBluetoothScan() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_SCAN)
                return
            }
        } else if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pendingScan = PendingScan.BLUETOOTH
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            return
        }
        startBluetoothScanNow()
    }

    private fun startBluetoothScanNow() {
        if (bluetoothScanning) return
        val manager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val scanner = try {
            manager?.adapter?.bluetoothLeScanner
        } catch (_: SecurityException) {
            null
        }
        if (scanner == null) {
            bluetoothStatus = "Bluetooth Low Energy scanning is unavailable. Check that Bluetooth is supported and turned on."
            return
        }

        bluetoothResults.clear()
        bluetoothDevices = emptyList()
        bluetoothScanner = scanner
        bluetoothStatus = "Scanning for nearby BLE broadcasts for up to 10 seconds…"
        bluetoothScanning = true

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                updateBluetoothResult(result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach(::updateBluetoothResult)
            }

            override fun onScanFailed(errorCode: Int) {
                handler.post {
                    bluetoothScanning = false
                    bluetoothStatus = "Bluetooth scan failed (Android error $errorCode)."
                    bluetoothScanner = null
                    bluetoothCallback = null
                    bluetoothStopRunnable?.let(handler::removeCallbacks)
                    bluetoothStopRunnable = null
                }
            }
        }
        bluetoothCallback = callback

        try {
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
                .build()
            scanner.startScan(null, settings, callback)
            bluetoothStopRunnable = Runnable { stopBluetoothScan(completed = true) }
                .also { handler.postDelayed(it, 10_000L) }
        } catch (_: SecurityException) {
            bluetoothScanning = false
            bluetoothStatus = "Android denied Bluetooth scanning. Grant Nearby Devices permission."
            bluetoothScanner = null
            bluetoothCallback = null
        } catch (_: RuntimeException) {
            bluetoothScanning = false
            bluetoothStatus = "Bluetooth scanning could not be started."
            bluetoothScanner = null
            bluetoothCallback = null
        }
    }

    private fun updateBluetoothResult(result: ScanResult) {
        val record = result.scanRecord
        val name = record?.deviceName?.takeIf { it.isNotBlank() } ?: "Unnamed BLE device"
        val services = record?.serviceUuids.orEmpty().joinToString(", ") { it.uuid.toString() }
        val details = buildString {
            append("Type: Bluetooth Low Energy broadcast")
            append("\nName: ").append(name)
            append("\nSignal: ").append(result.rssi).append(" dBm")
            if (result.txPower != Int.MIN_VALUE) append("\nAdvertised TX power: ").append(result.txPower).append(" dBm")
            if (services.isNotBlank()) append("\nService UUIDs: ").append(services)
            append("\nDevice address is not read; RF Radar only requests scan access.")
        }
        val key = "ble:${result.device.hashCode()}"
        handler.post {
            if (!bluetoothScanning) return@post
            bluetoothResults[key] = RadarDevice(
                id = key,
                name = name,
                kind = RadarKind.BLUETOOTH,
                rssi = result.rssi,
                details = details,
                isFresh = true
            )
            bluetoothDevices = bluetoothResults.values.sortedByDescending { it.rssi }
        }
    }

    private fun stopBluetoothScan(completed: Boolean) {
        val scanner = bluetoothScanner
        val callback = bluetoothCallback
        if (scanner != null && callback != null) {
            try { scanner.stopScan(callback) } catch (_: SecurityException) { }
            catch (_: RuntimeException) { }
        }
        bluetoothStopRunnable?.let(handler::removeCallbacks)
        bluetoothStopRunnable = null
        bluetoothScanner = null
        bluetoothCallback = null
        if (bluetoothScanning) {
            bluetoothScanning = false
            bluetoothStatus = when {
                completed && bluetoothDevices.isNotEmpty() -> "Fresh BLE scan complete"
                completed -> "Scan complete. No BLE broadcasts were detected."
                else -> "Bluetooth scan stopped because RF Radar left the foreground."
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RfRadarScreen(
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
                        "Android's privacy-safe scan permission can filter some BLE beacon advertisements.",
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
                "This is not a full RF-spectrum analyser or a reliable hidden-camera detector. It only finds Wi-Fi access points that the Android scan API exposes and Bluetooth Low Energy devices that are actively broadcasting. Wired, offline, non-broadcasting, SD-card, or otherwise undiscoverable cameras may not appear. Unknown devices do not prove surveillance.",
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
