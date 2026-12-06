package com.example.feature.system_hub

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

internal class KnittingCameraSensorTracker(
    context: Context,
    private val onMotion: (Float, Boolean) -> Unit,
    private val onLevel: (String) -> Unit
) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gyroSensor = manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val linearAccelerationSensor = manager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val gravitySensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val accelerometerSensor = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var estimatedGravity = floatArrayOf(0f, 0f, 0f)
    private var hasEstimatedGravity = false

    fun start() {
        if (gyroSensor != null) {
            manager.registerListener(this, gyroSensor, SensorManager.SENSOR_DELAY_GAME)
        } else {
            linearAccelerationSensor?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        }
        gravitySensor?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        if (gravitySensor == null || (gyroSensor == null && linearAccelerationSensor == null)) {
            accelerometerSensor?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        }
        if (gyroSensor == null && linearAccelerationSensor == null && accelerometerSensor == null) {
            onMotion(Float.MAX_VALUE, false)
        }
        if (gravitySensor == null && accelerometerSensor == null) {
            onLevel("Level estimate unavailable")
        }
    }

    fun stop() {
        manager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        when (event.sensor.type) {
            Sensor.TYPE_GYROSCOPE -> {
                val magnitude = sqrt(
                    event.values[0] * event.values[0] +
                        event.values[1] * event.values[1] +
                        event.values[2] * event.values[2]
                )
                onMotion(magnitude, magnitude < 0.12f)
            }
            Sensor.TYPE_LINEAR_ACCELERATION -> {
                val magnitude = sqrt(
                    event.values[0] * event.values[0] +
                        event.values[1] * event.values[1] +
                        event.values[2] * event.values[2]
                )
                onMotion(magnitude, magnitude < 0.65f)
            }
            Sensor.TYPE_GRAVITY -> updateLevel(event.values[0], event.values[1], event.values[2])
            Sensor.TYPE_ACCELEROMETER -> {
                if (!hasEstimatedGravity) {
                    estimatedGravity = event.values.clone()
                    hasEstimatedGravity = true
                } else {
                    val alpha = 0.82f
                    for (i in 0..2) {
                        estimatedGravity[i] = alpha * estimatedGravity[i] + (1f - alpha) * event.values[i]
                    }
                    if (gyroSensor == null && linearAccelerationSensor == null) {
                        val lx = event.values[0] - estimatedGravity[0]
                        val ly = event.values[1] - estimatedGravity[1]
                        val lz = event.values[2] - estimatedGravity[2]
                        val magnitude = sqrt(lx * lx + ly * ly + lz * lz)
                        onMotion(magnitude, magnitude < 0.65f)
                    }
                }
                if (gravitySensor == null && hasEstimatedGravity) {
                    updateLevel(estimatedGravity[0], estimatedGravity[1], estimatedGravity[2])
                }
            }
        }
    }

    private fun updateLevel(x: Float, y: Float, z: Float) {
        val pitch = Math.toDegrees(atan2(y.toDouble(), sqrt((x * x + z * z).toDouble())))
        val roll = Math.toDegrees(atan2(-x.toDouble(), z.toDouble()))
        val status = if (abs(pitch) < 3.0 && abs(roll) < 3.0) {
            "Level within about 3°"
        } else {
            String.format(Locale.US, "Tilt %.0f° / %.0f°", pitch, roll)
        }
        onLevel(status)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
