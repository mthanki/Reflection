package com.reflection.dashcam.ui.home

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.reflection.dashcam.data.AppSettings
import com.reflection.dashcam.data.SessionState
import com.reflection.dashcam.data.SessionUiState
import com.reflection.dashcam.data.StorageStats
import com.reflection.dashcam.engine.CameraEnumerator
import com.reflection.dashcam.ui.components.StandaloneCameraPreview

@Composable
fun HomeScreen(
    settings: AppSettings,
    sessionState: SessionUiState,
    storageStats: StorageStats,
    onStartStop: () -> Unit,
    onSaveClip: () -> Unit,
    onOpenBlackout: () -> Unit
) {
    val context = LocalContext.current
    val requiredPerms = remember {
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
        }
    }
    var missingPermsCount by remember {
        mutableStateOf(
            requiredPerms.count {
                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
            }
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        missingPermsCount = requiredPerms.count {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
    }

    val colors = MaterialTheme.colorScheme
    val isRecording = sessionState.sessionState == SessionState.RECORDING ||
        sessionState.sessionState == SessionState.ARMING_STOP
    var showIdlePreview by remember { mutableStateOf(false) }

    val speedValue = (sessionState.currentSpeedMps * settings.speedUnit.factorFromMps).toInt()
    val remainingLoopGb = (settings.loopQuotaGb - storageStats.loopUsedGb).coerceAtLeast(0f)
    val remainingHours = if (settings.effectiveGbPerHour > 0f) remainingLoopGb / settings.effectiveGbPerHour else 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // M3 Tonal Alert Banner for Missing Permissions
        if (missingPermsCount > 0) {
            Surface(
                onClick = { permLauncher.launch(requiredPerms.toTypedArray()) },
                shape = RoundedCornerShape(24.dp),
                color = colors.tertiaryContainer,
                contentColor = colors.onTertiaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Permissions needed ($missingPermsCount)",
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Tap to allow Camera, GPS, BT & Alerts",
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 12.sp,
                            color = colors.onTertiaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = colors.tertiary,
                        contentColor = colors.onTertiary
                    ) {
                        Text(
                            text = "Grant",
                            style = MaterialTheme.typography.labelLarge,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Expressive M3 Status Pill
        val (statusText, statusBg, statusFg) = when (sessionState.sessionState) {
            SessionState.IDLE -> Triple("Standby · Ready", colors.surfaceContainerHigh, colors.onSurfaceVariant)
            SessionState.ARMING_START -> Triple("Starting in ${sessionState.countdownSeconds}s", colors.tertiaryContainer, colors.onTertiaryContainer)
            SessionState.RECORDING -> Triple("Recording · ${formatElapsed(sessionState.currentSegmentElapsedSec)}", colors.errorContainer, colors.onErrorContainer)
            SessionState.ARMING_STOP -> Triple("Stopping in ${sessionState.countdownSeconds}s", colors.tertiaryContainer, colors.onTertiaryContainer)
            SessionState.THERMAL_PAUSED -> Triple("Paused · High temp", colors.tertiaryContainer, colors.onTertiaryContainer)
        }

        Surface(
            shape = CircleShape,
            color = statusBg,
            contentColor = statusFg
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusFg)
                )
                Spacer(Modifier.width(8.dp))
                Text(statusText, style = MaterialTheme.typography.labelLarge)
            }
        }

        Spacer(Modifier.height(16.dp))

        // Google Home–style Tonal Hero Metric Cards (24dp corners, zero hard borders)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TonalMetricTile(
                icon = Icons.Rounded.Speed,
                label = "Speed",
                value = if (sessionState.hasGpsFix) "$speedValue" else "--",
                unit = settings.speedUnit.label,
                containerColor = if (sessionState.hasGpsFix) colors.primaryContainer else colors.surfaceContainer,
                contentColor = if (sessionState.hasGpsFix) colors.onPrimaryContainer else colors.onSurface,
                modifier = Modifier.weight(1f)
            )
            TonalMetricTile(
                icon = Icons.Rounded.SdStorage,
                label = "Loop free",
                value = "%.1f".format(remainingHours),
                unit = "hours left",
                containerColor = colors.surfaceContainer,
                contentColor = colors.onSurface,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(12.dp))

        // Google Home–style Toggle/Status Tiles (Active = Tonal Container Fill!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HomeStatusTile(
                icon = Icons.Default.BatteryChargingFull,
                label = if (sessionState.isCharging) "Charging" else "Battery",
                active = sessionState.isCharging,
                modifier = Modifier.weight(1f)
            )
            HomeStatusTile(
                icon = Icons.Default.Bluetooth,
                label = sessionState.connectedBtName ?: if (sessionState.isCarBtConnected) "Car BT" else "No BT",
                active = sessionState.isCarBtConnected,
                modifier = Modifier.weight(1f)
            )
            HomeStatusTile(
                icon = if (sessionState.hasGpsFix) Icons.Default.GpsFixed else Icons.Default.GpsOff,
                label = if (sessionState.hasGpsFix) "GPS" else "No Fix",
                active = sessionState.hasGpsFix,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(18.dp))

        // Optional Framing Preview (only while idle)
        val previewCameraId = settings.selectedCameraId.takeIf { it.isNotBlank() }
            ?: remember { CameraEnumerator.getDefaultRearCameraId(context) }
        if (!isRecording && showIdlePreview && previewCameraId.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(24.dp))
            ) {
                StandaloneCameraPreview(
                    cameraId = previewCameraId,
                    flip180 = settings.flip180,
                    showFramingGuide = true,
                    use43Aspect = settings.fullSensor43,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(Modifier.height(14.dp))
        }

        // Pixel Recorder–inspired Expressive Record Control
        val btnColor by animateColorAsState(
            targetValue = if (isRecording) colors.errorContainer else colors.primary,
            label = "recordBtnColor"
        )
        val btnContent by animateColorAsState(
            targetValue = if (isRecording) colors.onErrorContainer else colors.onPrimary,
            label = "recordBtnContent"
        )
        val btnCorner by animateDpAsState(
            targetValue = if (isRecording) 32.dp else 72.dp,
            label = "recordBtnCorner"
        )

        Surface(
            onClick = {
                showIdlePreview = false
                onStartStop()
            },
            shape = RoundedCornerShape(btnCorner),
            color = btnColor,
            contentColor = btnContent,
            tonalElevation = 4.dp,
            modifier = Modifier.size(140.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                    contentDescription = if (isRecording) "Stop" else "Record",
                    modifier = Modifier.size(44.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (isRecording) "Stop" else "Record",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        // Action Buttons (M3 Pill Tonal Buttons)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onSaveClip,
                enabled = isRecording,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.tertiaryContainer,
                    contentColor = colors.onTertiaryContainer,
                    disabledContainerColor = colors.surfaceContainer,
                    disabledContentColor = colors.onSurface.copy(alpha = 0.38f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save clip", style = MaterialTheme.typography.labelLarge)
            }
            FilledTonalButton(
                onClick = onOpenBlackout,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colors.secondaryContainer,
                    contentColor = colors.onSecondaryContainer
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
            ) {
                Icon(Icons.Default.DarkMode, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Blackout", style = MaterialTheme.typography.labelLarge)
            }
        }

        if (!isRecording) {
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(
                onClick = { showIdlePreview = !showIdlePreview },
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colors.surfaceContainerHigh,
                    contentColor = colors.onSurface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(
                    if (showIdlePreview) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (showIdlePreview) "Hide framing preview" else "Check mount framing preview",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Active Profile Summary Card (24dp filled tonal container)
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        settings.qualityPreset.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface
                    )
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceContainerHighest
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Thermostat,
                                contentDescription = null,
                                tint = if (sessionState.isThermalSteppedDown) colors.tertiary else colors.secondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                sessionState.thermalStatusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurface
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "${settings.effectiveWidth}×${settings.effectiveHeight} (${if (settings.fullSensor43) "4:3" else "16:9"}) · ${settings.effectiveFps} fps · ${"%.1f".format(settings.effectiveBitrateMbps)} Mbps · ${settings.codecChoice.name} · Mic ${if (settings.audioRecordingEnabled) "ON" else "OFF"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Loop ${"%.2f".format(storageStats.loopUsedGb)}/${settings.loopQuotaGb} GB (${storageStats.loopClipCount})  ·  Locked ${"%.2f".format(storageStats.lockedUsedGb)}/${settings.lockedQuotaGb} GB (${storageStats.lockedClipCount})",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primary
                )
                sessionState.lastIncidentMessage?.let { msg ->
                    Spacer(Modifier.height(8.dp))
                    Text(msg, style = MaterialTheme.typography.bodyMedium, color = colors.tertiary, fontSize = 12.sp)
                }
                sessionState.lastErrorMessage?.let { err ->
                    Spacer(Modifier.height(8.dp))
                    Text(err, style = MaterialTheme.typography.bodyMedium, color = colors.error, fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun OledBlackoutOverlay(
    sessionState: SessionUiState,
    settings: AppSettings,
    onExit: () -> Unit
) {
    val speedValue = (sessionState.currentSpeedMps * settings.speedUnit.factorFromMps).toInt()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable { onExit() }
            .padding(24.dp)
    ) {
        if (settings.keepScreenMinimalHud) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (sessionState.hasGpsFix) "$speedValue ${settings.speedUnit.label}" else "REC",
                    color = Color(0x55FFFFFF),
                    style = MaterialTheme.typography.displaySmall,
                    fontSize = 44.sp
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "OLED Cool Mode · Tap anywhere to wake",
                    color = Color(0x33FFFFFF),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun TonalMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    unit: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = contentColor.copy(alpha = 0.78f)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor.copy(alpha = 0.78f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    value,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    unit,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.72f),
                    modifier = Modifier.padding(bottom = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun HomeStatusTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        targetValue = if (active) colors.secondaryContainer else colors.surfaceContainer,
        label = "statusTileBg"
    )
    val fg by animateColorAsState(
        targetValue = if (active) colors.onSecondaryContainer else colors.onSurfaceVariant,
        label = "statusTileFg"
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = bg,
        contentColor = fg,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

private fun formatElapsed(sec: Int): String {
    val m = sec / 60
    val s = sec % 60
    return "%02d:%02d".format(m, s)
}
