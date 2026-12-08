package com.fridgefirst.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgefirst.app.data.*
import com.fridgefirst.app.i18n.t
import com.fridgefirst.app.i18n.tf
import com.fridgefirst.app.scan.Scanner
import com.fridgefirst.app.ui.components.*
import com.fridgefirst.app.ui.theme.FF
import kotlinx.coroutines.launch
import java.time.LocalDate

private class Candidate(name: String, category: Category, selected: Boolean = true) {
    var name by mutableStateOf(name)
    var category by mutableStateOf(category)
    var selected by mutableStateOf(selected)
}

private fun storageFor(c: Category) = when (c) {
    Category.FROZEN -> Storage.FREEZER
    Category.SNACKS, Category.CONDIMENTS, Category.BAKERY -> Storage.PANTRY
    Category.OTHER -> Storage.PANTRY
    else -> Storage.FRIDGE
}

@Composable
fun ReceiptScreen(onBack: () -> Unit, onNewCameraUri: () -> Uri, onAdd: (List<FoodItem>) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var processing by remember { mutableStateOf(false) }
    var scanned by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val items = remember { mutableStateListOf<Candidate>() }
    var pendingCamera by rememberSaveable { mutableStateOf<String?>(null) }
    val errMsg = t("Couldn't read the receipt. Try a sharper, well-lit photo.")

    fun process(uri: Uri) = scope.launch {
        processing = true; error = null
        runCatching { Scanner.parseReceipt(Scanner.recognizeLines(context, uri)) }
            .onSuccess { names ->
                items.clear()
                names.forEach { n ->
                    val c = guessCategory(n)
                    // Unrecognised lines are kept but unticked: receipts mix food with other things.
                    items += Candidate(n, c ?: Category.OTHER, selected = c != null)
                }
                scanned = true
            }
            .onFailure { error = errMsg }
        processing = false
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = pendingCamera?.let(Uri::parse)
        if (ok && u != null) process(u)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) process(u) }
    fun takePhoto() { val u = onNewCameraUri(); pendingCamera = u.toString(); runCatching { camera.launch(u) } }
    fun pick() = gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    val selected = items.filter { it.selected && it.name.isNotBlank() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { FFTopBar(t("Scan receipt"), onBack = onBack) },
        bottomBar = {
            if (scanned) Button(
                onClick = {
                    val today = LocalDate.now()
                    onAdd(selected.map {
                        FoodItem(name = it.name.trim(), category = it.category, quantity = 1.0, unit = "pcs",
                            purchaseDate = today, expiryDate = today.plusDays(it.category.shelfDays.toLong()),
                            storage = storageFor(it.category))
                    })
                },
                enabled = selected.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp).height(54.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(Icons.Outlined.Kitchen, null); Spacer(Modifier.width(8.dp))
                Text(tf("Add %d items to fridge", selected.size), style = MaterialTheme.typography.titleMedium)
            }
        },
    ) { pad ->
        when {
            processing -> Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(t("Reading your receipt..."))
                }
            }
            !scanned -> Column(
                Modifier.padding(pad).fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.size(160.dp).clip(CircleShape).background(FF.colors.mint), contentAlignment = Alignment.Center) {
                    Text("🧾", fontSize = 80.sp)
                }
                Spacer(Modifier.height(20.dp))
                Text(t("Add groceries from a receipt"), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(t("Take a photo of your shopping receipt. We'll read the item names on your phone, then you choose what to add."),
                    color = FF.colors.subtext, textAlign = TextAlign.Center)
                error?.let { Spacer(Modifier.height(12.dp)); Text(it, color = FF.colors.danger, textAlign = TextAlign.Center) }
                Spacer(Modifier.height(28.dp))
                Button(::takePhoto, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
                    Icon(Icons.Outlined.PhotoCamera, null); Spacer(Modifier.width(8.dp)); Text(t("Take Photo"))
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(::pick, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
                    Icon(Icons.Outlined.Image, null); Spacer(Modifier.width(8.dp)); Text(t("Choose from Gallery"))
                }
                Spacer(Modifier.height(16.dp))
                Text("💡 " + t("Tip: lay the receipt flat and fill the frame."), style = MaterialTheme.typography.bodySmall, color = FF.colors.subtext)
            }
            else -> LazyColumn(
                Modifier.padding(pad).fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Text(
                        if (items.isEmpty()) t("No items found on this receipt. Add them by hand or try another photo.")
                        else tf("Found %d lines. Check the ones to add and fix any names.", items.size),
                        style = MaterialTheme.typography.bodyMedium, color = FF.colors.subtext,
                    )
                }
                itemsIndexed(items, key = { i, c -> System.identityHashCode(c) }) { _, c -> CandidateRow(c) { items.remove(c) } }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton({ items += Candidate("", Category.OTHER) }) { Icon(Icons.Filled.Add, null); Spacer(Modifier.width(4.dp)); Text(t("Add item")) }
                        TextButton(::takePhoto) { Icon(Icons.Outlined.PhotoCamera, null); Spacer(Modifier.width(4.dp)); Text(t("Scan again")) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CandidateRow(c: Candidate, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    FFCard(Modifier.fillMaxWidth(), color = if (c.selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)) {
        Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(c.selected, { c.selected = it })
            Column(Modifier.weight(1f)) {
                OutlinedTextField(
                    c.name, { c.name = it; if (it.isNotBlank()) guessCategory(it)?.let { g -> c.category = g } },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                    placeholder = { Text(t("Item name")) },
                    leadingIcon = { Text(guessEmoji(c.name, c.category), fontSize = 20.sp) },
                )
                Box {
                    Row(
                        Modifier.clip(RoundedCornerShape(8.dp)).clickable { menu = true }.padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${c.category.emoji} ${t(c.category.label)} · ${t(storageFor(c.category).label)} · " +
                            tf("%d days", c.category.shelfDays), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    DropdownMenu(menu, { menu = false }) {
                        Category.entries.forEach { cat ->
                            DropdownMenuItem({ Text("${cat.emoji}  ${t(cat.label)}") }, { c.category = cat; menu = false })
                        }
                    }
                }
            }
            IconButton(onRemove) { Icon(Icons.Filled.Close, t("Remove"), tint = FF.colors.subtext) }
        }
    }
}
