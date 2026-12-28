package com.reflection.dashcam.engine

import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import com.reflection.dashcam.data.CameraLensInfo
import kotlin.math.hypot

object CameraEnumerator {

    fun getRearLenses(context: Context): List<CameraLensInfo> {
        val manager = context.getSystemService(CameraManager::class.java) ?: return emptyList()
        val result = mutableListOf<CameraLensInfo>()
        val seenIds = mutableSetOf<String>()

        fun inspectCamera(cameraId: String, parentLabel: String? = null) {
            if (!seenIds.add(cameraId)) return
            val chars = runCatching { manager.getCameraCharacteristics(cameraId) }.getOrNull() ?: return
            val facing = chars.get(CameraCharacteristics.LENS_FACING)
            if (facing != CameraCharacteristics.LENS_FACING_BACK) return

            val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            val sensorSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
            val primaryFocal = focalLengths?.firstOrNull()

            // Estimate 35mm full-frame equivalent focal length
            val eqFocalMm = if (primaryFocal != null && sensorSize != null && sensorSize.width > 0f && sensorSize.height > 0f) {
                val diag = hypot(sensorSize.width.toDouble(), sensorSize.height.toDouble())
                val ffDiag = hypot(36.0, 24.0)
                (primaryFocal * (ffDiag / diag)).toFloat()
            } else null

            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val sizes = map?.getOutputSizes(SurfaceTexture::class.java) ?: emptyArray()
            val maxSize = sizes.maxByOrNull { it.width * it.height }
            val maxW = maxSize?.width ?: 1920
            val maxH = maxSize?.height ?: 1080

            val isUltraWide = eqFocalMm != null && eqFocalMm < 20f
            val isTelephoto = eqFocalMm != null && eqFocalMm > 40f

            val baseLabel = when {
                isUltraWide -> "Ultra-Wide (0.6×)"
                isTelephoto -> "Telephoto (${"%.1f".format((eqFocalMm ?: 52f) / 26f)}×)"
                parentLabel != null -> "Main Wide ($parentLabel)"
                else -> "Main Wide (1×)"
            }
            val eqText = eqFocalMm?.let { "~${it.toInt()}mm eq." } ?: "Rear lens"
            val resText = "${maxW}×${maxH}"

            result.add(
                CameraLensInfo(
                    cameraId = cameraId,
                    label = if (seenIds.size == 1 && !isUltraWide && !isTelephoto) "$baseLabel" else "$baseLabel · ID $cameraId",
                    subtitle = "$eqText • Max $resText",
                    focalLengthMm = eqFocalMm,
                    maxWidth = maxW,
                    maxHeight = maxH,
                    isUltraWide = isUltraWide,
                    isTelephoto = isTelephoto
                )
            )
        }

        val ids = runCatching { manager.cameraIdList }.getOrDefault(emptyArray())
        for (id in ids) {
            inspectCamera(id)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val chars = runCatching { manager.getCameraCharacteristics(id) }.getOrNull() ?: continue
                val physicalIds = chars.physicalCameraIds
                if (physicalIds.isNotEmpty()) {
                    for (physId in physicalIds) {
                        inspectCamera(physId, parentLabel = "Phys")
                    }
                }
            }
        }

        // Sort: Main Wide first, then Ultra-Wide, then Telephoto
        return result.sortedWith(
            compareBy<CameraLensInfo>(
                { it.isTelephoto },
                { it.isUltraWide },
                { it.focalLengthMm ?: 26f }
            )
        )
    }

    fun getDefaultRearCameraId(context: Context): String {
        val lenses = getRearLenses(context)
        return lenses.firstOrNull { !it.isUltraWide && !it.isTelephoto }?.cameraId
            ?: lenses.firstOrNull()?.cameraId
            ?: "0"
    }
}
