package com.fridgefirst.app.scan

import android.content.Context
import android.net.Uri
import com.fridgefirst.app.data.Category
import com.fridgefirst.app.data.fold
import com.fridgefirst.app.data.guessCategory
import com.fridgefirst.app.data.typeCategory
import com.google.android.gms.common.api.OptionalModuleApi
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Product(
    val barcode: String,
    val name: String,
    val category: Category,
    val quantity: Double?,
    val unit: String?,
    val imageUrl: String?,
)

sealed interface ScanResult {
    data class Code(val value: String) : ScanResult
    data object Cancelled : ScanResult
    data class Failed(val message: String) : ScanResult
}

object Scanner {

    private val ALL_FORMATS = intArrayOf(
        Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E, Barcode.FORMAT_CODE_128,
        Barcode.FORMAT_CODE_39, Barcode.FORMAT_ITF, Barcode.FORMAT_DATA_MATRIX, Barcode.FORMAT_AZTEC, Barcode.FORMAT_PDF417,
    )

    /**
     * Opens Google's barcode/QR scanner UI (no camera permission needed: Play services owns the camera).
     * On phones where the scanner module isn't downloaded yet, installs it first; [onDownloading] lets the UI say so.
     */
    suspend fun scanBarcode(context: Context, onDownloading: () -> Unit = {}): ScanResult = try {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE, Barcode.FORMAT_EAN_13, *ALL_FORMATS)
            .enableAutoZoom()
            .build()
        val client = GmsBarcodeScanning.getClient(context, options)
        ensureModule(context, client, onDownloading)
        val code = client.startScan().await()
        code.rawValue?.takeIf { it.isNotBlank() }?.let { ScanResult.Code(it) } ?: ScanResult.Failed("Empty code")
    } catch (e: MlKitException) {
        if (e.errorCode == MlKitException.CODE_SCANNER_CANCELLED) ScanResult.Cancelled else ScanResult.Failed(e.message ?: "Scanner error")
    } catch (e: Exception) {
        ScanResult.Failed(e.message ?: "Scanner error")
    }

    private suspend fun ensureModule(context: Context, api: OptionalModuleApi, onDownloading: () -> Unit) {
        val mi = ModuleInstall.getClient(context)
        if (mi.areModulesAvailable(api).await().areModulesAvailable()) return
        onDownloading()
        mi.installModules(ModuleInstallRequest.newBuilder().addApi(api).build()).await()
        // installModules returns once the request is accepted; wait (up to ~60s) for the download to land.
        repeat(60) {
            if (mi.areModulesAvailable(api).await().areModulesAvailable()) return
            delay(1000)
        }
    }

    /** Reads the first barcode/QR code found in an existing picture (screenshot, gallery photo). */
    suspend fun scanImage(context: Context, uri: Uri): ScanResult = try {
        val image = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, uri) }
        val client = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE, Barcode.FORMAT_EAN_13, *ALL_FORMATS).build()
        )
        try {
            val codes = client.process(image).await()
            codes.firstNotNullOfOrNull { it.rawValue?.takeIf(String::isNotBlank) }?.let { ScanResult.Code(it) }
                ?: ScanResult.Failed("No code found in this picture")
        } finally { client.close() }
    } catch (e: Exception) {
        ScanResult.Failed(e.message ?: "Scanner error")
    }

    /** What a scanned code tells us: a product from the database, or at least a name to prefill, plus a note. */
    data class CodeInfo(val product: Product?, val nameHint: String?, val note: String)

    /**
     * Makes sense of any scanned value:
     *  - plain EAN/UPC digits, GS1 element strings "(01)…" and GS1 Digital Link URLs ".../01/…" → product lookup;
     *  - other web links (brand / traceability pages) → the page title as a name;
     *  - plain text QR codes → the first line as a name.
     */
    suspend fun resolveCode(raw: String): CodeInfo = withContext(Dispatchers.IO) {
        val v = raw.trim()
        val gtin = extractGtin(v)
        if (gtin != null) lookupProduct(gtin)?.let { return@withContext CodeInfo(it, null, "Barcode: $gtin") }
        if (Regex("""^https?://""", RegexOption.IGNORE_CASE).containsMatchIn(v)) {
            return@withContext CodeInfo(null, fetchTitle(v), "QR: ${v.take(200)}")
        }
        if (gtin != null) return@withContext CodeInfo(null, null, "Barcode: $gtin")
        val first = v.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
        val hint = first?.takeIf { it.length in 2..60 && it.count(Char::isLetter) >= 2 }
        CodeInfo(null, hint, "QR: ${v.take(200)}")
    }

    /** What the user typed the last time they saved an item scanned from this code (stays on the phone). */
    data class Remembered(val name: String, val category: Category, val quantity: Double, val unit: String, val photo: String? = null)

    private fun memo(context: Context) = context.getSharedPreferences("barcode_memory", Context.MODE_PRIVATE)
    private fun codeKey(raw: String): String = extractGtin(raw.trim()) ?: raw.trim().take(300)

    fun recall(context: Context, raw: String): Remembered? = runCatching {
        val o = JSONObject(memo(context).getString(codeKey(raw), null) ?: return null)
        Remembered(
            o.getString("name"),
            Category.entries.firstOrNull { it.name == o.optString("category") } ?: Category.OTHER,
            o.optDouble("quantity", 1.0), o.optString("unit", "pcs"),
            memoPhoto(context, raw).takeIf { it.exists() }?.absolutePath,
        )
    }.getOrNull()

    private fun memoPhoto(context: Context, raw: String) =
        java.io.File(java.io.File(context.filesDir, "barcode_photos").apply { mkdirs() }, codeKey(raw).hashCode().toUInt().toString() + ".jpg")

    fun remember(context: Context, raw: String, r: Remembered) {
        // Keep our own copy of the photo: the item's photo is deleted when the item is.
        r.photo?.let { src -> runCatching { java.io.File(src).copyTo(memoPhoto(context, raw), overwrite = true) } }
        val o = JSONObject().put("name", r.name).put("category", r.category.name)
            .put("quantity", r.quantity).put("unit", r.unit)
        memo(context).edit().putString(codeKey(raw), o.toString()).apply()
    }

    /** Pulls a GTIN (EAN/UPC) out of a raw code, a GS1 element string or a GS1 Digital Link / ?gtin= URL. */
    fun extractGtin(v: String): String? {
        val g = when {
            v.matches(Regex("""\d{8}|\d{12,14}""")) -> v
            else -> Regex("""/01/(\d{14})""").find(v)?.groupValues?.get(1)
                ?: Regex("""^\(01\)(\d{14})""").find(v)?.groupValues?.get(1)
                ?: Regex("""^\u001D?01(\d{14})""").find(v)?.groupValues?.get(1)
                ?: Regex("""[?&](?:gtin|ean|barcode|upc)=(\d{8,14})\b""", RegexOption.IGNORE_CASE).find(v)?.groupValues?.get(1)
        } ?: return null
        // GTIN-14 with a leading 0 is the same product as its EAN-13.
        return if (g.length == 14 && g.startsWith("0")) g.drop(1) else g
    }

    /** Title of a web page (og:title or <title>), for QR codes that link to a product page. Null if unreachable. */
    private fun fetchTitle(link: String): String? = runCatching {
        val conn = (URL(link).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6000; readTimeout = 6000; instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Android) FridgeFirst/1.0")
        }
        if (conn.contentType?.contains("html", true) != true) return@runCatching null
        val html = conn.inputStream.bufferedReader().use { r ->
            // read() returns one network chunk at a time: keep reading until the head is in (max 128 KB).
            val buf = CharArray(128 * 1024); var n = 0
            while (n < buf.size) {
                val k = r.read(buf, n, buf.size - n); if (k < 0) break; n += k
                if (String(buf, 0, n).contains("</head>", true)) break
            }
            String(buf, 0, n)
        }
        val t = Regex("""<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)""", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)
            ?: Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)
            ?: return@runCatching null
        t.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ")
            .split(" | ", " – ", " - ").first().trim()
            .takeIf { it.length in 2..80 }
    }.getOrNull()

    /**
     * Looks a barcode up in Open Food Facts (free, open product database).
     * Only the barcode number is sent. Returns null when the product is unknown or offline.
     */
    suspend fun lookupProduct(barcode: String): Product? = withContext(Dispatchers.IO) {
        if (!barcode.all { it.isDigit() }) return@withContext null
        runCatching {
            val url = URL("https://world.openfoodfacts.org/api/v2/product/$barcode.json" +
                "?fields=product_name,product_name_vi,product_name_en,generic_name,brands,quantity,categories_tags,image_front_url,image_url,image_front_small_url,image_small_url")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000; readTimeout = 8000
                setRequestProperty("User-Agent", "FridgeFirst-Android/1.0")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val o = JSONObject(body)
            if (o.optInt("status") != 1) return@runCatching null
            val p = o.getJSONObject("product")
            val name = listOf("product_name_vi", "product_name", "product_name_en", "generic_name")
                .map { p.optString(it).trim() }.firstOrNull { it.isNotEmpty() } ?: return@runCatching null
            val brand = p.optString("brands").split(',').firstOrNull()?.trim().orEmpty()
            val tags = p.optJSONArray("categories_tags")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
            val (q, u) = parseQuantity(p.optString("quantity"))
            Product(
                barcode = barcode,
                name = if (brand.isNotEmpty() && !name.contains(brand, true)) "$name ($brand)" else name,
                category = typeCategory(name) ?: categoryFromTags(tags) ?: guessCategory(name) ?: Category.OTHER,
                quantity = q, unit = u,
                imageUrl = listOf("image_front_url", "image_url", "image_front_small_url", "image_small_url")
                    .map { p.optString(it).trim() }.firstOrNull { it.startsWith("http") },
            )
        }.getOrNull()
    }

    private fun categoryFromTags(tags: List<String>): Category? {
        // Drop umbrella tags like "plant-based-foods-and-beverages" that match everything.
        val t = tags.filterNot { "-and-" in it }.joinToString(" ")
        return when {
            "frozen" in t -> Category.FROZEN
            listOf("dairies", "milks", "cheeses", "yogurts", "butters").any { it in t } -> Category.DAIRY
            "eggs" in t -> Category.EGGS
            listOf("fishes", "seafood").any { it in t } -> Category.SEAFOOD
            listOf("meats", "poultr", "sausages", "hams").any { it in t } -> Category.MEAT
            listOf("fruits").any { it in t } && "juices" !in t -> Category.FRUITS
            listOf("vegetables").any { it in t } -> Category.VEGETABLES
            listOf("breads", "bakery", "pastries").any { it in t } -> Category.BAKERY
            listOf("noodles", "pastas", "cereals", "rices", "dried-products").any { it in t } -> Category.OTHER
            listOf("beverages", "drinks", "waters", "juices", "sodas").any { it in t } -> Category.BEVERAGES
            listOf("sauces", "condiments", "spices", "oils", "vinegars").any { it in t } -> Category.CONDIMENTS
            listOf("snacks", "biscuits", "chocolates", "sweets", "confectioner", "chips").any { it in t } -> Category.SNACKS
            else -> null
        }
    }

    /** "1 L" → (1, L); "500 g" → (500, g); "6 x 125 g" → (750, g). */
    fun parseQuantity(raw: String): Pair<Double?, String?> {
        val s = raw.lowercase().replace(',', '.')
        val m = Regex("""(?:(\d+)\s*[x×]\s*)?(\d+(?:\.\d+)?)\s*(kg|g|ml|cl|l)\b""").find(s) ?: return null to null
        val mult = m.groupValues[1].toDoubleOrNull() ?: 1.0
        var v = m.groupValues[2].toDouble() * mult
        val unit = when (m.groupValues[3]) {
            "kg" -> "kg"; "g" -> "g"; "ml" -> "ml"; "l" -> "L"
            "cl" -> { v *= 10; "ml" }
            else -> null
        }
        return v to unit
    }

    /** Runs on-device text recognition over a receipt photo and returns its lines, top to bottom. */
    suspend fun recognizeLines(context: Context, uri: Uri): List<String> {
        // Decoding a full-size photo takes seconds: keep it off the main thread.
        val image = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, uri) }
        val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val text = client.process(image).await()
            return text.textBlocks.flatMap { it.lines }
                .sortedBy { it.boundingBox?.top ?: 0 }
                .map { it.text }
        } finally {
            client.close()
        }
    }

    private val SKIP = listOf(
        "total", "subtotal", "sub total", "tax", "vat", "cash", "change", "card", "visa", "master", "receipt", "invoice",
        "thank", "welcome", "store", "market", "tel", "phone", "address", "date", "time", "cashier", "balance", "discount",
        "member", "points", "qty", "price", "amount", "item", "www", "http", ".com",
        "tổng", "cộng", "thành tiền", "tiền", "thuế", "hóa đơn", "hoá đơn", "cảm ơn", "địa chỉ", "điện thoại", "ngày",
        "giờ", "thu ngân", "khách", "giảm giá", "chiết khấu", "số lượng", "đơn giá", "mã", "quầy", "siêu thị", "phiếu",
        "mart", "co.op", "coop", "túi nilon", "bao bì", "mst", "hotline", "bán hàng",
    )

    // Whole-word, accent-insensitive: "mã" does not reject "mãng cầu", "tel" does not reject "pastel",
    // and the unaccented "HOA DON" still matches "hóa đơn".
    private val SKIP_RX = SKIP.map { Regex("""(?<!\p{L})""" + Regex.escape(it.fold()) + """(?!\p{L})""") }

    /**
     * Turns raw receipt lines into likely product names: drops headers, totals, prices and codes,
     * strips trailing prices/quantities, and de-duplicates.
     */
    fun parseReceipt(lines: List<String>): List<String> {
        val out = LinkedHashMap<String, String>()
        for (raw in lines) {
            var l = raw.trim()
            val lower = l.lowercase()
            if (l.length < 3) continue
            if (SKIP_RX.any { it.containsMatchIn(lower.fold()) }) continue
            // Strip trailing prices / amounts like "25.000", "3.99", "x2", "2 x 12,50", "đ", "vnd".
            l = l.replace(Regex("""(?i)\s*(\d+\s*[x×]\s*)?[\d.,]+\s*(đ|d|vnd|vnđ|\$|€|k)?\s*$"""), "")
            l = l.replace(Regex("""^\s*\d+[.)]?\s+"""), "")          // leading line numbers "1. "
            l = l.replace(Regex("""\s{2,}"""), " ").trim(' ', '-', '*', ':', '.', ',')
            val letters = l.count { it.isLetter() }
            if (letters < 3 || letters < l.length * 0.5) continue      // mostly digits/symbols: codes, prices
            if (l.length > 40) continue                                // address or slogan
            val key = l.lowercase()
            if (key !in out) out[key] = l.replaceFirstChar { it.titlecase() }
        }
        return out.values.toList()
    }
}
