package com.dora.companion.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dora.companion.core.AgentPhase
import com.dora.companion.core.EmotionType
import com.dora.companion.voice.VoiceState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Original futuristic blue-and-white DORA companion avatar rendered with lightweight Compose Canvas.
 * No copyrighted assets or heavy Lottie/GIF memory footprint — smooth even on 3 GB RAM devices.
 * Expresses all 8 emotional states plus live listening, thinking, and speaking states.
 */
@Composable
fun DoraAvatar(
    emotion: EmotionType,
    voiceState: VoiceState = VoiceState.IDLE,
    agentPhase: AgentPhase = AgentPhase.IDLE,
    audioLevel: Float = 0f,
    liteMode: Boolean = true,
    size: Dp = 72.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "dora_avatar")
    val breath by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (liteMode) 3000 else 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )
    val orbit by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit"
    )

    val eyeAccent = when (emotion) {
        EmotionType.HAPPINESS -> Color(0xFF4FC3F7)
        EmotionType.EXCITEMENT -> Color(0xFF29B6F6)
        EmotionType.CURIOSITY -> Color(0xFF4DD0E1)
        EmotionType.AFFECTION -> Color(0xFF80DEEA)
        EmotionType.SADNESS -> Color(0xFF90CAF9)
        EmotionType.FRUSTRATION -> Color(0xFFFFB74D)
        EmotionType.CONFIDENCE -> Color(0xFF26C6DA)
        EmotionType.SURPRISE -> Color(0xFF81D4FA)
    }

    val isThinking = agentPhase in listOf(AgentPhase.UNDERSTANDING, AgentPhase.PLANNING, AgentPhase.EXECUTING, AgentPhase.VERIFYING, AgentPhase.RECOVERING)
    val isListening = voiceState == VoiceState.LISTENING
    val isSpeaking = voiceState == VoiceState.SPEAKING

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val floatOffset = (breath - 0.5f) * h * 0.04f

        // Outer ambient halo / listening soundwave pulse
        val pulseBoost = if (isListening) audioLevel * w * 0.12f else breath * w * 0.04f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    (if (isListening) Color(0xFF29B6F6) else eyeAccent).copy(alpha = if (isListening) 0.42f else 0.22f),
                    Color.Transparent
                ),
                center = Offset(cx, cy + floatOffset),
                radius = w * 0.50f + pulseBoost
            ),
            radius = w * 0.50f + pulseBoost,
            center = Offset(cx, cy + floatOffset)
        )

        // Thinking / Executing orbiting indicator dot
        if (isThinking) {
            val r = w * 0.44f
            for (i in 0 until 3) {
                val a = orbit + i * (2f * PI / 3f).toFloat()
                drawCircle(
                    color = eyeAccent.copy(alpha = 0.85f),
                    radius = w * 0.032f,
                    center = Offset(cx + cos(a) * r, cy + floatOffset + sin(a) * r)
                )
            }
        }

        // Top sensor antenna
        val antTop = Offset(cx, cy - h * 0.40f + floatOffset)
        val antBase = Offset(cx, cy - h * 0.26f + floatOffset)
        drawLine(
            color = Color(0xFFE3F2FD),
            start = antBase,
            end = antTop,
            strokeWidth = w * 0.045f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = if (isListening) Color(0xFF4DD0E1) else Color(0xFF29B6F6),
            radius = w * (0.055f + if (isListening) audioLevel * 0.025f else 0f),
            center = antTop
        )

        // Side ear-audio pods
        val podW = w * 0.09f
        val podH = h * 0.22f
        val podY = cy - podH / 2f + floatOffset
        drawRoundRect(
            color = Color(0xFF1E88E5),
            topLeft = Offset(cx - w * 0.41f, podY),
            size = Size(podW, podH),
            cornerRadius = CornerRadius(podW, podW)
        )
        drawRoundRect(
            color = Color(0xFF1E88E5),
            topLeft = Offset(cx + w * 0.32f, podY),
            size = Size(podW, podH),
            cornerRadius = CornerRadius(podW, podW)
        )

        // Original rounded white companion pod shell
        val bodyW = w * 0.68f
        val bodyH = h * 0.60f
        val bodyLeft = cx - bodyW / 2f
        val bodyTop = cy - bodyH / 2f + floatOffset + h * 0.02f
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFDCEEFF))
            ),
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(w * 0.24f, w * 0.24f)
        )
        drawRoundRect(
            color = Color(0xFF90CAF9).copy(alpha = 0.65f),
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(w * 0.24f, w * 0.24f),
            style = Stroke(width = w * 0.02f)
        )

        // Inner dark futuristic visor screen
        val visorW = bodyW * 0.80f
        val visorH = bodyH * 0.64f
        val visorLeft = cx - visorW / 2f
        val visorTop = bodyTop + bodyH * 0.17f
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF0A1E38), Color(0xFF102E54))
            ),
            topLeft = Offset(visorLeft, visorTop),
            size = Size(visorW, visorH),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
        )

        // Eyes & Mouth based on emotional state
        val eyeY = visorTop + visorH * 0.42f + if (emotion == EmotionType.CURIOSITY) -h * 0.01f else 0f
        val leftEyeX = cx - visorW * 0.22f
        val rightEyeX = cx + visorW * 0.22f
        val eyeRadius = w * 0.068f
        val blinkClosed = !liteMode && breath > 0.96f && !isListening && !isSpeaking

        when {
            blinkClosed || emotion == EmotionType.HAPPINESS || emotion == EmotionType.AFFECTION -> {
                // Warm curved smiling arcs
                val arcStroke = Stroke(width = w * 0.036f, cap = StrokeCap.Round)
                drawArc(
                    color = eyeAccent,
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(leftEyeX - eyeRadius, eyeY - eyeRadius * 0.7f),
                    size = Size(eyeRadius * 2f, eyeRadius * 1.8f),
                    style = arcStroke
                )
                drawArc(
                    color = eyeAccent,
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(rightEyeX - eyeRadius, eyeY - eyeRadius * 0.7f),
                    size = Size(eyeRadius * 2f, eyeRadius * 1.8f),
                    style = arcStroke
                )
                if (emotion == EmotionType.AFFECTION) {
                    drawCircle(Color(0xFF80DEEA).copy(alpha = 0.35f), eyeRadius * 0.8f, Offset(leftEyeX - eyeRadius * 0.8f, eyeY + eyeRadius * 1.0f))
                    drawCircle(Color(0xFF80DEEA).copy(alpha = 0.35f), eyeRadius * 0.8f, Offset(rightEyeX + eyeRadius * 0.8f, eyeY + eyeRadius * 1.0f))
                }
            }
            emotion == EmotionType.SURPRISE -> {
                drawCircle(eyeAccent, eyeRadius * 1.15f, Offset(leftEyeX, eyeY), style = Stroke(w * 0.028f))
                drawCircle(eyeAccent, eyeRadius * 1.15f, Offset(rightEyeX, eyeY), style = Stroke(w * 0.028f))
                drawCircle(Color.White, eyeRadius * 0.4f, Offset(leftEyeX, eyeY))
                drawCircle(Color.White, eyeRadius * 0.4f, Offset(rightEyeX, eyeY))
            }
            emotion == EmotionType.FRUSTRATION -> {
                // Determined angled brows
                drawCircle(eyeAccent, eyeRadius * 0.78f, Offset(leftEyeX, eyeY + eyeRadius * 0.2f))
                drawCircle(eyeAccent, eyeRadius * 0.78f, Offset(rightEyeX, eyeY + eyeRadius * 0.2f))
                drawLine(Color(0xFFFFB74D), Offset(leftEyeX - eyeRadius, eyeY - eyeRadius * 0.7f), Offset(leftEyeX + eyeRadius * 0.7f, eyeY - eyeRadius * 0.1f), w * 0.032f, StrokeCap.Round)
                drawLine(Color(0xFFFFB74D), Offset(rightEyeX + eyeRadius, eyeY - eyeRadius * 0.7f), Offset(rightEyeX - eyeRadius * 0.7f, eyeY - eyeRadius * 0.1f), w * 0.032f, StrokeCap.Round)
            }
            emotion == EmotionType.SADNESS -> {
                val arcStroke = Stroke(width = w * 0.032f, cap = StrokeCap.Round)
                drawArc(eyeAccent, 20f, 140f, false, Offset(leftEyeX - eyeRadius, eyeY - eyeRadius * 0.5f), Size(eyeRadius * 2f, eyeRadius * 1.6f), style = arcStroke)
                drawArc(eyeAccent, 20f, 140f, false, Offset(rightEyeX - eyeRadius, eyeY - eyeRadius * 0.5f), Size(eyeRadius * 2f, eyeRadius * 1.6f), style = arcStroke)
            }
            else -> {
                // Friendly glowing eyes with subtle curiosity tilt & crisp highlight
                val gazeShift = if (emotion == EmotionType.CURIOSITY) (breath - 0.5f) * w * 0.03f else 0f
                drawCircle(eyeAccent, eyeRadius, Offset(leftEyeX + gazeShift, eyeY))
                drawCircle(eyeAccent, eyeRadius * (if (emotion == EmotionType.CURIOSITY) 1.12f else 1f), Offset(rightEyeX + gazeShift, eyeY))
                drawCircle(Color.White, eyeRadius * 0.34f, Offset(leftEyeX + gazeShift + eyeRadius * 0.25f, eyeY - eyeRadius * 0.28f))
                drawCircle(Color.White, eyeRadius * 0.34f, Offset(rightEyeX + gazeShift + eyeRadius * 0.25f, eyeY - eyeRadius * 0.28f))
            }
        }

        // Expressive mouth / speaking wave
        val mouthY = visorTop + visorH * 0.74f
        if (isSpeaking) {
            val waveAmp = h * (0.025f + breath * 0.035f)
            val path = Path().apply {
                moveTo(cx - visorW * 0.22f, mouthY)
                quadraticTo(cx - visorW * 0.10f, mouthY - waveAmp, cx, mouthY)
                quadraticTo(cx + visorW * 0.10f, mouthY + waveAmp, cx + visorW * 0.22f, mouthY)
            }
            drawPath(path, eyeAccent, style = Stroke(width = w * 0.03f, cap = StrokeCap.Round))
        } else if (emotion == EmotionType.SADNESS) {
            val path = Path().apply {
                moveTo(cx - visorW * 0.14f, mouthY + h * 0.015f)
                quadraticTo(cx, mouthY - h * 0.03f, cx + visorW * 0.14f, mouthY + h * 0.015f)
            }
            drawPath(path, eyeAccent.copy(alpha = 0.85f), style = Stroke(width = w * 0.028f, cap = StrokeCap.Round))
        } else if (emotion == EmotionType.SURPRISE) {
            drawCircle(eyeAccent, w * 0.038f, Offset(cx, mouthY), style = Stroke(w * 0.026f))
        } else {
            val smileDepth = if (emotion == EmotionType.EXCITEMENT || emotion == EmotionType.HAPPINESS) h * 0.055f else h * 0.032f
            val path = Path().apply {
                moveTo(cx - visorW * 0.16f, mouthY - smileDepth * 0.25f)
                quadraticTo(cx, mouthY + smileDepth, cx + visorW * 0.16f, mouthY - smileDepth * 0.25f)
            }
            drawPath(path, eyeAccent, style = Stroke(width = w * 0.028f, cap = StrokeCap.Round))
        }
    }
}
