package com.example.feature.system_hub

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import android.hardware.camera2.CameraManager
import com.example.core.LogKeeper

object DisplayHandler {
    @Volatile var torchEnabled = false
        private set
    private var torchCallbackRegistered = false

    fun handleDisplayAction(context: Context, action: String) {
        if (!Settings.System.canWrite(context) && action != "torch_toggle" && action != "blue_light_filter" && action != "keep_screen_on" && action != "privacy_curtain" && action != "e_ink_mode") {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Toast.makeText(context, "Please grant Write Settings permission first", Toast.LENGTH_LONG).show()
            return
        }

        try {
            com.example.core.LogKeeper.writeLog("DisplayHandler", "Handling action: $action")
            when (action) {
                "blue_light_filter" -> {
                    BlueLightFilterManager.toggle(context)
                    publishHomeElementState(
                        context,
                        "display:blue_light_filter",
                        BlueLightFilterManager.isEnabled,
                        0xFFFF9900.toInt()
                    )
                    context.sendBroadcast(Intent("com.example.UPDATE_SIDEBAR_ICONS").apply {
                        putExtra("item_id", "display:blue_light_filter")
                        setPackage(context.packageName)
                    })
                }
                "e_ink_mode" -> {
                    if (!Settings.canDrawOverlays(context)) {
                        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                            data = Uri.parse("package:${context.packageName}")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                        Toast.makeText(context, "Please grant Overlay permission for E-Ink Paper Mode", Toast.LENGTH_LONG).show()
                    } else {
                        EInkPaperFilterManager.toggle(context)
                        publishHomeElementState(
                            context,
                            "display:e_ink_mode",
                            EInkPaperFilterManager.isEnabled,
                            0xFFE6C280.toInt()
                        )
                        context.sendBroadcast(Intent("com.example.UPDATE_SIDEBAR_ICONS").apply {
                            putExtra("item_id", "display:e_ink_mode")
                            setPackage(context.packageName)
                        })
                    }
                }
                "privacy_curtain" -> {
                    if (!Settings.canDrawOverlays(context)) {
                        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                            data = Uri.parse("package:${context.packageName}")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                        Toast.makeText(context, "Please grant Overlay permission for Privacy Curtain", Toast.LENGTH_LONG).show()
                    } else {
                        PrivacyCurtainManager.toggle(context)
                        publishHomeElementState(
                            context,
                            "display:privacy_curtain",
                            PrivacyCurtainManager.isEnabled,
                            0xFF1DB954.toInt()
                        )
                        context.sendBroadcast(Intent("com.example.UPDATE_SIDEBAR_ICONS").apply {
                            putExtra("item_id", "display:privacy_curtain")
                            setPackage(context.packageName)
                        })
                    }
                }
                "torch_toggle" -> toggleTorch(context)
                "brightness_toggle" -> toggleBrightness(context)
                "timeout_cycle" -> cycleScreenTimeout(context)
                "orientation_toggle", "screen_orientation" -> toggleScreenOrientation(context)
                "keep_screen_on" -> toggleKeepScreenOn(context)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Failed to apply setting", Toast.LENGTH_SHORT).show()
        }
    }

    internal const val BRIGHTNESS_LOW_LEVEL = 26
    internal const val BRIGHTNESS_FULL_LEVEL = 255

    /**
     * Chooses the opposite fixed brightness mode from the persisted manual brightness value.
     * A value at or below 10% moves to 100%; every higher value moves to 10%.
     */
    internal fun nextBrightnessLevel(currentBrightness: Int): Int =
        if (currentBrightness.coerceIn(0, BRIGHTNESS_FULL_LEVEL) <= BRIGHTNESS_LOW_LEVEL) {
            BRIGHTNESS_FULL_LEVEL
        } else {
            BRIGHTNESS_LOW_LEVEL
        }

    private fun toggleBrightness(context: Context) {
        val resolver = context.contentResolver
        val current = Settings.System.getInt(
            resolver,
            Settings.System.SCREEN_BRIGHTNESS,
            BRIGHTNESS_FULL_LEVEL
        )
        val target = nextBrightnessLevel(current)

        // This is intentionally a fixed/manual toggle. It does not remember or restore
        // adaptive brightness; the user explicitly chose 100% and 10% modes.
        check(
            Settings.System.putInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
        ) { "Could not switch to manual brightness" }
        check(
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, target)
        ) { "Could not write screen brightness" }

        val percent = if (target == BRIGHTNESS_FULL_LEVEL) 100 else 10
        Toast.makeText(context, "Brightness: $percent%", Toast.LENGTH_SHORT).show()
        context.sendBroadcast(Intent("com.example.UPDATE_SIDEBAR_ICONS").apply {
            putExtra("item_id", "display:brightness_toggle")
            setPackage(context.packageName)
        })
    }

    @Volatile var keepScreenOnEnabled = false
        private set
    private var keepScreenOnOverlay: android.view.View? = null
    private var wakeLock: android.os.PowerManager.WakeLock? = null

    private fun toggleKeepScreenOn(context: Context) {
        keepScreenOnEnabled = !keepScreenOnEnabled
        if (keepScreenOnEnabled) {
            try {
                if (Settings.canDrawOverlays(context)) {
                    val wm = context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
                    val view = android.view.View(context)
                    val params = android.view.WindowManager.LayoutParams(
                        1, 1,
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                            android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        } else {
                            @Suppress("DEPRECATION")
                            android.view.WindowManager.LayoutParams.TYPE_PHONE
                        },
                        android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                        android.graphics.PixelFormat.TRANSLUCENT
                    )
                    params.gravity = android.view.Gravity.TOP or android.view.Gravity.START
                    wm.addView(view, params)
                    keepScreenOnOverlay = view
                }
            } catch (e: Exception) {
                LogKeeper.writeLog("DisplayHandler", "Overlay keep screen on failed: ${e.message}")
            }

            try {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                @Suppress("DEPRECATION")
                val wl = pm?.newWakeLock(
                    android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK or android.os.PowerManager.ON_AFTER_RELEASE,
                    "VianSide:KeepScreenOn"
                )
                wl?.acquire()
                wakeLock = wl
            } catch (e: Exception) {
                LogKeeper.writeLog("DisplayHandler", "WakeLock keep screen on failed: ${e.message}")
            }

            Toast.makeText(context, "Keep Screen On: Enabled", Toast.LENGTH_SHORT).show()
        } else {
            try {
                keepScreenOnOverlay?.let {
                    val wm = context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
                    wm.removeView(it)
                }
            } catch (e: Exception) {
                LogKeeper.writeLog("DisplayHandler", "Remove overlay failed: ${e.message}")
            }
            keepScreenOnOverlay = null

            try {
                wakeLock?.let {
                    if (it.isHeld) it.release()
                }
            } catch (e: Exception) {
                LogKeeper.writeLog("DisplayHandler", "Release wakeLock failed: ${e.message}")
            }
            wakeLock = null

            Toast.makeText(context, "Keep Screen On: Disabled", Toast.LENGTH_SHORT).show()
        }

        publishHomeElementState(
            context,
            "display:keep_screen_on",
            keepScreenOnEnabled,
            0xFF4CAF50.toInt()
        )
        context.sendBroadcast(Intent("com.example.UPDATE_SIDEBAR_ICONS").apply {
            putExtra("item_id", "display:keep_screen_on")
            setPackage(context.packageName)
        })
    }

    private fun toggleScreenOrientation(context: Context) {
        val resolver = context.contentResolver
        try {
            val currentAccel = try {
                Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION)
            } catch (e: Exception) { 1 }

            val currentUserRot = try {
                Settings.System.getInt(resolver, Settings.System.USER_ROTATION)
            } catch (e: Exception) { android.view.Surface.ROTATION_0 }

            if (currentAccel == 1) {
                // Auto Rotate -> Portrait
                Settings.System.putInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0)
                Settings.System.putInt(resolver, Settings.System.USER_ROTATION, android.view.Surface.ROTATION_0)
                Toast.makeText(context, "Orientation: Portrait", Toast.LENGTH_SHORT).show()
            } else if (currentUserRot == android.view.Surface.ROTATION_0 || currentUserRot == android.view.Surface.ROTATION_180) {
                // Portrait -> Landscape
                Settings.System.putInt(resolver, Settings.System.USER_ROTATION, android.view.Surface.ROTATION_90)
                Toast.makeText(context, "Orientation: Landscape", Toast.LENGTH_SHORT).show()
            } else {
                // Landscape -> Auto Rotate
                Settings.System.putInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 1)
                Toast.makeText(context, "Orientation: Auto Rotate", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Failed to change orientation", Toast.LENGTH_SHORT).show()
        }

        context.sendBroadcast(Intent("com.example.UPDATE_SIDEBAR_ICONS").apply {
            putExtra("item_id", "display:screen_orientation")
            setPackage(context.packageName)
        })
    }

    private fun toggleTorch(context: Context) {
        try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            if (!torchCallbackRegistered) {
                cameraManager.registerTorchCallback(object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        torchEnabled = enabled
                    }
                }, null)
                torchCallbackRegistered = true
            }
            val cameraId = cameraManager.cameraIdList.firstOrNull() ?: return
            
            val newState = !torchEnabled
            cameraManager.setTorchMode(cameraId, newState)
            torchEnabled = newState
            publishHomeElementState(context, "display:torch_toggle", newState, 0xFFFFC928.toInt())
            publishHomeElementState(context, "quicktile:torch", newState, 0xFFFFC928.toInt())
            context.sendBroadcast(Intent("com.example.UPDATE_SIDEBAR_ICONS").apply {
                putExtra("item_id", "display:torch_toggle")
                setPackage(context.packageName)
            })
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Torch not available", Toast.LENGTH_SHORT).show()
        }
    }

    private fun publishHomeElementState(
        context: Context,
        elementId: String,
        active: Boolean,
        glowColor: Int
    ) {
        try {
            context.contentResolver.call(
                Uri.parse("content://" + context.packageName + ".sidebar.elements"),
                com.example.core.SidebarHomeElementProvider.METHOD_SET_ELEMENT_STATE,
                null,
                Bundle().apply {
                    putString(com.example.core.SidebarHomeElementProvider.KEY_ELEMENT_ID, elementId)
                    putBoolean(com.example.core.SidebarHomeElementProvider.KEY_ACTIVE, active)
                    putInt(com.example.core.SidebarHomeElementProvider.KEY_GLOW_COLOR, glowColor)
                }
            )
        } catch (e: Exception) {
            LogKeeper.writeLog("DisplayHandler", "Unable to publish home icon state for " + elementId + ": " + e.message)
        }
    }

    private fun cycleScreenTimeout(context: Context) {
        val resolver = context.contentResolver
        val timeouts = intArrayOf(15000, 30000, 60000, 120000, 300000, 600000) // 15s, 30s, 1m, 2m, 5m, 10m
        try {
            val current = Settings.System.getInt(resolver, Settings.System.SCREEN_OFF_TIMEOUT)
            var nextIndex = timeouts.indexOfFirst { it > current }
            if (nextIndex == -1) nextIndex = 0
            val nextTimeout = timeouts[nextIndex]
            Settings.System.putInt(resolver, Settings.System.SCREEN_OFF_TIMEOUT, nextTimeout)
            Toast.makeText(context, "Screen timeout: ${nextTimeout / 1000}s", Toast.LENGTH_SHORT).show()
        } catch (e: Settings.SettingNotFoundException) {
            e.printStackTrace()
        }
    }

    private fun toggleOrientationLock(context: Context) {
        toggleScreenOrientation(context)
    }
}
