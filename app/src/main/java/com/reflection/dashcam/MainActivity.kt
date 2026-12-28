package com.reflection.dashcam

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.reflection.dashcam.ui.components.SplashOverlay
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.reflection.dashcam.data.AppSettings
import com.reflection.dashcam.data.DashcamClip
import com.reflection.dashcam.data.SessionState
import com.reflection.dashcam.data.StorageStats
import com.reflection.dashcam.ui.MainScaffold
import com.reflection.dashcam.ui.onboarding.OnboardingScreen
import com.reflection.dashcam.ui.theme.ReflectionTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as ReflectionApp

        setContent {
            ReflectionTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val scope = rememberCoroutineScope()
                val settings by app.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
                val sessionState by app.sessionController.uiState.collectAsState()

                var loopClips by remember { mutableStateOf<List<DashcamClip>>(emptyList()) }
                var lockedClips by remember { mutableStateOf<List<DashcamClip>>(emptyList()) }
                var storageStats by remember {
                    mutableStateOf(
                        StorageStats(0L, 0L, 0L, 0L, 0, 0)
                    )
                }
                val bondedBt = remember { app.sessionController.getBondedBluetoothDevices() }
                var showSplash by remember { mutableStateOf(true) }

                fun refreshClips() {
                    scope.launch {
                        loopClips = app.clipRepository.listClips(locked = false)
                        lockedClips = app.clipRepository.listClips(locked = true)
                        storageStats = app.clipRepository.getStorageStats()
                    }
                }

                LaunchedEffect(Unit) {
                    refreshClips()
                }

                LaunchedEffect(sessionState.segmentsRecordedThisSession) {
                    refreshClips()
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (!settings.onboardingCompleted) {
                        OnboardingScreen(
                            settings = settings,
                            bondedBtDevices = bondedBt,
                            onUpdateSettings = { transform ->
                                scope.launch { app.settingsRepository.update(transform) }
                            },
                            onFinish = {
                                refreshClips()
                            }
                        )
                    } else {
                        MainScaffold(
                            settings = settings,
                            sessionState = sessionState,
                            storageStats = storageStats,
                            loopClips = loopClips,
                            lockedClips = lockedClips,
                            bondedBtDevices = bondedBt,
                            clipRepository = app.clipRepository,
                            onUpdateSettings = { transform ->
                                scope.launch { app.settingsRepository.update(transform) }
                            },
                            onStartStop = {
                                val active = sessionState.sessionState == SessionState.RECORDING ||
                                    sessionState.sessionState == SessionState.ARMING_STOP
                                if (active) {
                                    app.sessionController.requestStopSession()
                                } else {
                                    app.sessionController.requestStartSession()
                                }
                            },
                            onSaveClip = {
                                scope.launch {
                                    app.sessionController.saveIncidentClip("Manual save")
                                    refreshClips()
                                }
                            },
                            onCalibrateMount = {
                                app.sessionController.calibrateMount { _, _, _ -> }
                            },
                            onRefreshClips = ::refreshClips
                        )
                    }
                    SplashOverlay(
                        visible = showSplash,
                        onFinished = { showSplash = false }
                    )
                }
                }
            }
        }
    }
}
