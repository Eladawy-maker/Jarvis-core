package com.jarvis.ai

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/* =================================
   J.A.R.V.I.S  HUD
   Iron-Man style heads-up display: arc reactor core, instrument
   rings, radar sweep, holographic chrome.
================================= */

private val HudCyan = Color(0xFF5FE3FF)
private val HudIce = Color(0xFFD9F6FF)
private val HudSteel = Color(0xFF2E7C96)
private val HudGold = Color(0xFFFFC169)
private val HudBlack = Color(0xFF030C14)

@Composable
fun JarvisHudScreen(
    state: JarvisState,
    formation: Float,
    wakeEnabled: Boolean,
    wakeAlive: Boolean,
    liveItems: List<String>,
    onToggleWake: () -> Unit,
    voiceLabel: String,
    voicePickerOpen: Boolean,
    voiceEngines: List<Pair<String, String>>,
    nameSpelling: String,
    ratePercent: Int,
    geminiKey: String,
    onGeminiKeyChange: (String) -> Unit,
    onOpenVoicePicker: () -> Unit,
    onCloseVoicePicker: () -> Unit,
    onSelectVoice: (String) -> Unit,
    onSpellingChange: (String) -> Unit,
    onCycleRate: () -> Unit,
    onTestVoice: () -> Unit,
    onInterrupt: () -> Unit,
    deviceStatus: String,
    devicePairingCode: String,
    deviceExplanation: String,
    devicesOpen: Boolean,
    onOpenDevices: () -> Unit,
    onCloseDevices: () -> Unit,
    onTestRing: () -> Unit,
    onOpenFirstAid: () -> Unit
) {

    val transition = rememberInfiniteTransition(label = "hud")

    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 34000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin"
    )

    val spinFast by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spinFast"
    )

    val breathe by transition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    val wave by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1700, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave"
    )

    val blink by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "blink"
    )

    val accent = when (state) {
        JarvisState.SPEAKING -> HudGold
        JarvisState.THINKING -> HudIce
        else -> HudCyan
    }

    val speaking = state == JarvisState.SPEAKING

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF04101A),
                        Color(0xFF020810),
                        Color.Black
                    ),
                    center = Offset.Unspecified,
                    radius = 1500f
                )
            )
    ) {

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawBackdrop()
            drawCorners(accent)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 28.dp)
        ) {

            HudHeader(state = state, accent = accent, blink = blink)

            Spacer(modifier = Modifier.height(14.dp))

            Hairline(accent = accent, alpha = 0.5f)

            Spacer(modifier = Modifier.height(18.dp))

            TelemetryRow(
                items = listOf("PWR  98", "SYN  04", "ARC  7.2"),
                accent = accent
            )

            if (liveItems.isNotEmpty()) {

                Spacer(modifier = Modifier.height(12.dp))

                LiveRow(items = liveItems, accent = accent)
            }

            Spacer(modifier = Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clickable(enabled = speaking) { onInterrupt() }
            ) {

                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawArcReactor(
                        state = state,
                        formation = formation,
                        spin = spin,
                        spinFast = spinFast,
                        breathe = breathe,
                        wave = wave,
                        blink = blink,
                        accent = accent
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            TelemetryRow(
                items = listOf("SYS  07", "TMP  36", "LINK OK"),
                accent = accent
            )

            Spacer(modifier = Modifier.height(26.dp))

            Text(
                text = logLine(state),
                color = accent.copy(alpha = 0.55f + 0.45f * blink),
                fontSize = 11.sp,
                letterSpacing = 3.sp,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = personaLine(state),
                color = HudIce.copy(alpha = 0.75f),
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(22.dp))

            Hairline(accent = accent, alpha = 0.35f)

            Spacer(modifier = Modifier.height(12.dp))

            WakeToggleRow(
                enabled = wakeEnabled,
                alive = wakeAlive,
                accent = accent,
                onToggle = onToggleWake
            )

            Spacer(modifier = Modifier.height(8.dp))

            VoiceRow(
                label = voiceLabel,
                accent = accent,
                onOpen = onOpenVoicePicker
            )

            Spacer(modifier = Modifier.height(8.dp))

            ActionRow(
                label = "الأجهزة",
                value = deviceStatus,
                accent = accent,
                onOpen = onOpenDevices
            )

            Spacer(modifier = Modifier.height(8.dp))

            ActionRow(
                label = "الرن والمكالمة",
                value = "جرّب",
                accent = accent,
                onOpen = onTestRing
            )

            Spacer(modifier = Modifier.height(8.dp))

            ActionRow(
                label = "الإسعافات الأولية",
                value = "١٣ حالة",
                accent = accent,
                onOpen = onOpenFirstAid
            )

            Spacer(modifier = Modifier.height(12.dp))

            HudFooter(state = state, accent = accent, blink = blink)
        }

        if (voicePickerOpen) {
            VoicePickerDialog(
                engines = voiceEngines,
                nameSpelling = nameSpelling,
                ratePercent = ratePercent,
                geminiKey = geminiKey,
                onGeminiKeyChange = onGeminiKeyChange,
                accent = accent,
                onSelect = onSelectVoice,
                onSpellingChange = onSpellingChange,
                onCycleRate = onCycleRate,
                onTest = onTestVoice,
                onDismiss = onCloseVoicePicker
            )
        }

        if (devicesOpen) {
            DeviceDialog(
                code = devicePairingCode,
                explanation = deviceExplanation,
                deviceName = DeviceLink.thisDeviceName(),
                accent = accent,
                onDismiss = onCloseDevices
            )
        }
    }
}

@Composable
private fun Hairline(accent: Color, alpha: Float) {

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color.Transparent,
                        accent.copy(alpha = alpha),
                        Color.Transparent
                    )
                )
            )
    )
}

@Composable
private fun TelemetryRow(items: List<String>, accent: Color) {

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {

        items.forEach { item ->

            Column {

                Text(
                    text = item,
                    color = accent.copy(alpha = 0.50f),
                    fontSize = 8.sp,
                    letterSpacing = 2.sp,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(5.dp))

                Box(
                    modifier = Modifier
                        .width(54.dp)
                        .height(1.dp)
                        .background(accent.copy(alpha = 0.18f))
                )
            }
        }
    }
}

@Composable
private fun HudHeader(
    state: JarvisState,
    accent: Color,
    blink: Float
) {

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {

        Column {

            Text(
                text = "J.A.R.V.I.S",
                color = HudIce,
                fontSize = 19.sp,
                letterSpacing = 7.sp,
                fontWeight = FontWeight.Light,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(5.dp))

            Text(
                text = "JUST A RATHER VERY INTELLIGENT SYSTEM",
                color = HudSteel,
                fontSize = 7.sp,
                letterSpacing = 1.4.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {

            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(accent.copy(alpha = blink), CircleShape)
            )

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = stateLabel(state),
                color = accent,
                fontSize = 9.sp,
                letterSpacing = 2.4.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

/** Shows which voice JARVIS speaks with; tapping opens the picker. */
@Composable
private fun VoiceRow(
    label: String,
    accent: Color,
    onOpen: () -> Unit
) {

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {

        Text(
            text = "صوت جارفيس",
            color = HudIce.copy(alpha = 0.7f),
            fontSize = 12.sp,
            letterSpacing = 1.sp,
            fontFamily = FontFamily.Monospace
        )

        Row(verticalAlignment = Alignment.CenterVertically) {

            Text(
                text = label,
                color = accent,
                fontSize = 9.sp,
                letterSpacing = 1.sp,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .width(30.dp)
                    .height(22.dp)
                    .background(HudSteel.copy(alpha = 0.30f), CircleShape),
                contentAlignment = Alignment.Center
            ) {

                Text(
                    text = "…",
                    color = HudIce,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

/** Lists every engine on the phone and speaks a sample with the chosen one. */
@Composable
private fun VoicePickerDialog(
    engines: List<Pair<String, String>>,
    nameSpelling: String,
    ratePercent: Int,
    geminiKey: String,
    accent: Color,
    onSelect: (String) -> Unit,
    onSpellingChange: (String) -> Unit,
    onGeminiKeyChange: (String) -> Unit,
    onCycleRate: () -> Unit,
    onTest: () -> Unit,
    onDismiss: () -> Unit
) {

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HudBlack,
        title = {
            Text(
                text = "صوت جارفيس",
                color = accent,
                fontSize = 14.sp,
                letterSpacing = 1.5.sp,
                fontFamily = FontFamily.Monospace
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {

                Text(
                    text = "اسم جارفيس بيتنطق إزاي",
                    color = HudSteel,
                    fontSize = 9.sp,
                    letterSpacing = 1.sp,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = nameSpelling,
                    onValueChange = onSpellingChange,
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = HudIce,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "مفتاح Gemini (اختياري، لو عايز صوته)",
                    color = HudSteel,
                    fontSize = 9.sp,
                    letterSpacing = 1.sp,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = geminiKey,
                    onValueChange = onGeminiKeyChange,
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "AIza...",
                            color = HudSteel,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    },
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = HudIce,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace
                    )
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCycleRate() }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {

                    Text(
                        text = "السرعة",
                        color = HudSteel,
                        fontSize = 9.sp,
                        letterSpacing = 1.sp,
                        fontFamily = FontFamily.Monospace
                    )

                    Text(
                        text = (if (ratePercent >= 0) "+" else "") + ratePercent + "%",
                        color = accent,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                engines.forEach { entry ->

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(entry.first) }
                            .padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Text(
                            text = "▸",
                            color = accent,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = entry.second,
                            color = HudIce,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onTest) {
                Text(
                    text = "تجربة الصوت",
                    color = accent,
                    fontFamily = FontFamily.Monospace
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "قفل",
                    color = HudSteel,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    )
}

/**
 * The one switch that decides whether JARVIS may touch the microphone while
 * the app is closed. Off by default.
 */
@Composable
private fun WakeToggleRow(
    enabled: Boolean,
    alive: Boolean,
    accent: Color,
    onToggle: () -> Unit
) {

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (enabled) accent.copy(alpha = 0.12f) else Color.Transparent
            )
            .clickable { onToggle() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {

        Column {

            Text(
                text = "الاستماع في الخلفية",
                color = if (enabled) accent else HudIce.copy(alpha = 0.7f),
                fontSize = 12.sp,
                letterSpacing = 1.sp,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(3.dp))

            Text(
                text = when {
                    !enabled -> "مقفول // اضغط للتشغيل"
                    alive -> "شغال في الخلفية // قول هاي جارفيس"
                    else -> "متوقف — محتاج صلاحية من إعدادات الموبايل"
                },
                color = HudSteel,
                fontSize = 8.sp,
                letterSpacing = 1.4.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        Box(
            modifier = Modifier
                .width(58.dp)
                .height(26.dp)
                .background(
                    if (enabled) accent else HudSteel.copy(alpha = 0.30f),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {

            Text(
                text = if (enabled) "ON" else "OFF",
                color = if (enabled) HudBlack else HudIce,
                fontSize = 10.sp,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun HudFooter(
    state: JarvisState,
    accent: Color,
    blink: Float
) {

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {

        Column {

            Text(
                text = "ARC CORE // MK VII",
                color = HudSteel,
                fontSize = 8.sp,
                letterSpacing = 2.sp,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(5.dp))

            Text(
                text = footerHint(state),
                color = accent.copy(alpha = 0.55f + 0.45f * blink),
                fontSize = 8.sp,
                letterSpacing = 2.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        Text(
            text = "VOICE LINK\nACTIVE",
            color = HudSteel,
            fontSize = 8.sp,
            letterSpacing = 1.8.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

private fun stateLabel(state: JarvisState): String = when (state) {
    JarvisState.LISTENING -> "بسمعك // LISTENING"
    JarvisState.THINKING -> "بفكر // THINKING"
    JarvisState.SPEAKING -> "بتكلم // SPEAKING"
    JarvisState.WAITING -> "مستني // STANDBY"
}

private fun logLine(state: JarvisState): String = when (state) {
    JarvisState.LISTENING -> "> MIC CHANNEL OPEN"
    JarvisState.THINKING -> "> ANALYSING REQUEST"
    JarvisState.SPEAKING -> "> RESPONSE STREAM"
    JarvisState.WAITING -> "> AWAITING COMMAND"
}

private fun footerHint(state: JarvisState): String = when (state) {
    JarvisState.LISTENING -> "اتكلم عادي"
    JarvisState.THINKING -> "STANDBY"
    JarvisState.SPEAKING -> "TAP CORE TO INTERRUPT"
    JarvisState.WAITING -> "SYSTEM IDLE"
}

/* =================================
   BACKDROP + CHROME
================================= */

private fun DrawScope.drawBackdrop() {

    val w = size.width
    val h = size.height

    val grid = HudCyan.copy(alpha = 0.040f)
    val step = 54f

    var x = 0f
    while (x < w) {
        drawLine(grid, Offset(x, 0f), Offset(x, h), 0.7f)
        x += step
    }

    var y = 0f
    while (y < h) {
        drawLine(grid, Offset(0f, y), Offset(w, y), 0.7f)
        y += step
    }

    var scan = 0f
    while (scan < h) {
        drawLine(Color.White.copy(alpha = 0.010f), Offset(0f, scan), Offset(w, scan), 1f)
        scan += 3f
    }

    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Color.Transparent, Color(0xE6000000)),
            center = Offset(w / 2f, h / 2f),
            radius = max(w, h) * 0.72f
        )
    )
}

private fun DrawScope.drawCorners(accent: Color) {

    val margin = 14f
    val arm = 26f
    val color = accent.copy(alpha = 0.38f)
    val stroke = 1.4f
    val w = size.width
    val h = size.height

    drawLine(color, Offset(margin, margin + arm), Offset(margin, margin), stroke)
    drawLine(color, Offset(margin, margin), Offset(margin + arm, margin), stroke)

    drawLine(color, Offset(w - margin - arm, margin), Offset(w - margin, margin), stroke)
    drawLine(color, Offset(w - margin, margin), Offset(w - margin, margin + arm), stroke)

    drawLine(color, Offset(margin, h - margin - arm), Offset(margin, h - margin), stroke)
    drawLine(color, Offset(margin, h - margin), Offset(margin + arm, h - margin), stroke)

    drawLine(color, Offset(w - margin - arm, h - margin), Offset(w - margin, h - margin), stroke)
    drawLine(color, Offset(w - margin, h - margin), Offset(w - margin, h - margin - arm), stroke)
}

/* =================================
   ARC REACTOR CORE
================================= */

private fun DrawScope.drawArcReactor(
    state: JarvisState,
    formation: Float,
    spin: Float,
    spinFast: Float,
    breathe: Float,
    wave: Float,
    blink: Float,
    accent: Color
) {

    val f = formation.coerceIn(0f, 1f)

    if (f <= 0.001f) return

    val c = center
    val radius = min(size.width, size.height) * 0.42f

    val listening = state == JarvisState.LISTENING
    val thinking = state == JarvisState.THINKING
    val speaking = state == JarvisState.SPEAKING

    // Ambient halo
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFF2AA8D8).copy(alpha = 0.34f * f),
                Color(0xFF1F6F92).copy(alpha = 0.22f * f),
                Color.Transparent
            ),
            center = c,
            radius = radius * 1.30f
        ),
        radius = radius * 1.30f,
        center = c
    )

    // Outer bezel
    drawCircle(
        color = accent.copy(alpha = 0.30f * f),
        radius = radius,
        center = c,
        style = Stroke(width = 1.0f)
    )

    // Instrument tick ring
    val ticks = 120
    for (i in 0 until ticks) {

        val major = i % 10 == 0
        val angle = Math.toRadians(i * 360.0 / ticks + spin * 0.05)
        val inner = radius * if (major) 0.895f else 0.935f
        val outer = radius * 0.978f
        val color = if (major) HudIce else accent

        drawLine(
            color = color.copy(alpha = (if (major) 0.62f else 0.22f) * f),
            start = Offset(c.x + cos(angle).toFloat() * inner, c.y + sin(angle).toFloat() * inner),
            end = Offset(c.x + cos(angle).toFloat() * outer, c.y + sin(angle).toFloat() * outer),
            strokeWidth = if (major) 2.0f else 0.9f
        )
    }

    // Main instrument arcs
    drawSegmentedRing(
        center = c,
        radius = radius * 0.860f,
        segments = 4,
        sweep = 40f,
        phase = spin * 0.30f,
        color = accent.copy(alpha = 0.85f * f),
        width = 2.6f
    )

    drawSegmentedRing(
        center = c,
        radius = radius * 0.800f,
        segments = 8,
        sweep = 14f,
        phase = -spinFast * 0.55f,
        color = HudIce.copy(alpha = 0.50f * f),
        width = 1.6f
    )

    // Dashed ring
    drawCircle(
        color = accent.copy(alpha = 0.32f * f),
        radius = radius * 0.740f,
        center = c,
        style = Stroke(
            width = 1.0f,
            pathEffect = PathEffect.dashPathEffect(
                intervals = floatArrayOf(3f, 10f),
                phase = -spin * 1.1f
            )
        )
    )

    // Radar sweep while thinking
    if (thinking) {
        drawArc(
            brush = Brush.sweepGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.Transparent,
                    accent.copy(alpha = 0.42f * f)
                ),
                center = c
            ),
            startAngle = spinFast * 3.4f,
            sweepAngle = 64f,
            useCenter = true,
            topLeft = Offset(c.x - radius * 0.860f, c.y - radius * 0.860f),
            size = Size(radius * 1.72f, radius * 1.72f)
        )
    }

    // Microphone level ring while listening
    if (listening) {

        val bars = 72
        for (i in 0 until bars) {

            val angle = Math.toRadians(i * 360.0 / bars)
            val raw = 0.5f + 0.5f * sin(i * 0.52f + spin * 0.26f)
            val level = raw * raw

            val inner = radius * 0.660f
            val outer = inner + radius * (0.008f + 0.048f * level) * f

            drawLine(
                color = accent.copy(alpha = (0.12f + 0.62f * level) * f),
                start = Offset(c.x + cos(angle).toFloat() * inner, c.y + sin(angle).toFloat() * inner),
                end = Offset(c.x + cos(angle).toFloat() * outer, c.y + sin(angle).toFloat() * outer),
                strokeWidth = 1.8f
            )
        }
    }

    // Three navigational nodes
    val nodeRadius = radius * 0.615f
    val nodeAngles = FloatArray(3) { i -> spin * 0.20f + i * 120f }

    for (i in 0 until 3) {

        val a1 = Math.toRadians(nodeAngles[i].toDouble())
        val a2 = Math.toRadians(nodeAngles[(i + 1) % 3].toDouble())

        drawLine(
            color = HudSteel.copy(alpha = 0.55f * f),
            start = Offset(c.x + cos(a1).toFloat() * nodeRadius, c.y + sin(a1).toFloat() * nodeRadius),
            end = Offset(c.x + cos(a2).toFloat() * nodeRadius, c.y + sin(a2).toFloat() * nodeRadius),
            strokeWidth = 1.0f
        )
    }

    for (angleDeg in nodeAngles) {

        val a = Math.toRadians(angleDeg.toDouble())
        val p = Offset(
            c.x + cos(a).toFloat() * nodeRadius,
            c.y + sin(a).toFloat() * nodeRadius
        )

        drawCircle(color = accent.copy(alpha = 0.14f * f), radius = 9f, center = p)
        drawCircle(color = accent.copy(alpha = 0.95f * f), radius = 3.4f, center = p)
    }

    // Core housing
    drawCircle(
        color = accent.copy(alpha = 0.70f * f),
        radius = radius * 0.500f,
        center = c,
        style = Stroke(width = 2.2f)
    )

    drawCircle(
        color = HudIce.copy(alpha = 0.28f * f),
        radius = radius * 0.440f,
        center = c,
        style = Stroke(width = 1.0f)
    )

    for (i in 0 until 36) {

        val a = Math.toRadians(i * 10.0)

        drawLine(
            color = accent.copy(alpha = 0.20f * f),
            start = Offset(c.x + cos(a).toFloat() * radius * 0.440f, c.y + sin(a).toFloat() * radius * 0.440f),
            end = Offset(c.x + cos(a).toFloat() * radius * 0.500f, c.y + sin(a).toFloat() * radius * 0.500f),
            strokeWidth = 1.0f
        )
    }

    // Reactor triangle
    val triangle = FloatArray(3) { i -> 270f + i * 120f }
    for (i in 0 until 3) {

        val a1 = Math.toRadians(triangle[i].toDouble())
        val a2 = Math.toRadians(triangle[(i + 1) % 3].toDouble())
        val r = radius * 0.340f

        drawLine(
            color = HudIce.copy(alpha = 0.55f * f),
            start = Offset(c.x + cos(a1).toFloat() * r, c.y + sin(a1).toFloat() * r),
            end = Offset(c.x + cos(a2).toFloat() * r, c.y + sin(a2).toFloat() * r),
            strokeWidth = 2.4f
        )
    }

    for (angleDeg in triangle) {

        val a = Math.toRadians(angleDeg.toDouble())

        drawCircle(
            color = Color.White.copy(alpha = 0.90f * f),
            radius = 3.6f,
            center = Offset(c.x + cos(a).toFloat() * radius * 0.340f, c.y + sin(a).toFloat() * radius * 0.340f)
        )
    }

    // Inner spokes
    for (i in 0 until 12) {

        val a = Math.toRadians(i * 30.0)

        drawLine(
            color = HudIce.copy(alpha = 0.20f * f),
            start = Offset(c.x + cos(a).toFloat() * radius * 0.220f, c.y + sin(a).toFloat() * radius * 0.220f),
            end = Offset(c.x + cos(a).toFloat() * radius * 0.340f, c.y + sin(a).toFloat() * radius * 0.340f),
            strokeWidth = 1.0f
        )
    }

    drawCircle(
        color = HudIce.copy(alpha = 0.85f * f),
        radius = radius * 0.220f,
        center = c,
        style = Stroke(width = 2.0f)
    )

    // Hot core with bloom
    val pulse = if (speaking) breathe else 1f

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.55f * f),
                accent.copy(alpha = 0.22f * f),
                Color.Transparent
            ),
            center = c,
            radius = radius * 0.300f * pulse
        ),
        radius = radius * 0.300f * pulse,
        center = c
    )

    drawCircle(
        color = HudBlack.copy(alpha = 0.95f * f),
        radius = radius * 0.152f,
        center = c,
        style = Stroke(width = 3.0f)
    )

    drawCircle(
        color = Color(0xFFB8F2FF).copy(alpha = 0.55f * f),
        radius = radius * 0.145f * pulse,
        center = c
    )

    drawCircle(
        color = Color.White.copy(alpha = 0.98f * f),
        radius = radius * 0.100f * pulse,
        center = c
    )

    // The face: two eyes and a mouth inside the core, so the assistant reads
    // as someone home rather than a gauge.
    drawJarvisFace(
        state = state,
        formation = f,
        blink = blink,
        wave = wave,
        accent = accent,
        center = c,
        radius = radius
    )

    // Voice waves while speaking
    if (speaking) {

        for (k in 0 until 2) {

            val progress = (wave + k * 0.5f) % 1f
            val ringRadius = radius * (0.30f + progress * 0.60f)

            drawCircle(
                color = HudGold.copy(alpha = (1f - progress) * 0.40f * f),
                radius = ringRadius,
                center = c,
                style = Stroke(width = 2.2f)
            )
        }
    }
}

private fun DrawScope.drawSegmentedRing(
    center: Offset,
    radius: Float,
    segments: Int,
    sweep: Float,
    phase: Float,
    color: Color,
    width: Float
) {

    val gap = 360f / segments

    for (i in 0 until segments) {

        drawArc(
            color = color,
            startAngle = i * gap + phase,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = Offset(center.x - radius, center.y - radius),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(width = width, cap = StrokeCap.Round)
        )
    }
}

/**
 * One tappable settings line: a label on the right, a value on the left.
 * The devices row and the ring test row are both this shape.
 */
@Composable
private fun ActionRow(
    label: String,
    value: String,
    accent: Color,
    onOpen: () -> Unit
) {

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {

        Text(
            text = label,
            color = HudIce.copy(alpha = 0.7f),
            fontSize = 12.sp,
            letterSpacing = 1.sp,
            fontFamily = FontFamily.Monospace
        )

        Text(
            text = value,
            color = accent,
            fontSize = 9.sp,
            letterSpacing = 1.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

/**
 * The devices screen: this device's pairing code, and the honest note that
 * controlling a second device needs a relay that is not built yet.
 */
@Composable
private fun DeviceDialog(
    code: String,
    explanation: String,
    deviceName: String,
    accent: Color,
    onDismiss: () -> Unit
) {

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HudBlack,
        title = {
            Text(
                text = "الأجهزة",
                color = accent,
                fontSize = 14.sp,
                letterSpacing = 1.5.sp,
                fontFamily = FontFamily.Monospace
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {

                Text(
                    text = "الجهاز ده: $deviceName",
                    color = HudIce,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "كود الجهاز",
                    color = HudSteel,
                    fontSize = 9.sp,
                    letterSpacing = 1.sp,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = code,
                    color = accent,
                    fontSize = 26.sp,
                    letterSpacing = 8.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = explanation,
                    color = HudIce.copy(alpha = 0.75f),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "قفل",
                    color = accent,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    )
}

/**
 * Prayer times, the weather and the dollar, straight from their sources.
 * Three items at most, so it reads at a glance.
 */
@Composable
private fun LiveRow(
    items: List<String>,
    accent: Color
) {

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(accent.copy(alpha = 0.06f))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {

        items.take(3).forEach { item ->

            Text(
                text = item,
                color = HudIce.copy(alpha = 0.85f),
                fontSize = 10.sp,
                letterSpacing = 0.5.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

/**
 * The face.
 *
 * Two eyes and a mouth drawn inside the reactor core. The eyes narrow while it
 * listens, widen and look up while it thinks, and the mouth moves with the
 * voice while it speaks, so the state is something he can read at a glance
 * instead of a colour change.
 */
private fun DrawScope.drawJarvisFace(
    state: JarvisState,
    formation: Float,
    blink: Float,
    wave: Float,
    accent: Color,
    center: Offset,
    radius: Float
) {

    val f = formation.coerceIn(0f, 1f)

    if (f <= 0.05f) return

    val listening = state == JarvisState.LISTENING
    val thinking = state == JarvisState.THINKING
    val speaking = state == JarvisState.SPEAKING

    val eyeY = center.y - radius * 0.10f
    val eyeOffset = radius * 0.24f
    val eyeWidth = radius * 0.20f

    // Listening: narrowed and bright. Thinking: open and raised. Waiting: soft.
    val openness = when {
        listening -> 0.55f
        thinking -> 1.05f
        speaking -> 0.85f
        else -> 0.70f
    }

    // A slow blink, driven by the same value the HUD already animates.
    val lid = (0.55f + 0.45f * blink).coerceIn(0.35f, 1f)

    val eyeHeight = radius * 0.16f * openness * lid

    val eyeColor = when {
        speaking -> HudGold
        listening -> accent
        else -> HudIce
    }

    for (side in listOf(-1f, 1f)) {

        val x = center.x + side * eyeOffset

        drawOval(
            color = eyeColor.copy(alpha = 0.88f * f),
            topLeft = Offset(x - eyeWidth / 2f, eyeY - eyeHeight / 2f),
            size = Size(eyeWidth, eyeHeight)
        )

        // A soft glow so the eyes read at a distance.
        drawOval(
            color = eyeColor.copy(alpha = 0.20f * f),
            topLeft = Offset(
                x - eyeWidth * 0.75f,
                eyeY - eyeHeight * 0.9f
            ),
            size = Size(eyeWidth * 1.5f, eyeHeight * 1.8f)
        )
    }

    // The mouth: a line that opens with the voice while speaking.
    val mouthY = center.y + radius * 0.34f
    val mouthWidth = radius * 0.46f

    val mouthOpen = if (speaking) {
        radius * (0.03f + 0.10f * kotlin.math.abs(sin(wave * 3.1f)))
    } else {
        radius * 0.012f
    }

    drawLine(
        color = eyeColor.copy(alpha = 0.55f * f),
        start = Offset(center.x - mouthWidth / 2f, mouthY),
        end = Offset(center.x + mouthWidth / 2f, mouthY),
        strokeWidth = mouthOpen,
        cap = StrokeCap.Round
    )
}

/** What it says about itself while it does each thing. */
private fun personaLine(state: JarvisState): String = when (state) {
    JarvisState.LISTENING -> "قول يا مهند، سامعك"
    JarvisState.THINKING -> "ثانية واحدة، بفكر"
    JarvisState.SPEAKING -> "…"
    JarvisState.WAITING -> "مستني أمرك يا مهند"
}
