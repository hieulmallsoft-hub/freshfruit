package com.fridgefirst.app.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgefirst.app.data.FoodItem
import com.fridgefirst.app.data.FreshStatus
import com.fridgefirst.app.i18n.t
import com.fridgefirst.app.i18n.tf
import com.fridgefirst.app.ui.theme.FF
import com.fridgefirst.app.ui.theme.statusColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

// ---------------- Images ----------------

@Composable
fun rememberPhoto(path: String?, maxPx: Int = 1080): ImageBitmap? {
    var bmp by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path) {
        bmp = if (path == null) null else withContext(Dispatchers.IO) {
            runCatching {
                val f = File(path)
                if (!f.exists()) return@runCatching null
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, o)
                var sample = 1
                while (o.outWidth / sample > maxPx * 2 || o.outHeight / sample > maxPx * 2) sample *= 2
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }.getOrNull()
        }
    }
    return bmp
}

/** Shows the item's photo if it has one, otherwise its emoji on a soft tinted background. */
@Composable
fun FoodVisual(item: FoodItem, modifier: Modifier = Modifier, emojiSize: Int = 28, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(14.dp), shared: Boolean = false) {
    val photo = rememberPhoto(item.photoPath, 400)
    Box(
        modifier.sharedFood(if (shared) item.id else null).clip(shape).background(FF.colors.mint),
        contentAlignment = Alignment.Center,
    ) {
        if (photo != null) {
            Image(photo, item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Text(item.emoji, fontSize = emojiSize.sp)
        }
    }
}

// ---------------- Text helpers ----------------

@Composable
fun daysLeftText(item: FoodItem): String {
    val d = item.daysLeft()
    return when {
        d < -1 -> tf("Expired %d days ago", abs(d))
        d == -1L -> t("Expired yesterday")
        d == 0L -> t("Expires today")
        d == 1L -> t("Expires tomorrow")
        else -> tf("%d days left", d)
    }
}

@Composable
fun StatusLine(item: FoodItem, remindDays: Int, modifier: Modifier = Modifier) {
    val status = item.status(remindDays)
    val color = when (status) {
        FreshStatus.EXPIRED -> FF.colors.danger
        FreshStatus.EXPIRING -> if (item.daysLeft() <= 1) FF.colors.danger else FF.colors.warn
        FreshStatus.FRESH -> MaterialTheme.colorScheme.primary
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        val urgent = status == FreshStatus.EXPIRED || item.daysLeft() <= 1
        Icon(Icons.Outlined.Schedule, null, tint = color, modifier = Modifier.size(14.dp).pulse(urgent, 1.2f))
        Spacer(Modifier.width(4.dp))
        Text(daysLeftText(item), color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    }
}

// ---------------- Bars ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FFTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    centered: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
    val nav: @Composable () -> Unit = {
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, t("Back")) }
    }
    val titleC: @Composable () -> Unit = { Text(title, style = MaterialTheme.typography.titleLarge) }
    if (centered) CenterAlignedTopAppBar(title = titleC, navigationIcon = nav, actions = actions, colors = colors)
    else TopAppBar(title = titleC, navigationIcon = nav, actions = actions, colors = colors)
}

enum class Tab(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    HOME("home", "Home", Icons.Outlined.Home, Icons.Filled.Home),
    FRIDGE("fridge", "Fridge", Icons.Outlined.Kitchen, Icons.Filled.Kitchen),
    SHOPPING("shopping", "Shopping", Icons.Outlined.ShoppingCart, Icons.Filled.ShoppingCart),
    PROFILE("profile", "Profile", Icons.Outlined.Person, Icons.Filled.Person),
}

@Composable
fun FFBottomBar(current: String?, shoppingBadge: Int, onTab: (Tab) -> Unit, onAdd: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 12.dp,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().height(68.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val tabs = Tab.entries
            tabs.take(2).forEach { BottomItem(it, current == it.route, 0, onTab) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                val breathe = rememberInfiniteTransition(label = "add")
                val glow by breathe.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")
                // soft halo that breathes behind the + button
                Box(Modifier.size(52.dp).graphicsLayer { scaleX = 1f + glow * 0.22f; scaleY = scaleX; alpha = 0.35f * (1f - glow) }
                    .clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                Box(
                    Modifier.size(54.dp).bouncyClick(pressedScale = 0.86f, onClick = onAdd).shadow(8.dp, CircleShape).clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(0xFF5CB85F), MaterialTheme.colorScheme.primary))),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Add, t("Add Food"), tint = Color.White, modifier = Modifier.size(30.dp)) }
            }
            tabs.drop(2).forEach { BottomItem(it, current == it.route, if (it == Tab.SHOPPING) shoppingBadge else 0, onTab) }
        }
    }
}

@Composable
private fun RowScope.BottomItem(tab: Tab, selected: Boolean, badge: Int, onTab: (Tab) -> Unit) {
    val color by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else FF.colors.subtext, label = "tab")
    // Selected tab: icon pops up with a springy overshoot and sits on a soft mint pill.
    val pop by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMediumLow), label = "pop")
    val pill by animateColorAsState(if (selected) FF.colors.mint else Color.Transparent, label = "pill")
    Column(
        Modifier.weight(1f).bouncyClick { onTab(tab) }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.clip(RoundedCornerShape(50)).background(pill).padding(horizontal = 16.dp, vertical = 3.dp)) {
            BadgedBox(badge = { if (badge > 0) Badge(Modifier.wiggle()) { Text("$badge") } }) {
                Icon(if (selected) tab.selectedIcon else tab.icon, null, tint = color,
                    modifier = Modifier.graphicsLayer { val sc = 1f + pop * 0.15f; scaleX = sc; scaleY = sc; translationY = -pop * 2f })
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(t(tab.label), color = color, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}

// ---------------- Controls ----------------

@Composable
fun SegmentedToggle(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, FF.colors.outline, RoundedCornerShape(50)).padding(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val sel = i == selected
            val bg by animateColorAsState(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent, label = "seg")
            Box(
                Modifier.weight(1f).bouncyClick { onSelect(i) }.clip(RoundedCornerShape(50)).background(bg).padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (sel) Color.White else FF.colors.text, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun FFChip(label: String, selected: Boolean, onClick: () -> Unit, leading: ImageVector? = null) {
    val bg by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, label = "chip")
    val fg = if (selected) Color.White else FF.colors.text
    Row(
        Modifier.bouncyClick(pressedScale = 0.9f, onClick = onClick).clip(RoundedCornerShape(50)).background(bg)
            .border(1.dp, if (selected) Color.Transparent else FF.colors.outline, RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { Icon(leading, null, tint = fg, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)) }
        Text(label, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
fun QtyStepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val s = if (compact) 28.dp else 36.dp
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        StepBtn(Icons.Filled.Remove, s, onMinus)
        Text(value, Modifier.widthIn(min = if (compact) 28.dp else 56.dp), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium, maxLines = 1)
        StepBtn(Icons.Filled.Add, s, onPlus)
    }
}

@Composable
private fun StepBtn(icon: ImageVector, size: Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).bouncyClick(pressedScale = 0.8f, onClick = onClick).clip(CircleShape).background(FF.colors.mint),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(size * 0.55f)) }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun FFCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.then(if (onClick != null) Modifier.bouncyClick(pressedScale = 0.96f, onClick = onClick) else Modifier)
            .shadow(6.dp, shape, ambientColor = Color(0x0F6B8F5E), spotColor = Color(0x1A6B8F5E))
            .clip(shape).background(color),
        content = content,
    )
}

/** List row used by the fridge list view and elsewhere. */
@Composable
fun FoodRow(item: FoodItem, remindDays: Int, onClick: () -> Unit, modifier: Modifier = Modifier, index: Int = 0) {
    val (bg, _) = statusColors(item.status(remindDays))
    val tinted = item.status(remindDays) != FreshStatus.FRESH
    FFCard(modifier.appear(index).fillMaxWidth(), color = if (tinted) bg else MaterialTheme.colorScheme.surface, onClick = onClick) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            FoodVisual(item, Modifier.size(62.dp).wiggle(item.status(remindDays) == FreshStatus.EXPIRED), emojiSize = 32, shape = RoundedCornerShape(18.dp), shared = true)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${item.quantityText} · ${t(item.storage.label)}" + (if (item.isOpened) " · 🔓 ${t("Opened")}" else ""), style = MaterialTheme.typography.bodySmall, color = FF.colors.subtext)
                Spacer(Modifier.height(4.dp))
                StatusLine(item, remindDays)
            }
            Icon(Icons.Filled.ChevronRight, null, tint = FF.colors.subtext)
        }
    }
}

@Composable
fun EmptyState(emoji: String, title: String, subtitle: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(modifier.appear().fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(112.dp).floaty(8.dp).clip(CircleShape).background(FF.colors.mint), contentAlignment = Alignment.Center) {
            Text(emoji, fontSize = 56.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = FF.colors.subtext, textAlign = TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(16.dp)); action() }
    }
}

// ---------------- Mascot ----------------

enum class Mood { HAPPY, WORRIED, SAD }

/**
 * The fridge mascot, drawn with Canvas so it scales crisply.
 * [eyeOpen] 0..1 drives blinking, [leafAngle] sways the sprout, [mood] changes the mouth and adds a sweat drop / tear.
 */
@Composable
fun FridgeMascot(
    modifier: Modifier = Modifier,
    wink: Boolean = true,
    mood: Mood = Mood.HAPPY,
    eyeOpen: Float = 1f,
    leafAngle: Float = 0f,
) {
    val green = Color(0xFF2E7D32)
    val leafA = Color(0xFF43A047)
    val leafB = Color(0xFF7CC576)
    val body = Color(0xFFF7FBF4)
    val outline = Color(0xFF2E5E33)
    val cheek = Color(0xFFF7A9A0)
    val dark = Color(0xFF1E2E20)
    val tear = Color(0xFF7EC8F2)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.025f
        val round = androidx.compose.ui.graphics.StrokeCap.Round
        val bx = w * 0.22f; val by = h * 0.2f; val bw = w * 0.56f; val bh = h * 0.68f
        val r = CornerRadius(w * 0.1f)
        // shadow
        drawOval(Color(0x22000000), Offset(bx, by + bh - h * 0.02f), Size(bw, h * 0.08f))
        // body
        drawRoundRect(body, Offset(bx, by), Size(bw, bh), r)
        drawRoundRect(outline, Offset(bx, by), Size(bw, bh), r, style = Stroke(stroke))
        // freezer door line
        val split = by + bh * 0.3f
        drawLine(outline, Offset(bx, split), Offset(bx + bw, split), stroke)
        // handles
        drawLine(green, Offset(bx + bw * 0.14f, by + bh * 0.1f), Offset(bx + bw * 0.14f, by + bh * 0.22f), stroke * 1.6f, cap = round)
        drawLine(green, Offset(bx + bw * 0.14f, split + bh * 0.08f), Offset(bx + bw * 0.14f, split + bh * 0.28f), stroke * 1.6f, cap = round)
        // eyes (blink = squash vertically)
        val ey = split + bh * 0.2f
        val er = w * 0.035f
        val open = eyeOpen.coerceIn(0.08f, 1f)
        fun eye(cx: Float) {
            if (open < 0.25f) {
                drawLine(dark, Offset(cx - er, ey), Offset(cx + er, ey), stroke * 1.2f, cap = round)
            } else {
                drawOval(dark, Offset(cx - er, ey - er * open), Size(er * 2, er * 2 * open))
                drawCircle(Color.White, w * 0.012f, Offset(cx + w * 0.01f, ey - w * 0.012f * open))
            }
        }
        eye(bx + bw * 0.38f)
        if (wink && mood == Mood.HAPPY) {
            val p = Path().apply {
                moveTo(bx + bw * 0.62f, ey)
                quadraticTo(bx + bw * 0.7f, ey - h * 0.035f, bx + bw * 0.78f, ey)
            }
            drawPath(p, dark, style = Stroke(stroke * 1.2f, cap = round))
        } else {
            eye(bx + bw * 0.7f)
        }
        // worried / sad eyebrows
        if (mood != Mood.HAPPY) {
            val lift = if (mood == Mood.SAD) h * 0.03f else h * 0.018f
            drawLine(dark, Offset(bx + bw * 0.3f, ey - h * 0.045f), Offset(bx + bw * 0.44f, ey - h * 0.045f - lift), stroke, cap = round)
            drawLine(dark, Offset(bx + bw * 0.78f, ey - h * 0.045f), Offset(bx + bw * 0.64f, ey - h * 0.045f - lift), stroke, cap = round)
        }
        // cheeks
        drawOval(cheek, Offset(bx + bw * 0.2f, ey + h * 0.03f), Size(w * 0.07f, h * 0.035f))
        drawOval(cheek, Offset(bx + bw * 0.74f, ey + h * 0.03f), Size(w * 0.07f, h * 0.035f))
        // mouth
        val mx0 = bx + bw * 0.42f; val mx1 = bx + bw * 0.66f; val mxc = bx + bw * 0.54f; val my = ey + h * 0.07f
        when (mood) {
            Mood.HAPPY -> {
                val smile = Path().apply { moveTo(mx0, my - h * 0.01f); quadraticTo(mxc, my + h * 0.06f, mx1, my - h * 0.01f); close() }
                drawPath(smile, Color(0xFFC0392B))
                drawPath(smile, dark, style = Stroke(stroke))
            }
            Mood.WORRIED -> {
                val wavy = Path().apply {
                    moveTo(mx0, my + h * 0.01f)
                    quadraticTo(mx0 + (mxc - mx0) / 2, my - h * 0.015f, mxc, my + h * 0.01f)
                    quadraticTo(mxc + (mx1 - mxc) / 2, my + h * 0.035f, mx1, my + h * 0.01f)
                }
                drawPath(wavy, dark, style = Stroke(stroke, cap = round))
                // sweat drop
                val sx = bx + bw * 0.9f; val sy = by + bh * 0.36f
                val drop = Path().apply { moveTo(sx, sy); quadraticTo(sx + w * 0.035f, sy + h * 0.05f, sx, sy + h * 0.055f); quadraticTo(sx - w * 0.035f, sy + h * 0.05f, sx, sy) }
                drawPath(drop, tear)
            }
            Mood.SAD -> {
                val frown = Path().apply { moveTo(mx0, my + h * 0.03f); quadraticTo(mxc, my - h * 0.025f, mx1, my + h * 0.03f) }
                drawPath(frown, dark, style = Stroke(stroke, cap = round))
                // tear
                val tx = bx + bw * 0.38f; val ty = ey + er + h * 0.005f
                drawOval(tear, Offset(tx - w * 0.015f, ty), Size(w * 0.03f, h * 0.045f))
            }
        }
        // legs
        drawRoundRect(outline, Offset(bx + bw * 0.18f, by + bh), Size(bw * 0.1f, h * 0.04f), CornerRadius(4f))
        drawRoundRect(outline, Offset(bx + bw * 0.72f, by + bh), Size(bw * 0.1f, h * 0.04f), CornerRadius(4f))
        // leaves on top, swaying around the stem
        val cx = w * 0.5f; val cy = by - h * 0.005f
        rotate(leafAngle, Offset(cx, cy)) {
            val l1 = Path().apply { moveTo(cx, cy); cubicTo(cx - w * 0.04f, cy - h * 0.12f, cx - w * 0.16f, cy - h * 0.13f, cx - w * 0.2f, cy - h * 0.1f); cubicTo(cx - w * 0.15f, cy - h * 0.02f, cx - w * 0.06f, cy, cx, cy) }
            val l2 = Path().apply { moveTo(cx, cy); cubicTo(cx + w * 0.04f, cy - h * 0.12f, cx + w * 0.16f, cy - h * 0.13f, cx + w * 0.2f, cy - h * 0.1f); cubicTo(cx + w * 0.15f, cy - h * 0.02f, cx + w * 0.06f, cy, cx, cy) }
            drawPath(l1, leafA); drawPath(l2, leafB)
            drawLine(green, Offset(cx, cy), Offset(cx, cy - h * 0.05f), stroke)
        }
    }
}

/**
 * The mascot, alive: breathes (squash & stretch), bobs, blinks every few seconds and sways its leaves.
 * Tapping makes it jump; [onPoke] lets the screen react (e.g. say something).
 */
@Composable
fun AnimatedMascot(modifier: Modifier = Modifier, mood: Mood = Mood.HAPPY, wink: Boolean = false, onPoke: (() -> Unit)? = null) {
    val t = rememberInfiniteTransition(label = "mascot")
    val bob by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")
    val leaf by t.animateFloat(-7f, 7f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "leaf")
    val blink by t.animateFloat(
        1f, 1f,
        infiniteRepeatable(keyframes { durationMillis = 3800; 1f at 0; 1f at 3500; 0f at 3600; 1f at 3720 }), label = "blink",
    )
    val jump = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    Box(
        modifier
            .graphicsLayer {
                // breathe: slightly wider when low, taller when high (squash & stretch)
                val squash = (bob - 0.5f) * 0.04f
                scaleX = 1f - squash + jump.value * 0.05f
                scaleY = 1f + squash + jump.value * 0.05f
                translationY = -bob * size.height * 0.03f - jump.value * size.height * 0.18f
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
            }
            .then(
                if (onPoke != null) Modifier.clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                ) {
                    view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                    scope.launch {
                        jump.snapTo(0f)
                        jump.animateTo(1f, tween(160, easing = FastOutSlowInEasing))
                        jump.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMediumLow))
                    }
                    onPoke()
                } else Modifier
            ),
    ) {
        FridgeMascot(Modifier.fillMaxSize(), wink = wink, mood = mood, eyeOpen = blink, leafAngle = leaf)
    }
}

@Composable
fun GradientHeader(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(20.dp)).background(
            Brush.linearGradient(listOf(FF.colors.mint, FF.colors.mintStrong))
        ),
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderTimeDialog(hour: Int, minute: Int, onDismiss: () -> Unit, onConfirm: (Int, Int) -> Unit) {
    val st = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Reminder time")) },
        text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(st) } },
        confirmButton = { TextButton({ onConfirm(st.hour, st.minute) }) { Text(t("Save")) } },
        dismissButton = { TextButton(onDismiss) { Text(t("Cancel")) } },
    )
}

fun formatTime(h: Int, m: Int) = "%02d:%02d".format(h, m)
