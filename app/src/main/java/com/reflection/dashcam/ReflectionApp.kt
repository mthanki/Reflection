package com.reflection.dashcam

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.reflection.dashcam.data.ClipRepository
import com.reflection.dashcam.data.DashcamSettingsRepository
import com.reflection.dashcam.engine.DashcamSessionController

class ReflectionApp : Application() {

    lateinit var settingsRepository: DashcamSettingsRepository
        private set

    lateinit var clipRepository: ClipRepository
        private set

    lateinit var sessionController: DashcamSessionController
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = DashcamSettingsRepository(this)
        clipRepository = ClipRepository(this)
        sessionController = DashcamSessionController(this, settingsRepository, clipRepository)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)

            val recordingChannel = NotificationChannel(
                CHANNEL_RECORDING,
                getString(R.string.channel_recording_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.channel_recording_desc)
                setShowBadge(false)
            }

            val triggersChannel = NotificationChannel(
                CHANNEL_TRIGGERS,
                getString(R.string.channel_triggers_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.channel_triggers_desc)
            }

            val alertsChannel = NotificationChannel(
                CHANNEL_ALERTS,
                getString(R.string.channel_alerts_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.channel_alerts_desc)
            }

            nm.createNotificationChannels(listOf(recordingChannel, triggersChannel, alertsChannel))
        }
    }

    companion object {
        const val CHANNEL_RECORDING = "dashcam_recording"
        const val CHANNEL_TRIGGERS = "dashcam_triggers"
        const val CHANNEL_ALERTS = "dashcam_alerts"
    }
}
