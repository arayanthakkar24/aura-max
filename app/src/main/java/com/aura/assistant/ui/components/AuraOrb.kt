package com.aura.assistant.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aura.assistant.ui.theme.AuraColors
import com.aura.assistant.voice.VoiceState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animated layered electric-blue Aura core orb reacting to voice & AI state.
 */
@Composable
fun AuraOrb(
    state: VoiceState,
    rmsLevel: Float,
    modifier: Modifier = Modifier,
    size: Dp = 156.dp,
    onClick: () -> Unit = {},
) {
    val transition = rememberInfiniteTransition(label = "aura_orb")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    VoiceState.PROCESSING -> 2400
                    VoiceState.LISTENING -> 4200
                    VoiceState.SPEAKING -> 3600
                    else -> 12000
                },
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "spin",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    VoiceState.LISTENING, VoiceState.SPEAKING -> 850
                    VoiceState.PROCESSING -> 1100
                    else -> 2600
                },
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    val coreColor = when (state) {
        VoiceState.LISTENING -> AuraColors.CyanGlow
        VoiceState.PROCESSING -> Color(0xFF5FA8FF)
        VoiceState.SPEAKING -> Color(0xFF00D4FF)
        VoiceState.INTERRUPTED -> AuraColors.Warning
        VoiceState.IDLE, VoiceState.RESUMING, VoiceState.COMPLETED -> AuraColors.ElectricBlue
    }

    val interaction = remember { MutableInteractionSource() }

    Canvas(
        modifier = modifier
            .size(size)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val baseR = this.size.minDimension / 2f
        val energy = (pulse + rmsLevel * 0.14f).coerceIn(0.88f, 1.2f)

        // Outer ambient halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(coreColor.copy(alpha = 0.34f), Color.Transparent),
                center = center,
                radius = baseR * 0.98f * energy,
            ),
            radius = baseR * 0.98f * energy,
            center = center,
        )

        // Rotating segmented holographic ring 1
        rotate(degrees = spin, pivot = center) {
            val r1 = baseR * 0.80f
            val topLeft = Offset(center.x - r1, center.y - r1)
            val arcSize = Size(r1 * 2, r1 * 2)
            drawArc(
                color = coreColor.copy(alpha = 0.68f),
                startAngle = 0f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 3.2f, cap = StrokeCap.Round),
            )
            drawArc(
                color = AuraColors.IndigoAccent.copy(alpha = 0.6f),
                startAngle = 160f,
                sweepAngle = 80f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 2.4f, cap = StrokeCap.Round),
            )
            drawArc(
                color = AuraColors.CyanGlow.copy(alpha = 0.55f),
                startAngle = 270f,
                sweepAngle = 55f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 2.0f, cap = StrokeCap.Round),
            )
        }

        // Counter-rotating ring 2
        rotate(degrees = -spin * 1.35f, pivot = center) {
            val r2 = baseR * 0.66f
            val topLeft = Offset(center.x - r2, center.y - r2)
            val arcSize = Size(r2 * 2, r2 * 2)
            drawArc(
                color = Color(0xAA8FE8FF),
                startAngle = 30f,
                sweepAngle = 130f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 2.0f, cap = StrokeCap.Round),
            )
            drawArc(
                color = coreColor.copy(alpha = 0.4f),
                startAngle = 210f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 1.6f, cap = StrokeCap.Round),
            )
        }

        // Subtle orbital dots
        val orbitR = baseR * 0.74f
        for (i in 0 until 6) {
            val angle = ((spin + i * 60f) * PI / 180.0)
            val px = center.x + (cos(angle) * orbitR).toFloat()
            val py = center.y + (sin(angle) * orbitR).toFloat()
            drawCircle(
                color = AuraColors.CyanGlow.copy(alpha = if (i % 2 == 0) 0.75f else 0.35f),
                radius = if (i % 2 == 0) 3.5f else 2.2f,
                center = Offset(px, py),
            )
        }

        // Inner luminous energy sphere
        val coreR = baseR * 0.46f * pulse
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFE6FAFF),
                    coreColor.copy(alpha = 0.92f),
                    AuraColors.IndigoAccent.copy(alpha = 0.55f),
                    Color(0x00050A14),
                ),
                center = Offset(center.x - coreR * 0.16f, center.y - coreR * 0.16f),
                radius = coreR * 1.15f,
            ),
            radius = coreR,
            center = center,
        )
    }
}

/** Compact animated audio waveform shown while listening or speaking. */
@Composable
fun AuraWaveform(
    active: Boolean,
    level: Float,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)),
        label = "phase",
    )
    Canvas(modifier = modifier) {
        val bars = 18
        val step = size.width / bars
        val midY = size.height / 2f
        val amp = if (active) (0.28f + level * 0.65f) else 0.12f
        for (i in 0 until bars) {
            val h = (size.height * 0.45f * amp * (0.45f + 0.55f * kotlin.math.abs(sin(phase + i * 0.55f))))
                .coerceAtLeast(3f)
            val x = i * step + step / 2f
            drawLine(
                color = if (active) AuraColors.CyanGlow else AuraColors.ElectricBlue.copy(alpha = 0.35f),
                start = Offset(x, midY - h),
                end = Offset(x, midY + h),
                strokeWidth = 4f,
                cap = StrokeCap.Round,
            )
        }
    }
}
