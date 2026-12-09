package com.fridgefirst.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/** Persists the whole app state as one JSON file in internal storage. */
class Repository(private val context: Context) {

    private val file: File get() = File(context.filesDir, "fridgefirst.json")

    @Synchronized
    fun load(): AppState? {
        if (!file.exists()) return null
        return runCatching { fromJson(JSONObject(file.readText())) }.getOrNull()
    }

    @Synchronized
    fun save(state: AppState) {
        val tmp = File(context.filesDir, "fridgefirst.json.tmp")
        tmp.writeText(toJson(state).toString())
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText()); tmp.delete()
        }
    }

    fun photoDir(): File = File(context.filesDir, "photos").apply { mkdirs() }

    companion object {
        fun toJson(s: AppState): JSONObject = JSONObject().apply {
            put("version", 1)
            put("foods", JSONArray().apply { s.foods.forEach { put(foodJson(it)) } })
            put("shopping", JSONArray().apply { s.shopping.forEach { put(shopJson(it)) } })
            put("logs", JSONArray().apply { s.logs.forEach { put(logJson(it)) } })
            put("settings", settingsJson(s.settings))
        }

        fun fromJson(o: JSONObject): AppState = AppState(
            loaded = true,
            foods = o.optJSONArray("foods").objects().mapNotNull { runCatching { food(it) }.getOrNull() },
            shopping = o.optJSONArray("shopping").objects().mapNotNull { runCatching { shop(it) }.getOrNull() },
            logs = o.optJSONArray("logs").objects().mapNotNull { runCatching { log(it) }.getOrNull() },
            settings = o.optJSONObject("settings")?.let { settings(it) } ?: Settings(),
        )

        private fun JSONArray?.objects(): List<JSONObject> =
            if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

        private inline fun <reified E : Enum<E>> enumOr(name: String?, def: E): E =
            enumValues<E>().firstOrNull { it.name == name } ?: def

        internal fun foodJson(f: FoodItem) = JSONObject().apply {
            put("id", f.id); put("name", f.name); put("category", f.category.name)
            put("quantity", f.quantity); put("unit", f.unit)
            put("purchase", f.purchaseDate.toString()); put("expiry", f.expiryDate.toString())
            put("storage", f.storage.name); put("notes", f.notes)
            put("photo", f.photoPath ?: ""); put("emoji", f.emoji); put("addedAt", f.addedAt)
            f.openedDate?.let { put("opened", it.toString()) }
            f.sealedExpiry?.let { put("sealedExpiry", it.toString()) }
            f.photoRef?.let { put("photoRef", it) }
        }

        internal fun food(o: JSONObject) = FoodItem(
            id = o.getString("id"),
            name = o.getString("name"),
            category = enumOr(o.optString("category"), Category.OTHER),
            quantity = o.optDouble("quantity", 1.0),
            unit = o.optString("unit", "pcs"),
            purchaseDate = LocalDate.parse(o.getString("purchase")),
            expiryDate = LocalDate.parse(o.getString("expiry")),
            storage = enumOr(o.optString("storage"), Storage.FRIDGE),
            notes = o.optString("notes"),
            photoPath = o.optString("photo").ifBlank { null },
            emoji = o.optString("emoji").ifBlank { "🍽️" },
            addedAt = o.optLong("addedAt", System.currentTimeMillis()),
            openedDate = o.optString("opened").ifBlank { null }?.let(LocalDate::parse),
            sealedExpiry = o.optString("sealedExpiry").ifBlank { null }?.let(LocalDate::parse),
            photoRef = o.optString("photoRef").ifBlank { null },
        )

        internal fun shopJson(s: ShoppingItem) = JSONObject().apply {
            put("id", s.id); put("name", s.name); put("category", s.category.name)
            put("quantity", s.quantity); put("unit", s.unit); put("bought", s.bought); put("emoji", s.emoji)
            put("createdAt", s.createdAt)
        }

        internal fun shop(o: JSONObject) = ShoppingItem(
            id = o.getString("id"),
            name = o.getString("name"),
            category = enumOr(o.optString("category"), Category.OTHER),
            quantity = o.optInt("quantity", 1),
            unit = o.optString("unit", "pcs"),
            bought = o.optBoolean("bought"),
            emoji = o.optString("emoji").ifBlank { "🛒" },
            createdAt = o.optLong("createdAt", 0L),
        )

        internal fun logJson(l: ActivityLog) = JSONObject().apply {
            put("id", l.id); put("type", l.type.name); put("name", l.itemName)
            put("emoji", l.emoji); put("detail", l.detail); put("ts", l.timestamp)
        }

        internal fun log(o: JSONObject) = ActivityLog(
            id = o.getString("id"),
            type = enumOr(o.optString("type"), LogType.ADDED),
            itemName = o.optString("name"),
            emoji = o.optString("emoji"),
            detail = o.optString("detail"),
            timestamp = o.optLong("ts"),
        )

        private fun settingsJson(s: Settings) = JSONObject().apply {
            put("onboarded", s.onboarded); put("authSkipped", s.authSkipped); put("userName", s.userName)
            put("notifications", s.notificationsEnabled); put("remindDays", s.remindDays); put("reminderHour", s.reminderHour); put("reminderMinute", s.reminderMinute)
            put("language", s.language.name); put("theme", s.theme.name)
            put("premium", s.premium); put("lastBackup", s.lastBackup)
        }

        private fun settings(o: JSONObject) = Settings(
            onboarded = o.optBoolean("onboarded"),
            authSkipped = o.optBoolean("authSkipped"),
            userName = o.optString("userName", "FridgeFirst User"),
            notificationsEnabled = o.optBoolean("notifications", true),
            remindDays = o.optInt("remindDays", 3),
            reminderHour = o.optInt("reminderHour", 9),
            reminderMinute = o.optInt("reminderMinute", 0),
            language = enumOr(o.optString("language"), AppLanguage.EN),
            theme = enumOr(o.optString("theme"), ThemeMode.LIGHT),
            premium = o.optBoolean("premium"),
            lastBackup = o.optLong("lastBackup"),
        )
    }
}
