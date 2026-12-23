package com.jarvis.ai

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.sin

/** Ringing, or already answered. */
enum class CallMode {
    RINGING,
    ACTIVE
}

private val CallBlack = Color(0xFF02070C)
private val CallIce = Color(0xFFD9F6FF)
private val CallSteel = Color(0xFF2E7C96)
private val CallGold = Color(0xFFFFC169)
private val CallRed = Color(0xFFFF5C5C)
private val CallGreen = Color(0xFF3BD98A)

/**
 * The call screen: who is calling, why, a live waveform and the buttons.
 *
 * The same composable is the ring screen ([CallMode.RINGING]) and the screen
 * shown while the call is up ([CallMode.ACTIVE]), so answering does not swap
 * to a different looking screen.
 */
@Composable
fun JarvisCallScreen(
    mode: CallMode,
    caller: String,
    reason: String,
    muted: Boolean,
    speaker: Boolean,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onEnd: () -> Unit
) {

    val transition = rememberInfiniteTransition(label = "call")

    val wave by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.2831855f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave"
    )

    val pulse by transition.animateFloat(
        initialValue = 0.82f,
        targetValue = 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val accent = when {
        mode == CallMode.RINGING -> CallGold
        muted -> CallSteel
        else -> CallIce
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF04121C), CallBlack, Color.Black)
                )
            )
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 26.dp, vertical = 42.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            Text(
                text = if (mode == CallMode.RINGING) {
                    "INCOMING LINK // جارفيس بيرن"
                } else {
                    "VOICE LINK ACTIVE // الخط مفتوح"
                },
                color = accent.copy(alpha = 0.75f),
                fontSize = 10.sp,
                letterSpacing = 3.sp,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(38.dp))

            // The arc-reactor style ring, breathing while the call is up.
            Canvas(modifier = Modifier.size(210.dp)) {

                val radius = size.minDimension / 2f

                drawCircle(
                    color = accent.copy(alpha = 0.10f),
                    radius = radius * pulse
                )

                drawCircle(
                    color = accent.copy(alpha = 0.35f),
                    radius = radius * 0.78f,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 2f
                    )
                )

                drawCircle(
                    color = accent.copy(alpha = 0.18f),
                    radius = radius * 0.60f,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 1f
                    )
                )

                drawCircle(
                    color = accent.copy(alpha = 0.55f),
                    radius = radius * 0.30f * pulse
                )
            }

            Spacer(modifier = Modifier.height(30.dp))

            Text(
                text = caller,
                color = CallIce,
                fontSize = 34.sp,
                letterSpacing = 2.sp,
                fontWeight = FontWeight.Light,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = reason.ifBlank {
                    if (mode == CallMode.RINGING) "مكالمة واردة" else "معاك"
                },
                color = CallIce.copy(alpha = 0.65f),
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(28.dp))

            // The waveform: bars that move while the line is open.
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
            ) {

                val bars = 27
                val gap = size.width / bars

                for (index in 0 until bars) {

                    val phase = wave + index * 0.55f

                    val amplitude = if (mode == CallMode.ACTIVE && !muted) {
                        0.18f + 0.82f * abs(sin(phase))
                    } else {
                        0.10f + 0.20f * abs(sin(phase))
                    }

                    val height = size.height * amplitude

                    val x = gap * index + gap / 2f

                    drawLine(
                        color = accent.copy(alpha = 0.35f + 0.55f * amplitude),
                        start = Offset(x, size.height / 2f - height / 2f),
                        end = Offset(x, size.height / 2f + height / 2f),
                        strokeWidth = 3f,
                        cap = StrokeCap.Round
                    )
                }
            }

            Spacer(modifier = Modifier.height(26.dp))

            if (mode == CallMode.RINGING) {

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {

                    CallButton(
                        label = "ارفض",
                        sub = "DECLINE",
                        color = CallRed,
                        onClick = onDecline
                    )

                    CallButton(
                        label = "رد",
                        sub = "ANSWER",
                        color = CallGreen,
                        onClick = onAnswer
                    )
                }
            } else {

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {

                    CallButton(
                        label = if (muted) "الميك مكتوم" else "كتم الميك",
                        sub = "MUTE",
                        color = if (muted) CallGold else CallSteel,
                        onClick = onToggleMute
                    )

                    CallButton(
                        label = if (speaker) "السماعة شغالة" else "السماعة",
                        sub = "SPEAKER",
                        color = if (speaker) CallGold else CallSteel,
                        onClick = onToggleSpeaker
                    )

                    CallButton(
                        label = "اقفل",
                        sub = "END",
                        color = CallRed,
                        onClick = onEnd
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = if (mode == CallMode.RINGING) {
                    "المكالمة دي من التطبيق نفسه، مش مكالمة تليفون"
                } else {
                    "اتكلم عادي، جارفيس سامعك"
                },
                color = CallSteel,
                fontSize = 9.sp,
                letterSpacing = 1.sp,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun CallButton(
    label: String,
    sub: String,
    color: Color,
    onClick: () -> Unit
) {

    Column(horizontalAlignment = Alignment.CenterHorizontally) {

        Box(
            modifier = Modifier
                .size(78.dp)
                .background(color.copy(alpha = 0.20f), CircleShape)
                .clickable { onClick() },
            contentAlignment = Alignment.Center
        ) {

            Text(
                text = label,
                color = color,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = sub,
            color = color.copy(alpha = 0.6f),
            fontSize = 8.sp,
            letterSpacing = 2.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}
