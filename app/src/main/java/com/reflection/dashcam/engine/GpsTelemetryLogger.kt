package com.reflection.dashcam.engine

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import com.reflection.dashcam.data.SidecarFormat
import com.reflection.dashcam.data.SpeedUnit
import com.reflection.dashcam.data.TelemetryPoint
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class GpsTelemetryLogger(
    private val context: Context,
    private val onLocationUpdate: (location: Location) -> Unit
) {
    private val locationManager = context.getSystemService(LocationManager::class.java)
    private var isRunning = false
    private val points = mutableListOf<TelemetryPoint>()
    private var segmentStartMs: Long = 0L

    private val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    private val localTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            onLocationUpdate(location)
            synchronized(points) {
                points.add(
                    TelemetryPoint(
                        timestampMs = location.time.takeIf { it > 0 } ?: System.currentTimeMillis(),
                        latitude = location.latitude,
                        longitude = location.longitude,
                        speedMps = if (location.hasSpeed()) location.speed else 0f,
                        bearingDeg = if (location.hasBearing()) location.bearing else 0f,
                        accuracyM = if (location.hasAccuracy()) location.accuracy else 99f
                    )
                )
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (isRunning || locationManager == null) return
        segmentStartMs = System.currentTimeMillis()
        synchronized(points) { points.clear() }
        runCatching {
            val provider = when {
                locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> return
            }
            locationManager.requestLocationUpdates(
                provider,
                1000L, // 1 Hz
                0f,
                listener,
                Looper.getMainLooper()
            )
            isRunning = true
        }
    }

    fun stop() {
        if (!isRunning) return
        runCatching { locationManager?.removeUpdates(listener) }
        isRunning = false
    }

    fun resetSegment(newStartMs: Long = System.currentTimeMillis()): List<TelemetryPoint> {
        val snapshot: List<TelemetryPoint>
        synchronized(points) {
            snapshot = points.toList()
            points.clear()
        }
        segmentStartMs = newStartMs
        return snapshot
    }

    fun flushSidecars(
        videoFile: File,
        pointsSnapshot: List<TelemetryPoint>,
        startMs: Long,
        format: SidecarFormat,
        speedUnit: SpeedUnit
    ) {
        if (pointsSnapshot.isEmpty()) return
        val parent = videoFile.parentFile ?: return
        val base = videoFile.nameWithoutExtension

        when (format) {
            SidecarFormat.SRT_AND_JSON -> {
                writeSrt(File(parent, "$base.srt"), pointsSnapshot, startMs, speedUnit)
                writeJson(File(parent, "$base.json"), pointsSnapshot, startMs)
            }
            SidecarFormat.SRT_ONLY -> {
                writeSrt(File(parent, "$base.srt"), pointsSnapshot, startMs, speedUnit)
            }
            SidecarFormat.JSON_ONLY -> {
                writeJson(File(parent, "$base.json"), pointsSnapshot, startMs)
            }
            SidecarFormat.GPX_AND_SRT -> {
                writeSrt(File(parent, "$base.srt"), pointsSnapshot, startMs, speedUnit)
                writeGpx(File(parent, "$base.gpx"), pointsSnapshot)
            }
        }
    }

    private fun writeSrt(file: File, pts: List<TelemetryPoint>, startMs: Long, unit: SpeedUnit) {
        runCatching {
            val sb = StringBuilder()
            pts.forEachIndexed { idx, p ->
                val relStart = (p.timestampMs - startMs).coerceAtLeast(0L)
                val relEnd = relStart + 1000L
                val speed = (p.speedMps * unit.factorFromMps).toInt()
                sb.append(idx + 1).append('\n')
                sb.append(formatSrtTime(relStart)).append(" --> ").append(formatSrtTime(relEnd)).append('\n')
                sb.append(localTimeFormat.format(Date(p.timestampMs)))
                    .append("  |  ")
                    .append("$speed ${unit.label}")
                    .append("  |  ")
                    .append("%.5f, %.5f".format(Locale.US, p.latitude, p.longitude))
                    .append("\n\n")
            }
            file.writeText(sb.toString())
        }
    }

    private fun writeJson(file: File, pts: List<TelemetryPoint>, startMs: Long) {
        runCatching {
            val root = JSONObject()
            root.put("segmentStartMs", startMs)
            val arr = JSONArray()
            pts.forEach { p ->
                arr.put(JSONObject().apply {
                    put("t", p.timestampMs)
                    put("lat", p.latitude)
                    put("lon", p.longitude)
                    put("speedMps", p.speedMps.toDouble())
                    put("bearing", p.bearingDeg.toDouble())
                    put("accM", p.accuracyM.toDouble())
                })
            }
            root.put("points", arr)
            file.writeText(root.toString())
        }
    }

    private fun writeGpx(file: File, pts: List<TelemetryPoint>) {
        runCatching {
            val sb = StringBuilder()
            sb.append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
            sb.append("""<gpx version="1.1" creator="ReflectionDashcam">""").append('\n')
            sb.append("  <trk><name>Dashcam Segment</name><trkseg>\n")
            pts.forEach { p ->
                sb.append(
                    """    <trkpt lat="${p.latitude}" lon="${p.longitude}"><time>${isoFormat.format(Date(p.timestampMs))}</time><speed>${p.speedMps}</speed></trkpt>"""
                ).append('\n')
            }
            sb.append("  </trkseg></trk>\n</gpx>\n")
            file.writeText(sb.toString())
        }
    }

    private fun formatSrtTime(ms: Long): String {
        val totalSec = ms / 1000L
        val millis = ms % 1000L
        val sec = totalSec % 60L
        val min = (totalSec / 60L) % 60L
        val hr = totalSec / 3600L
        return "%02d:%02d:%02d,%03d".format(Locale.US, hr, min, sec, millis)
    }
}
