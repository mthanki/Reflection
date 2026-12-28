package com.reflection.dashcam.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

private const val PREVIEW_BUF_W = 1280
private const val PREVIEW_BUF_H = 720

/**
 * Standalone Camera2 live preview with proper display-rotation matrix transform
 * and uncropped fit scaling so 100% of the recorded frame is visible.
 */
@Composable
fun StandaloneCameraPreview(
    cameraId: String,
    flip180: Boolean,
    showFramingGuide: Boolean,
    use43Aspect: Boolean = true,
    modifier: Modifier = Modifier
) {
    val bufW = 1280
    val bufH = if (use43Aspect) 960 else 720
    val context = LocalContext.current
    var errorText by remember { mutableStateOf<String?>(null) }
    val controller = remember(cameraId) { PreviewCameraController(context, cameraId) { errorText = it } }

    DisposableEffect(cameraId) {
        onDispose {
            controller.close()
        }
    }

    Box(modifier = modifier.background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                            surface.setDefaultBufferSize(bufW, bufH)
                            applyPreviewTransform(this@apply, width, height, bufW, bufH, flip180)
                            controller.openWithSurface(Surface(surface))
                        }

                        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                            applyPreviewTransform(this@apply, width, height, bufW, bufH, flip180)
                        }

                        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                            controller.close()
                            return true
                        }

                        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
                    }
                }
            },
            update = { view ->
                if (view.isAvailable && view.width > 0 && view.height > 0) {
                    view.surfaceTexture?.setDefaultBufferSize(bufW, bufH)
                    applyPreviewTransform(view, view.width, view.height, bufW, bufH, flip180)
                    val st = view.surfaceTexture
                    if (st != null && !controller.isOpen) {
                        controller.openWithSurface(Surface(st))
                    }
                }
            }
        )

        if (showFramingGuide) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                drawLine(
                    color = Color(0xAA0EA5E9),
                    start = Offset(0f, size.height * 0.45f),
                    end = Offset(size.width, size.height * 0.45f),
                    strokeWidth = 2f,
                    pathEffect = dash
                )
                drawLine(
                    color = Color(0x66FFFFFF),
                    start = Offset(size.width * 0.5f, 0f),
                    end = Offset(size.width * 0.5f, size.height),
                    strokeWidth = 1.5f,
                    pathEffect = dash
                )
                drawLine(
                    color = Color(0x99F59E0B),
                    start = Offset(0f, size.height * 0.80f),
                    end = Offset(size.width, size.height * 0.80f),
                    strokeWidth = 2f,
                    pathEffect = dash
                )
            }
            Text(
                text = "Align horizon on blue line • Keep hood below amber line",
                color = Color(0xDDFFFFFF),
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .background(Color(0x88000000))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        errorText?.let { msg ->
            Text(
                text = msg,
                color = Color(0xFFFECACA),
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xAA000000))
                    .padding(12.dp)
            )
        }
    }
}

private fun applyPreviewTransform(
    textureView: TextureView,
    viewWidth: Int,
    viewHeight: Int,
    bufW: Int,
    bufH: Int,
    flip180: Boolean
) {
    if (viewWidth == 0 || viewHeight == 0) return

    val rotation = @Suppress("DEPRECATION")
    (textureView.display?.rotation
        ?: (textureView.context.getSystemService(WindowManager::class.java)?.defaultDisplay?.rotation)
        ?: Surface.ROTATION_0)

    val matrix = Matrix()
    val viewRect = RectF(0f, 0f, viewWidth.toFloat(), viewHeight.toFloat())
    val bufferRect = RectF(0f, 0f, bufH.toFloat(), bufW.toFloat())
    val centerX = viewRect.centerX()
    val centerY = viewRect.centerY()

    if (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270) {
        bufferRect.offset(centerX - bufferRect.centerX(), centerY - bufferRect.centerY())
        matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
        // Use minOf so the full uncropped sensor frame fits inside the preview box
        val scale = minOf(
            viewHeight.toFloat() / bufH.toFloat(),
            viewWidth.toFloat() / bufW.toFloat()
        )
        matrix.postScale(scale, scale, centerX, centerY)
        val angle = 90f * (rotation - 2)
        matrix.postRotate(angle, centerX, centerY)
    } else if (rotation == Surface.ROTATION_180) {
        matrix.postRotate(180f, centerX, centerY)
    }

    if (flip180) {
        matrix.postRotate(180f, centerX, centerY)
    }

    textureView.setTransform(matrix)
}

private class PreviewCameraController(
    private val context: Context,
    private val cameraId: String,
    private val onError: (String?) -> Unit
) {
    private val manager = context.getSystemService(CameraManager::class.java)
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var surface: Surface? = null

    @Volatile
    var isOpen: Boolean = false
        private set

    @SuppressLint("MissingPermission")
    fun openWithSurface(targetSurface: Surface) {
        if (cameraId.isBlank() || manager == null) return
        close()
        surface = targetSurface
        thread = HandlerThread("PreviewThread-$cameraId").apply { start() }
        handler = Handler(thread!!.looper)
        onError(null)
        isOpen = true

        runCatching {
            manager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    device = camera
                    startPreview(camera, targetSurface)
                }

                override fun onDisconnected(camera: CameraDevice) {
                    camera.close()
                    isOpen = false
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    camera.close()
                    isOpen = false
                    onError("Camera $cameraId unavailable (code $error)")
                }
            }, handler)
        }.onFailure {
            isOpen = false
            onError("Grant Camera permission to preview lens")
        }
    }

    @Suppress("DEPRECATION")
    private fun startPreview(camera: CameraDevice, targetSurface: Surface) {
        runCatching {
            camera.createCaptureSession(listOf(targetSurface), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    session = s
                    runCatching {
                        val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                            addTarget(targetSurface)
                            set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                        }
                        s.setRepeatingRequest(req.build(), null, handler)
                    }
                }

                override fun onConfigureFailed(s: CameraCaptureSession) {
                    onError("Preview configuration failed for lens $cameraId")
                }
            }, handler)
        }
    }

    fun close() {
        isOpen = false
        runCatching { session?.stopRepeating() }
        runCatching { session?.close() }
        session = null
        runCatching { device?.close() }
        device = null
        runCatching { surface?.release() }
        surface = null
        runCatching { thread?.quitSafely() }
        thread = null
        handler = null
    }
}
