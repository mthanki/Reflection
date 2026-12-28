package com.reflection.dashcam.engine

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.reflection.dashcam.MainActivity
import com.reflection.dashcam.R
import com.reflection.dashcam.ReflectionApp
import com.reflection.dashcam.data.SessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class DashcamForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wakeLock: PowerManager.WakeLock? = null

    private val app: ReflectionApp
        get() = application as ReflectionApp

    override fun onCreate() {
        super.onCreate()
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Reflection::DashcamWakeLock")
            ?.apply { setReferenceCounted(false) }

        serviceScope.launch {
            app.sessionController.uiState.collectLatest { state ->
                if (state.sessionState == SessionState.RECORDING || state.sessionState == SessionState.ARMING_STOP) {
                    val nm = getSystemService(NotificationManager::class.java)
                    nm?.notify(NOTIFICATION_ID, buildNotification(state.activeCodec, state.activeResolution, state.thermalStatusLabel))
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                startAsForeground()
                wakeLock?.acquire(6 * 60 * 60 * 1000L) // safety cap 6h
                app.sessionController.startRecordingInternal()
            }
            ACTION_SAVE_CLIP -> {
                serviceScope.launch {
                    app.sessionController.saveIncidentClip("Notification save")
                }
            }
            ACTION_STOP -> {
                app.sessionController.stopRecordingInternal()
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun startAsForeground() {
        val hasCamera = ContextCompat.checkSelfPermission(
            this, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        val hasLocation = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val state = app.sessionController.uiState.value
        val notification = buildNotification(state.activeCodec, state.activeResolution, state.thermalStatusLabel)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var fgsType = 0
            if (hasCamera) fgsType = fgsType or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && hasLocation) {
                fgsType = fgsType or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            }
            if (fgsType != 0) {
                startForeground(NOTIFICATION_ID, notification, fgsType)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(codec: String, res: String, thermal: String): Notification {
        val openPi = PendingIntent.getActivity(
            this, 10, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val saveIntent = Intent(this, DashcamForegroundService::class.java).apply { action = ACTION_SAVE_CLIP }
        val savePi = PendingIntent.getService(
            this, 11, saveIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, DashcamForegroundService::class.java).apply { action = ACTION_STOP }
        val stopPi = PendingIntent.getService(
            this, 12, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, ReflectionApp.CHANNEL_RECORDING)
            .setSmallIcon(R.drawable.ic_qs_dashcam)
            .setContentTitle("Recording • $res $codec")
            .setContentText("Temp: $thermal • Tap Save Clip to lock")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPi)
            .addAction(R.drawable.ic_qs_dashcam, "Save Clip", savePi)
            .addAction(R.drawable.ic_qs_dashcam, "Stop", stopPi)
            .build()
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.reflection.dashcam.ACTION_START"
        const val ACTION_STOP = "com.reflection.dashcam.ACTION_STOP"
        const val ACTION_SAVE_CLIP = "com.reflection.dashcam.ACTION_SAVE_CLIP"
        const val NOTIFICATION_ID = 1001
    }
}
