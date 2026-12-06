package com.example.feature.settings

import android.Manifest
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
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
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat

class RfRadarActivity : ComponentActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var wifiManager: WifiManager
    private lateinit var locationPermissionLauncher: ActivityResultLauncher<Array<String>>
    private lateinit var bluetoothPermissionLauncher: ActivityResultLauncher<String>
    private var pendingScan: PendingScan? = null
    private var receiverRegistered = false
    private var wifiTimeout: Runnable? = null
    private var bluetoothScanner: BluetoothLeScanner? = null
    private var bluetoothCallback: ScanCallback? = null
    private var bluetoothStopRunnable: Runnable? = null
    private var bluetoothAfterWifiPermission = false

    private var notedDevices by mutableStateOf<List<RadarDevice>>(emptyList())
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
            val results = readWifiResults(updated)
            mergeSessionDevices(RadarKind.WIFI, results)
            wifiScanning = false
            wifiStatus = when {
                updated && results.any { it.isFresh } -> "Fresh Wi-Fi scan results"
                updated -> "Scan completed. No fresh Wi-Fi access points were returned."
                results.isNotEmpty() -> "Android did not update this scan; showing cached results."
                else -> "No updated results. The scan may have been throttled or unavailable."
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        @Suppress("UNCHECKED_CAST")
        (lastCustomNonConfigurationInstance as? List<RadarDevice>)?.let(::restoreSessionDevices)

        locationPermissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->
            val action = pendingScan
            pendingScan = null
            val fineGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (fineGranted) {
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
            val continueBluetooth = bluetoothAfterWifiPermission
            bluetoothAfterWifiPermission = false
            if (continueBluetooth && (fineGranted || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)) {
                startBluetoothScan()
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
                    onCopyNotedPoints = ::copyNotedPoints,
                    onStartScan = ::startSelectedScans,
                    onDeviceSelected = { selectedDevice = it },
                    selectedDevice = selectedDevice,
                    onDismissDevice = { selectedDevice = null },
                    onBack = { finish() }
                )
            }
        }
    }

    override fun onRetainCustomNonConfigurationInstance(): Any? = notedDevices.toList()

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
            mergeSessionDevices(RadarKind.WIFI, emptyList(), markExistingStale = true)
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
        bluetoothAfterWifiPermission = false
        stopBluetoothScan(completed = false)
        if (!isChangingConfigurations) {
            notedDevices = emptyList()
            wifiDevices = emptyList()
            bluetoothDevices = emptyList()
            selectedDevice = null
        }
        super.onDestroy()
    }

    private fun restoreSessionDevices(restored: List<RadarDevice>) {
        notedDevices = restored
        wifiDevices = restored.filter { it.kind == RadarKind.WIFI }.sortedByDescending { it.rssi }
        bluetoothDevices = restored.filter { it.kind == RadarKind.BLUETOOTH }.sortedByDescending { it.rssi }
    }

    private fun mergeSessionDevices(
        kind: RadarKind,
        updates: List<RadarDevice>,
        markExistingStale: Boolean = false
    ) {
        notedDevices = RfRadarSession.merge(
            existing = notedDevices,
            kind = kind,
            updates = updates,
            markExistingStale = markExistingStale
        )
        wifiDevices = notedDevices.filter { it.kind == RadarKind.WIFI }.sortedByDescending { it.rssi }
        bluetoothDevices = notedDevices.filter { it.kind == RadarKind.BLUETOOTH }.sortedByDescending { it.rssi }
        selectedDevice?.let { selected ->
            selectedDevice = notedDevices.firstOrNull { it.id == selected.id }
        }
    }

    private fun copyNotedPoints() {
        if (notedDevices.isEmpty()) return
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(
            ClipData.newPlainText("RF Scanner Noted Points", RfRadarSession.formatForClipboard(notedDevices))
        )
        Toast.makeText(this, "Copied ${notedDevices.size} Noted Points", Toast.LENGTH_SHORT).show()
    }

    private fun startSelectedScans(includeWifi: Boolean, includeBluetooth: Boolean) {
        if (!includeWifi && !includeBluetooth) return
        if (includeWifi && includeBluetooth) {
            bluetoothAfterWifiPermission = true
            startWifiScan()
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                bluetoothAfterWifiPermission = false
                startBluetoothScan()
            }
            return
        }
        if (includeWifi) startWifiScan()
        if (includeBluetooth) startBluetoothScan()
    }

    private fun startWifiScan() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pendingScan = PendingScan.WIFI
            locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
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
            val cachedResults = readWifiResults(updated = false)
            mergeSessionDevices(RadarKind.WIFI, cachedResults)
            wifiStatus = if (cachedResults.isEmpty()) {
                "Android declined the request. Wi-Fi scans are throttled by the system; try again later."
            } else {
                "New scan not accepted, possibly due to Android scan throttling. Showing cached results."
            }
            return
        }

        mergeSessionDevices(RadarKind.WIFI, emptyList(), markExistingStale = true)
        wifiTimeout?.let(handler::removeCallbacks)
        wifiTimeout = Runnable {
            if (wifiScanning) {
                wifiScanning = false
                val cachedResults = readWifiResults(updated = false)
                mergeSessionDevices(RadarKind.WIFI, cachedResults)
                wifiStatus = if (cachedResults.isEmpty()) {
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
                .distinctBy { result ->
                    result.BSSID?.takeIf { it.isNotBlank() }
                        ?: "ssid:${result.SSID}|${result.frequency}|${result.capabilities.orEmpty()}"
                }
                .map { result ->
                    val ageSeconds = ((nowMicros - result.timestamp).coerceAtLeast(0L) / 1_000_000L)
                    val name = result.SSID.takeIf { it.isNotBlank() } ?: "Hidden Wi-Fi network"
                    val bssid = result.BSSID?.takeIf { it.isNotBlank() } ?: "Unavailable"
                    val identity = result.BSSID?.takeIf { it.isNotBlank() }
                        ?: "ssid:${result.SSID}|${result.frequency}|${result.capabilities.orEmpty()}"
                    val details = buildString {
                        append("Network: ").append(name)
                        append("\nBSSID: ").append(bssid)
                        append("\nFrequency: ").append(result.frequency).append(" MHz")
                        append("\nSecurity: ").append(result.capabilities.orEmpty().ifBlank { "Unknown" })
                        append("\nLast seen: ").append(ageSeconds).append(" seconds ago")
                    }
                    RadarDevice(
                        id = "wifi:$identity",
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
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return true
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
            locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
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

        mergeSessionDevices(RadarKind.BLUETOOTH, emptyList(), markExistingStale = true)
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
            append("\nA platform hash is used only for session deduplication; it is not a durable device identity.")
        }
        val key = "ble:${result.device.hashCode()}"
        handler.post {
            if (!bluetoothScanning) return@post
            mergeSessionDevices(
                RadarKind.BLUETOOTH,
                listOf(
                    RadarDevice(
                        id = key,
                        name = name,
                        kind = RadarKind.BLUETOOTH,
                        rssi = result.rssi,
                        details = details,
                        isFresh = true
                    )
                )
            )
        }
    }

    private fun stopBluetoothScan(completed: Boolean) {
        if (!completed && bluetoothScanning) {
            mergeSessionDevices(RadarKind.BLUETOOTH, emptyList(), markExistingStale = true)
        }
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

