package com.reflection.dashcam.data

import android.content.Context
import android.os.Environment
import java.io.File

enum class QualityPreset(
    val displayName: String,
    val description: String,
    val width: Int,
    val height: Int,
    val bitrateMbps: Float,
    val approxGbPerHour: Float
) {
    ECO(
        displayName = "Eco / Hot Climate",
        description = "720p HEVC ~2.5 Mbps — lower heat & longest loop",
        width = 1280,
        height = 720,
        bitrateMbps = 2.5f,
        approxGbPerHour = 1.1f
    ),
    BALANCED(
        displayName = "Balanced (Default)",
        description = "1080p HEVC ~4.5 Mbps — crisp plates, low storage",
        width = 1920,
        height = 1080,
        bitrateMbps = 4.5f,
        approxGbPerHour = 2.0f
    ),
    SHARP(
        displayName = "Sharp",
        description = "1080p HEVC ~8 Mbps — best night & city detail",
        width = 1920,
        height = 1080,
        bitrateMbps = 8.0f,
        approxGbPerHour = 3.6f
    )
}

enum class AntiFlickerMode(val displayName: String, val targetFps: Int) {
    AUTO("Auto (Region)", 25),
    HZ_50("50 Hz (25 fps — India/EU)", 25),
    HZ_60("60 Hz (30 fps — US/JP)", 30)
}

enum class VideoCodecChoice(val displayName: String, val mimeType: String) {
    HEVC("H.265 / HEVC (Recommended)", "video/hevc"),
    H264("H.264 / AVC (Fallback)", "video/avc")
}

enum class TriggerMode(val displayName: String, val description: String) {
    CHARGING_AND_BT("Charging + Car Bluetooth", "Recommended — starts when both connect"),
    CHARGING_ONLY("Charging Only", "Starts whenever plugged into power"),
    BT_ONLY("Car Bluetooth Only", "Starts when car BT connects"),
    MANUAL("Manual Only", "No auto-start triggers")
}

enum class RotationMode(val displayName: String) {
    AUTO("Auto (Landscape)"),
    LANDSCAPE_LEFT("Landscape Left"),
    LANDSCAPE_RIGHT("Landscape Right"),
    FLIP_180("Flipped 180°")
}

enum class SpeedUnit(val label: String, val factorFromMps: Float) {
    KMH("km/h", 3.6f),
    MPH("mph", 2.23694f)
}

enum class SidecarFormat(val displayName: String) {
    SRT_AND_JSON("SRT + JSON (Default)"),
    SRT_ONLY("SRT Subtitle Only"),
    JSON_ONLY("JSON Track Only"),
    GPX_AND_SRT("GPX + SRT")
}

enum class ImpactSensitivity(val displayName: String, val thresholdMps2: Float) {
    LOW("Low (Hard Impact)", 16.0f),
    MEDIUM("Medium (Hard Brake/Bump)", 11.5f),
    HIGH("High (Sensitive)", 8.0f)
}

enum class ThermalPolicy(val displayName: String, val description: String) {
    NOTIFY_STEP_PAUSE("Notify → Step Down → Pause", "Recommended thermal safeguard"),
    NOTIFY_ONLY("Notify Only", "Warn on high temp without stopping"),
    AGGRESSIVE_PAUSE("Pause on Severe", "Stop immediately at severe heat")
}

enum class SessionState {
    IDLE,
    ARMING_START,
    RECORDING,
    ARMING_STOP,
    THERMAL_PAUSED
}

data class AppSettings(
    val onboardingCompleted: Boolean = false,
    // Camera & Video
    val selectedCameraId: String = "",
    val qualityPreset: QualityPreset = QualityPreset.BALANCED,
    val antiFlickerMode: AntiFlickerMode = AntiFlickerMode.HZ_50,
    val codecChoice: VideoCodecChoice = VideoCodecChoice.HEVC,
    val customBitrateMbps: Float = 4.5f,
    val rotationMode: RotationMode = RotationMode.AUTO,
    val flip180: Boolean = false,
    val exposureBiasSteps: Int = 0,
    val eisEnabled: Boolean = false,
    val fullSensor43: Boolean = true,
    // Triggers & Automation
    val autoStartEnabled: Boolean = true,
    val triggerMode: TriggerMode = TriggerMode.CHARGING_AND_BT,
    val carBluetoothAddresses: Set<String> = emptySet(),
    val anyBluetoothAudioFallback: Boolean = false,
    val startDelaySeconds: Int = 5,
    val stopDelaySeconds: Int = 5,
    val oledBlackoutTimeoutSec: Int = 30,
    val keepScreenMinimalHud: Boolean = true,
    // Storage & Loop
    val loopQuotaGb: Int = 8,
    val lockedQuotaGb: Int = 2,
    val safetyReserveGb: Int = 4,
    val segmentDurationMinutes: Int = 2,
    val maxRetentionDays: Int = 0, // 0 = unlimited (quota driven)
    // GPS & Telemetry
    val gpsTaggingEnabled: Boolean = true,
    val speedUnit: SpeedUnit = SpeedUnit.KMH,
    val sidecarFormat: SidecarFormat = SidecarFormat.SRT_AND_JSON,
    val burnInOverlayOnExport: Boolean = true,
    val omitCoordsOnShare: Boolean = false,
    // Incident Detection
    val gSensorAutoLockEnabled: Boolean = false,
    val impactSensitivity: ImpactSensitivity = ImpactSensitivity.MEDIUM,
    val calibrationOffsetX: Float = 0f,
    val calibrationOffsetY: Float = 0f,
    val calibrationOffsetZ: Float = 0f,
    val lockNextSegmentOnIncident: Boolean = true,
    // Audio & Safety
    val audioRecordingEnabled: Boolean = false,
    val thermalPolicy: ThermalPolicy = ThermalPolicy.NOTIFY_STEP_PAUSE
) {
    val effectiveBitrateMbps: Float
        get() = customBitrateMbps.coerceIn(1.0f, 16.0f)

    val effectiveGbPerHour: Float
        get() = (effectiveBitrateMbps * 3600f) / 8000f

    val estimatedLoopHours: Float
        get() = if (effectiveGbPerHour > 0f) loopQuotaGb / effectiveGbPerHour else 0f

    val effectiveWidth: Int
        get() = if (fullSensor43) {
            if (qualityPreset == QualityPreset.ECO) 960 else 1440
        } else {
            qualityPreset.width
        }

    val effectiveHeight: Int
        get() = if (fullSensor43) {
            if (qualityPreset == QualityPreset.ECO) 720 else 1080
        } else {
            qualityPreset.height
        }

    val effectiveFps: Int
        get() = when (qualityPreset) {
            QualityPreset.SHARP -> 30
            else -> antiFlickerMode.targetFps
        }
}

data class CameraLensInfo(
    val cameraId: String,
    val label: String,
    val subtitle: String,
    val focalLengthMm: Float?,
    val maxWidth: Int,
    val maxHeight: Int,
    val isUltraWide: Boolean = false,
    val isTelephoto: Boolean = false
)

data class TelemetryPoint(
    val timestampMs: Long,
    val latitude: Double,
    val longitude: Double,
    val speedMps: Float,
    val bearingDeg: Float,
    val accuracyM: Float
)

data class DashcamClip(
    val file: File,
    val isLocked: Boolean,
    val timestampMs: Long,
    val sizeBytes: Long,
    val durationMs: Long,
    val srtFile: File? = null,
    val jsonFile: File? = null,
    val gpxFile: File? = null
) {
    val name: String get() = file.name
    val sizeMb: Float get() = sizeBytes / (1024f * 1024f)
}

data class StorageStats(
    val loopUsedBytes: Long,
    val lockedUsedBytes: Long,
    val freeSpaceBytes: Long,
    val totalSpaceBytes: Long,
    val loopClipCount: Int,
    val lockedClipCount: Int
) {
    val loopUsedGb: Float get() = loopUsedBytes / (1024f * 1024f * 1024f)
    val lockedUsedGb: Float get() = lockedUsedBytes / (1024f * 1024f * 1024f)
    val freeSpaceGb: Float get() = freeSpaceBytes / (1024f * 1024f * 1024f)
}

data class SessionUiState(
    val sessionState: SessionState = SessionState.IDLE,
    val countdownSeconds: Int = 0,
    val isCharging: Boolean = false,
    val isCarBtConnected: Boolean = false,
    val connectedBtName: String? = null,
    val currentSpeedMps: Float = 0f,
    val hasGpsFix: Boolean = false,
    val currentLatitude: Double? = null,
    val currentLongitude: Double? = null,
    val activeCodec: String = "HEVC",
    val activeResolution: String = "1920×1080",
    val currentSegmentElapsedSec: Int = 0,
    val segmentsRecordedThisSession: Int = 0,
    val thermalStatusLabel: String = "Normal",
    val isThermalSteppedDown: Boolean = false,
    val lastIncidentMessage: String? = null,
    val lastErrorMessage: String? = null
)

fun getRecordingsBaseDir(context: Context): File {
    val base = context.getExternalFilesDir("recordings")
        ?: File(context.filesDir, "recordings")
    if (!base.exists()) base.mkdirs()
    return base
}
