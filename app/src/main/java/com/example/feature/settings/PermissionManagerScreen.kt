package com.example.feature.settings

import android.Manifest
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.text.TextUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.example.core.FeaturePermissionChecks

@Composable
fun PermissionManagerScreen(onContinue: () -> Unit, isFirstLaunch: Boolean = true) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    
    var hasManageStorage by remember { mutableStateOf(checkStoragePermission(context)) }
    var hasOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasNotificationAccess by remember { mutableStateOf(NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)) }
    var hasUsageAccess by remember { mutableStateOf(checkUsageAccess(context)) }
    var hasAccessibility by remember { mutableStateOf(isAccessibilityServiceEnabled(context)) }
    var hasLocation by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) }
    var hasBluetoothScan by remember { mutableStateOf(checkBluetoothScanPermission(context)) }
    var hasCamera by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var hasAudio by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    var hasPhoneState by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) }
    var hasVpnAuthorization by remember { mutableStateOf(VpnService.prepare(context) == null) }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        hasVpnAuthorization = VpnService.prepare(context) == null
    }

    var hasPostNotification by remember {
        mutableStateOf(FeaturePermissionChecks.hasNotificationPermission(context))
    }

    val requestPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasLocation = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        hasBluetoothScan = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions[Manifest.permission.BLUETOOTH_SCAN] == true || checkBluetoothScanPermission(context)
        } else {
            permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true || checkBluetoothScanPermission(context)
        }
        hasCamera = permissions[Manifest.permission.CAMERA] == true || ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasAudio = permissions[Manifest.permission.RECORD_AUDIO] == true || ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        hasPhoneState = permissions[Manifest.permission.READ_PHONE_STATE] == true || ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        hasPostNotification = FeaturePermissionChecks.hasNotificationPermission(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasManageStorage = checkStoragePermission(context)
                hasOverlay = Settings.canDrawOverlays(context)
                hasNotificationAccess = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
                hasUsageAccess = checkUsageAccess(context)
                hasAccessibility = isAccessibilityServiceEnabled(context)
                hasLocation = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                hasBluetoothScan = checkBluetoothScanPermission(context)
                hasCamera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                hasPhoneState = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
                hasVpnAuthorization = VpnService.prepare(context) == null
                hasPostNotification = FeaturePermissionChecks.hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = if (isFirstLaunch) "Welcome to VianSide" else "Vian Permission",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Grant the permissions needed by Sidebar and the features you use. Display Over Other Apps is required for floating handles and Sidebar overlays, but you can continue now and grant it later.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(24.dp))
        
        PermissionItem(
            title = "Display Over Other Apps",
            description = "Required to show the floating bubbles and sidebar.",
            isGranted = hasOverlay,
            onClick = {
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                context.startActivity(intent)
            }
        )
        Spacer(modifier = Modifier.height(12.dp))
        
        PermissionItem(
            title = "All Files Access",
            description = "Required for local storage, eReader, and backup.",
            isGranted = hasManageStorage,
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    try {
                        val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    }
                }
            }
        )
        Spacer(modifier = Modifier.height(12.dp))
        
        PermissionItem(
            title = "Post Notifications",
            description = "Required to show the Internet Speed Monitor & foreground status.",
            isGranted = hasPostNotification,
            onClick = {
                if (FeaturePermissionChecks.needsRuntimeNotificationPermission(context)) {
                    requestPermissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                } else if (!FeaturePermissionChecks.hasNotificationPermission(context)) {
                    context.startActivity(FeaturePermissionChecks.createNotificationSettingsIntent(context))
                }
            }
        )
        Spacer(modifier = Modifier.height(12.dp))
        
        PermissionItem(
            title = "Notification Access",
            description = "Required for notification reading features in mini-apps.",
            isGranted = hasNotificationAccess,
            onClick = {
                val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                context.startActivity(intent)
            }
        )
        Spacer(modifier = Modifier.height(12.dp))

        PermissionItem(
            title = "Shield VPN Authorization",
            description = "Required for Firewall to create and maintain its local VPN connection.",
            isGranted = hasVpnAuthorization,
            onClick = {
                try {
                    val intent = VpnService.prepare(context)
                    if (intent == null) hasVpnAuthorization = true else vpnPermissionLauncher.launch(intent)
                } catch (_: Exception) {
                    hasVpnAuthorization = VpnService.prepare(context) == null
                }
            }
        )
        Spacer(modifier = Modifier.height(12.dp))
        
        PermissionItem(
            title = "Usage Access",
            description = "Required to detect which apps are active on screen.",
            isGranted = hasUsageAccess,
            onClick = {
                val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                context.startActivity(intent)
            }
        )
        Spacer(modifier = Modifier.height(12.dp))
        
        PermissionItem(
            title = "Accessibility Access",
            description = "Required to perform global gestures (Back, Home, Recents).",
            isGranted = hasAccessibility,
            onClick = {
                val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                context.startActivity(intent)
            }
        )
        Spacer(modifier = Modifier.height(12.dp))
        
        PermissionItem(
            title = "Camera Access",
            description = "Required for PWAs and mini-apps that use the camera.",
            isGranted = hasCamera,
            onClick = {
                requestPermissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
            }
        )
        Spacer(modifier = Modifier.height(12.dp))
        
        PermissionItem(
            title = "Audio Recording",
            description = "Required for Call Recorder and audio tools.",
            isGranted = hasAudio,
            onClick = {
                requestPermissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            }
        )
        Spacer(modifier = Modifier.height(12.dp))

        PermissionItem(
            title = "Phone State (Call Sensor)",
            description = "Required for the main-process call-state sensor to detect ringing, active calls and call end.",
            isGranted = hasPhoneState,
            onClick = {
                requestPermissionLauncher.launch(arrayOf(Manifest.permission.READ_PHONE_STATE))
            }
        )
        Spacer(modifier = Modifier.height(12.dp))
        
        PermissionItem(
            title = "Location Access",
            description = "Required for Compass, Weather, geo-PWAs, and Wi-Fi scan results in RF Radar. Wi-Fi scans also require Location Services to be enabled.",
            isGranted = hasLocation,
            onClick = {
                requestPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        PermissionItem(
            title = "Nearby Devices (Bluetooth Scan)",
            description = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                "Required for RF Radar to discover nearby Bluetooth Low Energy broadcasts. This does not connect to devices."
            } else {
                "On Android 11 and earlier, Bluetooth scanning uses Location Access. Grant Location Access above."
            },
            isGranted = hasBluetoothScan,
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    requestPermissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_SCAN))
                } else {
                    requestPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
            }
        )
        
        Spacer(modifier = Modifier.height(32.dp))
        
        if (isFirstLaunch) {
            Button(
                onClick = onContinue,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("welcome_continue_button")
            ) {
                Text("Continue to Sidebar", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
fun PermissionItem(title: String, description: String, isGranted: Boolean, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = isGranted,
                onCheckedChange = { onClick() }
            )
        }
    }
}

private fun checkBluetoothScanPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
}

private fun checkStoragePermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        android.os.Environment.isExternalStorageManager()
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }
}

private fun checkUsageAccess(context: Context): Boolean {
    val appOpsManager = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        appOpsManager.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
    } else {
        appOpsManager.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
    }
    return mode == AppOpsManager.MODE_ALLOWED
}

private fun isAccessibilityServiceEnabled(context: Context): Boolean {
    // Assuming VianSideAccessibilityService is in service package
    val expectedComponentName = ComponentName(context, "com.example.feature.system_hub.VianSideAccessibilityService")
    val enabledServicesSetting = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
    if (enabledServicesSetting == null) return false
    val colonSplitter = TextUtils.SimpleStringSplitter(':')
    colonSplitter.setString(enabledServicesSetting)
    while (colonSplitter.hasNext()) {
        val componentNameString = colonSplitter.next()
        val enabledService = ComponentName.unflattenFromString(componentNameString)
        if (enabledService != null && enabledService == expectedComponentName) {
            return true
        }
    }
    return false
}
