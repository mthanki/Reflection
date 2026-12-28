package com.reflection.dashcam.engine

import android.content.Context
import android.os.Build
import android.os.PowerManager

class ThermalMonitor(
    context: Context,
    private val onStatusChanged: (statusCode: Int, label: String) -> Unit
) {
    private val powerManager = context.getSystemService(PowerManager::class.java)
    private var isRegistered = false

    private val listener = PowerManager.OnThermalStatusChangedListener { status ->
        onStatusChanged(status, statusToLabel(status))
    }

    fun start() {
        if (isRegistered || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        runCatching {
            powerManager?.addThermalStatusListener(listener)
            isRegistered = true
            val current = powerManager?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
            onStatusChanged(current, statusToLabel(current))
        }
    }

    fun stop() {
        if (!isRegistered || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        runCatching {
            powerManager?.removeThermalStatusListener(listener)
        }
        isRegistered = false
    }

    companion object {
        fun statusToLabel(status: Int): String = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> "Normal"
            status == PowerManager.THERMAL_STATUS_NONE -> "Normal"
            status == PowerManager.THERMAL_STATUS_LIGHT -> "Warm"
            status == PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
            status == PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
            status == PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
            status == PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
            status == PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
            else -> "Normal"
        }
    }
}
