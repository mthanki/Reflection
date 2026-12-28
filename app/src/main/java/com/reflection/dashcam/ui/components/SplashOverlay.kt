package com.reflection.dashcam.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Polished vector/SVG-style animated splash overlay on matching Material 3 Ocean Blue dark surface.
 * Eliminates harsh white launch flashes and gently animates aperture arcs + radar pulse.
 */
@Composable
fun SplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit
) {
    val scale = remember { Animatable(0.75f) }
    val contentAlpha = remember { Animatable(0f) }

    val infinite = rememberInfiniteTransition(label = "splashLoop")
    val spin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "apertureSpin"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radarPulse"
    )

    LaunchedEffect(Unit) {
        launch {
            contentAlpha.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        }
        launch {
            scale.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        }
        delay(1250L)
        onFinished()
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(320))
    ) {
        val colors = MaterialTheme.colorScheme
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = contentAlpha.value
                    scaleX = scale.value
                    scaleY = scale.value
                }
            ) {
                Canvas(modifier = Modifier.size(164.dp)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val baseR = size.minDimension * 0.28f

                    // Expanding subtle radar ring
                    drawCircle(
                        color = colors.primary.copy(alpha = (1f - pulse) * 0.35f),
                        radius = baseR + pulse * (size.minDimension * 0.24f),
                        center = center,
                        style = Stroke(width = 3.dp.toPx())
                    )

                    // Outer dark ocean container ring
                    drawCircle(
                        color = colors.primaryContainer,
                        radius = baseR * 1.18f,
                        center = center
                    )

                    // Rotating SVG-like aperture arc blades
                    rotate(degrees = spin, pivot = center) {
                        val arcSize = Size(baseR * 1.85f, baseR * 1.85f)
                        val arcTopLeft = Offset(
                            center.x - arcSize.width / 2f,
                            center.y - arcSize.height / 2f
                        )
                        for (i in 0 until 3) {
                            drawArc(
                                color = if (i == 0) colors.primary else colors.secondary,
                                startAngle = i * 120f + 18f,
                                sweepAngle = 68f,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }

                    // Inner dark lens barrel
                    drawCircle(
                        color = colors.background,
                        radius = baseR * 0.78f,
                        center = center
                    )

                    // Glowing ocean-blue glass lens core
                    drawCircle(
                        color = colors.primary,
                        radius = baseR * 0.44f,
                        center = center
                    )

                    // Specular glint dot
                    drawCircle(
                        color = Color.White.copy(alpha = 0.75f),
                        radius = baseR * 0.13f,
                        center = Offset(center.x - baseR * 0.14f, center.y - baseR * 0.14f)
                    )
                }

                Spacer(Modifier.height(18.dp))
                Text(
                    text = "Reflection",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                    letterSpacing = 0.5.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Smart Dashcam",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primary
                )
            }
        }
    }
}
