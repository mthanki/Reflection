package com.reflection.dashcam.engine

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.view.Surface
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.reflection.dashcam.MainActivity
import com.reflection.dashcam.R
import com.reflection.dashcam.ReflectionApp
import com.reflection.dashcam.data.AppSettings
import com.reflection.dashcam.data.ClipRepository
import com.reflection.dashcam.data.DashcamSettingsRepository
import com.reflection.dashcam.data.SessionState
import com.reflection.dashcam.data.SessionUiState
import com.reflection.dashcam.data.ThermalPolicy
import com.reflection.dashcam.data.TriggerMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class DashcamSessionController(
    private val context: Context,
    private val settingsRepository: DashcamSettingsRepository,
    private val clipRepository: ClipRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(SessionUiState())
    val uiState: StateFlow<SessionUiState> = _uiState.asStateFlow()

    private var countdownJob: Job? = null
    private var elapsedJob: Job? = null
    private var previousCompletedFile: File? = null
    private var currentActiveSettings: AppSettings = AppSettings()

    private val gpsLogger = GpsTelemetryLogger(context) { loc ->
        _uiState.update {
            it.copy(
                currentSpeedMps = if (loc.hasSpeed()) loc.speed else 0f,
                hasGpsFix = true,
                currentLatitude = loc.latitude,
                currentLongitude = loc.longitude
            )
        }
    }

    private val impactDetector = ImpactDetector(context) { magnitude ->
        if (_uiState.value.sessionState == SessionState.RECORDING) {
            scope.launch {
                saveIncidentClip(reason = "Impact (${"%.1f".format(magnitude)} m/s²)")
            }
        }
    }

    private val thermalMonitor = ThermalMonitor(context) { code, label ->
        _uiState.update { it.copy(thermalStatusLabel = label) }
        handleThermalChange(code, label)
    }

    private val recorderEngine = VideoRecorderEngine(
        context = context,
        createOutputFile = { isLocked -> clipRepository.createNewSegmentFile(locked = isLocked) },
        onSegmentRotated = { completed, startMs, _ ->
            handleSegmentRotated(completed, startMs)
        },
        onError = { msg ->
            _uiState.update { it.copy(lastErrorMessage = msg) }
        }
    )

    init {
        scope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                currentActiveSettings = settings
                impactDetector.configure(
                    thresholdMps2 = settings.impactSensitivity.thresholdMps2,
                    offX = settings.calibrationOffsetX,
                    offY = settings.calibrationOffsetY,
                    offZ = settings.calibrationOffsetZ
                )
            }
        }
        refreshChargingState()
    }

    fun refreshChargingState(): Boolean {
        val statusIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val plugged = statusIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) ?: -1
        val charging = plugged == BatteryManager.BATTERY_PLUGGED_AC ||
            plugged == BatteryManager.BATTERY_PLUGGED_USB ||
            plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS
        _uiState.update { it.copy(isCharging = charging) }
        return charging
    }

    fun onPowerEvent(connected: Boolean) {
        _uiState.update { it.copy(isCharging = connected) }
        evaluateAutoTrigger()
    }

    @SuppressLint("MissingPermission")
    fun onBluetoothAclEvent(deviceAddress: String?, deviceName: String?, connected: Boolean) {
        val settings = currentActiveSettings
        val matchesConfigured = settings.carBluetoothAddresses.isEmpty() && settings.anyBluetoothAudioFallback ||
            (deviceAddress != null && settings.carBluetoothAddresses.contains(deviceAddress))

        if (matchesConfigured || (settings.anyBluetoothAudioFallback && !connected)) {
            _uiState.update {
                it.copy(
                    isCarBtConnected = connected,
                    connectedBtName = if (connected) (deviceName ?: "Car Bluetooth") else null
                )
            }
            evaluateAutoTrigger()
        }
    }

    @SuppressLint("MissingPermission")
    fun getBondedBluetoothDevices(): List<Pair<String, String>> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        val bm = context.getSystemService(BluetoothManager::class.java) ?: return emptyList()
        return runCatching {
            bm.adapter?.bondedDevices
                ?.map { (it.name ?: "Unnamed Device") to it.address }
                ?.sortedBy { it.first.lowercase() }
                ?: emptyList()
        }.getOrDefault(emptyList())
    }

    private fun conditionsMetForStart(settings: AppSettings): Boolean {
        if (!settings.autoStartEnabled) return false
        val state = _uiState.value
        return when (settings.triggerMode) {
            TriggerMode.CHARGING_AND_BT -> state.isCharging && state.isCarBtConnected
            TriggerMode.CHARGING_ONLY -> state.isCharging
            TriggerMode.BT_ONLY -> state.isCarBtConnected
            TriggerMode.MANUAL -> false
        }
    }

    private fun evaluateAutoTrigger() {
        val settings = currentActiveSettings
        if (!settings.autoStartEnabled || settings.triggerMode == TriggerMode.MANUAL) return

        val met = conditionsMetForStart(settings)
        when (_uiState.value.sessionState) {
            SessionState.IDLE -> {
                if (met) startArmingStart(settings.startDelaySeconds)
            }
            SessionState.ARMING_START -> {
                if (!met) cancelArmingToIdle()
            }
            SessionState.RECORDING -> {
                if (!met) startArmingStop(settings.stopDelaySeconds)
            }
            SessionState.ARMING_STOP -> {
                if (met) cancelArmingToRecording()
            }
            SessionState.THERMAL_PAUSED -> Unit
        }
    }

    private fun startArmingStart(delaySeconds: Int) {
        countdownJob?.cancel()
        countdownJob = scope.launch {
            if (delaySeconds <= 0) {
                triggerAutoStartOrNotify()
                return@launch
            }
            for (sec in delaySeconds downTo 1) {
                _uiState.update { it.copy(sessionState = SessionState.ARMING_START, countdownSeconds = sec) }
                delay(1000L)
            }
            triggerAutoStartOrNotify()
        }
    }

    private fun startArmingStop(delaySeconds: Int) {
        countdownJob?.cancel()
        countdownJob = scope.launch {
            if (delaySeconds <= 0) {
                requestStopSession()
                return@launch
            }
            for (sec in delaySeconds downTo 1) {
                _uiState.update { it.copy(sessionState = SessionState.ARMING_STOP, countdownSeconds = sec) }
                delay(1000L)
            }
            requestStopSession()
        }
    }

    private fun cancelArmingToIdle() {
        countdownJob?.cancel()
        _uiState.update { it.copy(sessionState = SessionState.IDLE, countdownSeconds = 0) }
    }

    private fun cancelArmingToRecording() {
        countdownJob?.cancel()
        _uiState.update { it.copy(sessionState = SessionState.RECORDING, countdownSeconds = 0) }
    }

    /**
     * Always posts a reliable high-priority 1-tap notification when the car trigger
     * holds past the start delay. Tapping anywhere on the notification (or its action
     * button) immediately starts the dashcam foreground service.
     *
     * Note: StarterActivity remains exported for optional zero-tap launch via
     * Samsung Modes & Routines / Tasker / MacroDroid.
     */
    private fun triggerAutoStartOrNotify() {
        _uiState.update { it.copy(sessionState = SessionState.IDLE, countdownSeconds = 0) }
        postStartTriggerNotification()
    }

    fun requestStartSession() {
        val intent = Intent(context, DashcamForegroundService::class.java).apply {
            action = DashcamForegroundService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun requestStopSession() {
        countdownJob?.cancel()
        val intent = Intent(context, DashcamForegroundService::class.java).apply {
            action = DashcamForegroundService.ACTION_STOP
        }
        context.startService(intent)
    }

    fun startRecordingInternal(previewSurface: Surface? = null) {
        if (_uiState.value.sessionState == SessionState.RECORDING) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.cancel(NOTIF_TRIGGER_ID)
        val settings = currentActiveSettings
        previousCompletedFile = null

        _uiState.update {
            it.copy(
                sessionState = SessionState.RECORDING,
                countdownSeconds = 0,
                currentSegmentElapsedSec = 0,
                segmentsRecordedThisSession = 0,
                isThermalSteppedDown = false,
                lastErrorMessage = null
            )
        }

        thermalMonitor.start()
        if (settings.gpsTaggingEnabled) gpsLogger.start()
        if (settings.gSensorAutoLockEnabled) impactDetector.start()

        recorderEngine.startRecording(
            settings = settings,
            initialPreviewSurface = previewSurface
        )
        _uiState.update {
            it.copy(
                activeCodec = recorderEngine.activeCodecLabel,
                activeResolution = recorderEngine.activeResolutionLabel
            )
        }

        elapsedJob?.cancel()
        elapsedJob = scope.launch {
            while (_uiState.value.sessionState == SessionState.RECORDING ||
                _uiState.value.sessionState == SessionState.ARMING_STOP
            ) {
                delay(1000L)
                _uiState.update { it.copy(currentSegmentElapsedSec = it.currentSegmentElapsedSec + 1) }
            }
        }
    }

    fun stopRecordingInternal(nextState: SessionState = SessionState.IDLE) {
        elapsedJob?.cancel()
        countdownJob?.cancel()
        recorderEngine.stopRecording()
        gpsLogger.stop()
        impactDetector.stop()
        thermalMonitor.stop()
        _uiState.update {
            it.copy(
                sessionState = nextState,
                countdownSeconds = 0,
                currentSegmentElapsedSec = 0
            )
        }
    }

    fun attachPreviewSurface(surface: Surface?) {
        recorderEngine.setPreviewSurface(surface)
    }

    fun calibrateMount(onDone: (Float, Float, Float) -> Unit) {
        impactDetector.sampleCurrentVector { x, y, z ->
            scope.launch {
                settingsRepository.update {
                    it.copy(
                        calibrationOffsetX = x,
                        calibrationOffsetY = y,
                        calibrationOffsetZ = z
                    )
                }
                onDone(x, y, z)
            }
        }
    }

    suspend fun saveIncidentClip(reason: String = "Manual save") {
        val current = recorderEngine.getCurrentSegmentFile()
        val prev = previousCompletedFile
        val lockedNames = mutableListOf<String>()

        if (prev != null && prev.exists()) {
            clipRepository.lockClip(prev)?.let { lockedNames.add(it.name) }
        }
        if (currentActiveSettings.lockNextSegmentOnIncident) {
            recorderEngine.markNextSegmentLocked(true)
        }
        recorderEngine.forceRotateSegmentNow()

        _uiState.update {
            it.copy(lastIncidentMessage = "Saved clip ($reason) — ${lockedNames.size + 1} segment(s) protected")
        }
    }

    private fun handleSegmentRotated(completedFile: File, startMs: Long) {
        val settings = currentActiveSettings
        val points = gpsLogger.resetSegment()
        scope.launch(Dispatchers.IO) {
            if (settings.gpsTaggingEnabled && points.isNotEmpty()) {
                gpsLogger.flushSidecars(
                    videoFile = completedFile,
                    pointsSnapshot = points,
                    startMs = startMs,
                    format = settings.sidecarFormat,
                    speedUnit = settings.speedUnit
                )
            }
            clipRepository.enforceLoopQuota(settings, recorderEngine.getCurrentSegmentFile())
        }
        previousCompletedFile = completedFile
        _uiState.update {
            it.copy(
                currentSegmentElapsedSec = 0,
                segmentsRecordedThisSession = it.segmentsRecordedThisSession + 1
            )
        }
    }

    private fun handleThermalChange(statusCode: Int, label: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        if (_uiState.value.sessionState != SessionState.RECORDING) return
        val policy = currentActiveSettings.thermalPolicy

        when {
            statusCode >= PowerManager.THERMAL_STATUS_CRITICAL &&
                policy != ThermalPolicy.NOTIFY_ONLY -> {
                postAlertNotification("Thermal Critical ($label)", "Recording paused safely to protect your phone.")
                stopRecordingInternal(nextState = SessionState.THERMAL_PAUSED)
            }
            statusCode >= PowerManager.THERMAL_STATUS_SEVERE &&
                policy == ThermalPolicy.AGGRESSIVE_PAUSE -> {
                postAlertNotification("Thermal Severe ($label)", "Recording paused per your thermal policy.")
                stopRecordingInternal(nextState = SessionState.THERMAL_PAUSED)
            }
            statusCode >= PowerManager.THERMAL_STATUS_MODERATE &&
                policy == ThermalPolicy.NOTIFY_STEP_PAUSE &&
                !_uiState.value.isThermalSteppedDown -> {
                _uiState.update { it.copy(isThermalSteppedDown = true) }
                postAlertNotification("Phone Getting Warm ($label)", "Consider enabling OLED Blackout mode.")
            }
        }
    }

    private fun postStartTriggerNotification() {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val startIntent = Intent(context, DashcamForegroundService::class.java).apply {
            action = DashcamForegroundService.ACTION_START
        }
        val startPi = PendingIntent.getForegroundService(
            context, 1001, startIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, ReflectionApp.CHANNEL_TRIGGERS)
            .setSmallIcon(R.drawable.ic_qs_dashcam)
            .setColor(0xFF0EA5E9.toInt())
            .setContentTitle("Ready to record")
            .setContentText("Tap this notification to start dashcam immediately.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(startPi)
            .addAction(R.drawable.ic_qs_dashcam, "Start Recording", startPi)
            .build()
        nm.notify(NOTIF_TRIGGER_ID, notification)
    }

    private fun postAlertNotification(title: String, body: String) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val notification = NotificationCompat.Builder(context, ReflectionApp.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_qs_dashcam)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIF_ALERT_ID, notification)
    }

    companion object {
        const val NOTIF_TRIGGER_ID = 2001
        const val NOTIF_ALERT_ID = 2002
    }
}
