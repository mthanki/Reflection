package com.reflection.dashcam.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dashcamDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "reflection_dashcam_prefs"
)

class DashcamSettingsRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val SELECTED_CAMERA_ID = stringPreferencesKey("selected_camera_id")
        val QUALITY_PRESET = stringPreferencesKey("quality_preset")
        val ANTI_FLICKER = stringPreferencesKey("anti_flicker")
        val CODEC = stringPreferencesKey("codec")
        val CUSTOM_BITRATE = floatPreferencesKey("custom_bitrate")
        val ROTATION_MODE = stringPreferencesKey("rotation_mode")
        val FLIP_180 = booleanPreferencesKey("flip_180")
        val EXPOSURE_BIAS = intPreferencesKey("exposure_bias")
        val EIS_ENABLED = booleanPreferencesKey("eis_enabled")
        val FULL_SENSOR_43 = booleanPreferencesKey("full_sensor_43")

        val AUTO_START_ENABLED = booleanPreferencesKey("auto_start_enabled")
        val TRIGGER_MODE = stringPreferencesKey("trigger_mode")
        val CAR_BT_ADDRESSES = stringSetPreferencesKey("car_bt_addresses")
        val ANY_BT_FALLBACK = booleanPreferencesKey("any_bt_fallback")
        val START_DELAY_SEC = intPreferencesKey("start_delay_sec")
        val STOP_DELAY_SEC = intPreferencesKey("stop_delay_sec")
        val OLED_TIMEOUT_SEC = intPreferencesKey("oled_timeout_sec")
        val MINIMAL_HUD = booleanPreferencesKey("minimal_hud")

        val LOOP_QUOTA_GB = intPreferencesKey("loop_quota_gb")
        val LOCKED_QUOTA_GB = intPreferencesKey("locked_quota_gb")
        val SAFETY_RESERVE_GB = intPreferencesKey("safety_reserve_gb")
        val SEGMENT_MINUTES = intPreferencesKey("segment_minutes")
        val MAX_RETENTION_DAYS = intPreferencesKey("max_retention_days")

        val GPS_TAGGING = booleanPreferencesKey("gps_tagging")
        val SPEED_UNIT = stringPreferencesKey("speed_unit")
        val SIDECAR_FORMAT = stringPreferencesKey("sidecar_format")
        val BURN_IN_EXPORT = booleanPreferencesKey("burn_in_export")
        val OMIT_COORDS_SHARE = booleanPreferencesKey("omit_coords_share")

        val GSENSOR_ENABLED = booleanPreferencesKey("gsensor_enabled")
        val IMPACT_SENSITIVITY = stringPreferencesKey("impact_sensitivity")
        val CAL_X = floatPreferencesKey("cal_x")
        val CAL_Y = floatPreferencesKey("cal_y")
        val CAL_Z = floatPreferencesKey("cal_z")
        val LOCK_NEXT_SEGMENT = booleanPreferencesKey("lock_next_segment")

        val AUDIO_RECORDING = booleanPreferencesKey("audio_recording")
        val THERMAL_POLICY = stringPreferencesKey("thermal_policy")
    }

    val settingsFlow: Flow<AppSettings> = context.dashcamDataStore.data.map { prefs ->
        AppSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            selectedCameraId = prefs[Keys.SELECTED_CAMERA_ID] ?: "",
            qualityPreset = prefs[Keys.QUALITY_PRESET]?.let {
                runCatching { QualityPreset.valueOf(it) }.getOrNull()
            } ?: QualityPreset.BALANCED,
            antiFlickerMode = prefs[Keys.ANTI_FLICKER]?.let {
                runCatching { AntiFlickerMode.valueOf(it) }.getOrNull()
            } ?: AntiFlickerMode.HZ_50,
            codecChoice = prefs[Keys.CODEC]?.let {
                runCatching { VideoCodecChoice.valueOf(it) }.getOrNull()
            } ?: VideoCodecChoice.HEVC,
            customBitrateMbps = prefs[Keys.CUSTOM_BITRATE] ?: QualityPreset.BALANCED.bitrateMbps,
            rotationMode = prefs[Keys.ROTATION_MODE]?.let {
                runCatching { RotationMode.valueOf(it) }.getOrNull()
            } ?: RotationMode.AUTO,
            flip180 = prefs[Keys.FLIP_180] ?: false,
            exposureBiasSteps = prefs[Keys.EXPOSURE_BIAS] ?: 0,
            eisEnabled = prefs[Keys.EIS_ENABLED] ?: false,
            fullSensor43 = prefs[Keys.FULL_SENSOR_43] ?: true,

            autoStartEnabled = prefs[Keys.AUTO_START_ENABLED] ?: true,
            triggerMode = prefs[Keys.TRIGGER_MODE]?.let {
                runCatching { TriggerMode.valueOf(it) }.getOrNull()
            } ?: TriggerMode.CHARGING_AND_BT,
            carBluetoothAddresses = prefs[Keys.CAR_BT_ADDRESSES] ?: emptySet(),
            anyBluetoothAudioFallback = prefs[Keys.ANY_BT_FALLBACK] ?: false,
            startDelaySeconds = prefs[Keys.START_DELAY_SEC] ?: 5,
            stopDelaySeconds = prefs[Keys.STOP_DELAY_SEC] ?: 5,
            oledBlackoutTimeoutSec = prefs[Keys.OLED_TIMEOUT_SEC] ?: 30,
            keepScreenMinimalHud = prefs[Keys.MINIMAL_HUD] ?: true,

            loopQuotaGb = prefs[Keys.LOOP_QUOTA_GB] ?: 8,
            lockedQuotaGb = prefs[Keys.LOCKED_QUOTA_GB] ?: 2,
            safetyReserveGb = prefs[Keys.SAFETY_RESERVE_GB] ?: 4,
            segmentDurationMinutes = prefs[Keys.SEGMENT_MINUTES] ?: 2,
            maxRetentionDays = prefs[Keys.MAX_RETENTION_DAYS] ?: 0,

            gpsTaggingEnabled = prefs[Keys.GPS_TAGGING] ?: true,
            speedUnit = prefs[Keys.SPEED_UNIT]?.let {
                runCatching { SpeedUnit.valueOf(it) }.getOrNull()
            } ?: SpeedUnit.KMH,
            sidecarFormat = prefs[Keys.SIDECAR_FORMAT]?.let {
                runCatching { SidecarFormat.valueOf(it) }.getOrNull()
            } ?: SidecarFormat.SRT_AND_JSON,
            burnInOverlayOnExport = prefs[Keys.BURN_IN_EXPORT] ?: true,
            omitCoordsOnShare = prefs[Keys.OMIT_COORDS_SHARE] ?: false,

            gSensorAutoLockEnabled = prefs[Keys.GSENSOR_ENABLED] ?: false,
            impactSensitivity = prefs[Keys.IMPACT_SENSITIVITY]?.let {
                runCatching { ImpactSensitivity.valueOf(it) }.getOrNull()
            } ?: ImpactSensitivity.MEDIUM,
            calibrationOffsetX = prefs[Keys.CAL_X] ?: 0f,
            calibrationOffsetY = prefs[Keys.CAL_Y] ?: 0f,
            calibrationOffsetZ = prefs[Keys.CAL_Z] ?: 0f,
            lockNextSegmentOnIncident = prefs[Keys.LOCK_NEXT_SEGMENT] ?: true,

            audioRecordingEnabled = prefs[Keys.AUDIO_RECORDING] ?: false,
            thermalPolicy = prefs[Keys.THERMAL_POLICY]?.let {
                runCatching { ThermalPolicy.valueOf(it) }.getOrNull()
            } ?: ThermalPolicy.NOTIFY_STEP_PAUSE
        )
    }

    suspend fun getCurrentSettings(): AppSettings = settingsFlow.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        val current = getCurrentSettings()
        val updated = transform(current)
        context.dashcamDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = updated.onboardingCompleted
            prefs[Keys.SELECTED_CAMERA_ID] = updated.selectedCameraId
            prefs[Keys.QUALITY_PRESET] = updated.qualityPreset.name
            prefs[Keys.ANTI_FLICKER] = updated.antiFlickerMode.name
            prefs[Keys.CODEC] = updated.codecChoice.name
            prefs[Keys.CUSTOM_BITRATE] = updated.customBitrateMbps
            prefs[Keys.ROTATION_MODE] = updated.rotationMode.name
            prefs[Keys.FLIP_180] = updated.flip180
            prefs[Keys.EXPOSURE_BIAS] = updated.exposureBiasSteps
            prefs[Keys.EIS_ENABLED] = updated.eisEnabled
            prefs[Keys.FULL_SENSOR_43] = updated.fullSensor43

            prefs[Keys.AUTO_START_ENABLED] = updated.autoStartEnabled
            prefs[Keys.TRIGGER_MODE] = updated.triggerMode.name
            prefs[Keys.CAR_BT_ADDRESSES] = updated.carBluetoothAddresses
            prefs[Keys.ANY_BT_FALLBACK] = updated.anyBluetoothAudioFallback
            prefs[Keys.START_DELAY_SEC] = updated.startDelaySeconds
            prefs[Keys.STOP_DELAY_SEC] = updated.stopDelaySeconds
            prefs[Keys.OLED_TIMEOUT_SEC] = updated.oledBlackoutTimeoutSec
            prefs[Keys.MINIMAL_HUD] = updated.keepScreenMinimalHud

            prefs[Keys.LOOP_QUOTA_GB] = updated.loopQuotaGb
            prefs[Keys.LOCKED_QUOTA_GB] = updated.lockedQuotaGb
            prefs[Keys.SAFETY_RESERVE_GB] = updated.safetyReserveGb
            prefs[Keys.SEGMENT_MINUTES] = updated.segmentDurationMinutes
            prefs[Keys.MAX_RETENTION_DAYS] = updated.maxRetentionDays

            prefs[Keys.GPS_TAGGING] = updated.gpsTaggingEnabled
            prefs[Keys.SPEED_UNIT] = updated.speedUnit.name
            prefs[Keys.SIDECAR_FORMAT] = updated.sidecarFormat.name
            prefs[Keys.BURN_IN_EXPORT] = updated.burnInOverlayOnExport
            prefs[Keys.OMIT_COORDS_SHARE] = updated.omitCoordsOnShare

            prefs[Keys.GSENSOR_ENABLED] = updated.gSensorAutoLockEnabled
            prefs[Keys.IMPACT_SENSITIVITY] = updated.impactSensitivity.name
            prefs[Keys.CAL_X] = updated.calibrationOffsetX
            prefs[Keys.CAL_Y] = updated.calibrationOffsetY
            prefs[Keys.CAL_Z] = updated.calibrationOffsetZ
            prefs[Keys.LOCK_NEXT_SEGMENT] = updated.lockNextSegmentOnIncident

            prefs[Keys.AUDIO_RECORDING] = updated.audioRecordingEnabled
            prefs[Keys.THERMAL_POLICY] = updated.thermalPolicy.name
        }
    }
}
