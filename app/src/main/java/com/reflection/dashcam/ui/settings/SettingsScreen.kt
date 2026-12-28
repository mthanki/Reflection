package com.reflection.dashcam.ui.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reflection.dashcam.data.AntiFlickerMode
import com.reflection.dashcam.data.AppSettings
import com.reflection.dashcam.data.ClipRepository
import com.reflection.dashcam.data.ImpactSensitivity
import com.reflection.dashcam.data.QualityPreset
import com.reflection.dashcam.data.RotationMode
import com.reflection.dashcam.data.SidecarFormat
import com.reflection.dashcam.data.SpeedUnit
import com.reflection.dashcam.data.ThermalPolicy
import com.reflection.dashcam.data.TriggerMode
import com.reflection.dashcam.data.VideoCodecChoice
import com.reflection.dashcam.engine.CameraEnumerator
import com.reflection.dashcam.ui.theme.AccentCyan
import com.reflection.dashcam.ui.theme.AccentRed
import com.reflection.dashcam.ui.theme.BgObsidian
import com.reflection.dashcam.ui.theme.BorderSubtle
import com.reflection.dashcam.ui.theme.SurfaceCard
import com.reflection.dashcam.ui.theme.TextPrimary
import com.reflection.dashcam.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    settings: AppSettings,
    bondedBtDevices: List<Pair<String, String>>,
    clipRepository: ClipRepository,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onCalibrateMount: () -> Unit,
    onClipsChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lenses = remember { CameraEnumerator.getRearLenses(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Settings", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary)

        // 1. Camera & Video
        SectionCard("Camera & Video") {
            SubLabel("Camera Lens")
            lenses.forEach { lens ->
                RadioRow(
                    title = lens.label,
                    subtitle = lens.subtitle,
                    selected = settings.selectedCameraId == lens.cameraId,
                    onClick = { onUpdateSettings { it.copy(selectedCameraId = lens.cameraId) } }
                )
            }
            Divider()
            SubLabel("Quality Preset")
            QualityPreset.entries.forEach { preset ->
                RadioRow(
                    title = preset.displayName,
                    subtitle = "${preset.width}×${preset.height} • ~${"%.1f".format(preset.approxGbPerHour)} GB/hr",
                    selected = settings.qualityPreset == preset,
                    onClick = {
                        onUpdateSettings {
                            it.copy(qualityPreset = preset, customBitrateMbps = preset.bitrateMbps)
                        }
                    }
                )
            }
            Divider()
            SubLabel("Anti-Flicker / Frame Rate")
            AntiFlickerMode.entries.forEach { mode ->
                RadioRow(
                    title = mode.displayName,
                    selected = settings.antiFlickerMode == mode,
                    onClick = { onUpdateSettings { it.copy(antiFlickerMode = mode) } }
                )
            }
            Divider()
            SubLabel("Codec")
            VideoCodecChoice.entries.forEach { codec ->
                RadioRow(
                    title = codec.displayName,
                    selected = settings.codecChoice == codec,
                    onClick = { onUpdateSettings { it.copy(codecChoice = codec) } }
                )
            }
            Divider()
            SliderRow(
                label = "Bitrate: ${"%.1f".format(settings.customBitrateMbps)} Mbps",
                value = settings.customBitrateMbps,
                range = 1.5f..12f,
                onChange = { v -> onUpdateSettings { it.copy(customBitrateMbps = v) } }
            )
            SliderRow(
                label = "Exposure Bias (AE): ${settings.exposureBiasSteps}",
                value = settings.exposureBiasSteps.toFloat(),
                range = -4f..4f,
                onChange = { v -> onUpdateSettings { it.copy(exposureBiasSteps = v.toInt()) } }
            )
            SwitchRow(
                title = "Full Sensor 4:3 FOV (Max Height)",
                subtitle = "Uses full 4:3 sensor (${settings.effectiveWidth}×${settings.effectiveHeight}) to catch traffic lights & bumper",
                checked = settings.fullSensor43,
                onChange = { c -> onUpdateSettings { it.copy(fullSensor43 = c) } }
            )
            SwitchRow(
                title = "Flip 180° (Cable Exit Side)",
                checked = settings.flip180,
                onChange = { c -> onUpdateSettings { it.copy(flip180 = c) } }
            )
            SwitchRow(
                title = "Electronic Stabilization (EIS)",
                subtitle = "May slightly crop FOV and increase heat",
                checked = settings.eisEnabled,
                onChange = { c -> onUpdateSettings { it.copy(eisEnabled = c) } }
            )
        }

        // 2. Triggers & Automation
        SectionCard("Triggers & Automation") {
            SwitchRow(
                title = "Auto-Start Enabled",
                checked = settings.autoStartEnabled,
                onChange = { c -> onUpdateSettings { it.copy(autoStartEnabled = c) } }
            )
            Divider()
            SubLabel("Trigger Condition")
            TriggerMode.entries.forEach { mode ->
                RadioRow(
                    title = mode.displayName,
                    subtitle = mode.description,
                    selected = settings.triggerMode == mode,
                    onClick = { onUpdateSettings { it.copy(triggerMode = mode) } }
                )
            }
            SliderRow(
                label = "Start Delay: ${settings.startDelaySeconds}s",
                value = settings.startDelaySeconds.toFloat(),
                range = 0f..60f,
                onChange = { v -> onUpdateSettings { it.copy(startDelaySeconds = v.toInt()) } }
            )
            SliderRow(
                label = "Stop Delay: ${settings.stopDelaySeconds}s",
                value = settings.stopDelaySeconds.toFloat(),
                range = 0f..60f,
                onChange = { v -> onUpdateSettings { it.copy(stopDelaySeconds = v.toInt()) } }
            )
            SwitchRow(
                title = "Any Bluetooth Audio Fallback",
                subtitle = "Use if no specific car device is selected",
                checked = settings.anyBluetoothAudioFallback,
                onChange = { c -> onUpdateSettings { it.copy(anyBluetoothAudioFallback = c) } }
            )
            SwitchRow(
                title = "Minimal HUD in OLED Blackout",
                checked = settings.keepScreenMinimalHud,
                onChange = { c -> onUpdateSettings { it.copy(keepScreenMinimalHud = c) } }
            )
            if (bondedBtDevices.isNotEmpty()) {
                Divider()
                SubLabel("Paired Car Bluetooth Devices")
                bondedBtDevices.forEach { (name, address) ->
                    val checked = settings.carBluetoothAddresses.contains(address)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onUpdateSettings { s ->
                                    val next = s.carBluetoothAddresses.toMutableSet()
                                    if (checked) next.remove(address) else next.add(address)
                                    s.copy(carBluetoothAddresses = next)
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                onUpdateSettings { s ->
                                    val next = s.carBluetoothAddresses.toMutableSet()
                                    if (isChecked) next.add(address) else next.remove(address)
                                    s.copy(carBluetoothAddresses = next)
                                }
                            }
                        )
                        Column {
                            Text(name, fontSize = 13.sp)
                            Text(address, fontSize = 11.sp, color = TextSecondary)
                        }
                    }
                }
            }
        }

        // 3. Storage & Loop
        SectionCard("Storage & Loop Buffer") {
            SliderRow(
                label = "Loop Storage Limit: ${settings.loopQuotaGb} GB (~${"%.1f".format(settings.estimatedLoopHours)} hrs)",
                value = settings.loopQuotaGb.toFloat(),
                range = 2f..64f,
                onChange = { v -> onUpdateSettings { it.copy(loopQuotaGb = v.toInt()) } }
            )
            SliderRow(
                label = "Locked Clips Quota: ${settings.lockedQuotaGb} GB",
                value = settings.lockedQuotaGb.toFloat(),
                range = 1f..16f,
                onChange = { v -> onUpdateSettings { it.copy(lockedQuotaGb = v.toInt()) } }
            )
            SliderRow(
                label = "Free-Space Safety Reserve: ${settings.safetyReserveGb} GB",
                value = settings.safetyReserveGb.toFloat(),
                range = 2f..12f,
                onChange = { v -> onUpdateSettings { it.copy(safetyReserveGb = v.toInt()) } }
            )
            SubLabel("Segment Duration")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 3, 5).forEach { mins ->
                    val selected = settings.segmentDurationMinutes == mins
                    OutlinedButton(
                        onClick = { onUpdateSettings { it.copy(segmentDurationMinutes = mins) } },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (selected) AccentCyan else TextSecondary
                        )
                    ) {
                        Text("${mins}m")
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = AccentRed),
                onClick = {
                    scope.launch {
                        val count = clipRepository.clearAllUnlockedClips()
                        Toast.makeText(context, "Cleared $count unlocked clip(s)", Toast.LENGTH_SHORT).show()
                        onClipsChanged()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Clear Unlocked Loop Clips")
            }
        }

        // 4. GPS & Telemetry
        SectionCard("GPS & Telemetry") {
            SwitchRow(
                title = "GPS Tagging (1 Hz Sidecar)",
                subtitle = "Zero video re-encode overhead",
                checked = settings.gpsTaggingEnabled,
                onChange = { c -> onUpdateSettings { it.copy(gpsTaggingEnabled = c) } }
            )
            SubLabel("Units")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SpeedUnit.entries.forEach { u ->
                    OutlinedButton(
                        onClick = { onUpdateSettings { it.copy(speedUnit = u) } },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (settings.speedUnit == u) AccentCyan else TextSecondary
                        )
                    ) { Text(u.label) }
                }
            }
            Spacer(Modifier.height(6.dp))
            SubLabel("Sidecar Format")
            SidecarFormat.entries.forEach { fmt ->
                RadioRow(
                    title = fmt.displayName,
                    selected = settings.sidecarFormat == fmt,
                    onClick = { onUpdateSettings { it.copy(sidecarFormat = fmt) } }
                )
            }
            SwitchRow(
                title = "Omit Exact Coordinates on Share",
                checked = settings.omitCoordsOnShare,
                onChange = { c -> onUpdateSettings { it.copy(omitCoordsOnShare = c) } }
            )
        }

        // 5. Incident Detection
        SectionCard("Incident Detection") {
            SwitchRow(
                title = "G-Sensor Auto-Lock",
                subtitle = "Locks current & previous segment on impact / hard brake",
                checked = settings.gSensorAutoLockEnabled,
                onChange = { c -> onUpdateSettings { it.copy(gSensorAutoLockEnabled = c) } }
            )
            ImpactSensitivity.entries.forEach { sens ->
                RadioRow(
                    title = sens.displayName,
                    selected = settings.impactSensitivity == sens,
                    onClick = { onUpdateSettings { it.copy(impactSensitivity = sens) } }
                )
            }
            SwitchRow(
                title = "Also Lock Next Segment",
                checked = settings.lockNextSegmentOnIncident,
                onChange = { c -> onUpdateSettings { it.copy(lockNextSegmentOnIncident = c) } }
            )
            OutlinedButton(
                onClick = {
                    onCalibrateMount()
                    Toast.makeText(context, "Mount orientation calibrated", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Calibrate Current Mount Orientation")
            }
        }

        // 6. Audio & Safety
        SectionCard("Audio & Thermal Safety") {
            SwitchRow(
                title = "Cabin Audio Recording (Mic)",
                subtitle = "Default OFF to avoid Spotify / Android Auto focus conflicts",
                checked = settings.audioRecordingEnabled,
                onChange = { c -> onUpdateSettings { it.copy(audioRecordingEnabled = c) } }
            )
            Divider()
            SubLabel("Thermal Throttling Policy")
            ThermalPolicy.entries.forEach { pol ->
                RadioRow(
                    title = pol.displayName,
                    subtitle = pol.description,
                    selected = settings.thermalPolicy == pol,
                    onClick = { onUpdateSettings { it.copy(thermalPolicy = pol) } }
                )
            }
        }

        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(2.dp))
            content()
        }
    }
}

@Composable
private fun SubLabel(text: String) {
    Text(text, fontSize = 12.sp, color = TextSecondary, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun Divider() {
    HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 6.dp))
}

@Composable
private fun SwitchRow(title: String, subtitle: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontSize = 14.sp, color = TextPrimary)
            if (subtitle != null) Text(subtitle, fontSize = 11.sp, color = TextSecondary)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun RadioRow(title: String, subtitle: String? = null, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column {
            Text(title, fontSize = 13.sp, color = TextPrimary)
            if (subtitle != null) Text(subtitle, fontSize = 11.sp, color = TextSecondary)
        }
    }
}

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, fontSize = 13.sp, color = TextPrimary)
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}
