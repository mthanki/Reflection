package com.reflection.dashcam.engine

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Handler
import android.os.HandlerThread
import android.util.Range
import android.view.Surface
import android.view.WindowManager
import com.reflection.dashcam.data.AppSettings
import com.reflection.dashcam.data.VideoCodecChoice
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Dual-surface Camera2 + MediaCodec (HEVC preferred, H.264 fallback) + MediaMuxer
 * rolling segment recorder.
 *
 * - Never requests AUDIO_FOCUS (audio recording is omitted unless explicitly added in a future audio mux track).
 * - Preview surface is optional and can be attached/detached without tearing down encoding.
 * - Splits segments cleanly on keyframes with minimal gap.
 */
class VideoRecorderEngine(
    private val context: Context,
    private val createOutputFile: (isLockedSegment: Boolean) -> File,
    private val onSegmentRotated: (completedFile: File, startTimeMs: Long, nextFile: File) -> Unit,
    private val onError: (String) -> Unit
) {
    private val cameraManager = context.getSystemService(CameraManager::class.java)
    private var bgThread: HandlerThread? = null
    private var bgHandler: Handler? = null

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var mediaCodec: MediaCodec? = null
    private var encoderSurface: Surface? = null
    private var previewSurface: Surface? = null

    private var muxer: MediaMuxer? = null
    private var muxerTrackIndex = -1
    private var muxerStarted = false
    private var currentOutputFile: File? = null
    private var currentSegmentStartMs = 0L
    private var lastSegmentRotateMs = 0L
    private var segmentDurationMs = 120_000L
    private var pendingNextSegmentLocked = false

    private val isRecording = AtomicBoolean(false)
    private val lock = Any()
    private var encoderThread: Thread? = null

    var activeCodecLabel: String = "HEVC"
        private set
    var activeResolutionLabel: String = "1920×1080"
        private set

    fun startRecording(
        settings: AppSettings,
        overrideWidth: Int? = null,
        overrideHeight: Int? = null,
        overrideBitrateMbps: Float? = null,
        initialPreviewSurface: Surface? = null
    ) {
        if (isRecording.getAndSet(true)) return

        val targetWidth = overrideWidth ?: settings.effectiveWidth
        val targetHeight = overrideHeight ?: settings.effectiveHeight
        val targetFps = settings.effectiveFps
        val targetBitrateBps = ((overrideBitrateMbps ?: settings.effectiveBitrateMbps) * 1_000_000f).toInt()
        segmentDurationMs = (settings.segmentDurationMinutes.coerceIn(1, 5)) * 60_000L
        previewSurface = initialPreviewSurface
        activeResolutionLabel = "${targetWidth}×${targetHeight}"

        bgThread = HandlerThread("ReflectionCamThread").apply { start() }
        bgHandler = Handler(bgThread!!.looper)

        val codecResult = createEncoderWithFallback(
            preferredMime = settings.codecChoice.mimeType,
            width = targetWidth,
            height = targetHeight,
            fps = targetFps,
            bitrateBps = targetBitrateBps
        )
        if (codecResult == null) {
            isRecording.set(false)
            onError("No hardware video encoder available for ${targetWidth}×${targetHeight}")
            return
        }

        val (codec, mime) = codecResult
        mediaCodec = codec
        activeCodecLabel = if (mime == MediaFormat.MIMETYPE_VIDEO_HEVC) "HEVC" else "H.264"
        encoderSurface = codec.createInputSurface()
        codec.start()

        val firstFile = createOutputFile(false)
        currentOutputFile = firstFile
        currentSegmentStartMs = System.currentTimeMillis()
        lastSegmentRotateMs = currentSegmentStartMs
        cachedOrientationHint = computeOrientationHint(settings)
        openMuxer(firstFile)

        startEncoderDrainLoop(codec)
        openCamera(settings, targetFps)
    }

    fun markNextSegmentLocked(locked: Boolean = true) {
        pendingNextSegmentLocked = locked
    }

    fun getCurrentSegmentFile(): File? = synchronized(lock) { currentOutputFile }

    fun setPreviewSurface(surface: Surface?) {
        if (previewSurface === surface) return
        previewSurface = surface
        if (isRecording.get() && cameraDevice != null) {
            bgHandler?.post {
                recreateCaptureSession(cameraDevice, targetFpsCached)
            }
        }
    }

    fun forceRotateSegmentNow() {
        lastSegmentRotateMs = 0L
    }

    fun stopRecording(): File? {
        if (!isRecording.getAndSet(false)) return null
        val finalFile: File?
        val finalStartMs: Long

        runCatching { captureSession?.stopRepeating() }
        runCatching { captureSession?.close() }
        captureSession = null

        runCatching { cameraDevice?.close() }
        cameraDevice = null

        runCatching { mediaCodec?.signalEndOfInputStream() }
        runCatching { encoderThread?.join(2000) }
        encoderThread = null

        synchronized(lock) {
            finalFile = currentOutputFile
            finalStartMs = currentSegmentStartMs
            closeMuxer()
            currentOutputFile = null
        }

        runCatching { mediaCodec?.stop() }
        runCatching { mediaCodec?.release() }
        mediaCodec = null

        runCatching { encoderSurface?.release() }
        encoderSurface = null

        runCatching { bgThread?.quitSafely() }
        bgThread = null
        bgHandler = null

        if (finalFile != null && finalFile.exists()) {
            onSegmentRotated(finalFile, finalStartMs, finalFile)
        }
        return finalFile
    }

    private var targetFpsCached = 25
    private var cachedOrientationHint = 0

    @Suppress("DEPRECATION")
    private fun computeOrientationHint(settings: AppSettings): Int {
        val camId = settings.selectedCameraId.takeIf { it.isNotBlank() }
            ?: CameraEnumerator.getDefaultRearCameraId(context)
        val sensorOrientation = runCatching {
            cameraManager?.getCameraCharacteristics(camId)?.get(CameraCharacteristics.SENSOR_ORIENTATION)
        }.getOrNull() ?: 90

        val displayRotation = context.getSystemService(WindowManager::class.java)?.defaultDisplay?.rotation
            ?: Surface.ROTATION_0
        val deviceDegrees = when (displayRotation) {
            Surface.ROTATION_0 -> 0
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        val extraFlip = if (settings.flip180) 180 else 0
        return (sensorOrientation - deviceDegrees + extraFlip + 360) % 360
    }

    @SuppressLint("MissingPermission")
    private fun openCamera(settings: AppSettings, targetFps: Int) {
        targetFpsCached = targetFps
        val manager = cameraManager ?: run {
            onError("CameraManager unavailable")
            stopRecording()
            return
        }
        val cameraId = settings.selectedCameraId.takeIf { it.isNotBlank() }
            ?: CameraEnumerator.getDefaultRearCameraId(context)

        runCatching {
            manager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    cameraDevice = camera
                    recreateCaptureSession(camera, targetFps, settings)
                }

                override fun onDisconnected(camera: CameraDevice) {
                    camera.close()
                    cameraDevice = null
                    if (isRecording.get()) {
                        onError("Camera disconnected")
                        stopRecording()
                    }
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    camera.close()
                    cameraDevice = null
                    if (isRecording.get()) {
                        onError("Camera error code $error")
                        stopRecording()
                    }
                }
            }, bgHandler)
        }.onFailure {
            onError("Failed to open camera: ${it.localizedMessage}")
            stopRecording()
        }
    }

    @Suppress("DEPRECATION")
    private fun recreateCaptureSession(
        camera: CameraDevice?,
        targetFps: Int,
        settings: AppSettings? = null
    ) {
        val cam = camera ?: return
        val encSurf = encoderSurface ?: return
        val targets = mutableListOf(encSurf)
        previewSurface?.takeIf { it.isValid }?.let { targets.add(it) }

        runCatching { captureSession?.close() }
        runCatching {
            cam.createCaptureSession(targets, object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    if (!isRecording.get()) return
                    captureSession = session
                    runCatching {
                        val builder = cam.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                            addTarget(encSurf)
                            previewSurface?.takeIf { it.isValid }?.let { addTarget(it) }
                            set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                            set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                            set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                            set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(targetFps, targetFps))
                            if (settings != null) {
                                set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, settings.exposureBiasSteps)
                                val stab = if (settings.eisEnabled) {
                                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
                                } else {
                                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
                                }
                                set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, stab)
                                val orientationDeg = if (settings.flip180) 180 else 0
                                set(CaptureRequest.JPEG_ORIENTATION, orientationDeg)
                            }
                        }
                        session.setRepeatingRequest(builder.build(), null, bgHandler)
                    }.onFailure {
                        onError("Capture request failed: ${it.localizedMessage}")
                    }
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    onError("Failed to configure camera capture session")
                }
            }, bgHandler)
        }.onFailure {
            onError("Failed to create capture session: ${it.localizedMessage}")
        }
    }

    private fun createEncoderWithFallback(
        preferredMime: String,
        width: Int,
        height: Int,
        fps: Int,
        bitrateBps: Int
    ): Pair<MediaCodec, String>? {
        val candidates = if (preferredMime == VideoCodecChoice.HEVC.mimeType) {
            listOf(MediaFormat.MIMETYPE_VIDEO_HEVC, MediaFormat.MIMETYPE_VIDEO_AVC)
        } else {
            listOf(MediaFormat.MIMETYPE_VIDEO_AVC)
        }

        for (mime in candidates) {
            val encoderName = findHardwareEncoderName(mime) ?: continue
            val result = runCatching {
                val format = MediaFormat.createVideoFormat(mime, width, height).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
                    setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2) // 2-sec GOP for fast segment switching
                    setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
                }
                val codec = MediaCodec.createByCodecName(encoderName)
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                codec to mime
            }.getOrNull()
            if (result != null) return result
        }
        return null
    }

    private fun findHardwareEncoderName(mime: String): String? {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        val matching = list.codecInfos.filter { info ->
            info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
        }
        return matching.firstOrNull { !it.name.contains("OMX.google", ignoreCase = true) && !it.name.contains("c2.android", ignoreCase = true) }?.name
            ?: matching.firstOrNull()?.name
    }

    private fun openMuxer(file: File) {
        muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).apply {
            setOrientationHint(cachedOrientationHint)
        }
        muxerTrackIndex = -1
        muxerStarted = false
    }

    private fun closeMuxer() {
        runCatching {
            if (muxerStarted) {
                muxer?.stop()
            }
        }
        runCatching { muxer?.release() }
        muxer = null
        muxerTrackIndex = -1
        muxerStarted = false
    }

    private fun startEncoderDrainLoop(codec: MediaCodec) {
        encoderThread = Thread({
            val bufferInfo = MediaCodec.BufferInfo()
            var cachedOutputFormat: MediaFormat? = null

            while (isRecording.get()) {
                val outIndex = runCatching { codec.dequeueOutputBuffer(bufferInfo, 10_000L) }
                    .getOrDefault(MediaCodec.INFO_TRY_AGAIN_LATER)

                when {
                    outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        synchronized(lock) {
                            cachedOutputFormat = codec.outputFormat
                            val m = muxer
                            if (m != null && !muxerStarted) {
                                muxerTrackIndex = m.addTrack(cachedOutputFormat!!)
                                m.start()
                                muxerStarted = true
                            }
                        }
                    }
                    outIndex >= 0 -> {
                        val encodedData: ByteBuffer? = runCatching { codec.getOutputBuffer(outIndex) }.getOrNull()
                        if (encodedData != null && bufferInfo.size > 0 && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            val isKeyFrame = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0
                            val now = System.currentTimeMillis()
                            if (isKeyFrame && now - lastSegmentRotateMs >= segmentDurationMs) {
                                val fmt = cachedOutputFormat
                                if (fmt != null) {
                                    rotateSegment(fmt, now)
                                }
                            }
                            synchronized(lock) {
                                val m = muxer
                                if (m != null && muxerStarted && muxerTrackIndex >= 0) {
                                    encodedData.position(bufferInfo.offset)
                                    encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                    runCatching {
                                        m.writeSampleData(muxerTrackIndex, encodedData, bufferInfo)
                                    }
                                }
                            }
                        }
                        runCatching { codec.releaseOutputBuffer(outIndex, false) }
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }
        }, "ReflectionEncoderDrain").apply { start() }
    }

    private fun rotateSegment(outputFormat: MediaFormat, nowMs: Long) {
        val completed: File?
        val completedStartMs: Long
        val nextFile: File
        val nextLocked = pendingNextSegmentLocked
        pendingNextSegmentLocked = false

        synchronized(lock) {
            completed = currentOutputFile
            completedStartMs = currentSegmentStartMs
            closeMuxer()

            nextFile = createOutputFile(nextLocked)
            currentOutputFile = nextFile
            currentSegmentStartMs = nowMs
            lastSegmentRotateMs = nowMs

            runCatching {
                openMuxer(nextFile)
                val m = muxer
                if (m != null) {
                    muxerTrackIndex = m.addTrack(outputFormat)
                    m.start()
                    muxerStarted = true
                }
            }.onFailure {
                onError("Muxer rotation failed: ${it.localizedMessage}")
            }
        }

        if (completed != null) {
            onSegmentRotated(completed, completedStartMs, nextFile)
        }
    }
}
