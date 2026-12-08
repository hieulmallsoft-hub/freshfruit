package com.fridgefirst.app.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgefirst.app.data.*
import com.fridgefirst.app.i18n.t
import com.fridgefirst.app.i18n.tf
import com.fridgefirst.app.ui.components.*
import com.fridgefirst.app.ui.theme.FF

private enum class SortBy { EXPIRY_ASC, EXPIRY_DESC, NAME }

@Composable
fun FridgeScreen(
    state: AppState,
    initialList: Boolean,
    initialStatus: StatFilter,
    onBack: () -> Unit,
    onItem: (FoodItem) -> Unit,
    onAdd: () -> Unit,
) {
    var listMode by rememberSaveable { mutableStateOf(initialList) }
    Column(Modifier.fillMaxSize()) {
        FFTopBar(t("My Fridge"), onBack = onBack)
        SegmentedToggle(
            listOf(t("Fridge View"), t("List View")), if (listMode) 1 else 0, { listMode = it == 1 },
            Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        AnimatedContent(listMode, label = "mode", modifier = Modifier.weight(1f)) { list ->
            if (list) FridgeList(state, initialStatus, onItem, onAdd)
            else FridgeVisual(state, onItem, onShowList = { listMode = true })
        }
    }
}

// ------------------------------------------------------------------ Fridge View

@Composable
private fun FridgeVisual(state: AppState, onItem: (FoodItem) -> Unit, onShowList: () -> Unit) {
    var storage by rememberSaveable { mutableStateOf(Storage.FRIDGE) }
    val remind = state.settings.remindDays
    val items = state.foods.filter { it.storage == storage }.sortedBy { it.expiryDate }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            FridgeDoors(storage) { FridgeCabinet(storage, items, remind, onItem, onShowList) }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Storage.entries.forEach { s ->
                val sel = s == storage
                val count = state.foods.count { it.storage == s }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                        .background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                        .border(1.dp, if (sel) Color.Transparent else FF.colors.outline, RoundedCornerShape(16.dp))
                        .bouncyClick { storage = s }.padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(s.emoji, fontSize = 18.sp, modifier = Modifier.pulse(sel, 1.12f))
                    Text(t(s.label), style = MaterialTheme.typography.labelLarge, color = if (sel) Color.White else FF.colors.text, maxLines = 1)
                    Text(tf("%d Items", count), style = MaterialTheme.typography.labelSmall, color = if (sel) Color.White.copy(0.85f) else FF.colors.subtext)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** Roughly when the doors are open enough to see inside; shelf items start popping out then. */
private const val DOOR_MS = 760

/**
 * Two doors that swing open in 3D around their hinges, a lamp that flickers on, and cold mist rolling
 * out of the freezer. Replays whenever the storage changes (each one is "its own fridge").
 */
@Composable
private fun FridgeDoors(storage: Storage, content: @Composable () -> Unit) {
    val open = remember(storage) { Animatable(0f) }
    val lamp = remember(storage) { Animatable(0f) }
    val mist = remember(storage) { Animatable(0f) }
    val view = LocalView.current
    LaunchedEffect(storage) {
        delay(320)
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        // Slow start (the seal "unsticks"), then a smooth swing that eases out.
        launch { open.animateTo(1f, tween(1000, easing = CubicBezierEasing(0.55f, 0f, 0.2f, 1f))) }
        launch { if (storage == Storage.FREEZER) mist.animateTo(1f, tween(2200, easing = LinearOutSlowInEasing)) }
        delay(160)
        // Fluorescent-style flicker, then a soft steady glow.
        lamp.animateTo(1f, tween(70)); lamp.animateTo(0.35f, tween(60)); lamp.animateTo(1f, tween(90))
        lamp.animateTo(0.45f, tween(900))
    }
    val isPantry = storage == Storage.PANTRY
    val doorColors = if (isPantry) listOf(Color(0xFFC6935E), Color(0xFFA8743F)) else listOf(Color(0xFFE9EFF2), Color(0xFFC5D1D7))
    Box(Modifier.fillMaxSize()) {
        key(storage) { content() }
        // Lamp light pooling from the top of the cabinet.
        Box(
            Modifier.matchParentSize().clip(RoundedCornerShape(26.dp)).graphicsLayer { alpha = lamp.value }
                .background(Brush.radialGradient(
                    listOf(Color(if (isPantry) 0x66FFD54F else 0x80FFF8E1), Color.Transparent),
                    center = androidx.compose.ui.geometry.Offset.Unspecified, radius = 900f,
                )),
        )
        if (mist.value in 0.001f..0.999f) Canvas(Modifier.matchParentSize()) {
            val m = mist.value
            repeat(9) { i ->
                val x = size.width * (0.08f + 0.105f * i)
                val y = size.height * (0.05f + 0.55f * m * (0.6f + 0.4f * ((i * 37) % 10) / 10f))
                val r = (34f + 26f * ((i * 53) % 7) / 7f).dp.toPx() * (0.6f + m)
                drawCircle(Color.White.copy(alpha = 0.55f * (1f - m)), r, androidx.compose.ui.geometry.Offset(x, y))
            }
        }
        // Doors stay composed only while they're visible, so they never swallow taps on the food.
        if (open.value < 0.98f || open.isRunning) Row(Modifier.matchParentSize()) {
            listOf(true, false).forEach { left ->
                val angle = 112f * open.value
                Box(
                    Modifier.weight(1f).fillMaxHeight().graphicsLayer {
                        transformOrigin = TransformOrigin(if (left) 0f else 1f, 0.5f)
                        rotationY = if (left) -angle else angle
                        cameraDistance = 14f * density
                        alpha = 1f - ((angle - 70f) / 30f).coerceIn(0f, 1f)
                    }
                        .clip(RoundedCornerShape(
                            topStart = if (left) 26.dp else 4.dp, bottomStart = if (left) 26.dp else 4.dp,
                            topEnd = if (left) 4.dp else 26.dp, bottomEnd = if (left) 4.dp else 26.dp,
                        ))
                        .background(Brush.linearGradient(if (left) doorColors else doorColors.reversed()))
                        .border(1.5.dp, Color(0x33000000), RoundedCornerShape(
                            topStart = if (left) 26.dp else 4.dp, bottomStart = if (left) 26.dp else 4.dp,
                            topEnd = if (left) 4.dp else 26.dp, bottomEnd = if (left) 4.dp else 26.dp,
                        )),
                ) {
                    // Handle along the inner edge.
                    Box(
                        Modifier.align(if (left) Alignment.CenterEnd else Alignment.CenterStart)
                            .padding(horizontal = 12.dp).width(9.dp).fillMaxHeight(0.32f)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF9EAEB6), Color(0xFF6F8189)))),
                    )
                    // A couple of fridge magnets for charm.
                    if (left) Column(Modifier.align(Alignment.TopStart).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (isPantry) "🌾" else "🍓", fontSize = 26.sp, modifier = Modifier.graphicsLayer { rotationZ = -12f })
                        Text(if (storage == Storage.FREEZER) "❄️" else "⭐", fontSize = 22.sp, modifier = Modifier.graphicsLayer { rotationZ = 10f })
                    } else Text(
                        storage.emoji, fontSize = 30.sp,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp).graphicsLayer { rotationZ = 8f },
                    )
                }
            }
        }
    }
}

@Composable
private fun FridgeCabinet(storage: Storage, items: List<FoodItem>, remind: Int, onItem: (FoodItem) -> Unit, onShowList: () -> Unit) {
    val isPantry = storage == Storage.PANTRY
    val outer = if (isPantry) Color(0xFFB98552) else Color(0xFFCFD8DC)
    val inner = when (storage) {
        Storage.FRIDGE -> Brush.verticalGradient(listOf(Color(0xFFF4F8FA), Color(0xFFE3EAEE)))
        Storage.FREEZER -> Brush.verticalGradient(listOf(Color(0xFFEAF5FC), Color(0xFFD3E7F4)))
        Storage.PANTRY -> Brush.verticalGradient(listOf(Color(0xFFF7EBDC), Color(0xFFEBD7BE)))
    }
    val shelfColor = if (isPantry) Color(0xFFC9996A) else Color(0xFFB8C6CD)

    // Drawers hold produce in the fridge; everything else goes on shelves.
    val drawerItems = if (storage == Storage.FRIDGE) items.filter { it.category == Category.VEGETABLES || it.category == Category.FRUITS } else emptyList()
    val shelfItems = items - drawerItems.toSet()
    val shelves = 3
    val perShelf = ((shelfItems.size + shelves - 1) / shelves).coerceIn(3, 4)
    val shown = shelfItems.take(perShelf * shelves)
    val hidden = items.size - shown.size - drawerItems.take(6).size

    Column(
        Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)).background(outer).padding(8.dp)
            .clip(RoundedCornerShape(20.dp)).background(inner).padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState("🫙", t("Nothing here yet"), t("Tap + to add food"))
            }
            return@Column
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.SpaceEvenly) {
            repeat(shelves) { s ->
                val row = shown.drop(s * perShelf).take(perShelf)
                Column(Modifier.weight(1f)) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                        row.forEachIndexed { i, it -> ShelfItem(it, remind, Modifier.weight(1f).popIn(DOOR_MS + (s * perShelf + i) * 60)) { onItem(it) } }
                        repeat(perShelf - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(shelfColor))
                }
            }
        }
        if (storage == Storage.FRIDGE) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().height(86.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                drawerItems.take(6).chunked(3).let { chunks ->
                    repeat(2) { d ->
                        val c = chunks.getOrNull(d).orEmpty()
                        Box(
                            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp))
                                .background(Color(0x66FFFFFF)).border(2.dp, Color(0xFFC9D3D8), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (c.isEmpty()) Text(t("Crisper"), style = MaterialTheme.typography.labelSmall, color = Color(0xFF90A4AE))
                            Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                                c.forEachIndexed { i, it -> ShelfItem(it, remind, Modifier.weight(1f).popIn(DOOR_MS + 500 + (d * 3 + i) * 60), small = true) { onItem(it) } }
                            }
                        }
                    }
                }
            }
        }
        if (hidden > 0) {
            TextButton(onClick = onShowList, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(tf("+%d more · See all", hidden), color = Color(0xFF37474F))
            }
        }
    }
}

@Composable
private fun ShelfItem(item: FoodItem, remind: Int, modifier: Modifier, small: Boolean = false, onClick: () -> Unit) {
    val status = item.status(remind)
    val dot = when (status) {
        FreshStatus.EXPIRED -> FF.colors.danger
        FreshStatus.EXPIRING -> FF.colors.warn
        FreshStatus.FRESH -> null
    }
    Column(
        modifier.bouncyClick(pressedScale = 0.85f, onClick = onClick).clip(RoundedCornerShape(12.dp)).padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.wiggle(status == FreshStatus.EXPIRED)) {
            if (item.photoPath != null) FoodVisual(item, Modifier.size(if (small) 36.dp else 46.dp), shape = RoundedCornerShape(10.dp))
            else Text(item.emoji, fontSize = if (small) 30.sp else 38.sp)
            if (dot != null) Box(Modifier.align(Alignment.TopEnd).pulse(true, 1.3f).size(10.dp).clip(CircleShape).background(dot).border(1.5.dp, Color.White, CircleShape))
        }
        if (!small) Text(item.name, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color(0xFF455A64), textAlign = TextAlign.Center)
    }
}

// ------------------------------------------------------------------ List View

@Composable
private fun FridgeList(state: AppState, initialStatus: StatFilter, onItem: (FoodItem) -> Unit, onAdd: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var storage by rememberSaveable { mutableStateOf<Storage?>(null) }
    var status by rememberSaveable { mutableStateOf(initialStatus) }
    var sort by rememberSaveable { mutableStateOf(SortBy.EXPIRY_ASC) }
    var menu by remember { mutableStateOf(false) }
    val remind = state.settings.remindDays

    val filtered = state.foods
        .filter { storage == null || it.storage == storage }
        .filter {
            when (status) {
                StatFilter.ALL -> true
                StatFilter.EXPIRING -> it.status(remind) == FreshStatus.EXPIRING
                StatFilter.EXPIRED -> it.status(remind) == FreshStatus.EXPIRED
            }
        }
        .filter { query.isBlank() || it.name.contains(query.trim(), true) || it.category.label.contains(query.trim(), true) }
        .let {
            when (sort) {
                SortBy.EXPIRY_ASC -> it.sortedBy { f -> f.expiryDate }
                SortBy.EXPIRY_DESC -> it.sortedByDescending { f -> f.expiryDate }
                SortBy.NAME -> it.sortedBy { f -> f.name.lowercase() }
            }
        }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    query, { query = it }, Modifier.weight(1f),
                    placeholder = { Text(t("Search food...")) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Filled.Close, null) } },
                    singleLine = true, shape = RoundedCornerShape(50),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = FF.colors.outline,
                    ),
                )
                Box {
                    IconButton({ menu = true }) {
                        BadgedBox(badge = { if (status != StatFilter.ALL) Badge() }) { Icon(Icons.Outlined.FilterList, t("Filter")) }
                    }
                    DropdownMenu(menu, { menu = false }) {
                        Text(t("Status"), style = MaterialTheme.typography.labelMedium, color = FF.colors.subtext, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                        listOf(StatFilter.ALL to "All items", StatFilter.EXPIRING to "Expiring soon", StatFilter.EXPIRED to "Expired").forEach { (f, l) ->
                            DropdownMenuItem({ Text((if (status == f) "✓ " else "    ") + t(l)) }, { status = f; menu = false })
                        }
                        HorizontalDivider()
                        Text(t("Sort by"), style = MaterialTheme.typography.labelMedium, color = FF.colors.subtext, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                        listOf(SortBy.EXPIRY_ASC to "Expiry date ↑", SortBy.EXPIRY_DESC to "Expiry date ↓", SortBy.NAME to "Name A–Z").forEach { (s, l) ->
                            DropdownMenuItem({ Text((if (sort == s) "✓ " else "    ") + t(l)) }, { sort = s; menu = false })
                        }
                    }
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FFChip("${t("All")} (${state.foods.size})", storage == null, { storage = null }) }
                items(Storage.entries.toList()) { s ->
                    FFChip("${t(s.shortLabel)} (${state.foods.count { it.storage == s }})", storage == s, { storage = s })
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                        sort = if (sort == SortBy.EXPIRY_ASC) SortBy.EXPIRY_DESC else SortBy.EXPIRY_ASC
                    }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (sort == SortBy.NAME) t("Name A–Z") else t("Expiry date"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (sort != SortBy.NAME) Icon(if (sort == SortBy.EXPIRY_ASC) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward, null, Modifier.size(16.dp))
                }
                Spacer(Modifier.weight(1f))
                if (status != StatFilter.ALL) {
                    AssistChip(
                        onClick = { status = StatFilter.ALL },
                        label = { Text(if (status == StatFilter.EXPIRING) t("Expiring soon") else t("Expired")) },
                        trailingIcon = { Icon(Icons.Filled.Close, null, Modifier.size(14.dp)) },
                    )
                }
            }
        }
        if (filtered.isEmpty()) {
            item {
                EmptyState("🔍", t("No food found"), t("Try another filter or add new food")) {
                    Button(onAdd) { Text(t("Add Food")) }
                }
            }
        }
        itemsIndexed(filtered, key = { _, f -> f.id }) { i, f -> FoodRow(f, remind, { onItem(f) }, Modifier.animateItem(), index = i) }
    }
}
