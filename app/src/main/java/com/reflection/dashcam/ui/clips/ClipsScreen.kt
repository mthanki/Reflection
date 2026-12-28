package com.reflection.dashcam.ui.clips

import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.reflection.dashcam.data.ClipRepository
import com.reflection.dashcam.data.DashcamClip
import com.reflection.dashcam.ui.theme.AccentAmber
import com.reflection.dashcam.ui.theme.AccentCyan
import com.reflection.dashcam.ui.theme.AccentEmerald
import com.reflection.dashcam.ui.theme.AccentRed
import com.reflection.dashcam.ui.theme.BgObsidian
import com.reflection.dashcam.ui.theme.SurfaceCard
import com.reflection.dashcam.ui.theme.TextPrimary
import com.reflection.dashcam.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ClipsScreen(
    isLockedView: Boolean,
    clips: List<DashcamClip>,
    clipRepository: ClipRepository,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var playingClip by remember { mutableStateOf<DashcamClip?>(null) }

    val dateFormatter = remember { SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()) }
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    val grouped = remember(clips) {
        clips.groupBy { dateFormatter.format(Date(it.timestampMs)) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (isLockedView) "Locked / Saved Clips" else "Loop Recordings",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                val totalMb = clips.sumOf { it.sizeBytes } / (1024f * 1024f)
                Text(
                    text = "${clips.size} clip(s) • ${"%.1f".format(totalMb)} MB",
                    fontSize = 12.sp,
                    color = TextSecondary
                )
            }
            TextButton(onClick = onRefresh) {
                Text("Refresh", color = AccentCyan)
            }
        }

        Spacer(Modifier.height(10.dp))

        if (clips.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.VideoLibrary,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (isLockedView) "No locked incident clips yet." else "No loop clips recorded yet.",
                        color = TextSecondary
                    )
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                grouped.forEach { (dateHeader, dayClips) ->
                    item(key = "hdr_$dateHeader") {
                        Text(
                            text = dateHeader,
                            color = AccentCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                    }
                    items(dayClips, key = { it.file.absolutePath }) { clip ->
                        ClipRowCard(
                            clip = clip,
                            timeText = timeFormatter.format(Date(clip.timestampMs)),
                            onPlay = { playingClip = clip },
                            onLock = {
                                scope.launch {
                                    clipRepository.lockClip(clip.file)
                                    Toast.makeText(context, "Moved to Locked clips", Toast.LENGTH_SHORT).show()
                                    onRefresh()
                                }
                            },
                            onExport = {
                                scope.launch {
                                    val uri = clipRepository.exportToGallery(clip)
                                    val msg = if (uri != null) "Exported to Movies/ReflectionDashcam" else "Export failed"
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            },
                            onDelete = {
                                scope.launch {
                                    clipRepository.deleteClipWithSidecars(clip.file)
                                    onRefresh()
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    playingClip?.let { clip ->
        AlertDialog(
            onDismissRequest = { playingClip = null },
            containerColor = SurfaceCard,
            title = {
                Text(clip.name, fontSize = 14.sp, maxLines = 1)
            },
            text = {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black)
                    ) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    val mc = MediaController(ctx)
                                    mc.setAnchorView(this)
                                    setMediaController(mc)
                                    setVideoPath(clip.file.absolutePath)
                                    setOnPreparedListener { start() }
                                }
                            }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    val sidecars = buildList {
                        if (clip.srtFile != null) add("SRT")
                        if (clip.jsonFile != null) add("JSON")
                        if (clip.gpxFile != null) add("GPX")
                    }
                    Text(
                        text = "Size: ${"%.1f".format(clip.sizeMb)} MB • Telemetry: ${sidecars.ifEmpty { listOf("None") }.joinToString(", ")}",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { playingClip = null }) {
                    Text("Close", color = AccentCyan)
                }
            }
        )
    }
}

@Composable
private fun ClipRowCard(
    clip: DashcamClip,
    timeText: String,
    onPlay: () -> Unit,
    onLock: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onPlay() },
        colors = CardDefaults.cardColors(containerColor = SurfaceCard)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.PlayCircle,
                contentDescription = "Play",
                tint = if (clip.isLocked) AccentAmber else AccentCyan,
                modifier = Modifier.size(34.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(timeText, fontWeight = FontWeight.SemiBold, color = TextPrimary, fontSize = 15.sp)
                val durSec = (clip.durationMs / 1000L).toInt()
                val gpsBadge = if (clip.srtFile != null || clip.jsonFile != null) " • GPS" else ""
                Text(
                    text = "${"%.1f".format(clip.sizeMb)} MB • ${durSec / 60}m ${durSec % 60}s$gpsBadge",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }
            if (!clip.isLocked) {
                IconButton(onClick = onLock) {
                    Icon(Icons.Default.Lock, contentDescription = "Lock clip", tint = AccentAmber)
                }
            }
            IconButton(onClick = onExport) {
                Icon(Icons.Default.Download, contentDescription = "Export to Gallery", tint = AccentEmerald)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete clip", tint = AccentRed)
            }
        }
    }
}
