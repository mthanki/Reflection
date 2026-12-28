package com.reflection.dashcam.ui.onboarding

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reflection.dashcam.data.AppSettings
import com.reflection.dashcam.data.CameraLensInfo
import com.reflection.dashcam.data.QualityPreset
import com.reflection.dashcam.data.TriggerMode
import com.reflection.dashcam.engine.CameraEnumerator
import com.reflection.dashcam.ui.components.StandaloneCameraPreview
import com.reflection.dashcam.ui.theme.AccentCyan
import com.reflection.dashcam.ui.theme.AccentEmerald
import com.reflection.dashcam.ui.theme.BgObsidian
import com.reflection.dashcam.ui.theme.BorderSubtle
import com.reflection.dashcam.ui.theme.SurfaceCard
import com.reflection.dashcam.ui.theme.TextPrimary
import com.reflection.dashcam.ui.theme.TextSecondary

@Composable
fun OnboardingScreen(
    settings: AppSettings,
    bondedBtDevices: List<Pair<String, String>>,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onFinish: () -> Unit
) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    val totalSteps = 4

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .systemBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Text(
            text = "Reflection Dashcam Setup",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
        Text(
            text = "Step ${step + 1} of $totalSteps",
            fontSize = 13.sp,
            color = TextSecondary
        )
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { (step + 1).toFloat() / totalSteps },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = AccentCyan,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        Spacer(Modifier.height(18.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (step) {
                0 -> PermissionsStep()
                1 -> CameraSelectionStep(settings, onUpdateSettings)
                2 -> TriggerSetupStep(settings, bondedBtDevices, onUpdateSettings)
                3 -> StoragePresetStep(settings, onUpdateSettings)
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (step > 0) {
                OutlinedButton(onClick = { step-- }) {
                    Text("Back")
                }
            } else {
                Spacer(Modifier.width(1.dp))
            }

            Button(
                colors = ButtonDefaults.buttonColors(containerColor = AccentCyan),
                onClick = {
                    if (step < totalSteps - 1) {
                        step++
                    } else {
                        onUpdateSettings { it.copy(onboardingCompleted = true) }
                        onFinish()
                    }
                }
            ) {
                Text(
                    text = if (step < totalSteps - 1) "Continue" else "Finish Setup",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun PermissionsStep() {
    val context = LocalContext.current
    var grantedSummary by remember { mutableStateOf("Tap below to grant core permissions") }

    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.count { it }
        grantedSummary = "$granted of ${results.size} permissions granted"
    }

    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        Text(
            "Core Permissions",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Standalone from XHalo to isolate sensitive background permissions cleanly.",
            color = TextSecondary,
            fontSize = 14.sp
        )
        Spacer(Modifier.height(16.dp))

        PermissionInfoRow(Icons.Default.CameraAlt, "Camera", "Records loop video in the background while driving.")
        PermissionInfoRow(Icons.Default.LocationOn, "Precise Location", "Logs 1 Hz GPS speed, heading, and coordinates into SRT/JSON sidecars.")
        PermissionInfoRow(Icons.Default.Bluetooth, "Bluetooth Connect", "Detects your paired car Bluetooth for automatic start & stop.")
        PermissionInfoRow(Icons.Default.BatteryChargingFull, "Notifications & Battery", "Shows ongoing recording status and keeps loops reliable.")

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { launcher.launch(requiredPermissions) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Grant Core Permissions")
        }
        Spacer(Modifier.height(6.dp))
        Text(grantedSummary, color = AccentEmerald, fontSize = 13.sp)

        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                runCatching { context.startActivity(intent) }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Exempt from Battery Optimization (Recommended)")
        }
    }
}

@Composable
private fun PermissionInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    desc: String
) {
        Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, fontWeight = FontWeight.SemiBold, color = TextPrimary, fontSize = 14.sp)
                Text(desc, fontSize = 12.sp, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun CameraSelectionStep(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    val context = LocalContext.current
    val lenses: List<CameraLensInfo> = remember { CameraEnumerator.getRearLenses(context) }
    val selectedId = settings.selectedCameraId.takeIf { id -> lenses.any { it.cameraId == id } }
        ?: lenses.firstOrNull()?.cameraId.orEmpty()

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            "Select Camera Lens",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "Switch lenses below to check FOV, sharpness, and whether your mount clips the edge.",
            color = TextSecondary,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
        ) {
            StandaloneCameraPreview(
                cameraId = selectedId,
                flip180 = settings.flip180,
                showFramingGuide = true,
                use43Aspect = settings.fullSensor43,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, tint = AccentCyan)
                Spacer(Modifier.width(6.dp))
                Text("Flip preview 180° (cable side)", fontSize = 13.sp)
            }
            Switch(
                checked = settings.flip180,
                onCheckedChange = { flip -> onUpdateSettings { it.copy(flip180 = flip) } }
            )
        }

        Spacer(Modifier.height(6.dp))
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            lenses.forEach { lens ->
                val isSelected = lens.cameraId == selectedId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) SurfaceCard else BgObsidian)
                        .border(
                            1.dp,
                            if (isSelected) AccentCyan else BorderSubtle,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            onUpdateSettings { it.copy(selectedCameraId = lens.cameraId) }
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = isSelected,
                        onClick = { onUpdateSettings { it.copy(selectedCameraId = lens.cameraId) } }
                    )
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(lens.label, fontWeight = FontWeight.SemiBold, color = TextPrimary, fontSize = 14.sp)
                        Text(lens.subtitle, color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
            if (lenses.isEmpty()) {
                Text("No rear cameras detected yet. Grant Camera permission first.", color = TextSecondary)
            }
        }
    }
}

@Composable
private fun TriggerSetupStep(
    settings: AppSettings,
    bondedBtDevices: List<Pair<String, String>>,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        Text(
            "Car Trigger Setup",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "Auto-start silently when you plug in and connect to your car.",
            color = TextSecondary,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(14.dp))

        Text("Trigger Mode", fontWeight = FontWeight.SemiBold, color = TextPrimary)
        Spacer(Modifier.height(6.dp))
        TriggerMode.entries.forEach { mode ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onUpdateSettings { it.copy(triggerMode = mode) } }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = settings.triggerMode == mode,
                    onClick = { onUpdateSettings { it.copy(triggerMode = mode) } }
                )
                Column {
                    Text(mode.displayName, fontWeight = FontWeight.Medium)
                    Text(mode.description, fontSize = 12.sp, color = TextSecondary)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Text("Start Delay: ${settings.startDelaySeconds}s", fontWeight = FontWeight.Medium)
        Slider(
            value = settings.startDelaySeconds.toFloat(),
            onValueChange = { v -> onUpdateSettings { it.copy(startDelaySeconds = v.toInt()) } },
            valueRange = 0f..30f
        )

        Text("Stop Delay: ${settings.stopDelaySeconds}s", fontWeight = FontWeight.Medium)
        Text("Increase to 15–30s if ignition cranking cuts 12V power briefly.", fontSize = 11.sp, color = TextSecondary)
        Slider(
            value = settings.stopDelaySeconds.toFloat(),
            onValueChange = { v -> onUpdateSettings { it.copy(stopDelaySeconds = v.toInt()) } },
            valueRange = 0f..60f
        )

        Spacer(Modifier.height(10.dp))
        Text("Paired Car Bluetooth Devices", fontWeight = FontWeight.SemiBold)
        if (bondedBtDevices.isEmpty()) {
            Text(
                "No paired Bluetooth devices visible yet. You can pick them later in Settings.",
                color = TextSecondary,
                fontSize = 12.sp
            )
        } else {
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
                        }
                        .padding(vertical = 4.dp),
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
                        Text(name, fontWeight = FontWeight.Medium)
                        Text(address, fontSize = 11.sp, color = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun StoragePresetStep(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit
) {
    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        Text(
            "Storage & Quality Preset",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "HEVC saves ~40% space with crisp license plates at 25/30 fps.",
            color = TextSecondary,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(14.dp))

        QualityPreset.entries.forEach { preset ->
            val selected = settings.qualityPreset == preset
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .border(
                        1.dp,
                        if (selected) AccentCyan else BorderSubtle,
                        RoundedCornerShape(12.dp)
                    )
                    .clickable {
                        onUpdateSettings {
                            it.copy(
                                qualityPreset = preset,
                                customBitrateMbps = preset.bitrateMbps
                            )
                        }
                    },
                colors = CardDefaults.cardColors(containerColor = SurfaceCard)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = {
                            onUpdateSettings {
                                it.copy(
                                    qualityPreset = preset,
                                    customBitrateMbps = preset.bitrateMbps
                                )
                            }
                        }
                    )
                    Column {
                        Text(preset.displayName, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                        Text(preset.description, fontSize = 12.sp, color = TextSecondary)
                        Text(
                            "~${"%.1f".format(preset.approxGbPerHour)} GB/hr",
                            fontSize = 11.sp,
                            color = AccentCyan
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Storage, contentDescription = null, tint = AccentCyan)
                Spacer(Modifier.width(6.dp))
                Text("Loop Storage Limit", fontWeight = FontWeight.SemiBold)
            }
            Text("${settings.loopQuotaGb} GB", color = AccentCyan, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = settings.loopQuotaGb.toFloat(),
            onValueChange = { v -> onUpdateSettings { it.copy(loopQuotaGb = v.toInt()) } },
            valueRange = 2f..64f
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = SurfaceCard)
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = AccentEmerald)
                Spacer(Modifier.width(10.dp))
                Text(
                    "Estimated loop capacity: ~${"%.1f".format(settings.estimatedLoopHours)} hours (plus ${settings.lockedQuotaGb} GB locked quota)",
                    fontSize = 13.sp,
                    color = TextPrimary
                )
            }
        }
    }
}
