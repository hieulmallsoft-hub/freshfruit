package com.fridgefirst.app.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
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

private data class OnboardPage(val art: List<String>, val title: String, val body: String)

private val PAGES = listOf(
    OnboardPage(listOf("🥛", "🧀", "🥚", "🍅", "🥬", "🥕"), "Track Expiry Easily", "Know what to use first and\nreduce food waste"),
    OnboardPage(listOf("🔔", "⏰", "🥗"), "Get Smart Reminders", "We'll alert you before food\ngoes bad, every morning"),
    OnboardPage(listOf("🛒", "🍎", "🍞"), "Shop Smarter", "Build your shopping list and\nmove groceries into your fridge"),
)

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val pager = rememberPagerState { PAGES.size }
    val scope = rememberCoroutineScope()
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDone) { Text(t("Skip"), color = FF.colors.text) }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { i ->
            val p = PAGES[i]
            // Parallax: the art shrinks, tilts and drifts as the page slides away.
            val off = ((pager.currentPage - i) + pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.weight(0.3f))
                Box(Modifier.graphicsLayer {
                    val sc = 1f - kotlin.math.abs(off) * 0.25f
                    scaleX = sc; scaleY = sc; translationX = off * size.width * 0.35f; rotationZ = off * -8f
                    alpha = 1f - kotlin.math.abs(off) * 0.6f
                }) { OnboardArt(i, p.art) }
                Spacer(Modifier.weight(0.3f))
                Text(t(p.title), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Text(t(p.body), style = MaterialTheme.typography.bodyLarge, color = FF.colors.subtext, textAlign = TextAlign.Center)
                Spacer(Modifier.weight(0.2f))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(PAGES.size) { i ->
                val sel = pager.currentPage == i
                val w by animateDpAsState(if (sel) 26.dp else 8.dp, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow), label = "dot")
                Box(
                    Modifier.height(8.dp).width(w).clip(CircleShape)
                        .background(if (sel) MaterialTheme.colorScheme.primary else FF.colors.mintStrong),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        val last = pager.currentPage == PAGES.lastIndex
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

@Composable
private fun OnboardArt(index: Int, art: List<String>) {
    if (index == 0) {
        // An open fridge full of food.
        Box(
            Modifier.size(260.dp, 300.dp).clip(RoundedCornerShape(24.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFF1F4F5), Color(0xFFDCE3E6)))),
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                art.chunked(3).forEachIndexed { row, items ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        items.forEachIndexed { k, e -> Text(e, fontSize = 40.sp, modifier = Modifier.appear(row * 3 + k).floaty(4.dp, 1800 + k * 300)) }
                    }
                    if (row == 0) HorizontalDivider(thickness = 3.dp, color = Color(0xFFC3CDD1))
                }
                HorizontalDivider(thickness = 3.dp, color = Color(0xFFC3CDD1))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("🥦", "🍓", "🧃").forEachIndexed { k, e -> Text(e, fontSize = 36.sp, modifier = Modifier.appear(6 + k).floaty(4.dp, 2000 + k * 250)) }
                }
            }
        }
    } else {
        Box(Modifier.size(260.dp).clip(CircleShape).background(FF.colors.mint), contentAlignment = Alignment.Center) {
            Text(art[0], fontSize = 110.sp, modifier = Modifier.wiggle())
            Text(art[1], fontSize = 48.sp, modifier = Modifier.align(Alignment.TopEnd).padding(24.dp).floaty(10.dp, 1900))
            Text(art[2], fontSize = 48.sp, modifier = Modifier.align(Alignment.BottomStart).padding(24.dp).floaty(10.dp, 2300))
        }
    }
}
