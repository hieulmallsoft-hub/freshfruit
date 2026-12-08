package com.fridgefirst.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgefirst.app.data.*
import com.fridgefirst.app.i18n.t
import com.fridgefirst.app.i18n.tf
import com.fridgefirst.app.ui.components.*
import com.fridgefirst.app.ui.theme.FF
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class NFilter { ALL, SOON, EXPIRED, BOUGHT }

@Composable
fun NotificationsScreen(
    state: AppState,
    onBack: () -> Unit,
    onItem: (FoodItem) -> Unit,
    onSettings: (Settings) -> Unit,
    onTestNotification: () -> Unit,
    onClearHistory: () -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf(NFilter.ALL) }
    var showSettings by remember { mutableStateOf(false) }
    val remind = state.settings.remindDays
    val soon = state.foods.filter { it.status(remind) == FreshStatus.EXPIRING }.sortedBy { it.expiryDate }
    val expired = state.foods.filter { it.status(remind) == FreshStatus.EXPIRED }.sortedByDescending { it.expiryDate }
    val bought = state.logs.filter { it.type == LogType.BOUGHT }
    val today = LocalDate.now()
    val zone = ZoneId.systemDefault()
    val time = DateTimeFormatter.ofPattern("HH:mm")

    Column(Modifier.fillMaxSize()) {
        FFTopBar(t("Notifications"), onBack = onBack) {
            IconButton({ showSettings = true }) { Icon(Icons.Outlined.Settings, t("Settings")) }
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                GradientHeader(Modifier.fillMaxWidth().height(116.dp)) {
                    Column(Modifier.align(Alignment.CenterStart).padding(20.dp).fillMaxWidth(0.65f)) {
                        Text("🔔 ${t("Food Alerts")}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        Text(t("Stay on top of your food before it goes to waste"), style = MaterialTheme.typography.bodySmall, color = FF.colors.text)
                    }
                    Box(Modifier.align(Alignment.CenterEnd).padding(end = 20.dp)) {
                        Text("🔔", fontSize = 56.sp)
                        if (soon.size + expired.size > 0) Box(
                            Modifier.align(Alignment.TopEnd).size(22.dp).clip(CircleShape).background(FF.colors.danger),
                            contentAlignment = Alignment.Center,
                        ) { Text("!", color = Color.White, fontWeight = FontWeight.Bold) }
                    }
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FFChip(t("All"), filter == NFilter.ALL, { filter = NFilter.ALL }) }
                    item { FFChip("${t("Expiring Soon")} (${soon.size})", filter == NFilter.SOON, { filter = NFilter.SOON }) }
                    item { FFChip("${t("Expired")} (${expired.size})", filter == NFilter.EXPIRED, { filter = NFilter.EXPIRED }) }
                    item { FFChip("${t("Bought")} (${bought.size})", filter == NFilter.BOUGHT, { filter = NFilter.BOUGHT }) }
                }
            }
            if (!state.settings.notificationsEnabled) {
                item {
                    FFCard(Modifier.fillMaxWidth(), color = FF.colors.warnBg, onClick = { showSettings = true }) {
                        Text(t("Reminders are turned off. Tap to turn them on."), Modifier.padding(14.dp), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            val showFood = filter == NFilter.ALL || filter == NFilter.SOON || filter == NFilter.EXPIRED
            val foods = when (filter) { NFilter.SOON -> soon; NFilter.EXPIRED -> expired; NFilter.ALL -> soon + expired; else -> emptyList() }
            if (showFood && foods.isNotEmpty()) {
                item { SectionTitle(t("Today")) }
                items(foods, key = { "f" + it.id }) { f -> AlertCard(f) { onItem(f) } }
            }
            val logs = if (filter == NFilter.ALL || filter == NFilter.BOUGHT) bought else emptyList()
            if (logs.isNotEmpty()) {
                logs.groupBy { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }.forEach { (day, entries) ->
                    item(key = "d$day") {
                        SectionTitle(when (day) { today -> if (showFood && foods.isNotEmpty()) t("Bought today") else t("Today"); today.minusDays(1) -> t("Yesterday"); else -> day.format(DATE_FMT) })
                    }
                    items(entries, key = { "l" + it.id }) { l ->
                        FFCard(Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(FF.colors.mint), contentAlignment = Alignment.Center) {
                                    Text(l.emoji, fontSize = 26.sp)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(t("Bought"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                    Text("${l.itemName} · ${l.detail}", style = MaterialTheme.typography.bodySmall)
                                }
                                Text(Instant.ofEpochMilli(l.timestamp).atZone(zone).format(time), style = MaterialTheme.typography.labelSmall, color = FF.colors.subtext)
                            }
                        }
                    }
                }
            }
            if ((!showFood || foods.isEmpty()) && logs.isEmpty()) {
                item { EmptyState("🎉", t("All caught up!"), t("No alerts right now. Your food is fresh.")) }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }

    if (showSettings) {
        var enabled by remember { mutableStateOf(state.settings.notificationsEnabled) }
        var days by remember { mutableFloatStateOf(state.settings.remindDays.toFloat()) }
        var hour by remember { mutableIntStateOf(state.settings.reminderHour) }
        var minute by remember { mutableIntStateOf(state.settings.reminderMinute) }
        var pickTime by remember { mutableStateOf(false) }
        if (pickTime) ReminderTimeDialog(hour, minute, { pickTime = false }) { h, m -> hour = h; minute = m; pickTime = false }
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text(t("Notification settings")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t("Daily expiry reminders"), Modifier.weight(1f))
                        Switch(enabled, { enabled = it })
                    }
                    Text(tf("Remind me %d days before expiry", days.toInt()), style = MaterialTheme.typography.bodyMedium)
                    Slider(days, { days = it }, valueRange = 1f..7f, steps = 5)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t("Reminder time"), Modifier.weight(1f))
                        OutlinedButton({ pickTime = true }) { Text("⏰ " + formatTime(hour, minute)) }
                    }
                    TextButton(onTestNotification) { Text(t("Send a test notification")) }
                    TextButton({ onClearHistory(); showSettings = false }) { Text(t("Clear history"), color = FF.colors.danger) }
                }
            },
            confirmButton = {
                TextButton({ onSettings(state.settings.copy(notificationsEnabled = enabled, remindDays = days.toInt(), reminderHour = hour, reminderMinute = minute)); showSettings = false }) { Text(t("Save")) }
            },
            dismissButton = { TextButton({ showSettings = false }) { Text(t("Cancel")) } },
        )
    }
}

@Composable
private fun AlertCard(f: FoodItem, onClick: () -> Unit) {
    val d = f.daysLeft()
    val (bg, fg) = when {
        d < 0 -> FF.colors.dangerBg to FF.colors.danger
        d <= 1 -> FF.colors.dangerBg to FF.colors.danger
        else -> FF.colors.warnBg to FF.colors.warn
    }
    val title = when {
        d < 0 -> t("Expired")
        d == 0L -> t("Expiring Today")
        d == 1L -> t("Expiring Tomorrow")
        else -> tf("Expiring in %d Days", d)
    }
    FFCard(Modifier.fillMaxWidth(), color = bg, onClick = onClick) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            FoodVisual(f, Modifier.size(56.dp), emojiSize = 30)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = fg, fontWeight = FontWeight.Bold)
                Text("${f.name} · ${f.quantityText}", style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Schedule, null, Modifier.size(12.dp), tint = fg)
                    Spacer(Modifier.width(4.dp))
                    Text("${f.expiryDate.format(DATE_FMT)} (${daysLeftText(f)})", style = MaterialTheme.typography.labelSmall, color = fg)
                }
            }
            Icon(Icons.Filled.ChevronRight, null, tint = fg)
        }
    }
}
