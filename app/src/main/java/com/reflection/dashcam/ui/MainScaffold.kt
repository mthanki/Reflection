package com.reflection.dashcam.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reflection.dashcam.data.AppSettings
import com.reflection.dashcam.data.ClipRepository
import com.reflection.dashcam.data.DashcamClip
import com.reflection.dashcam.data.QualityPreset
import com.reflection.dashcam.data.SessionState
import com.reflection.dashcam.data.SessionUiState
import com.reflection.dashcam.data.StorageStats
import com.reflection.dashcam.ui.clips.ClipsScreen
import com.reflection.dashcam.ui.guide.GuideScreen
import com.reflection.dashcam.ui.home.HomeScreen
import com.reflection.dashcam.ui.home.OledBlackoutOverlay
import com.reflection.dashcam.ui.settings.SettingsScreen
import com.reflection.dashcam.ui.theme.AccentCyan
import com.reflection.dashcam.ui.theme.BgObsidian
import com.reflection.dashcam.ui.theme.BorderSubtle
import com.reflection.dashcam.ui.theme.SurfaceCard
import com.reflection.dashcam.ui.theme.TextPrimary
import com.reflection.dashcam.ui.theme.TextSecondary
import kotlinx.coroutines.launch

enum class DrawerDestination(val title: String) {
    HOME("Live / Record"),
    LOOP_CLIPS("Loop Clips"),
    LOCKED_CLIPS("Locked / Saved"),
    SETTINGS("Settings"),
    GUIDE("Mount & Guide")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScaffold(
    settings: AppSettings,
    sessionState: SessionUiState,
    storageStats: StorageStats,
    loopClips: List<DashcamClip>,
    lockedClips: List<DashcamClip>,
    bondedBtDevices: List<Pair<String, String>>,
    clipRepository: ClipRepository,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onStartStop: () -> Unit,
    onSaveClip: () -> Unit,
    onCalibrateMount: () -> Unit,
    onRefreshClips: () -> Unit
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var currentDest by remember { mutableStateOf(DrawerDestination.HOME) }
    var blackoutMode by remember { mutableStateOf(false) }

    BackHandler(enabled = blackoutMode || drawerState.isOpen || currentDest != DrawerDestination.HOME) {
        when {
            blackoutMode -> blackoutMode = false
            drawerState.isOpen -> scope.launch { drawerState.close() }
            currentDest != DrawerDestination.HOME -> currentDest = DrawerDestination.HOME
        }
    }

    if (blackoutMode) {
        OledBlackoutOverlay(
            sessionState = sessionState,
            settings = settings,
            onExit = { blackoutMode = false }
        )
        return
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.width(304.dp)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            "Reflection",
                            style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
                            color = AccentCyan
                        )
                        Text(
                            "Standalone Dashcam",
                            style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                    }
                    HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 8.dp))

                    NavigationDrawerItem(
                        label = { Text("Live / Record Home") },
                        icon = { Icon(Icons.Default.FiberManualRecord, null) },
                        selected = currentDest == DrawerDestination.HOME,
                        onClick = {
                            currentDest = DrawerDestination.HOME
                            scope.launch { drawerState.close() }
                        }
                    )
                    NavigationDrawerItem(
                        label = { Text("Loop Clips (${loopClips.size})") },
                        icon = { Icon(Icons.Default.VideoLibrary, null) },
                        selected = currentDest == DrawerDestination.LOOP_CLIPS,
                        onClick = {
                            currentDest = DrawerDestination.LOOP_CLIPS
                            onRefreshClips()
                            scope.launch { drawerState.close() }
                        }
                    )
                    NavigationDrawerItem(
                        label = { Text("Locked / Saved (${lockedClips.size})") },
                        icon = { Icon(Icons.Default.Lock, null) },
                        selected = currentDest == DrawerDestination.LOCKED_CLIPS,
                        onClick = {
                            currentDest = DrawerDestination.LOCKED_CLIPS
                            onRefreshClips()
                            scope.launch { drawerState.close() }
                        }
                    )

                    HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 8.dp))
                    Text(
                        "QUICK TOGGLES",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                    )
                    DrawerToggleRow(
                        label = "Auto-Start (Trigger)",
                        checked = settings.autoStartEnabled,
                        onToggle = { v -> onUpdateSettings { it.copy(autoStartEnabled = v) } }
                    )
                    DrawerToggleRow(
                        label = "Mic Audio",
                        checked = settings.audioRecordingEnabled,
                        onToggle = { v -> onUpdateSettings { it.copy(audioRecordingEnabled = v) } }
                    )
                    DrawerToggleRow(
                        label = "GPS Tagging",
                        checked = settings.gpsTaggingEnabled,
                        onToggle = { v -> onUpdateSettings { it.copy(gpsTaggingEnabled = v) } }
                    )
                    DrawerToggleRow(
                        label = "4:3 Max FOV",
                        checked = settings.fullSensor43,
                        onToggle = { v -> onUpdateSettings { it.copy(fullSensor43 = v) } }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Preset", fontSize = 13.sp, color = TextPrimary)
                        Row {
                            QualityPreset.entries.forEach { p ->
                                val shortLabel = when (p) {
                                    QualityPreset.ECO -> "Eco"
                                    QualityPreset.BALANCED -> "Bal"
                                    QualityPreset.SHARP -> "Shp"
                                }
                                TextButton(
                                    onClick = {
                                        onUpdateSettings {
                                            it.copy(qualityPreset = p, customBitrateMbps = p.bitrateMbps)
                                        }
                                    }
                                ) {
                                    Text(
                                        shortLabel,
                                        fontSize = 12.sp,
                                        fontWeight = if (settings.qualityPreset == p) FontWeight.Bold else FontWeight.Normal,
                                        color = if (settings.qualityPreset == p) AccentCyan else TextSecondary
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 8.dp))
                    NavigationDrawerItem(
                        label = { Text("Settings") },
                        icon = { Icon(Icons.Default.Settings, null) },
                        selected = currentDest == DrawerDestination.SETTINGS,
                        onClick = {
                            currentDest = DrawerDestination.SETTINGS
                            scope.launch { drawerState.close() }
                        }
                    )
                    NavigationDrawerItem(
                        label = { Text("Mount & Troubleshooting") },
                        icon = { Icon(Icons.AutoMirrored.Filled.HelpOutline, null) },
                        selected = currentDest == DrawerDestination.GUIDE,
                        onClick = {
                            currentDest = DrawerDestination.GUIDE
                            scope.launch { drawerState.close() }
                        }
                    )
                }
            }
        }
    ) {
        Scaffold(
            containerColor = BgObsidian,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = BgObsidian,
                        titleContentColor = TextPrimary
                    ),
                    title = {
                        Text(currentDest.title, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Open menu", tint = TextPrimary)
                        }
                    },
                    actions = {
                        if (sessionState.sessionState == SessionState.RECORDING) {
                            Text(
                                "REC",
                                color = com.reflection.dashcam.ui.theme.AccentRed,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(end = 16.dp)
                            )
                        }
                    }
                )
            }
        ) { padding ->
            Box(modifier = Modifier.padding(padding)) {
                when (currentDest) {
                    DrawerDestination.HOME -> HomeScreen(
                        settings = settings,
                        sessionState = sessionState,
                        storageStats = storageStats,
                        onStartStop = onStartStop,
                        onSaveClip = onSaveClip,
                        onOpenBlackout = { blackoutMode = true }
                    )
                    DrawerDestination.LOOP_CLIPS -> ClipsScreen(
                        isLockedView = false,
                        clips = loopClips,
                        clipRepository = clipRepository,
                        onRefresh = onRefreshClips
                    )
                    DrawerDestination.LOCKED_CLIPS -> ClipsScreen(
                        isLockedView = true,
                        clips = lockedClips,
                        clipRepository = clipRepository,
                        onRefresh = onRefreshClips
                    )
                    DrawerDestination.SETTINGS -> SettingsScreen(
                        settings = settings,
                        bondedBtDevices = bondedBtDevices,
                        clipRepository = clipRepository,
                        onUpdateSettings = onUpdateSettings,
                        onCalibrateMount = onCalibrateMount,
                        onClipsChanged = onRefreshClips
                    )
                    DrawerDestination.GUIDE -> GuideScreen()
                }
            }
        }
    }
}

@Composable
private fun DrawerToggleRow(
    label: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 13.sp, color = TextPrimary)
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}
