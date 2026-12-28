package com.reflection.dashcam.engine

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.reflection.dashcam.MainActivity
import com.reflection.dashcam.ReflectionApp
import com.reflection.dashcam.data.SessionState

class DashcamTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val app = application as? ReflectionApp ?: return
        val hasCamera = ContextCompat.checkSelfPermission(
            this, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasCamera) {
            Toast.makeText(this, "Grant Camera permission in Reflection first", Toast.LENGTH_SHORT).show()
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pi = PendingIntent.getActivity(
                    this, 3001, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pi)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
            refreshTile()
            return
        }

        val currentState = app.sessionController.uiState.value.sessionState
        if (currentState == SessionState.RECORDING || currentState == SessionState.ARMING_STOP) {
            app.sessionController.requestStopSession()
            Toast.makeText(this, "Dashcam stopped", Toast.LENGTH_SHORT).show()
        } else {
            app.sessionController.requestStartSession()
            Toast.makeText(this, "Dashcam starting…", Toast.LENGTH_SHORT).show()
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val app = application as? ReflectionApp ?: return
        val hasCamera = ContextCompat.checkSelfPermission(
            this, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        val active = app.sessionController.uiState.value.sessionState == SessionState.RECORDING

        tile.state = when {
            !hasCamera -> Tile.STATE_INACTIVE
            active -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.label = if (active) "Recording" else "Dashcam"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !hasCamera -> "Needs permission"
                active -> "Tap to stop"
                else -> "Tap to start"
            }
        }
        tile.updateTile()
    }
}
