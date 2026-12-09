package com.fridgefirst.app.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

enum class Storage(val label: String, val emoji: String) {
    FRIDGE("Refrigerator", "❄️"),
    FREEZER("Freezer", "🧊"),
    PANTRY("Pantry", "🥫");

    val shortLabel: String get() = if (this == FRIDGE) "Fridge" else label
}

enum class Category(val label: String, val emoji: String, val shelfDays: Int) {
    DAIRY("Dairy", "🥛", 7),
    MEAT("Meat", "🥩", 3),
    SEAFOOD("Seafood", "🐟", 2),
    VEGETABLES("Vegetables", "🥬", 5),
    FRUITS("Fruits", "🍎", 7),
    BAKERY("Bakery", "🍞", 4),
    EGGS("Eggs", "🥚", 21),
    BEVERAGES("Beverages", "🧃", 10),
    FROZEN("Frozen", "🧊", 90),
    CONDIMENTS("Condiments", "🧂", 60),
    SNACKS("Snacks", "🍪", 30),
    OTHER("Other", "🍽️", 7);
}

val UNITS = listOf("pcs", "g", "kg", "ml", "L", "bottles", "boxes", "packs", "head", "bunch", "cans")

enum class FreshStatus { FRESH, EXPIRING, EXPIRED }

data class FoodItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val category: Category,
    val quantity: Double,
    val unit: String,
    val purchaseDate: LocalDate,
    val expiryDate: LocalDate,
    val storage: Storage,
    val notes: String = "",
    val photoPath: String? = null,
    val emoji: String = guessEmoji(name, category),
    val addedAt: Long = System.currentTimeMillis(),
    /** When the package was opened; null = still sealed. */
    val openedDate: LocalDate? = null,
    /** The date printed on the package, kept so "opened" can be undone. [expiryDate] is the date that counts now. */
    val sealedExpiry: LocalDate? = null,
    /** Cloud Storage path of the photo once uploaded (households/{hid}/photos/...); [photoPath] is this phone's copy. */
    val photoRef: String? = null,
) {
    val isOpened: Boolean get() = openedDate != null

    /**
     * How long this food keeps once opened, or null when "opened" doesn't apply
     * (fresh produce, eggs, anything kept in the freezer).
     */
    val afterOpeningDays: Int? get() = if (storage == Storage.FREEZER) null else afterOpeningDays(name, category)

    /**
     * Marks the package opened [on] that day: the expiry becomes whichever comes first,
     * the printed date or [on] + the after-opening shelf life. No-op if already opened or not applicable.
     */
    fun opened(on: LocalDate = LocalDate.now()): FoodItem {
        val days = afterOpeningDays ?: return this
        if (isOpened) return this
        val byOpening = on.plusDays(days.toLong())
        return copy(openedDate = on, sealedExpiry = expiryDate, expiryDate = minOf(expiryDate, byOpening))
    }

    /** Undoes [opened]: back to the printed date. */
    fun unopened(): FoodItem =
        if (!isOpened) this else copy(openedDate = null, expiryDate = sealedExpiry ?: expiryDate, sealedExpiry = null)

    fun daysLeft(today: LocalDate = LocalDate.now()): Long = ChronoUnit.DAYS.between(today, expiryDate)

    fun status(remindDays: Int, today: LocalDate = LocalDate.now()): FreshStatus {
        val d = daysLeft(today)
        return when {
            d < 0 -> FreshStatus.EXPIRED
            d <= remindDays -> FreshStatus.EXPIRING
            else -> FreshStatus.FRESH
        }
    }

    val quantityText: String get() = "${formatQty(quantity)} $unit"
}

data class ShoppingItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val category: Category,
    val quantity: Int = 1,
    val unit: String = "pcs",
    val bought: Boolean = false,
    val emoji: String = guessEmoji(name, category),
    val createdAt: Long = System.currentTimeMillis(),
)

enum class LogType { ADDED, USED, BOUGHT, DISCARDED }

data class ActivityLog(
    val id: String = UUID.randomUUID().toString(),
    val type: LogType,
    val itemName: String,
    val emoji: String,
    val detail: String,
    val timestamp: Long = System.currentTimeMillis(),
)

enum class ThemeMode(val label: String) { SYSTEM("System default"), LIGHT("Light Mode"), DARK("Dark Mode") }
enum class AppLanguage(val label: String, val code: String) { EN("English (US)", "en"), VI("Tiếng Việt", "vi") }

data class Settings(
    val onboarded: Boolean = false,
    /** The user chose "continue without an account"; reset on sign-out so the sign-in screen shows again. */
    val authSkipped: Boolean = false,
    val userName: String = "FridgeFirst User",
    val notificationsEnabled: Boolean = true,
    val remindDays: Int = 3,
    val reminderHour: Int = 9,
    val reminderMinute: Int = 0,
    val language: AppLanguage = AppLanguage.EN,
    val theme: ThemeMode = ThemeMode.LIGHT,
    val premium: Boolean = false,
    val lastBackup: Long = 0L,
)

data class AppState(
    val loaded: Boolean = false,
    val foods: List<FoodItem> = emptyList(),
    val shopping: List<ShoppingItem> = emptyList(),
    val logs: List<ActivityLog> = emptyList(),
    val settings: Settings = Settings(),
)

fun formatQty(q: Double): String =
    if (q % 1.0 == 0.0) q.toLong().toString() else "%.1f".format(q)

private val EMOJI_KEYWORDS: List<Pair<List<String>, String>> = listOf(
    listOf("milk", "sữa") to "🥛",
    listOf("salmon", "cá hồi", "sushi") to "🍣",
    listOf("fish", "cá", "tuna") to "🐟",
    listOf("shrimp", "prawn", "tôm") to "🦐",
    listOf("crab", "cua") to "🦀",
    listOf("lettuce", "xà lách", "cabbage", "bắp cải", "rau") to "🥬",
    listOf("broccoli", "súp lơ", "bông cải") to "🥦",
    listOf("carrot", "cà rốt") to "🥕",
    listOf("tomato", "cà chua") to "🍅",
    listOf("potato", "khoai") to "🥔",
    listOf("onion", "hành") to "🧅",
    listOf("garlic", "tỏi") to "🧄",
    listOf("corn", "ngô", "bắp") to "🌽",
    listOf("cucumber", "dưa leo", "dưa chuột") to "🥒",
    listOf("pepper", "ớt") to "🌶️",
    listOf("mushroom", "nấm") to "🍄",
    listOf("avocado", "bơ sáp") to "🥑",
    listOf("egg", "trứng") to "🥚",
    listOf("cheese", "phô mai") to "🧀",
    listOf("butter", "bơ") to "🧈",
    listOf("yogurt", "sữa chua") to "🥣",
    listOf("chicken", "gà") to "🍗",
    listOf("beef", "steak", "bò", "meat", "thịt") to "🥩",
    listOf("bacon", "ba chỉ") to "🥓",
    listOf("sausage", "xúc xích") to "🌭",
    listOf("bread", "bánh mì", "toast") to "🍞",
    listOf("cake", "bánh ngọt") to "🍰",
    listOf("apple", "táo") to "🍎",
    listOf("banana", "chuối") to "🍌",
    listOf("orange", "cam") to "🍊",
    listOf("lemon", "chanh") to "🍋",
    listOf("grape", "nho") to "🍇",
    listOf("strawberr", "dâu") to "🍓",
    listOf("watermelon", "dưa hấu") to "🍉",
    listOf("mango", "xoài") to "🥭",
    listOf("pineapple", "dứa", "thơm") to "🍍",
    listOf("juice", "nước ép") to "🧃",
    listOf("water", "nước") to "💧",
    listOf("beer", "bia") to "🍺",
    listOf("wine", "rượu") to "🍷",
    listOf("ice cream", "kem") to "🍨",
    listOf("rice", "gạo", "cơm") to "🍚",
    listOf("noodle", "mì", "phở", "pasta") to "🍜",
    listOf("tofu", "đậu phụ", "đậu hũ") to "🧈",
    listOf("chocolate", "sô cô la") to "🍫",
    listOf("cookie", "bánh quy") to "🍪",
)

private val CATEGORY_KEYWORDS: List<Pair<Category, List<String>>> = listOf(
    Category.DAIRY to listOf("milk", "sữa", "cheese", "phô mai", "yogurt", "yoghurt", "butter", "cream", "kem tươi"),
    Category.EGGS to listOf("egg", "trứng"),
    Category.SEAFOOD to listOf("salmon", "fish", "tuna", "shrimp", "prawn", "crab", "squid", "cá", "tôm", "cua", "mực", "nghêu", "sò"),
    Category.MEAT to listOf("chicken", "beef", "pork", "steak", "bacon", "sausage", "ham", "meat", "gà", "bò", "heo", "lợn", "thịt", "xúc xích", "giò", "chả"),
    Category.VEGETABLES to listOf("lettuce", "cabbage", "broccoli", "carrot", "tomato", "potato", "onion", "garlic", "cucumber", "pepper",
        "mushroom", "spinach", "bean", "corn", "rau", "cải", "cà rốt", "cà chua", "khoai", "hành", "tỏi", "dưa leo", "nấm", "ớt", "bí", "đậu", "giá"),
    Category.FRUITS to listOf("apple", "banana", "orange", "lemon", "grape", "strawberr", "mango", "melon", "pear", "berry", "avocado",
        "táo", "chuối", "cam", "chanh", "nho", "dâu", "xoài", "dưa hấu", "lê", "bưởi", "ổi", "thanh long"),
    Category.BAKERY to listOf("bread", "bun", "bagel", "croissant", "cake", "bánh mì", "bánh bao", "bánh ngọt"),
    Category.BEVERAGES to listOf("juice", "water", "soda", "cola", "beer", "wine", "tea", "coffee", "nước", "bia", "trà", "cà phê", "rượu"),
    Category.FROZEN to listOf("frozen", "ice cream", "đông lạnh", "kem"),
    Category.CONDIMENTS to listOf("sauce", "ketchup", "mayo", "salt", "sugar", "oil", "vinegar", "nước mắm", "tương", "muối", "đường", "dầu", "giấm", "hạt nêm"),
    Category.SNACKS to listOf("chip", "cookie", "biscuit", "chocolate", "candy", "snack", "kẹo", "bánh quy", "sô cô la", "snack"),
)

/** Lowercase, strip Vietnamese diacritics ("Cá hồi" -> "ca hoi"), so unaccented receipts still match. */
fun String.fold(): String =
    java.text.Normalizer.normalize(lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("""\p{Mn}+"""), "").replace('đ', 'd')

/**
 * Longest keyword wins. Exact (accented) substring first; if nothing matches, retry without
 * diacritics on whole words, because supermarket receipts are usually printed unaccented.
 */
private fun <T> bestKeyword(name: String, pairs: List<Pair<String, T>>): T? {
    val n = name.lowercase().trim()
    if (n.isEmpty()) return null
    val sorted = pairs.sortedByDescending { it.first.length }
    sorted.firstOrNull { n.contains(it.first) }?.let { return it.second }
    val f = n.fold()
    return sorted.firstOrNull { (k, _) ->
        Regex("""(?<![\p{L}\d])""" + Regex.escape(k.fold()) + """(?![\p{L}\d])""").containsMatchIn(f)
    }?.second
}

/**
 * Words that say what a product IS. They beat ingredient / flavour words:
 * "Mì tôm" is noodles and "Muối chấm vị tôm" is salt, not shrimp.
 */
private val TYPE_KEYWORDS: List<Triple<List<String>, Category, String>> = listOf(
    Triple(listOf("muối chấm", "muối", "salt", "gia vị", "seasoning", "hạt nêm", "bột ngọt", "mì chính", "nước mắm", "fish sauce",
        "nước tương", "xì dầu", "tương ớt", "tương cà", "sauce", "ketchup", "mayonnaise", "sa tế", "dầu ăn", "giấm"), Category.CONDIMENTS, "🧂"),
    Triple(listOf("mì", "mỳ", "noodle", "phở", "bún", "miến", "hủ tiếu", "cháo", "pasta", "spaghetti", "ramen"), Category.OTHER, "🍜"),
    Triple(listOf("bánh mì", "bread"), Category.BAKERY, "🍞"),
    Triple(listOf("snack", "bim bim", "chips", "bánh quy", "cookie", "biscuit", "kẹo", "candy"), Category.SNACKS, "🍪"),
)

private fun productType(name: String): Pair<Category, String>? =
    bestKeyword(name, TYPE_KEYWORDS.flatMap { (keys, c, e) -> keys.map { it to (c to e) } })

/**
 * Days a food keeps in the fridge once its package is opened (conservative, after USDA FoodKeeper-style guidance).
 * -1 = "opened" doesn't apply. Longest keyword wins, so "sữa chua" beats "sữa" and "bánh mì" beats "mì".
 */
private val OPENED_KEYWORDS: List<Pair<List<String>, Int>> = listOf(
    listOf("milk", "sữa", "sữa tươi", "cream", "kem tươi", "whipping") to 5,
    listOf("condensed milk", "sữa đặc") to 14,
    listOf("yogurt", "yoghurt", "sữa chua") to 7,
    listOf("cheese", "phô mai") to 21,
    listOf("cream cheese", "mozzarella", "ricotta") to 7,
    listOf("butter", "bơ lạt", "bơ thực vật", "margarine") to 30,
    listOf("juice", "nước ép") to 7,
    listOf("wine", "rượu vang") to 5,
    listOf("beer", "bia") to 1,
    listOf("soda", "cola", "nước ngọt") to 3,
    listOf("ham", "giò", "chả", "sausage", "xúc xích", "deli", "salami") to 5,
    listOf("bacon", "ba chỉ xông khói") to 7,
    listOf("tofu", "đậu phụ", "đậu hũ") to 3,
    listOf("hummus", "pesto", "salsa") to 5,
    listOf("bread", "bánh mì") to 5,
    listOf("ketchup", "tương cà", "tương ớt", "chili sauce", "sriracha") to 180,
    listOf("mayo", "mayonnaise") to 60,
    listOf("mustard", "mù tạt") to 365,
    listOf("soy sauce", "nước tương", "xì dầu", "fish sauce", "nước mắm") to 365,
    listOf("oyster sauce", "dầu hào") to 90,
    listOf("jam", "mứt", "jelly") to 30,
    listOf("rice", "gạo", "pasta", "noodle", "mì", "bún khô", "flour", "bột", "cereal", "oat", "yến mạch") to 180,
    listOf("ice cream", "kem", "egg", "trứng") to -1,
)

private val OPENED_DEFAULT = mapOf(
    Category.DAIRY to 5, Category.MEAT to 3, Category.SEAFOOD to 2, Category.BAKERY to 5,
    Category.BEVERAGES to 7, Category.CONDIMENTS to 90, Category.SNACKS to 14, Category.OTHER to 7,
    // Fresh vegetables, fruit, eggs and frozen food aren't "opened": no entry.
)

/** See [FoodItem.afterOpeningDays]. */
fun afterOpeningDays(name: String, category: Category): Int? {
    val byName = bestKeyword(name, OPENED_KEYWORDS.flatMap { (keys, d) -> keys.map { it to d } })
    if (byName != null) return byName.takeIf { it > 0 }
    return OPENED_DEFAULT[category]
}

/** Best-effort category from a product name, or null when nothing matches. */
fun guessCategory(name: String): Category? =
    productType(name)?.first ?: bestKeyword(name, CATEGORY_KEYWORDS.flatMap { (c, keys) -> keys.map { it to c } })

/** The product type from its name alone, when the name states it plainly (used over database tags). */
fun typeCategory(name: String): Category? = productType(name)?.first

fun guessEmoji(name: String, category: Category): String =
    productType(name)?.second
        // Longer keywords first so "sữa chua" beats "sữa", "cá hồi" beats "cá".
        ?: bestKeyword(name, EMOJI_KEYWORDS.flatMap { (keys, e) -> keys.map { it to e } }) ?: category.emoji

fun sampleState(): AppState {
    val t = LocalDate.now()
    fun f(name: String, c: Category, q: Double, u: String, days: Long, s: Storage, bought: Long = 2, notes: String = "") =
        FoodItem(name = name, category = c, quantity = q, unit = u, purchaseDate = t.minusDays(bought),
            expiryDate = t.plusDays(days), storage = s, notes = notes)
    val foods = listOf(
        f("Fresh Milk", Category.DAIRY, 2.0, "bottles", 1, Storage.FRIDGE),
        f("Salmon", Category.SEAFOOD, 300.0, "g", 2, Storage.FRIDGE, notes = "For dinner"),
        f("Lettuce", Category.VEGETABLES, 1.0, "head", 3, Storage.FRIDGE),
        f("Cheese", Category.DAIRY, 200.0, "g", 12, Storage.FRIDGE),
        f("Eggs", Category.EGGS, 10.0, "pcs", 18, Storage.FRIDGE),
        f("Tomatoes", Category.VEGETABLES, 4.0, "pcs", 5, Storage.FRIDGE),
        f("Broccoli", Category.VEGETABLES, 1.0, "head", 4, Storage.FRIDGE),
        f("Carrots", Category.VEGETABLES, 500.0, "g", 9, Storage.FRIDGE),
        f("Yogurt", Category.DAIRY, 4.0, "pcs", -1, Storage.FRIDGE, bought = 9),
        f("Strawberries", Category.FRUITS, 250.0, "g", 6, Storage.FRIDGE),
        f("Butter", Category.DAIRY, 1.0, "pcs", 25, Storage.FRIDGE),
        f("Orange Juice", Category.BEVERAGES, 1.0, "L", 8, Storage.FRIDGE),
        f("Chicken Breast", Category.MEAT, 600.0, "g", 60, Storage.FREEZER, bought = 5),
        f("Shrimp", Category.SEAFOOD, 400.0, "g", 75, Storage.FREEZER, bought = 6),
        f("Ice Cream", Category.FROZEN, 1.0, "boxes", 120, Storage.FREEZER),
        f("Frozen Corn", Category.FROZEN, 500.0, "g", 150, Storage.FREEZER),
        f("Beef Steak", Category.MEAT, 2.0, "pcs", 45, Storage.FREEZER),
        f("Peas", Category.FROZEN, 300.0, "g", 180, Storage.FREEZER),
        f("Rice", Category.OTHER, 5.0, "kg", 300, Storage.PANTRY, bought = 20),
        f("Pasta", Category.OTHER, 2.0, "packs", 240, Storage.PANTRY),
        f("Bread", Category.BAKERY, 1.0, "pcs", 10, Storage.PANTRY, bought = 1),
    )
    val shopping = listOf(
        ShoppingItem(name = "Milk", category = Category.DAIRY, quantity = 2, unit = "bottles"),
        ShoppingItem(name = "Cheese", category = Category.DAIRY, quantity = 1, unit = "packs"),
        ShoppingItem(name = "Lettuce", category = Category.VEGETABLES, quantity = 1, unit = "head"),
        ShoppingItem(name = "Carrot", category = Category.VEGETABLES, quantity = 1, unit = "kg"),
        ShoppingItem(name = "Apples", category = Category.FRUITS, quantity = 6, unit = "pcs"),
        ShoppingItem(name = "Bananas", category = Category.FRUITS, quantity = 1, unit = "bunch"),
        ShoppingItem(name = "Eggs", category = Category.EGGS, quantity = 10, unit = "pcs", bought = true),
        ShoppingItem(name = "Chicken", category = Category.MEAT, quantity = 1, unit = "kg", bought = true),
        ShoppingItem(name = "Bread", category = Category.BAKERY, quantity = 1, unit = "pcs", bought = true),
        ShoppingItem(name = "Orange Juice", category = Category.BEVERAGES, quantity = 1, unit = "L", bought = true),
    )
    val now = System.currentTimeMillis()
    val logs = listOf(
        ActivityLog(type = LogType.BOUGHT, itemName = "Eggs", emoji = "🥚", detail = "10 pcs", timestamp = now - 3_600_000),
        ActivityLog(type = LogType.BOUGHT, itemName = "Bread", emoji = "🍞", detail = "1 pcs", timestamp = now - 86_400_000),
    ) + sampleHistory(now)
    return AppState(loaded = true, foods = foods, shopping = shopping, logs = logs)
}

/** Six months of plausible used/thrown-away history so the insights chart has something to show. */
private fun sampleHistory(now: Long): List<ActivityLog> {
    val rnd = java.util.Random(42)
    val pool = listOf(
        Triple("Milk", "🥛", "1 bottles"), Triple("Lettuce", "🥬", "1 head"), Triple("Bread", "🍞", "1 pcs"),
        Triple("Tomatoes", "🍅", "2 pcs"), Triple("Yogurt", "🥣", "1 pcs"), Triple("Chicken", "🍗", "500 g"),
        Triple("Strawberries", "🍓", "250 g"), Triple("Cheese", "🧀", "100 g"), Triple("Eggs", "🥚", "2 pcs"),
        Triple("Salmon", "🍣", "300 g"), Triple("Bananas", "🍌", "3 pcs"), Triple("Carrots", "🥕", "200 g"),
    )
    val day = 86_400_000L
    val out = ArrayList<ActivityLog>()
    for (d in 1..180) {
        // Waste trends down over time: the app is "working".
        val wasteChance = 0.10 + 0.25 * (d / 180.0)
        repeat(1 + rnd.nextInt(3)) {
            val (n, e, q) = pool[rnd.nextInt(pool.size)]
            val type = if (rnd.nextDouble() < wasteChance) LogType.DISCARDED else LogType.USED
            out += ActivityLog(type = type, itemName = n, emoji = e, detail = q, timestamp = now - d * day - rnd.nextInt(12) * 3_600_000L)
        }
    }
    return out
}
