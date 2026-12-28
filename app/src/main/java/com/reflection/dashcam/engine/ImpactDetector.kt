package com.reflection.dashcam.engine

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

class ImpactDetector(
    context: Context,
    private val onImpactDetected: (magnitudeMps2: Float) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val accelSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var threshold: Float = 11.5f
    private var offsetX = 0f
    private var offsetY = 0f
    private var offsetZ = 0f
    private var lastTriggerMs = 0L
    private var isActive = false

    fun configure(thresholdMps2: Float, offX: Float, offY: Float, offZ: Float) {
        threshold = thresholdMps2
        offsetX = offX
        offsetY = offY
        offsetZ = offZ
    }

    fun start() {
        if (isActive || accelSensor == null) return
        sensorManager?.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_GAME)
        isActive = true
    }

    fun stop() {
        if (!isActive) return
        sensorManager?.unregisterListener(this)
        isActive = false
    }

    fun sampleCurrentVector(onSample: (Float, Float, Float) -> Unit) {
        val sensor = accelSensor ?: return
        val oneShot = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                sensorManager?.unregisterListener(this)
                onSample(event.values[0], event.values[1], event.values[2])
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sensorManager?.registerListener(oneShot, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val dx = event.values[0] - offsetX
        val dy = event.values[1] - offsetY
        val dz = event.values[2] - offsetZ
        val mag = sqrt(dx * dx + dy * dy + dz * dz)

        val now = System.currentTimeMillis()
        if (mag >= threshold && now - lastTriggerMs > COOLDOWN_MS) {
            lastTriggerMs = now
            onImpactDetected(mag)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    companion object {
        private const val COOLDOWN_MS = 10_000L
    }
}
