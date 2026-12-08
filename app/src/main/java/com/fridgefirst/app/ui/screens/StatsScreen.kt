package com.fridgefirst.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgefirst.app.data.*
import com.fridgefirst.app.i18n.LocalLang
import com.fridgefirst.app.i18n.t
import com.fridgefirst.app.i18n.tf
import com.fridgefirst.app.ui.components.*
import com.fridgefirst.app.ui.theme.FF
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlin.math.roundToInt

private enum class Period(val label: String) { WEEK("Week"), MONTH("Month"), HALF_YEAR("6 Months") }

private data class Bucket(val label: String, val fullLabel: String, val start: LocalDate, val end: LocalDate, val used: Int, val wasted: Int)

/** Chart series colors, validated with the dataviz palette checker for light and dark surfaces. */
private data class SeriesColors(val used: Color, val wasted: Color)

private val LightSeries = SeriesColors(Color(0xFF2E7D32), Color(0xFFE8833A))
private val DarkSeries = SeriesColors(Color(0xFF2F7F3A), Color(0xFFE3803A))

private fun buckets(period: Period, logs: List<ActivityLog>, lang: AppLanguage, shift: Int = 0): List<Bucket> {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now()
    val vi = lang == AppLanguage.VI
    val ranges: List<Triple<String, String, Pair<LocalDate, LocalDate>>> = when (period) {
        Period.WEEK -> (6 downTo 0).map { i ->
            val d = today.minusDays(i.toLong() + 7L * shift)
            val dow = d.dayOfWeek.value // 1 = Monday
            val short = if (vi) (if (dow == 7) "CN" else "T${dow + 1}") else d.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
            Triple(short, d.format(DateTimeFormatter.ofPattern(if (vi) "d/M" else "MMM d")), d to d.plusDays(1))
        }
        Period.MONTH -> (3 downTo 0).map { i ->
            val end = today.plusDays(1).minusDays(7L * i + 28L * shift)
            val start = end.minusDays(7)
            val f = DateTimeFormatter.ofPattern(if (vi) "d/M" else "MMM d")
            Triple(start.format(f), "${start.format(f)} – ${end.minusDays(1).format(f)}", start to end)
        }
        Period.HALF_YEAR -> (5 downTo 0).map { i ->
            val ym = YearMonth.now().minusMonths(i.toLong() + 6L * shift)
            val label = if (vi) "Th${ym.monthValue}" else ym.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
            Triple(label, if (vi) "Tháng ${ym.monthValue}/${ym.year}" else "${label} ${ym.year}", ym.atDay(1) to ym.plusMonths(1).atDay(1))
        }
    }
    val dated = logs.filter { it.type == LogType.USED || it.type == LogType.DISCARDED }
        .map { it to Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }
    return ranges.map { (short, full, r) ->
        val inRange = dated.filter { (_, d) -> !d.isBefore(r.first) && d.isBefore(r.second) }
        Bucket(short, full, r.first, r.second,
            used = inRange.count { it.first.type == LogType.USED },
            wasted = inRange.count { it.first.type == LogType.DISCARDED })
    }
}

@Composable
fun StatsScreen(state: AppState, onBack: () -> Unit) {
    var period by rememberSaveable { mutableStateOf(Period.WEEK) }
    var selected by remember(period) { mutableStateOf<Int?>(null) }
    var showTable by rememberSaveable { mutableStateOf(false) }
    val lang = LocalLang.current
    val data = remember(period, state.logs, lang) { buckets(period, state.logs, lang) }
    val prev = remember(period, state.logs, lang) { buckets(period, state.logs, lang, shift = 1) }
    val used = data.sumOf { it.used }
    val wasted = data.sumOf { it.wasted }
    val rate = if (used + wasted == 0) 0 else (wasted * 100.0 / (used + wasted)).roundToInt()
    val prevUsed = prev.sumOf { it.used }
    val prevWasted = prev.sumOf { it.wasted }
    val prevRate = if (prevUsed + prevWasted == 0) null else (prevWasted * 100.0 / (prevUsed + prevWasted)).roundToInt()
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val series = if (dark) DarkSeries else LightSeries

    val periodStart = data.first().start
    val zone = ZoneId.systemDefault()
    val topWasted = state.logs.asSequence()
        .filter { it.type == LogType.DISCARDED && !Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate().isBefore(periodStart) }
        .groupBy { it.itemName }
        .map { (n, l) -> Triple(n, l.first().emoji, l.size) }
        .sortedByDescending { it.third }.take(5).toList()

    Column(Modifier.fillMaxSize()) {
        FFTopBar(t("Waste Insights"), onBack = onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SegmentedToggle(Period.entries.map { t(it.label) }, period.ordinal, { period = Period.entries[it] }, Modifier.fillMaxWidth())

            // Headline numbers
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(Modifier.weight(1f), "🍽️", "$used", t("Used up"))
                StatTile(Modifier.weight(1f), "🗑️", "$wasted", t("Thrown away"))
                StatTile(Modifier.weight(1f), "♻️", "$rate%", t("Waste rate"))
            }
            if (prevRate != null && used + wasted > 0) {
                val diff = rate - prevRate
                val (icon, text, color) = when {
                    diff < 0 -> Triple(Icons.AutoMirrored.Filled.TrendingDown, tf("%d%% less waste than the previous period. Great job!", -diff), MaterialTheme.colorScheme.primary)
                    diff > 0 -> Triple(Icons.AutoMirrored.Filled.TrendingUp, tf("%d%% more waste than the previous period. Check \"Use These First\" daily.", diff), FF.colors.danger)
                    else -> Triple(Icons.AutoMirrored.Filled.TrendingFlat, t("Same waste rate as the previous period."), FF.colors.subtext)
                }
                FFCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, null, tint = color)
                        Spacer(Modifier.width(10.dp))
                        Text(text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // Chart
            FFCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(t("Used vs. thrown away"), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        LegendDot(series.used, t("Used up"))
                        LegendDot(series.wasted, t("Thrown away"))
                    }
                    Spacer(Modifier.height(8.dp))
                    // Tooltip line for the tapped group (keeps numbers off the bars).
                    val sel = selected?.let { data.getOrNull(it) }
                    Text(
                        if (sel != null) "${sel.fullLabel}:  ${t("Used up")} ${sel.used} · ${t("Thrown away")} ${sel.wasted}"
                        else t("Tap a bar to see the numbers"),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (sel != null) FF.colors.text else FF.colors.subtext,
                        modifier = Modifier.height(20.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    GroupedBarChart(data, series, selected, { selected = if (selected == it) null else it },
                        Modifier.fillMaxWidth().height(210.dp))
                    TextButton({ showTable = !showTable }, contentPadding = PaddingValues(0.dp)) {
                        Text(if (showTable) t("Hide table") else t("Show as table"))
                    }
                    if (showTable) DataTable(data)
                }
            }

            // Most wasted
            FFCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(t("Most thrown away"), style = MaterialTheme.typography.titleMedium)
                    if (topWasted.isEmpty()) {
                        Text(t("Nothing thrown away in this period. 🎉"), color = FF.colors.subtext)
                    } else {
                        val max = topWasted.first().third
                        topWasted.forEach { (n, e, c) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(e, fontSize = 20.sp, modifier = Modifier.width(30.dp))
                                Column(Modifier.weight(1f)) {
                                    Row {
                                        Text(n, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                        Text("×$c", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(FF.colors.outline)) {
                                        Box(Modifier.fillMaxWidth(c / max.toFloat()).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(series.wasted))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Text(t("Counts every time you mark food as used or throw it away."),
                style = MaterialTheme.typography.labelSmall, color = FF.colors.subtext, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp))
        }
    }
}

@Composable
private fun StatTile(modifier: Modifier, emoji: String, value: String, label: String) {
    FFCard(modifier) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(emoji, fontSize = 18.sp)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = FF.colors.subtext, maxLines = 1)
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = FF.colors.text)
    }
}

private fun niceMax(v: Int): Int {
    if (v <= 4) return 4
    val step = listOf(1, 2, 5, 10, 20, 25, 50, 100, 200, 250, 500).first { ceil(v / it.toDouble()) <= 4 }
    return step * ceil(v / step.toDouble()).toInt()
}

@Composable
private fun GroupedBarChart(data: List<Bucket>, series: SeriesColors, selected: Int?, onSelect: (Int) -> Unit, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val axisColor = FF.colors.subtext
    val gridColor = FF.colors.outline
    val highlight = FF.colors.mint
    val labelStyle = TextStyle(fontSize = 11.sp, color = axisColor)
    val maxV = niceMax(data.maxOf { maxOf(it.used, it.wasted) })
    Canvas(
        modifier.pointerInput(data) {
            detectTapGestures { pos ->
                val left = 30.dp.toPx()
                val groupW = (size.width - left) / data.size
                val i = ((pos.x - left) / groupW).toInt()
                if (i in data.indices) onSelect(i)
            }
        },
    ) {
        val left = 30.dp.toPx()
        val bottom = 22.dp.toPx()
        val plotH = size.height - bottom
        val plotW = size.width - left
        val groupW = plotW / data.size
        // Recessive grid: 0, half, max.
        listOf(0, maxV / 2, maxV).forEach { v ->
            val y = plotH - plotH * v / maxV
            drawLine(gridColor, Offset(left, y), Offset(size.width, y), 1.dp.toPx(),
                pathEffect = if (v == 0) null else PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            val tl = measurer.measure("$v", labelStyle)
            drawText(tl, topLeft = Offset(left - tl.size.width - 6.dp.toPx(), y - tl.size.height / 2))
        }
        val barW = minOf(groupW * 0.3f, 16.dp.toPx())
        val gap = 2.dp.toPx()
        val radius = 4.dp.toPx()
        data.forEachIndexed { i, b ->
            val cx = left + groupW * i + groupW / 2
            if (selected == i) drawRoundRect(highlight, Offset(cx - groupW / 2 + 2, 0f), Size(groupW - 4, plotH), CornerRadius(8.dp.toPx()))
            fun bar(x: Float, v: Int, c: Color) {
                if (v == 0) return
                val h = plotH * v / maxV
                // Rounded data-end, square at the baseline.
                val p = Path().apply {
                    moveTo(x, plotH); lineTo(x, plotH - h + radius)
                    quadraticTo(x, plotH - h, x + radius, plotH - h)
                    lineTo(x + barW - radius, plotH - h)
                    quadraticTo(x + barW, plotH - h, x + barW, plotH - h + radius)
                    lineTo(x + barW, plotH); close()
                }
                drawPath(p, if (selected == null || selected == i) c else c.copy(alpha = 0.45f))
            }
            bar(cx - barW - gap / 2, b.used, series.used)
            bar(cx + gap / 2, b.wasted, series.wasted)
            val tl = measurer.measure(b.label, labelStyle)
            drawText(tl, topLeft = Offset(cx - tl.size.width / 2, plotH + 5.dp.toPx()))
        }
    }
}

@Composable
private fun DataTable(data: List<Bucket>) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Text(t("Period"), Modifier.weight(1.6f), style = MaterialTheme.typography.labelMedium, color = FF.colors.subtext)
            Text(t("Used up"), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = FF.colors.subtext, textAlign = TextAlign.End)
            Text(t("Thrown away"), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = FF.colors.subtext, textAlign = TextAlign.End)
        }
        HorizontalDivider(color = FF.colors.outline)
        data.forEach { b ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(b.fullLabel, Modifier.weight(1.6f), style = MaterialTheme.typography.bodySmall)
                Text("${b.used}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
                Text("${b.wasted}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
            }
        }
    }
}
