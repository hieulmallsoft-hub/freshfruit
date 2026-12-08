package com.fridgefirst.app.data

/** One ingredient of a recipe. [keys] are matched (lowercase, substring) against food names, EN + VI. */
data class Ing(
    val keys: List<String>,
    val en: String,
    val vi: String,
    val category: Category,
    val optional: Boolean = false,
)

data class Recipe(
    val id: String,
    val en: String,
    val vi: String,
    val emoji: String,
    val minutes: Int,
    val ings: List<Ing>,
    val stepsEn: List<String>,
    val stepsVi: List<String>,
) {
    fun name(lang: AppLanguage) = if (lang == AppLanguage.VI) vi else en
    fun steps(lang: AppLanguage) = if (lang == AppLanguage.VI) stepsVi else stepsEn
}

fun Ing.label(lang: AppLanguage) = if (lang == AppLanguage.VI) vi else en

data class RecipeMatch(
    val recipe: Recipe,
    /** Ingredient → the food in the fridge that covers it (earliest-expiring first). */
    val matched: List<Pair<Ing, FoodItem>>,
    val missing: List<Ing>,
    /** How many matched foods are expiring soon: the reason this recipe is suggested. */
    val urgent: Int,
    val score: Double,
)

// ---- Ingredient shorthands -------------------------------------------------
private val SALMON = Ing(listOf("salmon", "cá hồi"), "Salmon", "Cá hồi", Category.SEAFOOD)
private val FISH = Ing(listOf("fish", "salmon", "tuna", "cá"), "Fish", "Cá", Category.SEAFOOD)
private val SHRIMP = Ing(listOf("shrimp", "prawn", "tôm"), "Shrimp", "Tôm", Category.SEAFOOD)
private val CHICKEN = Ing(listOf("chicken", "gà"), "Chicken", "Thịt gà", Category.MEAT)
private val BEEF = Ing(listOf("beef", "steak", "bò"), "Beef", "Thịt bò", Category.MEAT)
private val PORK = Ing(listOf("pork", "thịt heo", "thịt lợn", "ba chỉ"), "Pork", "Thịt heo", Category.MEAT)
private val EGGS = Ing(listOf("egg", "trứng"), "Eggs", "Trứng", Category.EGGS)
private val MILK = Ing(listOf("milk", "sữa tươi", "sữa bò", "sữa đặc"), "Milk", "Sữa", Category.DAIRY)
private val CHEESE = Ing(listOf("cheese", "phô mai"), "Cheese", "Phô mai", Category.DAIRY)
private val YOGURT = Ing(listOf("yogurt", "yoghurt", "sữa chua"), "Yogurt", "Sữa chua", Category.DAIRY)
private val BUTTER = Ing(listOf("butter", "bơ lạt", "bơ thực vật"), "Butter", "Bơ", Category.DAIRY, optional = true)
private val LETTUCE = Ing(listOf("lettuce", "xà lách", "salad"), "Lettuce", "Xà lách", Category.VEGETABLES)
private val TOMATO = Ing(listOf("tomato", "cà chua"), "Tomatoes", "Cà chua", Category.VEGETABLES)
private val BROCCOLI = Ing(listOf("broccoli", "súp lơ", "bông cải"), "Broccoli", "Bông cải xanh", Category.VEGETABLES)
private val CARROT = Ing(listOf("carrot", "cà rốt"), "Carrots", "Cà rốt", Category.VEGETABLES)
private val POTATO = Ing(listOf("potato", "khoai tây"), "Potatoes", "Khoai tây", Category.VEGETABLES)
private val ONION = Ing(listOf("onion", "hành"), "Onion", "Hành", Category.VEGETABLES, optional = true)
private val GARLIC = Ing(listOf("garlic", "tỏi"), "Garlic", "Tỏi", Category.VEGETABLES, optional = true)
private val GREENS = Ing(listOf("cabbage", "spinach", "broccoli", "rau", "cải", "bông cải"), "Leafy greens", "Rau xanh", Category.VEGETABLES)
private val CORN_PEAS = Ing(listOf("corn", "peas", "ngô", "bắp", "đậu hà lan"), "Corn or peas", "Ngô hoặc đậu Hà Lan", Category.FROZEN, optional = true)
private val RICE = Ing(listOf("rice", "gạo", "cơm"), "Rice", "Gạo / cơm", Category.OTHER)
private val PASTA = Ing(listOf("pasta", "spaghetti", "mì ý", "nui"), "Pasta", "Mì Ý", Category.OTHER)
private val NOODLES = Ing(listOf("noodle", "phở", "bún", "mì gói", "mì tôm", "miến"), "Rice noodles", "Bánh phở / bún", Category.OTHER)
private val BREAD = Ing(listOf("bread", "toast", "bánh mì"), "Bread", "Bánh mì", Category.BAKERY)
private val STRAWBERRY = Ing(listOf("strawberr", "dâu"), "Strawberries", "Dâu tây", Category.FRUITS)
private val BANANA = Ing(listOf("banana", "chuối"), "Banana", "Chuối", Category.FRUITS)
private val FRUIT = Ing(listOf("strawberr", "banana", "apple", "mango", "berry", "dâu", "chuối", "táo", "xoài"), "Fresh fruit", "Trái cây", Category.FRUITS)
private val LEMON = Ing(listOf("lemon", "lime", "chanh"), "Lemon", "Chanh", Category.FRUITS, optional = true)
private val PINEAPPLE = Ing(listOf("pineapple", "dứa", "thơm"), "Pineapple", "Dứa", Category.FRUITS, optional = true)
private val FLOUR = Ing(listOf("flour", "bột"), "Flour", "Bột mì", Category.OTHER)

val RECIPES: List<Recipe> = listOf(
    Recipe("salmon_salad", "Salmon Salad", "Salad cá hồi", "🥗", 15,
        listOf(SALMON, LETTUCE, TOMATO, LEMON),
        listOf("Season the salmon with salt and pepper, pan-sear 3–4 min per side.",
            "Tear the lettuce and cut the tomatoes into wedges.",
            "Flake the salmon over the greens, squeeze lemon and drizzle olive oil."),
        listOf("Ướp cá hồi với muối tiêu, áp chảo mỗi mặt 3–4 phút.",
            "Xé nhỏ xà lách, cắt cà chua múi cau.",
            "Xé cá hồi lên rau, vắt chanh và rưới dầu ô liu.")),
    Recipe("teriyaki_salmon", "Teriyaki Salmon Bowl", "Cơm cá hồi sốt teriyaki", "🍱", 25,
        listOf(SALMON, RICE, BROCCOLI, GARLIC),
        listOf("Cook the rice.",
            "Steam the broccoli for 4 minutes.",
            "Pan-sear the salmon, then glaze with soy sauce, honey and garlic until sticky.",
            "Serve salmon and broccoli over rice."),
        listOf("Nấu cơm.",
            "Hấp bông cải xanh 4 phút.",
            "Áp chảo cá hồi, thêm nước tương, mật ong và tỏi, đun đến khi sốt sệt.",
            "Bày cá và bông cải lên cơm.")),
    Recipe("omelette", "Veggie Cheese Omelette", "Trứng ốp la phô mai rau củ", "🍳", 10,
        listOf(EGGS, TOMATO, CHEESE, ONION),
        listOf("Beat the eggs with a pinch of salt.",
            "Soften diced onion and tomato in a pan with a little oil.",
            "Pour in the eggs, sprinkle cheese, fold when just set."),
        listOf("Đánh tan trứng với chút muối.",
            "Xào hành và cà chua thái hạt lựu với ít dầu.",
            "Đổ trứng vào, rắc phô mai, gập đôi khi trứng vừa chín.")),
    Recipe("tomato_egg", "Tomato & Egg Stir-fry", "Trứng xào cà chua", "🍅", 10,
        listOf(EGGS, TOMATO, ONION),
        listOf("Scramble the eggs until just set, set aside.",
            "Stir-fry tomato wedges until soft, add a pinch of sugar and salt.",
            "Return the eggs, toss and top with spring onion."),
        listOf("Chưng trứng vừa chín tới, để riêng.",
            "Xào cà chua đến khi mềm, nêm chút đường và muối.",
            "Cho trứng vào đảo đều, rắc hành lá.")),
    Recipe("chicken_broccoli", "Chicken & Broccoli Stir-fry", "Gà xào bông cải", "🥦", 20,
        listOf(CHICKEN, BROCCOLI, CARROT, GARLIC),
        listOf("Slice the chicken thinly and season with soy sauce.",
            "Stir-fry garlic and chicken over high heat until browned.",
            "Add broccoli and sliced carrot with a splash of water, cook 3–4 minutes."),
        listOf("Thái mỏng thịt gà, ướp nước tương.",
            "Phi tỏi, xào gà lửa lớn đến khi săn lại.",
            "Thêm bông cải và cà rốt thái lát cùng chút nước, xào 3–4 phút.")),
    Recipe("chicken_soup", "Chicken Vegetable Soup", "Canh gà rau củ", "🍲", 40,
        listOf(CHICKEN, CARROT, POTATO, ONION),
        listOf("Simmer the chicken in water with onion for 20 minutes, skim the foam.",
            "Add chunks of carrot and potato, cook 15 more minutes.",
            "Season with salt and pepper, serve hot."),
        listOf("Hầm gà với hành trong 20 phút, hớt bọt.",
            "Cho cà rốt và khoai tây cắt khúc, nấu thêm 15 phút.",
            "Nêm muối tiêu, dùng nóng.")),
    Recipe("steak_salad", "Steak with Side Salad", "Bò bít tết kèm salad", "🥩", 20,
        listOf(BEEF, LETTUCE, TOMATO, BUTTER),
        listOf("Bring the steak to room temperature and season well.",
            "Sear in a very hot pan 2–3 min per side, finish with butter.",
            "Rest 5 minutes, slice and serve with lettuce and tomatoes."),
        listOf("Để thịt bò về nhiệt độ phòng, ướp muối tiêu.",
            "Áp chảo thật nóng mỗi mặt 2–3 phút, thêm bơ cuối cùng.",
            "Để nghỉ 5 phút, cắt lát, ăn kèm xà lách và cà chua.")),
    Recipe("shrimp_fried_rice", "Shrimp Fried Rice", "Cơm chiên tôm", "🍤", 20,
        listOf(SHRIMP, RICE, EGGS, CORN_PEAS),
        listOf("Use cold, day-old rice if you have it.",
            "Scramble the eggs, then stir-fry the shrimp until pink.",
            "Add rice, corn or peas and soy sauce, toss over high heat."),
        listOf("Dùng cơm nguội để cơm tơi hơn.",
            "Chưng trứng, sau đó xào tôm đến khi chuyển hồng.",
            "Cho cơm, ngô hoặc đậu và nước tương vào, đảo lửa lớn.")),
    Recipe("egg_fried_rice", "Egg Fried Rice with Veggies", "Cơm chiên trứng rau củ", "🍚", 15,
        listOf(RICE, EGGS, CARROT, CORN_PEAS),
        listOf("Dice the carrot small and stir-fry for 2 minutes.",
            "Push aside, scramble the eggs in the pan.",
            "Add rice and corn or peas, season with soy sauce and toss."),
        listOf("Thái hạt lựu cà rốt, xào 2 phút.",
            "Gạt sang bên, cho trứng vào chưng.",
            "Thêm cơm và ngô hoặc đậu, nêm nước tương, đảo đều.")),
    Recipe("tomato_pasta", "Cheesy Tomato Pasta", "Mì Ý sốt cà chua phô mai", "🍝", 25,
        listOf(PASTA, TOMATO, CHEESE, GARLIC),
        listOf("Boil the pasta in salted water.",
            "Cook chopped tomatoes with garlic and olive oil into a sauce.",
            "Toss pasta with the sauce and grated cheese."),
        listOf("Luộc mì Ý trong nước có muối.",
            "Nấu cà chua băm với tỏi và dầu ô liu thành sốt.",
            "Trộn mì với sốt và phô mai bào.")),
    Recipe("smoothie", "Berry Banana Smoothie", "Sinh tố dâu chuối", "🥤", 5,
        listOf(STRAWBERRY, BANANA, YOGURT, MILK),
        listOf("Put fruit, yogurt and milk in a blender.",
            "Blend until smooth, add ice if you like."),
        listOf("Cho trái cây, sữa chua và sữa vào máy xay.",
            "Xay mịn, thêm đá nếu thích.")),
    Recipe("yogurt_bowl", "Yogurt Fruit Bowl", "Sữa chua trái cây", "🥣", 5,
        listOf(YOGURT, FRUIT, BANANA),
        listOf("Spoon yogurt into a bowl.",
            "Top with sliced fruit and a drizzle of honey."),
        listOf("Cho sữa chua ra bát.",
            "Thêm trái cây cắt lát và chút mật ong.")),
    Recipe("cheese_toast", "Cheese Toast", "Bánh mì nướng phô mai", "🧀", 8,
        listOf(BREAD, CHEESE, BUTTER),
        listOf("Butter the bread and top with cheese.",
            "Toast in a pan with a lid or in the oven until the cheese melts."),
        listOf("Phết bơ lên bánh mì, phủ phô mai.",
            "Nướng trong chảo có nắp hoặc lò đến khi phô mai tan chảy.")),
    Recipe("french_toast", "French Toast", "Bánh mì nướng kiểu Pháp", "🍞", 15,
        listOf(BREAD, EGGS, MILK, BUTTER),
        listOf("Whisk eggs with milk and a little sugar.",
            "Soak the bread slices for a few seconds each side.",
            "Fry in butter until golden on both sides."),
        listOf("Đánh trứng với sữa và chút đường.",
            "Nhúng từng lát bánh mì vài giây mỗi mặt.",
            "Chiên với bơ đến khi vàng hai mặt.")),
    Recipe("veggie_soup", "Vegetable Soup", "Canh rau củ", "🥕", 30,
        listOf(CARROT, POTATO, BROCCOLI, TOMATO),
        listOf("Cut all vegetables into bite-size pieces.",
            "Simmer carrots and potatoes in stock for 15 minutes.",
            "Add broccoli and tomato for the last 5 minutes, season to taste."),
        listOf("Cắt rau củ thành miếng vừa ăn.",
            "Nấu cà rốt và khoai tây trong nước dùng 15 phút.",
            "Thêm bông cải và cà chua 5 phút cuối, nêm vừa ăn.")),
    Recipe("pancakes", "Banana Pancakes", "Bánh pancake chuối", "🥞", 20,
        listOf(MILK, EGGS, FLOUR, BANANA),
        listOf("Mix flour, milk, eggs and mashed banana into a batter.",
            "Cook small rounds in a lightly oiled pan until bubbles form, then flip."),
        listOf("Trộn bột, sữa, trứng và chuối nghiền thành hỗn hợp.",
            "Đổ từng lớp nhỏ vào chảo có chút dầu, khi nổi bọt thì lật mặt.")),
    Recipe("beef_noodle", "Quick Beef Noodle Soup", "Phở bò nhanh", "🍜", 30,
        listOf(BEEF, NOODLES, ONION),
        listOf("Simmer stock with charred onion, star anise and cinnamon for 20 minutes.",
            "Blanch the noodles and place in bowls with thin raw beef slices.",
            "Pour the boiling stock over to cook the beef, add herbs and lime."),
        listOf("Nấu nước dùng với hành nướng, hoa hồi, quế trong 20 phút.",
            "Trụng bánh phở, cho vào tô cùng thịt bò thái mỏng.",
            "Chan nước dùng sôi để chín bò, thêm rau thơm và chanh.")),
    Recipe("canh_chua", "Sour Fish Soup", "Canh chua cá", "🐟", 25,
        listOf(FISH, TOMATO, PINEAPPLE),
        listOf("Sauté tomato wedges, add water and bring to a boil.",
            "Add the fish and pineapple, season with tamarind, fish sauce and sugar.",
            "Simmer 5–7 minutes, finish with herbs."),
        listOf("Phi thơm cà chua, thêm nước và đun sôi.",
            "Cho cá và dứa vào, nêm me, nước mắm và đường.",
            "Đun 5–7 phút, thêm rau thơm.")),
    Recipe("garlic_greens", "Garlic Stir-fried Greens", "Rau xào tỏi", "🥬", 10,
        listOf(GREENS, GARLIC),
        listOf("Wash and cut the greens.",
            "Fry plenty of garlic in oil until fragrant.",
            "Add greens over high heat, season with oyster sauce, toss 2 minutes."),
        listOf("Rửa sạch và cắt rau.",
            "Phi thật nhiều tỏi đến khi thơm.",
            "Cho rau vào xào lửa lớn, nêm dầu hào, đảo 2 phút.")),
    Recipe("chicken_sandwich", "Chicken Salad Sandwich", "Bánh mì kẹp gà", "🥪", 15,
        listOf(CHICKEN, BREAD, LETTUCE, TOMATO),
        listOf("Cook and shred the chicken, mix with a little mayo.",
            "Fill the bread with lettuce, tomato and the chicken."),
        listOf("Luộc hoặc áp chảo gà, xé nhỏ, trộn chút mayonnaise.",
            "Kẹp vào bánh mì cùng xà lách và cà chua.")),
    Recipe("pork_caramel", "Caramelized Pork with Eggs", "Thịt kho trứng", "🍖", 60,
        listOf(PORK, EGGS, ONION),
        listOf("Hard-boil and peel the eggs.",
            "Caramelize sugar, add the pork and sear.",
            "Add fish sauce, coconut water and the eggs, simmer 45 minutes."),
        listOf("Luộc trứng, bóc vỏ.",
            "Thắng đường, cho thịt vào xào săn.",
            "Thêm nước mắm, nước dừa và trứng, kho liu riu 45 phút.")),
)

private fun Ing.matches(food: FoodItem): Boolean {
    val n = food.name.lowercase()
    return keys.any { n.contains(it) }
}

/**
 * Ranks recipes by how well they use what is in the fridge, weighting foods that expire soon.
 * Expired food is never suggested. With [focusFoodId], only recipes that use that food are returned.
 */
fun suggestRecipes(foods: List<FoodItem>, remindDays: Int, focusFoodId: String? = null): List<RecipeMatch> {
    val usable = foods.filter { it.status(remindDays) != FreshStatus.EXPIRED }.sortedBy { it.expiryDate }
    return RECIPES.mapNotNull { r ->
        val matched = mutableListOf<Pair<Ing, FoodItem>>()
        val missing = mutableListOf<Ing>()
        val used = mutableSetOf<String>()
        for (ing in r.ings) {
            val f = usable.firstOrNull { it.id !in used && ing.matches(it) }
            if (f != null) { matched += ing to f; used += f.id } else if (!ing.optional) missing += ing
        }
        val required = r.ings.count { !it.optional }
        val requiredMatched = matched.count { !it.first.optional }
        if (requiredMatched == 0 || requiredMatched * 2 < required) return@mapNotNull null
        if (focusFoodId != null && matched.none { it.second.id == focusFoodId }) return@mapNotNull null
        var urgent = 0
        var score = 0.0
        matched.forEach { (_, f) ->
            if (f.status(remindDays) == FreshStatus.EXPIRING) {
                urgent++
                score += 3.0 + (remindDays - f.daysLeft()).coerceAtLeast(0)
            } else score += 1.0
        }
        score -= missing.size * 1.5
        RecipeMatch(r, matched, missing, urgent, score)
    }.sortedWith(compareByDescending<RecipeMatch> { it.score }.thenBy { it.missing.size })
}
