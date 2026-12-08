package com.fridgefirst.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgefirst.app.data.*
import com.fridgefirst.app.i18n.t
import com.fridgefirst.app.ui.components.*
import com.fridgefirst.app.ui.theme.FF

@Composable
fun ShoppingScreen(
    state: AppState,
    onBack: () -> Unit,
    onToggle: (String) -> Unit,
    onQty: (String, Int) -> Unit,
    onDelete: (String) -> Unit,
    onAdd: (String, Category, Int, String) -> Unit,
    onClearBought: () -> Unit,
    onAddToFridge: () -> Unit,
    onShare: () -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val collapsed = remember { mutableStateListOf<Category>() }
    val toBuy = state.shopping.filter { !it.bought }
    val bought = state.shopping.filter { it.bought }
    val list = if (tab == 0) toBuy else bought
    val groups = list.groupBy { it.category }.toSortedMap(compareBy { it.ordinal })

    Column(Modifier.fillMaxSize()) {
        FFTopBar(t("Shopping List"), onBack = onBack) {
            IconButton({ showAdd = true }) { Icon(Icons.Filled.Add, t("Add item")) }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, t("More")) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(t("Share list")) }, { menu = false; onShare() }, leadingIcon = { Icon(Icons.Outlined.Share, null) })
                    DropdownMenuItem({ Text(t("Clear bought items")) }, { menu = false; onClearBought() }, enabled = bought.isNotEmpty(),
                        leadingIcon = { Icon(Icons.Outlined.DeleteSweep, null) })
                }
            }
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                GradientHeader(Modifier.fillMaxWidth().height(120.dp)) {
                    Column(Modifier.align(Alignment.CenterStart).padding(20.dp)) {
                        Text(t("Shopping List"), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        Text(t("Buy what you need\nfor your fridge"), style = MaterialTheme.typography.bodySmall, color = FF.colors.text)
                    }
                    Text("🛍️🥦🥖", fontSize = 40.sp, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 16.dp))
                }
            }
            item {
                SegmentedToggle(
                    listOf("🛒 ${t("To Buy")} (${toBuy.size})", "✓ ${t("Bought")} (${bought.size})"), tab, { tab = it },
                    Modifier.fillMaxWidth(),
                )
            }
            if (list.isEmpty()) {
                item {
                    if (tab == 0) EmptyState("🧺", t("Your list is empty"), t("Tap + to add what you need")) {
                        Button({ showAdd = true }) { Text(t("Add item")) }
                    } else EmptyState("🛍️", t("Nothing bought yet"), t("Check items off as you shop"))
                }
            }
            groups.forEach { (cat, items) ->
                item(key = "h_${cat.name}") {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(FF.colors.mint)
                            .clickable { if (cat in collapsed) collapsed.remove(cat) else collapsed.add(cat) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(cat.emoji, fontSize = 18.sp); Spacer(Modifier.width(8.dp))
                        Text("${t(cat.label)} (${items.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Icon(if (cat in collapsed) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp, null)
                    }
                }
                if (cat !in collapsed) {
                    items(items, key = { it.id }) { s -> ShoppingRow(s, onToggle, onQty, onDelete, Modifier.animateItem()) }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
        Button(
            onClick = onAddToFridge,
            enabled = bought.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp).height(54.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(Icons.Outlined.Kitchen, null); Spacer(Modifier.width(8.dp))
            Text(if (bought.isEmpty()) t("Add to Fridge") else "${t("Add to Fridge")} (${bought.size})", style = MaterialTheme.typography.titleMedium)
        }
    }

    if (showAdd) AddShoppingDialog({ showAdd = false }) { n, c, q, u -> onAdd(n, c, q, u); showAdd = false }
}

@Composable
private fun ShoppingRow(s: ShoppingItem, onToggle: (String) -> Unit, onQty: (String, Int) -> Unit, onDelete: (String) -> Unit, modifier: Modifier) {
    val dismiss = rememberSwipeToDismissBoxState(confirmValueChange = {
        if (it == SwipeToDismissBoxValue.EndToStart) { onDelete(s.id); true } else false
    })
    SwipeToDismissBox(
        state = dismiss, modifier = modifier, enableDismissFromStartToEnd = false,
        backgroundContent = {
            // Only paint the red "delete" layer while swiping; otherwise it peeks out around the rounded card.
            if (dismiss.dismissDirection == SwipeToDismissBoxValue.EndToStart) Box(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(FF.colors.danger).padding(end = 20.dp), contentAlignment = Alignment.CenterEnd) {
                Icon(Icons.Outlined.Delete, null, tint = Color.White)
            }
        },
    ) {
        // Checking an item off: the emoji does a happy hop and the row settles to a softer look.
        val hop = remember { androidx.compose.animation.core.Animatable(0f) }
        var first by remember { mutableStateOf(true) }
        LaunchedEffect(s.bought) {
            if (first) { first = false; return@LaunchedEffect }
            if (s.bought) {
                hop.animateTo(1f, androidx.compose.animation.core.tween(140))
                hop.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.3f, stiffness = 300f))
            }
        }
        val fade by androidx.compose.animation.core.animateFloatAsState(if (s.bought) 0.6f else 1f, label = "fade")
        FFCard(Modifier.fillMaxWidth().graphicsLayer { alpha = fade }, onClick = { onToggle(s.id) }) {
            Row(Modifier.padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(s.bought, { onToggle(s.id) })
                Box(Modifier.size(40.dp).graphicsLayer {
                    translationY = -hop.value * 28f; rotationZ = hop.value * 20f
                    val sc = 1f + hop.value * 0.25f; scaleX = sc; scaleY = sc
                }.clip(CircleShape).background(FF.colors.mint), contentAlignment = Alignment.Center) {
                    Text(if (s.bought) "✅" else s.emoji, fontSize = 22.sp)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                        textDecoration = if (s.bought) TextDecoration.LineThrough else null, maxLines = 1)
                    Text("${s.quantity} ${t(s.unit)}", style = MaterialTheme.typography.bodySmall, color = FF.colors.subtext)
                }
                QtyStepper("${s.quantity}", { onQty(s.id, -1) }, { onQty(s.id, 1) }, compact = true)
                Spacer(Modifier.width(6.dp))
            }
        }
    }
}

@Composable
private fun AddShoppingDialog(onDismiss: () -> Unit, onAdd: (String, Category, Int, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf(Category.VEGETABLES) }
    var qty by remember { mutableIntStateOf(1) }
    var unit by remember { mutableStateOf("pcs") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t("Add item")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(t("Item name")) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    leadingIcon = { Text(guessEmoji(name, cat), fontSize = 20.sp) })
                Picker("${cat.emoji}  ${t(cat.label)}", Category.entries.map { "${it.emoji}  ${t(it.label)}" }, { cat = Category.entries[it] })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    QtyStepper("$qty", { qty = (qty - 1).coerceAtLeast(1) }, { qty++ })
                    Spacer(Modifier.width(12.dp))
                    Picker(t(unit), UNITS.map { t(it) }, { unit = UNITS[it] }, Modifier.weight(1f))
                }
            }
        },
        confirmButton = { TextButton({ if (name.isNotBlank()) onAdd(name, cat, qty, unit) }, enabled = name.isNotBlank()) { Text(t("Add")) } },
        dismissButton = { TextButton(onDismiss) { Text(t("Cancel")) } },
    )
}
