package com.fridgefirst.app.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgefirst.app.i18n.t
import com.fridgefirst.app.i18n.tf
import com.fridgefirst.app.ui.components.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateDpAsState
import com.fridgefirst.app.ui.theme.FF
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(ready: Boolean, onFinished: () -> Unit) {
    val progress = remember { Animatable(0f) }
    // Mascot pops in with an overshoot, then the title drops in.
    val pop = remember { Animatable(0f) }
    val title = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessLow)) }
        launch { delay(250); title.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow)) }
        progress.animateTo(1f, tween(1600, easing = LinearOutSlowInEasing))
    }
    LaunchedEffect(ready, progress.value >= 1f) {
        if (ready && progress.value >= 1f) { delay(150); onFinished() }
    }
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFF7FBF3), FF.colors.mint, FF.colors.mintStrong))),
    ) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(48.dp))
            Column(
                Modifier.graphicsLayer { alpha = title.value.coerceIn(0f, 1f); translationY = (1f - title.value) * -60f },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("🌱", fontSize = 34.sp, modifier = Modifier.wiggle())
                Text("FridgeFirst", style = MaterialTheme.typography.headlineLarge, color = Color(0xFF1B5E20))
                Spacer(Modifier.height(6.dp))
                Text(t("Never let your food\ngo to waste"), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleMedium, color = Color(0xFF3D5A40))
            }
            Spacer(Modifier.weight(1f))
            Box(contentAlignment = Alignment.BottomCenter) {
                AnimatedMascot(Modifier.size(260.dp).scale(pop.value), wink = true)
                Row(Modifier.width(300.dp).scale(pop.value), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("🍅", fontSize = 40.sp, modifier = Modifier.floaty(10.dp, 1700))
                    Text("🥕", fontSize = 40.sp, modifier = Modifier.padding(bottom = 30.dp).floaty(10.dp, 2100))
                }
            }
            Spacer(Modifier.weight(1f))
            LinearProgressIndicator(
                progress = { progress.value },
                modifier = Modifier.width(140.dp).height(6.dp).clip(RoundedCornerShape(50)),
                color = Color(0xFF2E7D32), trackColor = Color.White,
                drawStopIndicator = {},
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** The first-run guide: five short pages on how the app is actually used. */
private data class GuidePage(val step: String, val title: String, val body: String, val art: @Composable () -> Unit)

private val GUIDE = listOf(
    GuidePage("1", "Add food in seconds", "Tap ＋, then scan the barcode, snap the receipt\nor just type the name. We guess the expiry for you.") { AddArt() },
    GuidePage("2", "Colors tell you what to eat first", "Red: today or already past. Yellow: soon.\nGreen: still fresh. Start with the red ones.") { ColorsArt() },
    GuidePage("3", "A nudge every morning", "We remind you before food goes bad,\nwith an idea of what to cook with it.") { ReminderArt() },
    GuidePage("4", "Shop, then move it all in", "Tick items off your shopping list.\nOne tap puts everything you bought into the fridge.") { ShoppingArt() },
    GuidePage("5", "Cook with what you have", "Ask the assistant or open Recipes for meals\nthat use your oldest food first.") { CookArt() },
)

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val pager = rememberPagerState { GUIDE.size }
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(t("How it works"), style = MaterialTheme.typography.titleMedium, color = FF.colors.subtext, modifier = Modifier.weight(1f))
            TextButton(onClick = onDone) { Text(t("Skip"), color = FF.colors.text) }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { i ->
            val p = GUIDE[i]
            // Parallax: the art shrinks and drifts as the page slides away.
            val off = ((pager.currentPage - i) + pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.weight(0.25f))
                Box(
                    Modifier.size(300.dp).graphicsLayer {
                        val sc = 1f - kotlin.math.abs(off) * 0.2f
                        scaleX = sc; scaleY = sc; translationX = off * size.width * 0.3f
                        alpha = 1f - kotlin.math.abs(off) * 0.6f
                    },
                    contentAlignment = Alignment.Center,
                ) { p.art() }
                Spacer(Modifier.weight(0.25f))
                Box(
                    Modifier.size(30.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) { Text(p.step, color = Color.White, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(10.dp))
                Text(t(p.title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Text(t(p.body), style = MaterialTheme.typography.bodyLarge, color = FF.colors.subtext, textAlign = TextAlign.Center)
                Spacer(Modifier.weight(0.2f))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(GUIDE.size) { i ->
                val sel = pager.currentPage == i
                val w by animateDpAsState(if (sel) 26.dp else 8.dp, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow), label = "dot")
                Box(
                    Modifier.height(8.dp).width(w).clip(CircleShape)
                        .background(if (sel) MaterialTheme.colorScheme.primary else FF.colors.mintStrong),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        val last = pager.currentPage == GUIDE.lastIndex
        Button(
            onClick = { if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
            modifier = Modifier.fillMaxWidth().height(56.dp).pulse(last, 1.03f),
            shape = RoundedCornerShape(50),
        ) {
            Text(if (last) t("Get Started") else t("Next"), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null)
        }
    }
}

// ---------------- guide illustrations: small mock-ups of the real screens ----------------

@Composable
private fun MockCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, FF.colors.outline, RoundedCornerShape(18.dp)).padding(14.dp),
        content = content,
    )
}

@Composable
private fun MockRow(emoji: String, name: String, tag: String, color: Color, bg: Color, index: Int) {
    Row(Modifier.fillMaxWidth().appear(index).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(FF.colors.mint), contentAlignment = Alignment.Center) {
            Text(emoji, fontSize = 22.sp)
        }
        Spacer(Modifier.width(10.dp))
        Text(name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text(tag, color = color, fontWeight = FontWeight.Bold, fontSize = 12.sp,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

@Composable
private fun AddArt() {
    Box(Modifier.size(300.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(260.dp).clip(CircleShape).background(FF.colors.mint))
        Box(
            Modifier.size(84.dp).pulse(true, 1.08f).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) { Text("＋", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold) }
        @Composable fun Chip(text: String, m: Modifier, i: Int) = Text(
            text, style = MaterialTheme.typography.labelLarge,
            modifier = m.appear(i).floaty(6.dp, 1800 + i * 300).clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surface).border(1.dp, FF.colors.outline, RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
        Chip("▥ " + t("Barcode"), Modifier.align(Alignment.TopCenter).padding(top = 34.dp), 0)
        Chip("🧾 " + t("Receipt"), Modifier.align(Alignment.BottomStart).padding(start = 4.dp, bottom = 56.dp), 1)
        Chip("⌨️ " + t("Type"), Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 56.dp), 2)
    }
}

@Composable
private fun ColorsArt() {
    MockCard(Modifier.width(290.dp)) {
        MockRow("🥛", t("Milk"), t("Today"), FF.colors.danger, FF.colors.dangerBg, 0)
        MockRow("🥬", t("Lettuce"), tf("%d days", 2), FF.colors.warn, FF.colors.warnBg, 1)
        MockRow("🧀", t("Cheese"), tf("%d days", 12), MaterialTheme.colorScheme.primary, FF.colors.mint, 2)
    }
}

@Composable
private fun ReminderArt() {
    Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
        Text("⏰", fontSize = 120.sp, modifier = Modifier.align(Alignment.TopCenter).wiggle())
        MockCard(Modifier.width(290.dp).align(Alignment.BottomCenter).appear(1).floaty(4.dp, 2400)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🌱", fontSize = 14.sp)
                Spacer(Modifier.width(6.dp))
                Text("FridgeFirst · 8:00", style = MaterialTheme.typography.labelMedium, color = FF.colors.subtext)
            }
            Spacer(Modifier.height(6.dp))
            Text(t("Milk expires today"), style = MaterialTheme.typography.titleSmall)
            Text(t("Use it in a smoothie or pancakes 🥞"), style = MaterialTheme.typography.bodyMedium, color = FF.colors.subtext)
        }
    }
}

@Composable
private fun ShoppingArt() {
    MockCard(Modifier.width(290.dp)) {
        listOf("🥚" to "Eggs", "🍞" to "Bread", "🍎" to "Apples").forEachIndexed { i, (e, n) ->
            Row(Modifier.fillMaxWidth().appear(i).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                    Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Text("$e  ${t(n)}", style = MaterialTheme.typography.titleSmall)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "→ 🧊 " + t("Move to fridge"), color = Color.White, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.fillMaxWidth().appear(3).pulse(true, 1.03f).clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primary).padding(vertical = 10.dp),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CookArt() {
    Box(Modifier.size(290.dp), contentAlignment = Alignment.Center) {
        Text("🍳", fontSize = 110.sp, modifier = Modifier.align(Alignment.TopCenter).floaty(8.dp, 2000))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                t("What can I cook tonight?"), color = Color.White, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.align(Alignment.End).appear(0).clip(RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp))
                    .background(MaterialTheme.colorScheme.primary).padding(horizontal = 12.dp, vertical = 8.dp),
            )
            Text(
                "🤖 " + t("Milk and eggs expire soon: try pancakes!"), style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.appear(1).clip(RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp))
                    .background(MaterialTheme.colorScheme.surface).border(1.dp, FF.colors.outline, RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}
