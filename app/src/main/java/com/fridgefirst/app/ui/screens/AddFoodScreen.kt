package com.fridgefirst.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.fridgefirst.app.scan.ScanResult
import com.fridgefirst.app.scan.Scanner
import com.fridgefirst.app.data.*
import com.fridgefirst.app.i18n.t
import com.fridgefirst.app.ui.components.*
import com.fridgefirst.app.ui.theme.FF
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFoodScreen(
    existing: FoodItem?,
    onBack: () -> Unit,
    onNewCameraUri: () -> Uri,
    onSavePhotoUri: suspend (Uri) -> String?,
    onSavePhotoUrl: suspend (String) -> String?,
    onDiscardPhoto: (String?) -> Unit,
    onScanReceipt: () -> Unit,
    onSave: (FoodItem) -> Unit,
) {
    val today = LocalDate.now()
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var category by rememberSaveable { mutableStateOf(existing?.category ?: Category.OTHER) }
    var quantity by rememberSaveable { mutableStateOf(existing?.quantity ?: 1.0) }
    var qtyText by rememberSaveable { mutableStateOf(formatQty(existing?.quantity ?: 1.0)) }
    var unit by rememberSaveable { mutableStateOf(existing?.unit ?: "pcs") }
    var purchase by rememberSaveable { mutableStateOf(existing?.purchaseDate ?: today) }
    var expiry by rememberSaveable { mutableStateOf(existing?.expiryDate ?: today.plusDays(Category.OTHER.shelfDays.toLong())) }
    var expiryTouched by rememberSaveable { mutableStateOf(existing != null) }
    var storage by rememberSaveable { mutableStateOf(existing?.storage ?: Storage.FRIDGE) }
    var notes by rememberSaveable { mutableStateOf(existing?.notes ?: "") }
    var photo by rememberSaveable { mutableStateOf(existing?.photoPath) }
    var nameError by remember { mutableStateOf(false) }
    var datePicker by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val nameMsg = t("Please enter a food name")

    var categoryTouched by rememberSaveable { mutableStateOf(existing != null) }
    fun applyCategory(c: Category) {
        category = c
        if (!expiryTouched) expiry = purchase.plusDays(c.shelfDays.toLong())
        if (c == Category.FROZEN) storage = Storage.FREEZER
    }

    val context = LocalContext.current
    var busy by remember { mutableStateOf<String?>(null) }
    // Photos taken in this session but not yet saved with the item; cleaned up if discarded.
    val sessionPhotos = remember { mutableListOf<String>() }
    fun setPhoto(p: String?) { if (p != null) { sessionPhotos += p; photo = p } }

    var pendingCamera by rememberSaveable { mutableStateOf<String?>(null) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCamera?.let(Uri::parse)
        if (ok && uri != null) scope.launch { busy = "photo"; setPhoto(onSavePhotoUri(uri)); busy = null }
    }
    fun launchCamera() {
        val uri = onNewCameraUri(); pendingCamera = uri.toString()
        runCatching { takePhoto.launch(uri) }
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { busy = "photo"; setPhoto(onSavePhotoUri(uri)); busy = null }
    }
    val msgScanFail = t("Couldn't open the scanner")
    val msgFound = t("Product found")
    val msgFromQr = t("Filled in from the QR code. Please check the details.")
    val msgNoCode = t("No barcode or QR code found in this picture")
    val msgRemembered = t("Filled in from your last scan of this product")
    var scannedCode by rememberSaveable { mutableStateOf<String?>(null) }
    var notFoundCode by remember { mutableStateOf<String?>(null) }
    var noPhotoFor by remember { mutableStateOf<String?>(null) }
    val nameFocus = remember { FocusRequester() }
    suspend fun handleCode(raw: String) {
        scannedCode = raw.trim()
        Scanner.recall(context, raw)?.let { r ->
            name = r.name; nameError = false
            applyCategory(r.category)
            quantity = r.quantity; qtyText = formatQty(r.quantity); unit = r.unit
            r.photo?.let { busy = "photo"; setPhoto(onSavePhotoUri(Uri.fromFile(java.io.File(it)))) }
            busy = null
            snack.showSnackbar(msgRemembered)
            return
        }
        busy = "lookup"
        val info = Scanner.resolveCode(raw)
        val p = info.product
        when {
            p != null -> {
                name = p.name; nameError = false
                applyCategory(p.category)
                if (p.quantity != null && p.unit != null) { quantity = p.quantity; qtyText = formatQty(p.quantity); unit = p.unit }
                val got = p.imageUrl?.let { onSavePhotoUrl(it) }
                setPhoto(got)
                busy = null
                if (got == null) noPhotoFor = p.name else snack.showSnackbar(msgFound)
            }
            info.nameHint != null -> {
                name = info.nameHint; nameError = false
                guessCategory(info.nameHint)?.let { applyCategory(it) }
                if (notes.isBlank()) notes = info.note
                busy = null
                snack.showSnackbar(msgFromQr)
            }
            else -> {
                if (notes.isBlank()) notes = info.note
                busy = null
                notFoundCode = info.note
            }
        }
    }
    fun scanBarcode() = scope.launch {
        when (val r = Scanner.scanBarcode(context) { busy = "module" }) {
            is ScanResult.Code -> handleCode(r.value)
            is ScanResult.Failed -> { busy = null; snack.showSnackbar("$msgScanFail: ${r.message}") }
            ScanResult.Cancelled -> busy = null
        }
    }
    val pickCodeImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            busy = "lookup"
            when (val r = Scanner.scanImage(context, uri)) {
                is ScanResult.Code -> handleCode(r.value)
                else -> { busy = null; snack.showSnackbar(msgNoCode) }
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { sessionPhotos.filter { it != photo }.forEach(onDiscardPhoto) }
    }

    fun step(dir: Int) {
        val s = if (unit == "g" || unit == "ml") 50.0 else if (unit == "kg" || unit == "L") 0.5 else 1.0
        quantity = (quantity + dir * s).coerceAtLeast(s)
        qtyText = formatQty(quantity)
    }

    notFoundCode?.let { code ->
        AlertDialog(
            onDismissRequest = { notFoundCode = null },
            icon = { Text("🔍", fontSize = 40.sp) },
            title = { Text(t("This product isn't in the database yet"), textAlign = TextAlign.Center) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(code, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(t("The scan worked, but the online product database has no entry for this code (common for local brands). Type the name once – next time you scan it, the app fills everything in for you."))
                }
            },
            confirmButton = {
                Button({ notFoundCode = null; launchCamera() }) { Text(t("Take a photo")) }
            },
            dismissButton = { TextButton({ notFoundCode = null; runCatching { nameFocus.requestFocus() } }) { Text(t("Just the name")) } },
        )
    }
    noPhotoFor?.let { product ->
        AlertDialog(
            onDismissRequest = { noPhotoFor = null },
            icon = { Text("📸", fontSize = 40.sp) },
            title = { Text(t("Found it! But there's no picture"), textAlign = TextAlign.Center) },
            text = { Text("$product\n\n" + t("Snap a quick photo of the package – the app remembers it for the next scan.")) },
            confirmButton = { Button({ noPhotoFor = null; launchCamera() }) { Text(t("Take a photo")) } },
            dismissButton = { TextButton({ noPhotoFor = null }) { Text(t("Later")) } },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { FFTopBar(if (existing == null) t("Add Food") else t("Edit Food"), onBack = onBack) },
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            Button(
                onClick = {
                    if (name.isBlank()) { nameError = true; scope.launch { snack.showSnackbar(nameMsg) }; return@Button }
                    val q = qtyText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 } ?: quantity
                    val base = existing ?: FoodItem(name = name.trim(), category = category, quantity = q, unit = unit,
                        purchaseDate = purchase, expiryDate = expiry, storage = storage)
                    val keepEmoji = existing != null && existing.name.equals(name.trim(), true) && existing.category == category
                    scannedCode?.let { Scanner.remember(context, it, Scanner.Remembered(name.trim(), category, q, unit, photo)) }
                    onSave(base.copy(
                        name = name.trim(), category = category, quantity = q, unit = unit, purchaseDate = purchase,
                        expiryDate = expiry, storage = storage, notes = notes.trim(), photoPath = photo,
                        emoji = if (keepEmoji) existing!!.emoji else guessEmoji(name, category),
                    ))
                },
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp).height(54.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(Icons.Filled.Save, null); Spacer(Modifier.width(8.dp))
                Text(t("Save Food"), style = MaterialTheme.typography.titleMedium)
            }
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (existing == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    QuickScan(Modifier.weight(1f), Icons.Outlined.QrCodeScanner, t("Scan barcode"), t("Fill in details automatically")) { scanBarcode() }
                    QuickScan(Modifier.weight(1f), Icons.Outlined.ReceiptLong, t("Scan receipt"), t("Add many items at once"), onScanReceipt)
                }
                TextButton(
                    onClick = { pickCodeImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.offset(y = (-8).dp),
                ) {
                    Icon(Icons.Outlined.Image, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text(t("Scan a code from a saved picture"))
                }
            }
            // Photo
            val bmp = rememberPhoto(photo)
            Box(
                Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(FF.colors.mint, FF.colors.mintStrong)))
                    .clickable { launchCamera() },
                contentAlignment = Alignment.Center,
            ) {
                if (busy != null) {
                    ScanBeam(
                        when (busy) { "lookup" -> t("Looking up product..."); "module" -> t("Downloading the scanner..."); else -> t("Processing photo...") },
                        Modifier.fillMaxSize(),
                    )
                } else if (bmp != null) {
                    Image(bmp, null, Modifier.fillMaxSize().revealOn(bmp), contentScale = ContentScale.Crop)
                    IconButton(
                        onClick = { photo = null },
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(CircleShape).background(Color(0x88000000)),
                    ) { Icon(Icons.Filled.Close, t("Remove photo"), tint = Color.White) }
                } else {
                    Text(guessEmoji(name, category), fontSize = 64.sp, modifier = Modifier.align(Alignment.CenterStart).padding(start = 28.dp))
                }
                if (busy == null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.92f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.PhotoCamera, null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(if (bmp == null) t("Add a photo") else t("Change photo"), color = if (bmp != null) Color.White else FF.colors.text, style = MaterialTheme.typography.labelLarge)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton({ launchCamera() }, Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Outlined.PhotoCamera, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(t("Take Photo"))
                }
                OutlinedButton({ pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Outlined.Image, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(t("Gallery"))
                }
            }

            Label(t("Food Name"), required = true)
            OutlinedTextField(
                name, { name = it; nameError = false; if (!categoryTouched) guessCategory(it)?.let(::applyCategory) }, Modifier.fillMaxWidth().focusRequester(nameFocus),
                placeholder = { Text(t("e.g. Salmon")) }, singleLine = true, isError = nameError,
                supportingText = if (nameError) ({ Text(t("Please enter a food name")) }) else null,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            Label(t("Category"))
            Picker(
                value = "${category.emoji}  ${t(category.label)}",
                options = Category.entries.map { "${it.emoji}  ${t(it.label)}" },
                onPick = { categoryTouched = true; applyCategory(Category.entries[it]) },
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1.2f)) {
                    Label(t("Quantity"))
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton({ step(-1) }, Modifier.size(32.dp)) { Text("−", fontSize = 22.sp, color = MaterialTheme.colorScheme.primary) }
                        androidx.compose.foundation.text.BasicTextField(
                            qtyText, { v -> qtyText = v.filter { it.isDigit() || it == '.' || it == ',' }.take(7); v.replace(',', '.').toDoubleOrNull()?.let { quantity = it } },
                            Modifier.weight(1f), singleLine = true,
                            textStyle = MaterialTheme.typography.titleMedium.copy(color = FF.colors.text, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                        )
                        IconButton({ step(1) }, Modifier.size(32.dp)) { Text("+", fontSize = 22.sp, color = MaterialTheme.colorScheme.primary) }
                    }
                }
                Column(Modifier.weight(1f)) {
                    Label(t("Unit"))
                    Spacer(Modifier.height(6.dp))
                    Picker(t(unit), UNITS.map { t(it) }, { unit = UNITS[it] })
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Label(t("Purchase Date")); Spacer(Modifier.height(6.dp))
                    DateField(purchase) { datePicker = "purchase" }
                }
                Column(Modifier.weight(1f)) {
                    Label(t("Expiry Date")); Spacer(Modifier.height(6.dp))
                    DateField(expiry, warn = expiry.isBefore(purchase)) { datePicker = "expiry" }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(3, 7, 14, 30).forEach { d ->
                    SuggestionChip(onClick = { expiry = purchase.plusDays(d.toLong()); expiryTouched = true }, label = { Text("+$d ${t("days")}") })
                }
            }

            Label(t("Storage Location"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Storage.entries.forEach { s ->
                    val sel = s == storage
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                            .border(1.dp, if (sel) Color.Transparent else FF.colors.outline, RoundedCornerShape(14.dp))
                            .clickable { storage = s }.padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(s.emoji, fontSize = 14.sp); Spacer(Modifier.width(4.dp))
                        Text(t(s.label), color = if (sel) Color.White else FF.colors.text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }

            Label(t("Notes"))
            OutlinedTextField(notes, { notes = it }, Modifier.fillMaxWidth(), placeholder = { Text(t("e.g. For dinner")) },
                shape = RoundedCornerShape(14.dp), minLines = 2)
            Spacer(Modifier.height(8.dp))
        }
    }

    datePicker?.let { which ->
        val initial = if (which == "purchase") purchase else expiry
        val st = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { datePicker = null },
            confirmButton = {
                TextButton({
                    st.selectedDateMillis?.let { ms ->
                        val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        if (which == "purchase") {
                            val shift = java.time.temporal.ChronoUnit.DAYS.between(purchase, d)
                            purchase = d
                            if (!expiryTouched) expiry = expiry.plusDays(shift)
                        } else { expiry = d; expiryTouched = true }
                    }
                    datePicker = null
                }) { Text(t("OK")) }
            },
            dismissButton = { TextButton({ datePicker = null }) { Text(t("Cancel")) } },
        ) { DatePicker(st) }
    }
}

@Composable
private fun QuickScan(modifier: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    FFCard(modifier, color = FF.colors.mint, onClick = onClick) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color.White)
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = FF.colors.subtext, maxLines = 2)
            }
        }
    }
}

@Composable
private fun Label(text: String, required: Boolean = false) {
    Row {
        Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        if (required) Text(" *", color = FF.colors.danger, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Picker(value: String, options: List<String>, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(open, { open = it }, modifier) {
        OutlinedTextField(
            value, {}, readOnly = true, singleLine = true,
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            shape = RoundedCornerShape(14.dp),
        )
        ExposedDropdownMenu(open, { open = false }) {
            options.forEachIndexed { i, o -> DropdownMenuItem({ Text(o) }, { onPick(i); open = false }) }
        }
    }
}

@Composable
private fun DateField(date: LocalDate, warn: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp))
            .border(1.dp, if (warn) FF.colors.danger else MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.CalendarMonth, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(date.format(DATE_FMT), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
    }
}
