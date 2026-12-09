package com.fridgefirst.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fridgefirst.app.data.*
import com.fridgefirst.app.notify.ExpiryScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.UUID

class FridgeViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = Repository(app)
    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    val cloud = com.fridgefirst.app.cloud.CloudSync(
        app, viewModelScope,
        current = { _state.value },
        applyRemote = ::applyFromCloud,
        mutate = ::mutate,
    )

    init {
        viewModelScope.launch {
            // Emoji are always auto-picked, so refresh them when the guessing rules improve.
            val loaded = withContext(Dispatchers.IO) { repo.load() }
                ?.let { s -> s.copy(foods = s.foods.map { it.copy(emoji = com.fridgefirst.app.data.guessEmoji(it.name, it.category)) }) }
            // A new user starts with an empty fridge; sample data is only loaded on request (Profile > Backup).
            _state.value = loaded ?: AppState(loaded = true).also { withContext(Dispatchers.IO) { repo.save(it) } }
            ExpiryScheduler.sync(getApplication(), _state.value.settings)
            cloud.start()
        }
    }

    private fun mutate(block: (AppState) -> AppState) {
        var old = _state.value
        _state.update { old = it; block(it) }
        val snapshot = _state.value
        viewModelScope.launch(Dispatchers.IO) { repo.save(snapshot) }
        cloud.push(old, snapshot)
    }

    /** State coming from the cloud: saved locally, never written back. */
    private fun applyFromCloud(block: (AppState) -> AppState) {
        _state.update(block)
        val snapshot = _state.value
        viewModelScope.launch(Dispatchers.IO) { repo.save(snapshot) }
    }

    private fun log(type: LogType, name: String, emoji: String, detail: String) =
        ActivityLog(type = type, itemName = name, emoji = emoji, detail = detail)

    private fun List<ActivityLog>.plusLog(l: ActivityLog) = (listOf(l) + this).take(3000)

    // ---------- Food ----------
    fun food(id: String?): FoodItem? = _state.value.foods.firstOrNull { it.id == id }

    fun saveFood(item: FoodItem) = mutate { s ->
        val exists = s.foods.any { it.id == item.id }
        val old = s.foods.firstOrNull { it.id == item.id }
        val photoChanged = old != null && old.photoPath != item.photoPath
        if (photoChanged && old?.photoPath != null) File(old.photoPath).delete()
        val saved = if (photoChanged) item.copy(photoRef = null) else item
        s.copy(
            foods = if (exists) s.foods.map { if (it.id == item.id) saved else it } else s.foods + saved,
            logs = if (exists) s.logs else s.logs.plusLog(log(LogType.ADDED, item.name, item.emoji, item.quantityText)),
        )
    }

    /** [wasted] = the food was thrown away (counts in waste insights); false = removed by mistake. */
    fun deleteFood(id: String, wasted: Boolean) = mutate { s ->
        val f = s.foods.firstOrNull { it.id == id } ?: return@mutate s
        f.photoPath?.let { File(it).delete() }
        s.copy(foods = s.foods.filterNot { it.id == id },
            logs = if (wasted) s.logs.plusLog(log(LogType.DISCARDED, f.name, f.emoji, f.quantityText)) else s.logs)
    }

    fun addFoods(items: List<FoodItem>) = mutate { s ->
        s.copy(foods = s.foods + items,
            logs = items.fold(s.logs) { acc, f -> acc.plusLog(log(LogType.ADDED, f.name, f.emoji, f.quantityText)) })
    }

    /** Cooking a recipe uses one unit of each matched food. Returns how many foods were touched. */
    fun cookRecipe(foodIds: List<String>): Int {
        foodIds.forEach { useOne(it) }
        return foodIds.size
    }

    fun addShoppingItems(items: List<Pair<String, Category>>) = mutate { s ->
        val existing = s.shopping.filter { !it.bought }.map { it.name.lowercase() }.toSet()
        s.copy(shopping = s.shopping + items.filter { it.first.lowercase() !in existing }
            .map { (n, c) -> ShoppingItem(name = n, category = c) })
    }

    /** Uses one unit (or 1 piece). Removes the item when it runs out. Returns true if removed. */
    fun useOne(id: String): Boolean {
        var removed = false
        mutate { s ->
            val f = s.foods.firstOrNull { it.id == id } ?: return@mutate s
            val step = if (f.unit in listOf("g", "ml")) minOf(100.0, f.quantity) else 1.0
            val left = f.quantity - step
            removed = left <= 0.0
            s.copy(
                foods = if (removed) s.foods.filterNot { it.id == id } else s.foods.map { if (it.id == id) it.copy(quantity = left) else it },
                logs = s.logs.plusLog(log(LogType.USED, f.name, f.emoji, "${formatQty(step)} ${f.unit}")),
            )
        }
        return removed
    }

    fun markUsed(id: String) = mutate { s ->
        val f = s.foods.firstOrNull { it.id == id } ?: return@mutate s
        f.photoPath?.let { File(it).delete() }
        s.copy(foods = s.foods.filterNot { it.id == id },
            logs = s.logs.plusLog(log(LogType.USED, f.name, f.emoji, f.quantityText)))
    }

    /** Starts (or, with [opened] = false, undoes) the after-opening timer. */
    fun setOpened(id: String, opened: Boolean) = mutate { s ->
        s.copy(foods = s.foods.map { if (it.id == id) (if (opened) it.opened() else it.unopened()) else it })
    }

    fun moveToShopping(id: String) = mutate { s ->
        val f = s.foods.firstOrNull { it.id == id } ?: return@mutate s
        val existing = s.shopping.firstOrNull { it.name.equals(f.name, true) && !it.bought }
        val shopping = if (existing != null) s.shopping.map { if (it.id == existing.id) it.copy(quantity = it.quantity + 1) else it }
        else s.shopping + ShoppingItem(name = f.name, category = f.category, quantity = 1,
            unit = if (f.unit in listOf("g", "ml")) "packs" else f.unit, emoji = f.emoji)
        s.copy(shopping = shopping)
    }

    // ---------- Shopping ----------
    fun addShopping(name: String, category: Category, qty: Int, unit: String) = mutate { s ->
        s.copy(shopping = s.shopping + ShoppingItem(name = name.trim(), category = category, quantity = qty.coerceAtLeast(1), unit = unit))
    }

    fun toggleBought(id: String) = mutate { s ->
        val item = s.shopping.firstOrNull { it.id == id } ?: return@mutate s
        val nowBought = !item.bought
        s.copy(
            shopping = s.shopping.map { if (it.id == id) it.copy(bought = nowBought) else it },
            logs = if (nowBought) s.logs.plusLog(log(LogType.BOUGHT, item.name, item.emoji, "${item.quantity} ${item.unit}")) else s.logs,
        )
    }

    fun changeShoppingQty(id: String, delta: Int) = mutate { s ->
        s.copy(shopping = s.shopping.map { if (it.id == id) it.copy(quantity = (it.quantity + delta).coerceAtLeast(1)) else it })
    }

    fun deleteShopping(id: String) = mutate { s -> s.copy(shopping = s.shopping.filterNot { it.id == id }) }

    fun clearBought() = mutate { s -> s.copy(shopping = s.shopping.filterNot { it.bought }) }

    /** Moves every bought item into the fridge with a default expiry date for its category. */
    fun addBoughtToFridge(): Int {
        var count = 0
        mutate { s ->
            val bought = s.shopping.filter { it.bought }
            count = bought.size
            val today = LocalDate.now()
            val newFoods = bought.map {
                val storage = when (it.category) {
                    Category.FROZEN -> Storage.FREEZER
                    Category.SNACKS, Category.CONDIMENTS, Category.BAKERY -> Storage.PANTRY
                    else -> Storage.FRIDGE
                }
                FoodItem(name = it.name, category = it.category, quantity = it.quantity.toDouble(), unit = it.unit,
                    purchaseDate = today, expiryDate = today.plusDays(it.category.shelfDays.toLong()),
                    storage = storage, emoji = it.emoji)
            }
            s.copy(foods = s.foods + newFoods, shopping = s.shopping.filterNot { it.bought },
                logs = newFoods.fold(s.logs) { acc, f -> acc.plusLog(log(LogType.ADDED, f.name, f.emoji, f.quantityText)) })
        }
        return count
    }

    // ---------- Settings ----------
    fun completeOnboarding() = mutate { it.copy(settings = it.settings.copy(onboarded = true)) }
    fun setAuthSkipped(skipped: Boolean) = mutate { it.copy(settings = it.settings.copy(onboarded = true, authSkipped = skipped)) }

    /** Show the sign-in screen at launch: cloud is set up, nobody is signed in, and the user hasn't said "not now". */
    fun wantsSignIn(): Boolean = cloud.available && !cloud.signedIn && !_state.value.settings.authSkipped

    fun updateSettings(block: (Settings) -> Settings) {
        mutate { it.copy(settings = block(it.settings)) }
        ExpiryScheduler.sync(getApplication(), _state.value.settings)
    }

    /** Clears the "Bought" history shown on the notifications screen. Used/thrown-away logs feed the insights and stay. */
    fun clearNotifications() = mutate { s -> s.copy(logs = s.logs.filterNot { it.type == LogType.BOUGHT }) }

    fun exportBackup(): String {
        updateSettings { it.copy(lastBackup = System.currentTimeMillis()) }
        return Repository.toJson(_state.value).toString(2)
    }

    fun importBackup(json: String): Boolean = runCatching {
        val imported = Repository.fromJson(JSONObject(json))
        mutate { imported.copy(settings = imported.settings.copy(onboarded = true)) }
    }.isSuccess

    fun loadSampleData() = mutate { s ->
        s.foods.forEach { f -> f.photoPath?.let { File(it).delete() } }
        sampleState().copy(settings = s.settings)
    }

    /** Deletes every food (and its photo), the shopping list and all history. Settings are kept. */
    fun clearAllData() = mutate { s ->
        s.foods.forEach { f -> f.photoPath?.let { File(it).delete() } }
        s.copy(foods = emptyList(), shopping = emptyList(), logs = emptyList())
    }

    // ---------- Photos ----------
    suspend fun savePhoto(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        val f = File(repo.photoDir(), "${UUID.randomUUID()}.jpg")
        FileOutputStream(f).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        f.absolutePath
    }

    /** Copies an image into app storage, downscaled to at most 1600px and rotated upright per EXIF. */
    suspend fun savePhoto(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val cr = getApplication<Application>().contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 1600 || bounds.outHeight / (sample * 2) >= 1600) sample *= 2
            var bmp = cr.openInputStream(uri)!!.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }!!
            val rotation = cr.openInputStream(uri)!!.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }
            if (rotation != 0f) {
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation) }, true)
            }
            savePhoto(bmp)
        }.getOrNull()
    }

    /** Downloads a product image (from the barcode lookup) into app storage. */
    suspend fun savePhotoFromUrl(url: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 8000; readTimeout = 10000; instanceFollowRedirects = true
                setRequestProperty("User-Agent", "FridgeFirst-Android/1.0")
            }
            val bmp = conn.inputStream.use { BitmapFactory.decodeStream(it) } ?: return@runCatching null
            savePhoto(bmp)
        }.getOrNull()
    }

    /** A fresh file:// target exposed through FileProvider, for full-resolution camera capture. */
    fun newCameraUri(): Uri {
        val app = getApplication<Application>()
        val dir = File(app.cacheDir, "camera").apply { mkdirs() }
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 3_600_000 }?.forEach { it.delete() }
        val f = File(dir, "${UUID.randomUUID()}.jpg")
        return androidx.core.content.FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", f)
    }

    /** Deletes a photo the user took but never saved with a food item. */
    fun discardPhoto(path: String?) {
        if (path == null) return
        if (_state.value.foods.none { it.photoPath == path }) File(path).delete()
    }
}
