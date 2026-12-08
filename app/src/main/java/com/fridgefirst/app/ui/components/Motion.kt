package com.fridgefirst.app.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgefirst.app.ui.theme.FF
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Motion vocabulary shared by every screen, so the whole app moves the same way:
// soft springs that overshoot a little, never long or blocking animations.

/** Springy "squish" on press plus a light haptic tick: makes every tappable thing feel alive. */
fun Modifier.bouncyClick(
    enabled: Boolean = true,
    pressedScale: Float = 0.94f,
    haptic: Boolean = true,
    onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed && enabled) pressedScale else 1f,
        spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMediumLow), label = "bounce",
    )
    val view = LocalView.current
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(source, LocalIndication.current, enabled) {
            if (haptic) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onClick()
        }
}

/** Fades and floats content up when it first appears; [index] staggers siblings (capped so long lists stay snappy). */
fun Modifier.appear(index: Int = 0, distance: Dp = 18.dp): Modifier = composed {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(min(index, 8) * 55L)
        p.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow))
    }
    val d = with(LocalDensity.current) { distance.toPx() }
    graphicsLayer {
        alpha = p.value.coerceIn(0f, 1f)
        translationY = (1f - p.value) * d
        val s = 0.94f + 0.06f * p.value
        scaleX = s; scaleY = s
    }
}

/** Gentle endless up-and-down float, for mascots and empty-state emoji. */
fun Modifier.floaty(amplitude: Dp = 6.dp, periodMs: Int = 2200): Modifier = composed {
    val t = rememberInfiniteTransition(label = "floaty")
    val y by t.animateFloat(-1f, 1f, infiniteRepeatable(tween(periodMs, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "y")
    val a = with(LocalDensity.current) { amplitude.toPx() }
    graphicsLayer { translationY = y * a }
}

/** Soft heartbeat, for things that need attention (expiring food). */
fun Modifier.pulse(enabled: Boolean = true, to: Float = 1.25f): Modifier = composed {
    if (!enabled) return@composed this
    val t = rememberInfiniteTransition(label = "pulse")
    val s by t.animateFloat(1f, to, infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s")
    graphicsLayer { scaleX = s; scaleY = s }
}

/** A little shake every few seconds ("hey, look at me!"). */
fun Modifier.wiggle(enabled: Boolean = true): Modifier = composed {
    if (!enabled) return@composed this
    val t = rememberInfiniteTransition(label = "wiggle")
    val r by t.animateFloat(
        0f, 0f,
        infiniteRepeatable(keyframes {
            durationMillis = 3200
            0f at 0; 0f at 2400; -8f at 2500; 8f at 2600; -6f at 2700; 4f at 2800; 0f at 2900
        }), label = "r",
    )
    graphicsLayer { rotationZ = r }
}

/** Number that counts up from 0 the first time it's shown, then animates between values. */
@Composable
fun AnimatedCount(value: Int, style: TextStyle, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    var target by remember { mutableIntStateOf(0) }
    LaunchedEffect(value) { target = value }
    val shown by animateIntAsState(target, tween(800, easing = FastOutSlowInEasing), label = "count")
    Text("$shown", modifier, style = style, color = color)
}

// ---------------- Celebration (emoji confetti) ----------------

/** Call to throw a burst of food confetti over the whole app. Provided by [CelebrationOverlay]. */
val LocalCelebrate = staticCompositionLocalOf<() -> Unit> { {} }

private class Particle(
    val emoji: String, var x: Float, var y: Float, var vx: Float, var vy: Float,
    var rot: Float, val vr: Float, val size: Float,
    var layout: androidx.compose.ui.text.TextLayoutResult? = null,
)

private val CONFETTI = listOf("🎉", "✨", "🥕", "🍎", "🥦", "🍋", "🍓", "💚", "⭐", "🧀", "🥑")

/**
 * Wraps the app and draws an emoji confetti burst on demand. Particles fly up from the
 * bottom-centre, spread out, and fall with gravity for ~1.8 s. Drawn on one Canvas: cheap.
 */
@Composable
fun CelebrationOverlay(content: @Composable () -> Unit) {
    var burstId by remember { mutableIntStateOf(0) }
    val particles = remember { mutableStateListOf<Particle>() }
    var frame by remember { mutableLongStateOf(0L) }
    val view = LocalView.current
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    CompositionLocalProvider(LocalCelebrate provides {
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM.takeIf { android.os.Build.VERSION.SDK_INT >= 30 } ?: HapticFeedbackConstants.LONG_PRESS)
        burstId++
    }) {
        Box(Modifier.fillMaxSize()) {
            content()
            if (particles.isNotEmpty()) Canvas(Modifier.fillMaxSize()) {
                frame // read so the canvas redraws every frame
                particles.forEach { p ->
                    // Skip pieces that have flown off-screen. Measure unconstrained: drawText(measurer, …)
                    // would size the text to the space left after topLeft, which is negative past the edge.
                    if (p.x < -p.size || p.x > size.width + p.size || p.y < -p.size || p.y > size.height + p.size) return@forEach
                    val layout = p.layout ?: measurer.measure(p.emoji, TextStyle(fontSize = with(density) { p.size.toSp() })).also { p.layout = it }
                    rotate(p.rot, Offset(p.x, p.y)) {
                        drawText(layout, topLeft = Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f))
                    }
                }
            }
        }
    }

    LaunchedEffect(burstId) {
        if (burstId == 0) return@LaunchedEffect
        val w = view.width.toFloat(); val h = view.height.toFloat()
        val unit = with(density) { 1.dp.toPx() }
        repeat(34) {
            val angle = Math.toRadians(-90.0 + Random.nextDouble(-55.0, 55.0))
            val speed = (Random.nextFloat() * 9f + 11f) * unit * 60f   // px per second
            particles += Particle(
                CONFETTI.random(), w / 2 + Random.nextFloat() * w * 0.3f - w * 0.15f, h * 0.92f,
                (cos(angle) * speed).toFloat(), (sin(angle) * speed).toFloat(),
                Random.nextFloat() * 360f, Random.nextFloat() * 360f - 180f, (Random.nextFloat() * 10f + 22f) * unit,
            )
        }
        val gravity = 1500f * unit
        var last = withFrameNanos { it }
        val start = last
        while (particles.isNotEmpty()) {
            val now = withFrameNanos { it }
            val dt = (now - last) / 1e9f; last = now
            particles.forEach { p -> p.vy += gravity * dt; p.x += p.vx * dt; p.y += p.vy * dt; p.rot += p.vr * dt }
            particles.removeAll { it.y > h + 100 || now - start > 3_000_000_000L }
            frame = now
        }
    }
}

// ---------------- Friendly snackbar ----------------

/** Rounded pill snackbar with a mood emoji picked from the message, sliding in with a spring. */
@Composable
fun CuteSnackbar(data: SnackbarData) {
    val msg = data.visuals.message
    val emoji = when {
        listOf("deleted", "removed", "xóa", "đã xoá", "thrown", "vứt").any { msg.contains(it, true) } -> "🗑️"
        listOf("couldn't", "not found", "error", "không", "lỗi").any { msg.contains(it, true) } -> "🙈"
        listOf("shopping", "mua sắm").any { msg.contains(it, true) } -> "🛒"
        listOf("enjoy", "ngon", "nice", "tuyệt", "used up", "dùng hết").any { msg.contains(it, true) } -> "😋"
        else -> "🥳"
    }
    val p = remember { Animatable(0f) }
    LaunchedEffect(data) { p.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)) }
    Surface(
        Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
            .graphicsLayer { translationY = (1f - p.value) * 120f; scaleX = 0.9f + 0.1f * p.value; scaleY = scaleX },
        shape = RoundedCornerShape(50),
        color = FF.colors.text,
        shadowElevation = 8.dp,
    ) {
        Row(Modifier.padding(start = 10.dp, end = 20.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(50), color = FF.colors.mint, modifier = Modifier.size(36.dp)) {
                Box(contentAlignment = Alignment.Center) { Text(emoji, fontSize = 18.sp) }
            }
            Spacer(Modifier.width(12.dp))
            Text(msg, color = FF.colors.background, style = MaterialTheme.typography.labelLarge)
        }
    }
}

// ---------------- Shared element: food picture flies from a list row into the detail hero ----------------

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalNavScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Which screen a shared picture belongs to. The detail screen takes the tag of the screen it was opened
 * from, so only that pair matches (Home and Fridge rows never fly into each other on a tab switch).
 */
val LocalSharedTag = compositionLocalOf { "" }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedFood(id: String?): Modifier {
    val s = LocalSharedScope.current
    val a = LocalNavScope.current
    if (id == null || s == null || a == null) return this
    val tag = LocalSharedTag.current
    return with(s) {
        this@sharedFood.sharedBounds(
            rememberSharedContentState("$tag/food/$id"), a,
            boundsTransform = { _, _ -> spring(dampingRatio = 0.82f, stiffness = 380f) },
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
        )
    }
}

// ---------------- Scanning: laser beam sweeping a framed area ----------------

/** Corner brackets plus a glowing line sweeping up and down, shown while a code is being looked up. */
@Composable
fun ScanBeam(label: String, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "beam")
    val y by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "y")
    val glow by t.animateFloat(0.55f, 1f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "glow")
    val dots by t.animateFloat(0f, 3.99f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "dots")
    val green = MaterialTheme.colorScheme.primary
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(22.dp)) {
            val c = 26.dp.toPx(); val sw = 5.dp.toPx()
            val cap = androidx.compose.ui.graphics.StrokeCap.Round
            // corner brackets
            listOf(
                Offset(0f, 0f) to Offset(1f, 1f), Offset(size.width, 0f) to Offset(-1f, 1f),
                Offset(0f, size.height) to Offset(1f, -1f), Offset(size.width, size.height) to Offset(-1f, -1f),
            ).forEach { (o, d) ->
                drawLine(green, o, Offset(o.x + d.x * c, o.y), sw, cap)
                drawLine(green, o, Offset(o.x, o.y + d.y * c), sw, cap)
            }
            // beam with a soft trail
            val ly = size.height * (0.08f + 0.84f * y)
            drawRect(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(androidx.compose.ui.graphics.Color.Transparent, green.copy(alpha = 0.28f * glow)),
                    startY = ly - 46.dp.toPx(), endY = ly,
                ),
                topLeft = Offset(8.dp.toPx(), ly - 46.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(size.width - 16.dp.toPx(), 46.dp.toPx()),
            )
            drawLine(green.copy(alpha = glow), Offset(8.dp.toPx(), ly), Offset(size.width - 8.dp.toPx(), ly), 3.dp.toPx(), cap)
        }
        Text(
            label.trimEnd('.', '…') + ".".repeat(dots.toInt()),
            Modifier.align(Alignment.BottomCenter).padding(bottom = 30.dp)
                .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f), RoundedCornerShape(50))
                .padding(horizontal = 14.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelLarge, color = green,
        )
    }
}

/** Fades in and settles from a slight zoom whenever [key] changes: for pictures that just arrived. */
fun Modifier.revealOn(key: Any?): Modifier = composed {
    val p = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { p.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 140f)) }
    graphicsLayer {
        alpha = p.value.coerceIn(0f, 1f)
        val s = 1.18f - 0.18f * p.value
        scaleX = s; scaleY = s
    }
}

/** Pops in from small with a bouncy overshoot after [delayMs]: for things "revealed" by another animation. */
fun Modifier.popIn(delayMs: Int): Modifier = composed {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        p.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 300f))
    }
    graphicsLayer {
        alpha = (p.value * 2f).coerceIn(0f, 1f)
        val s = 0.3f + 0.7f * p.value
        scaleX = s; scaleY = s
        translationY = (1f - p.value) * 24.dp.toPx()
    }
}

// ---------------- Cute backdrop: soft pastel blobs and tiny sprinkles behind every screen ----------------

@Composable
fun CuteBackdrop(modifier: Modifier = Modifier) {
    val c = FF.colors
    val t = rememberInfiniteTransition(label = "backdrop")
    val drift by t.animateFloat(-1f, 1f, infiniteRepeatable(tween(7000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "drift")
    val sprinkles = remember {
        val r = Random(7)
        List(22) { Triple(Offset(r.nextFloat(), r.nextFloat()), r.nextInt(4), r.nextFloat()) }
    }
    val palette = listOf(c.mintStrong, c.peach, c.pink, c.lavender, c.sky, c.butter)
    Canvas(modifier.fillMaxSize()) {
        drawRect(c.background)
        val d = drift * 18.dp.toPx()
        drawCircle(c.mint.copy(alpha = 0.9f), 190.dp.toPx(), Offset(size.width * 0.95f + d, size.height * 0.02f))
        drawCircle(c.peach.copy(alpha = 0.6f), 150.dp.toPx(), Offset(size.width * 0.02f - d, size.height * 0.55f))
        drawCircle(c.lavender.copy(alpha = 0.55f), 130.dp.toPx(), Offset(size.width * 0.98f, size.height * 0.92f + d))
        drawCircle(c.butter.copy(alpha = 0.6f), 70.dp.toPx(), Offset(size.width * 0.12f + d, size.height * 0.12f))
        sprinkles.forEachIndexed { i, (p, kind, s) ->
            val o = Offset(p.x * size.width, p.y * size.height + drift * (6 + 6 * s).dp.toPx())
            val col = palette[i % palette.size].copy(alpha = 0.95f)
            val r = (3f + 4f * s).dp.toPx()
            when (kind) {
                0 -> drawCircle(col, r, o)
                1 -> drawCircle(col, r * 0.8f, o, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                2 -> rotate(45f + 40f * drift, o) { drawRect(col, Offset(o.x - r * 0.7f, o.y - r * 0.7f), androidx.compose.ui.geometry.Size(r * 1.4f, r * 1.4f)) }
                else -> { // tiny plus / sparkle
                    drawLine(col, Offset(o.x - r, o.y), Offset(o.x + r, o.y), 2.5.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
                    drawLine(col, Offset(o.x, o.y - r), Offset(o.x, o.y + r), 2.5.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
        }
    }
}

/** An emoji sitting in a soft pastel bubble: the app's cute replacement for flat line icons. */
@Composable
fun EmojiBadge(emoji: String, bg: androidx.compose.ui.graphics.Color, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).graphicsLayer { shape = RoundedCornerShape(size * 0.36f); clip = true }
            .background(bg),
        contentAlignment = Alignment.Center,
    ) { Text(emoji, fontSize = (size.value * 0.5f).sp) }
}
