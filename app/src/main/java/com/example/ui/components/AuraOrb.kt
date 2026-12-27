package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.OrbState
import com.example.ui.theme.AuroraMagenta
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.IrisViolet
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animated iridescent AI voice orb inspired by Apple Siri.
 * Reacts smoothly to IDLE, LISTENING (real RMS amplitude), THINKING, SPEAKING, and ERROR states.
 */
@Composable
fun AuraOrb(
    state: OrbState,
    amplitude: Float = 0f,
    size: Dp = 200.dp,
    onClick: (() -> Unit)? = null,
    contentDescriptionText: String = "Aura voice orb"
) {
    val infinite = rememberInfiniteTransition(label = "aura_orb_transition")

    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    OrbState.THINKING -> 1800
                    OrbState.SPEAKING -> 2400
                    OrbState.LISTENING -> 3000
                    else -> 5800
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_phase"
    )

    val breathe by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (state == OrbState.SPEAKING || state == OrbState.LISTENING) 900 else 2800,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_breathe"
    )

    val smoothAmp by animateFloatAsState(
        targetValue = amplitude.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "orb_amp"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val boxModifier = Modifier
        .size(size)
        .semantics { contentDescription = contentDescriptionText }
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                )
            } else Modifier
        )

    val primaryColor = when (state) {
        OrbState.ERROR -> CoralError
        OrbState.LISTENING -> CyanGlow
        OrbState.THINKING -> IrisViolet
        OrbState.SPEAKING -> AuroraMagenta
        OrbState.IDLE -> CyanPulse
    }

    val secondaryColor = when (state) {
        OrbState.ERROR -> AuroraMagenta
        OrbState.LISTENING -> CyanPulse
        OrbState.THINKING -> CyanPulse
        OrbState.SPEAKING -> CyanGlow
        OrbState.IDLE -> IrisViolet
    }

    val tertiaryColor = when (state) {
        OrbState.ERROR -> Color(0xFFFFA3A3)
        else -> AuroraMagenta
    }

    Box(modifier = boxModifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = kotlin.math.min(this.size.width, this.size.height)
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val ampBoost = if (state == OrbState.LISTENING) smoothAmp * 0.14f else 0f
            val baseRadius = minDim * (0.28f * breathe + ampBoost)

            // 1. Soft atmospheric radial halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = if (state == OrbState.IDLE) 0.34f else 0.55f),
                        secondaryColor.copy(alpha = 0.22f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = minDim * 0.52f
                ),
                radius = minDim * 0.52f,
                center = center
            )

            // 2. Reactive expanding sound-wave rings while LISTENING / SPEAKING
            if (state == OrbState.LISTENING || state == OrbState.SPEAKING) {
                val ringCount = 3
                for (i in 0 until ringCount) {
                    val progress = ((phase / (2f * PI).toFloat()) + i.toFloat() / ringCount) % 1f
                    val ringRadius = baseRadius * (1.05f + progress * (0.58f + smoothAmp * 0.25f))
                    val ringAlpha = (1f - progress) * (if (state == OrbState.SPEAKING) 0.45f else 0.5f)
                    drawCircle(
                        color = if (i % 2 == 0) CyanGlow.copy(alpha = ringAlpha) else tertiaryColor.copy(alpha = ringAlpha),
                        radius = ringRadius,
                        center = center,
                        style = Stroke(width = 2.2f.dp.toPx())
                    )
                }
            }

            // 3. Outer glowing orb glass shell
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        secondaryColor.copy(alpha = 0.72f),
                        primaryColor.copy(alpha = 0.65f),
                        tertiaryColor.copy(alpha = 0.58f)
                    ),
                    start = Offset(center.x - baseRadius, center.y - baseRadius),
                    end = Offset(center.x + baseRadius, center.y + baseRadius)
                ),
                radius = baseRadius * 1.15f,
                center = center,
                alpha = 0.52f
            )

            // 4. Intertwining iridescent light ribbons
            val ribbonCount = if (state == OrbState.THINKING) 5 else 4
            for (r in 0 until ribbonCount) {
                val deg = ((phase * 180f / PI.toFloat()) * (if (r % 2 == 0) 1f else -1f)) + r * (180f / ribbonCount)
                val waveAmp = baseRadius * when (state) {
                    OrbState.SPEAKING -> 0.30f + 0.14f * sin(phase * 3f + r)
                    OrbState.LISTENING -> 0.22f + smoothAmp * 0.30f
                    OrbState.THINKING -> 0.26f
                    else -> 0.14f
                }
                rotate(degrees = deg, pivot = center) {
                    val path = Path()
                    val steps = 48
                    for (s in 0..steps) {
                        val t = s.toFloat() / steps.toFloat()
                        val angle = t * 2f * PI.toFloat()
                        val wobble = sin(angle * (2 + r % 2) + phase * (1.5f + r * 0.3f)) * waveAmp * 0.45f
                        val rx = baseRadius * (0.94f + 0.12f * cos(phase + r)) + wobble
                        val ry = baseRadius * (0.58f + 0.24f * sin(phase * 1.2f + r))
                        val x = center.x + cos(angle) * rx
                        val y = center.y + sin(angle) * ry
                        if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    path.close()
                    val ribbonBrush = Brush.sweepGradient(
                        colors = listOf(
                            CyanGlow.copy(alpha = 0.90f),
                            secondaryColor.copy(alpha = 0.85f),
                            tertiaryColor.copy(alpha = 0.88f),
                            CyanGlow.copy(alpha = 0.90f)
                        ),
                        center = center
                    )
                    drawPath(
                        path = path,
                        brush = ribbonBrush,
                        style = Stroke(width = (3.6f - r * 0.35f).coerceAtLeast(1.8f).dp.toPx(), cap = StrokeCap.Round),
                        blendMode = BlendMode.Screen
                    )
                }
            }

            // 5. Inner bright specular core sphere
            val coreRadius = baseRadius * (0.62f + if (state == OrbState.SPEAKING) 0.08f * sin(phase * 4f) else 0f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.92f),
                        CyanGlow.copy(alpha = 0.78f),
                        secondaryColor.copy(alpha = 0.55f),
                        Color.Transparent
                    ),
                    center = Offset(center.x - coreRadius * 0.22f, center.y - coreRadius * 0.24f),
                    radius = coreRadius * 1.15f
                ),
                radius = coreRadius,
                center = center
            )

            // 6. Subtle crystalline rim ring
            drawCircle(
                color = Color.White.copy(alpha = 0.28f),
                radius = baseRadius * 1.14f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }
    }
}
