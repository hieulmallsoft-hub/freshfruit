package com.fridgefirst.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgefirst.app.data.AppState
import com.fridgefirst.app.data.FoodItem
import com.fridgefirst.app.data.FreshStatus
import com.fridgefirst.app.i18n.t
import com.fridgefirst.app.i18n.tf
import com.fridgefirst.app.ui.components.*
import com.fridgefirst.app.ui.theme.FF
import java.time.LocalTime

enum class StatFilter { ALL, EXPIRING, EXPIRED }

@Composable
fun HomeScreen(
    state: AppState,
    alertCount: Int,
    onBell: () -> Unit,
    onStat: (StatFilter) -> Unit,
    onUseFirst: () -> Unit,
    onItem: (FoodItem) -> Unit,
    onAddFood: () -> Unit,
    onShopping: () -> Unit,
    onShare: () -> Unit,
    onRecipes: () -> Unit,
    onRecipe: (String) -> Unit,
    onStats: () -> Unit,
) {
    val remind = state.settings.remindDays
    val expiring = state.foods.filter { it.status(remind) == FreshStatus.EXPIRING }.sortedBy { it.expiryDate }
    val expired = state.foods.filter { it.status(remind) == FreshStatus.EXPIRED }
    val hour = LocalTime.now().hour
    val greet = when (hour) { in 5..11 -> "Good morning!"; in 12..17 -> "Good afternoon!"; else -> "Good evening!" }
    val greetEmoji = when (hour) { in 5..11 -> "☀️"; in 12..17 -> "🌤️"; else -> "🌙" }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🌱", fontSize = 22.sp)
                Spacer(Modifier.width(6.dp))
                Text("FridgeFirst", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                IconButton(onClick = onBell) {
                    BadgedBox(badge = { if (alertCount > 0) Badge { Text("$alertCount") } }) {
                        Icon(Icons.Outlined.Notifications, t("Notifications"))
                    }
                }
            }
        }
        item {
            val n = state.settings.userName
            val sub = if (n == com.fridgefirst.app.data.Settings().userName) t("Here's your fridge status today") else tf("Hi %s, here's your fridge status today", n.substringBefore(' '))
            MascotHeader("${t(greet)} $greetEmoji", sub, state.foods.size, expiring.size, expired.size, Modifier.appear(0))
        }
        item {
            Row(Modifier.appear(1), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard(Modifier.weight(1f), "🧺", state.foods.size, t("Items"), FF.colors.mint, MaterialTheme.colorScheme.primary) { onStat(StatFilter.ALL) }
                StatCard(Modifier.weight(1f), "⏳", expiring.size, t("Expiring"), FF.colors.warnBg, FF.colors.warn) { onStat(StatFilter.EXPIRING) }
                StatCard(Modifier.weight(1f), "⚠️", expired.size, t("Expired"), FF.colors.dangerBg, FF.colors.danger) { onStat(StatFilter.EXPIRED) }
            }
        }
        item {
            val first = (expired + expiring).ifEmpty { state.foods.sortedBy { it.expiryDate } }.take(3)
            FFCard(Modifier.appear(2).fillMaxWidth(), color = FF.colors.warnBg, onClick = onUseFirst) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                        Text("🥗", fontSize = 30.sp, modifier = Modifier.wiggle())
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t("Use These First"), style = MaterialTheme.typography.titleMedium, color = FF.colors.warn, fontWeight = FontWeight.Bold)
                        Text(
                            if (first.isEmpty()) t("Your fridge is empty") else first.joinToString(" · ") { it.name },
                            style = MaterialTheme.typography.bodySmall, color = FF.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = FF.colors.warn)
                }
            }
        }
        if (expiring.isNotEmpty() || expired.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed((expired + expiring).take(10), key = { _, f -> f.id }) { i, f -> UrgentCard(f, remind, Modifier.appear(3 + i)) { onItem(f) } }
                }
            }
        }
        item { SectionTitle(t("Quick Actions"), Modifier.appear(3)) }
        item {
            Row(Modifier.appear(4), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickAction(Modifier.weight(1f), "📸", FF.colors.peach, t("Add Food"), onAddFood)
                QuickAction(Modifier.weight(1f), "🛒", FF.colors.butter, t("Shopping List"), onShopping)
                QuickAction(Modifier.weight(1f), "📤", FF.colors.lavender, t("Share list"), onShare)
            }
        }
        item {
            val ideas = remember(state.foods, remind) { com.fridgefirst.app.data.suggestRecipes(state.foods, remind).take(6) }
            if (ideas.isNotEmpty()) Column(Modifier.appear(5), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle(t("Recipe Ideas")) { TextButton(onRecipes) { Text(t("See all")) } }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(ideas, key = { it.recipe.id }) { m -> RecipeMiniCard(m) { onRecipe(m.recipe.id) } }
                }
            }
        }
        item {
            val weekAgo = System.currentTimeMillis() - 7 * 86_400_000L
            val recentLogs = state.logs.filter { it.timestamp >= weekAgo }
            val used = recentLogs.count { it.type == com.fridgefirst.app.data.LogType.USED }
            val wasted = recentLogs.count { it.type == com.fridgefirst.app.data.LogType.DISCARDED }
            FFCard(Modifier.appear(6).fillMaxWidth(), onClick = onStats) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    EmojiBadge("📊", FF.colors.sky, 48.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t("Waste Insights"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(tf("Last 7 days: %d used up, %d thrown away", used, wasted), style = MaterialTheme.typography.bodySmall, color = FF.colors.subtext)
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = FF.colors.subtext)
                }
            }
        }
        item {
            val recent = state.foods.sortedByDescending { it.addedAt }.take(4)
            if (recent.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle(t("Recently Added"))
                    recent.forEachIndexed { i, f -> FoodRow(f, remind, { onItem(f) }, index = 7 + i) }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun StatCard(modifier: Modifier, emoji: String, value: Int, label: String, bg: Color, fg: Color, onClick: () -> Unit) {
    FFCard(modifier, color = bg, onClick = onClick) {
        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.floaty(3.dp, 1600 + emoji.hashCode() % 600).size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)), contentAlignment = Alignment.Center) {
                Text(emoji, fontSize = 20.sp)
            }
            Spacer(Modifier.height(4.dp))
            AnimatedCount(value, MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black), fg)
            Text(label, style = MaterialTheme.typography.labelMedium, color = fg)
        }
    }
}

@Composable
private fun UrgentCard(f: FoodItem, remind: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FFCard(modifier.width(132.dp), onClick = onClick) {
        Column(Modifier.padding(10.dp)) {
            FoodVisual(f, Modifier.fillMaxWidth().height(72.dp), emojiSize = 36)
            Spacer(Modifier.height(8.dp))
            Text(f.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            StatusLine(f, remind)
        }
    }
}

@Composable
private fun QuickAction(modifier: Modifier, emoji: String, tint: Color, label: String, onClick: () -> Unit) {
    FFCard(modifier, onClick = onClick) {
        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            EmojiBadge(emoji, tint, 50.dp, Modifier.floaty(2.dp, 2000 + emoji.hashCode() % 700))
            Spacer(Modifier.height(8.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Friendly header: the mascot reacts to the fridge (happy / worried / sad) and chats in a speech bubble. Tap it! */
@Composable
private fun MascotHeader(greeting: String, sub: String, total: Int, expiring: Int, expired: Int, modifier: Modifier = Modifier) {
    val mood = when { expired > 0 -> Mood.SAD; expiring > 0 -> Mood.WORRIED; else -> Mood.HAPPY }
    val status = when {
        total == 0 -> t("I'm feeling empty... let's add some food!")
        expired == 1 -> t("Uh-oh! 1 item has expired 😢")
        expired > 1 -> tf("Uh-oh! %d items have expired 😢", expired)
        expiring == 1 -> t("1 item needs some love soon!")
        expiring > 1 -> tf("%d items need some love soon!", expiring)
        else -> t("Everything is fresh. Great job! 🥰")
    }
    val pokes = listOf(
        t("Hehe, that tickles! 😆"), t("Eat your veggies! 🥦"), t("Let's save food today! 🌱"),
        t("I keep things cool 😎"), t("Snack time? 🍎"), t("You're doing great! 💚"),
    )
    var line by remember(status) { mutableStateOf(status) }
    var pokeCount by remember { mutableIntStateOf(0) }
    GradientHeader(modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 6.dp, end = 16.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            AnimatedMascot(Modifier.size(104.dp), mood = mood, wink = mood == Mood.HAPPY) {
                line = pokes[pokeCount % pokes.size]; pokeCount++
            }
            Column(Modifier.weight(1f)) {
                Text(greeting, style = MaterialTheme.typography.titleLarge)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = FF.colors.subtext)
                Spacer(Modifier.height(8.dp))
                // Speech bubble; the text swaps with a little pop whenever the mascot says something new.
                androidx.compose.animation.AnimatedContent(
                    line,
                    transitionSpec = {
                        (androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.8f,
                            animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.5f)))
                            .togetherWith(androidx.compose.animation.fadeOut())
                    },
                    label = "bubble",
                ) { msg ->
                    Box(
                        Modifier.clip(RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp))
                            .background(MaterialTheme.colorScheme.surface).padding(horizontal = 12.dp, vertical = 8.dp),
                    ) { Text(msg, style = MaterialTheme.typography.labelLarge, color = FF.colors.text) }
                }
            }
        }
    }
}
