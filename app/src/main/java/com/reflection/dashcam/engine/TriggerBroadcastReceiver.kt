package com.reflection.dashcam.engine

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.reflection.dashcam.ReflectionApp

class TriggerBroadcastReceiver : BroadcastReceiver() {

    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? ReflectionApp ?: return
        val controller = app.sessionController

        when (intent.action) {
            Intent.ACTION_POWER_CONNECTED -> controller.onPowerEvent(connected = true)
            Intent.ACTION_POWER_DISCONNECTED -> controller.onPowerEvent(connected = false)
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                val device = getBtDevice(intent)
                val name = runCatching { device?.name }.getOrNull()
                controller.onBluetoothAclEvent(device?.address, name, connected = true)
            }
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                val device = getBtDevice(intent)
                val name = runCatching { device?.name }.getOrNull()
                controller.onBluetoothAclEvent(device?.address, name, connected = false)
            }
            Intent.ACTION_BOOT_COMPLETED -> {
                controller.refreshChargingState()
            }
        }
    }

    private fun getBtDevice(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }
}
