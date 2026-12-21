package com.obliprabu.lunchbuddy

import kotlin.random.Random

data class Food(
    val id: String,
    val name: String,
    val group: String,
    val allergens: Set<String>,
    val kind: String,
    val emoji: String,
    /** About how much one kid needs; empty for foods the admin added. */
    val amount: String = "",
    /** The cuisines that bring this food; empty for the ordinary ones every cuisine has. */
    val cuisines: Set<String> = emptySet(),
) {
    val hasGluten get() = "Gluten" in allergens

    /** What to call it. Gluten-free families see which things to buy specially. */
    fun label(glutenFree: Boolean) = if (glutenFree && hasGluten) "Gluten-free ${name.lowercase()}" else name
}

/** [effort]: 1 no cooking, 2 quick, 3 takes a while. */
data class Dish(val name: String, val needs: List<String>, val meals: Set<String>, val how: String, val effort: Int = 2, val cuisines: Set<String> = emptySet())

enum class Diet(val title: String, val detail: String, val excluded: Set<String>) {
    EVERYTHING("Eats everything", "No food groups left out", emptySet()),
    VEGETARIAN("Vegetarian", "No meat or fish", setOf("meat", "fish")),
    VEGAN("Vegan", "No meat, fish, dairy or eggs", setOf("meat", "fish", "animal")),
}

/** How many times a kid has been offered a new food, how often they ate some, and when last. */
data class Tried(val offered: Int, val ate: Int, val lastDay: Long) {
    /** Worth offering again: not today, and not given up on. Kids often need a dozen tries. */
    fun due(today: Long) = offered < MAX_OFFERS && today - lastDay >= GAP_DAYS

    fun offer(ate: Boolean, today: Long) = Tried(offered + 1, this.ate + if (ate) 1 else 0, today)

    /** Saved as one piece of text so it syncs like the other lists. */
    fun encode(food: String) = "$food:$offered:$ate:$lastDay"

    companion object {
        const val MAX_OFFERS = 10
        const val GAP_DAYS = 3

        fun decode(text: String): Pair<String, Tried>? {
            val parts = text.split(":")
            if (parts.size != 4) return null
            return parts[0] to Tried(parts[1].toIntOrNull() ?: return null, parts[2].toIntOrNull() ?: return null, parts[3].toLongOrNull() ?: return null)
        }
    }
}

/** [ANY] shows everything. */
enum class Cuisine(val id: String, val title: String) {
    ANY("", "Any"),
    AMERICAN("american", "American"),
    MEXICAN("mexican", "Mexican"),
    ITALIAN("italian", "Italian"),
    INDIAN("indian", "Indian"),
    CHINESE("chinese", "Chinese"),
    JAPANESE("japanese", "Japanese"),
    KOREAN("korean", "Korean"),
    MEDITERRANEAN("mediterranean", "Mediterranean"),
    THAI("thai", "Thai"),
    FILIPINO("filipino", "Filipino"),
}

enum class Meal(val id: String, val title: String) {
    BREAKFAST("breakfast", "Breakfast"),
    LUNCH("lunch", "Lunch"),
    SNACK("snack", "Snack"),
    DINNER("dinner", "Dinner"),
}

/** What this child must not be given. */
data class Rules(
    val diet: Diet = Diet.EVERYTHING,
    val blockedFoods: Set<String> = emptySet(),
    val blockedAllergens: Set<String> = emptySet(),
)

/** The instructions, one sentence to a step. */
val Dish.steps: List<String> get() = how.split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }

/** A dish idea, plus the foods it needs that weren't picked. */
data class Idea(val dish: Dish, val missing: List<String>)

/**
 * The deciding part of the app, kept free of Android code so it can be unit
 * tested. iOS has the same rules in LunchPicker.swift - change both together.
 * Gluten-free is not a filter: every food with gluten has a gluten-free version
 * in shops, so the screens relabel those foods instead (see [Food.label]).
 */
/** Video sites a recipe can be watched on. YouTube is first because it explains steps best. */
enum class VideoSite(val label: String) { YOUTUBE("YouTube"), TIKTOK("TikTok"), INSTAGRAM("Instagram"), FACEBOOK("Facebook") }

object LunchPicker {
    /** A search for this dish on the chosen site (we link to searches, so links never go stale). */
    fun videoLink(site: VideoSite, dishName: String): String {
        val words = "$dishName recipe for kids"
        val q = java.net.URLEncoder.encode(words, "UTF-8")
        return when (site) {
            VideoSite.YOUTUBE -> "https://www.youtube.com/results?search_query=$q"
            VideoSite.TIKTOK -> "https://www.tiktok.com/search?q=$q"
            VideoSite.INSTAGRAM -> "https://www.instagram.com/explore/tags/" +
                dishName.lowercase().filter { it.isLetterOrDigit() } + "recipe/"
            VideoSite.FACEBOOK -> "https://www.facebook.com/search/videos/?q=$q"
        }
    }

    const val MAX_MISSING = 2

    /** Foods that cost more, so dishes without them are the budget ones. */
    val PRICEY = setOf(
        "salmon", "shrimp", "crab", "lamb", "whitefish", "avocado", "mango", "pineapple", "berries",
        "almondbutter", "falafel", "paneer", "beef", "feta", "mozzarella", "edamame",
    )

    fun isBudget(dish: Dish) = dish.needs.none(PRICEY::contains)

    /**
     * Dishes for any meal that use up what is picked, most of it first. For when the
     * fridge needs clearing rather than a meal needs choosing.
     */
    fun useUp(
        picked: Set<String>,
        rules: Rules,
        maxEffort: Int = 3,
        budget: Boolean = false,
        liked: Set<String> = emptySet(),
        disliked: Set<String> = emptySet(),
    ): List<Idea> {
        val unsafe = unsafeFoods(rules)
        val have = picked - unsafe
        return Catalog.dishes
            .filter { it.effort <= maxEffort && it.needs.none(unsafe::contains) && (!budget || isBudget(it)) }
            .filter { dish -> dish.needs.any(have::contains) }
            .map { dish -> Idea(dish, dish.needs.filterNot(have::contains)) }
            .filter { it.missing.size <= MAX_MISSING }
            .sortedWith(
                compareBy<Idea> { it.dish.name in disliked }
                    .thenByDescending { it.dish.name in liked }
                    .thenByDescending { it.dish.needs.size - it.missing.size }
                    .thenBy { it.missing.size }
                    .thenBy { it.dish.name },
            )
    }

    /** Days since 1970 by the clock on the wall, so a new day starts at local midnight. */
    fun localDay(millis: Long, zone: java.util.TimeZone = java.util.TimeZone.getDefault()) =
        (millis + zone.getOffset(millis)) / 86_400_000L

    /** What goes in the lunchbox besides the main dish. */
    val PACKING = listOf("\uD83E\uDD64 A drink", "\uD83C\uDF4E A fruit", "\uD83C\uDF6A A snack", "\uD83E\uDD44 A spoon or fork", "\uD83E\uDDFB A napkin", "\u2744\uFE0F An ice pack")

    fun unsafeFoods(rules: Rules): Set<String> =
        Catalog.foods
            .filter {
                it.id in rules.blockedFoods || it.kind in rules.diet.excluded ||
                    it.allergens.any(rules.blockedAllergens::contains)
            }
            .map { it.id }
            .toSet()

    /**
     * Lunches for every day of the week: different dishes, safe for this kid and never
     * ones they turned down. Each day may have its own cuisine ([cuisines] is in [DAYS]
     * order; missing or ANY means no preference). Liked ones come first, then those
     * needing least beyond what is normally given. [random] breaks ties so weeks differ.
     * A day is null when nothing safe fits its cuisine.
     */
    fun planWeek(
        rules: Rules,
        usual: Set<String>,
        liked: Set<String>,
        disliked: Set<String>,
        random: Random = Random,
        budget: Boolean = false,
        cuisines: List<Cuisine> = emptyList(),
    ): List<Dish?> {
        val unsafe = unsafeFoods(rules)
        val pool = Catalog.dishes
            .filter { Meal.LUNCH.id in it.meals && it.needs.none(unsafe::contains) && it.name !in disliked && (!budget || isBudget(it)) }
            .shuffled(random)
            .sortedWith(compareBy<Dish> { it.name !in liked }.thenBy { dish -> dish.needs.count { it !in usual } })
        val used = mutableSetOf<String>()
        return DAYS.indices.map { i ->
            val cuisine = cuisines.getOrNull(i) ?: Cuisine.ANY
            pool.firstOrNull { it.name !in used && (cuisine == Cuisine.ANY || cuisine.id in it.cuisines) }
                ?.also { used.add(it.name) }
        }
    }

    val DAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

    /** How long to set a timer for a step, or null if it names no time. The lower number, to check early. */
    fun stepMinutes(step: String): Int? {
        Regex("""(\d+)(?: (?:to|or) \d+)? (?:more )?minutes?""").find(step)?.let { return it.groupValues[1].toInt() }
        return if (Regex("""\b1 hour\b""").containsMatchIn(step)) 60 else null
    }

    /** Roughly how long a dish takes: the timed steps plus a little for getting things ready. */
    fun dishMinutes(dish: Dish): Int {
        val total = dish.steps.sumOf { stepMinutes(it) ?: 0 } + if (dish.effort == 3) 10 else 5
        return (total + 4) / 5 * 5
    }

    /** Safe dishes whose name, or one of whose foods, contains [query]. */
    fun search(query: String, rules: Rules): List<Dish> {
        val wanted = query.trim().lowercase()
        if (wanted.isEmpty()) return emptyList()
        val names = Catalog.foods.associate { it.id to it.name.lowercase() }
        val unsafe = unsafeFoods(rules)
        return Catalog.dishes
            .filter { dish -> dish.needs.none(unsafe::contains) }
            .filter { dish -> wanted in dish.name.lowercase() || dish.needs.any { wanted in names[it].orEmpty() } }
            .sortedBy { it.name }
    }

    fun isSafe(dish: Dish, rules: Rules) = dish.needs.none(unsafeFoods(rules)::contains)

    /**
     * Another dish to make when [missing] foods turn out not to be at home: the
     * best one that needs none of them, or null if there isn't one.
     */
    fun another(
        current: Dish, missing: Set<String>, meal: Meal, have: Set<String>, rules: Rules, maxEffort: Int,
        cuisine: Cuisine = Cuisine.ANY,
    ): Dish? =
        ideas(meal, have - missing, rules.copy(blockedFoods = rules.blockedFoods + missing), maxEffort, cuisine)
            .firstOrNull { it.dish.name != current.name }
            ?.dish

    /**
     * Dishes for this meal that use at least one picked food, need at most
     * [MAX_MISSING] others, and contain nothing unsafe. The ones needing the
     * least extra shopping come first.
     *
     * Choosing a cuisine is asking to see its dishes, so those are all listed
     * however much shopping they need.
     */
    fun ideas(
        meal: Meal,
        picked: Set<String>,
        rules: Rules,
        maxEffort: Int = 3,
        cuisine: Cuisine = Cuisine.ANY,
        liked: Set<String> = emptySet(),
        disliked: Set<String> = emptySet(),
        budget: Boolean = false,
    ): List<Idea> {
        val unsafe = unsafeFoods(rules)
        val safePicked = picked - unsafe
        return Catalog.dishes
            .filter { meal.id in it.meals && it.effort <= maxEffort && it.needs.none(unsafe::contains) && (!budget || isBudget(it)) }
            .filter { if (cuisine == Cuisine.ANY) it.needs.any(safePicked::contains) else cuisine.id in it.cuisines }
            .map { dish -> Idea(dish, dish.needs.filterNot(safePicked::contains)) }
            .filter { cuisine != Cuisine.ANY || it.missing.size <= MAX_MISSING }
            .sortedWith(
                // What the kid turned down goes last, what they enjoyed comes first.
                compareBy<Idea> { it.dish.name in disliked }
                    .thenByDescending { it.dish.name in liked }
                    .thenBy { it.missing.size }
                    .thenByDescending { it.dish.needs.size - it.missing.size }
                    .thenBy { it.dish.name },
            )
    }
}
