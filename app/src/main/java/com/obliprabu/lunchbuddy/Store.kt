package com.obliprabu.lunchbuddy

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

/** Everything the app remembers, kept on this phone only. */
class Store(context: Context) {
    val prefs = context.getSharedPreferences("lunchbuddy", Context.MODE_PRIVATE)

    /** True once someone has signed in or chosen to continue without an account. */
    var entered: Boolean
        get() = prefs.getBoolean("entered", false)
        set(value) = prefs.edit().putBoolean("entered", value).apply()

    var setUp: Boolean
        get() = prefs.getBoolean("setUp", false)
        set(value) = prefs.edit().putBoolean("setUp", value).apply()

    var diet: Diet
        get() = Diet.entries.firstOrNull { it.name == prefs.getString(key("diet"), null) } ?: Diet.EVERYTHING
        set(value) = prefs.edit().putString(key("diet"), value.name).apply()

    var glutenFree: Boolean
        get() = prefs.getBoolean(key("glutenFree"), false)
        set(value) = prefs.edit().putBoolean(key("glutenFree"), value).apply()

    /** An AppCompatDelegate night mode; "follow the phone" until someone chooses. */
    var theme: Int
        get() = prefs.getInt("theme", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        set(value) = prefs.edit().putInt("theme", value).apply()

    /** The hardest dish wanted today: 1 when tired, 3 when happy to cook. */
    var effort: Int
        get() = prefs.getInt("effort", 3)
        set(value) = prefs.edit().putInt("effort", value).apply()

    var cuisine: Cuisine
        get() = Cuisine.entries.firstOrNull { it.name == prefs.getString("cuisine", null) } ?: Cuisine.ANY
        set(value) = prefs.edit().putString("cuisine", value.name).apply()

    var meal: Meal
        get() = Meal.entries.firstOrNull { it.name == prefs.getString("meal", null) } ?: Meal.LUNCH
        set(value) = prefs.edit().putString("meal", value.name).apply()

    // ---- kids ----

    /** The kid whose answers are showing. The first one is number 0. */
    var kid: Int
        get() = prefs.getInt("kid", 0).takeIf { it in kids } ?: kids.first()
        set(value) = prefs.edit().putInt("kid", value).apply()

    val kids: List<Int> get() = prefs.getStringSet("kids", null)?.map { it.toInt() }?.sorted() ?: listOf(0)

    fun name(id: Int) = prefs.getString("name_$id", null) ?: if (id == 0) "My kid" else "Kid ${id + 1}"

    fun rename(id: Int, name: String) = prefs.edit().putString("name_$id", name).apply()

    /** Adds a kid and switches to them. */
    fun addKid(name: String) {
        val id = kids.max() + 1
        prefs.edit().putStringSet("kids", (kids + id).map { it.toString() }.toSet()).apply()
        rename(id, name)
        kid = id
    }

    /** Forgets a kid and everything about them. The last one can't be removed. */
    fun removeKid(id: Int) {
        if (kids.size < 2) return
        val edit = prefs.edit().putStringSet("kids", (kids - id).map { it.toString() }.toSet()).remove("name_$id")
        (PER_KID + LunchPicker.DAYS.flatMap { listOf("plan_$it", "dayc_$it") }).forEach { edit.remove(key(it, id)) }
        edit.apply()
    }

    // The first kid keeps the plain keys, so nothing saved before kids existed is lost.
    private fun key(name: String, id: Int = kid) =
        if (id == 0 || (name !in PER_KID && !name.startsWith("plan_") && !name.startsWith("dayc_"))) name else "k${id}_$name"

    fun set(name: String): Set<String> = prefs.getStringSet(key(name), emptySet()).orEmpty().toSet()

    fun put(name: String, values: Set<String>) = prefs.edit().putStringSet(key(name), values).apply()

    fun toggle(name: String, id: String) {
        val values = set(name).toMutableSet()
        if (!values.remove(id)) values.add(id)
        put(name, values)
    }

    /** True for liked, false for turned down, null for no answer. Tapping the same answer again clears it. */
    fun rating(dish: String) = if (dish in set("liked")) true else if (dish in set("disliked")) false else null

    fun rate(dish: String, liked: Boolean?) {
        val answer = if (rating(dish) == liked) null else liked
        put("liked", if (answer == true) set("liked") + dish else set("liked") - dish)
        put("disliked", if (answer == false) set("disliked") + dish else set("disliked") - dish)
    }

    fun planned(day: String): String? = prefs.getString(key("plan_$day"), null)

    /** The cuisine chosen for this day of the week (ANY when none). */
    fun dayCuisine(day: String): Cuisine {
        val id = prefs.getString(key("dayc_$day"), null)
        return Cuisine.entries.firstOrNull { it.id == id } ?: Cuisine.ANY
    }

    fun setDayCuisine(day: String, cuisine: Cuisine) =
        prefs.edit().putString(key("dayc_$day"), cuisine.id.ifEmpty { null }).apply()

    fun plan(day: String, dish: String?) = prefs.edit().putString(key("plan_$day"), dish).apply()

    /** The code of the family this account shares, or null when it keeps its own. */
    var family: String?
        get() = prefs.getString("family", null)
        set(value) = prefs.edit().putString("family", value).apply()

    // ---- the same on all your devices ----

    /** Everything that follows the account, in the shape iOS uses too. */
    fun export(): Map<String, Any> = mapOf(
        "setUp" to setUp,
        "shopping" to set("shopping").sorted(),
        "bought" to set("bought").sorted(),
        "kids" to kids.map { id ->
            fun list(name: String) = prefs.getStringSet(key(name, id), emptySet()).orEmpty().sorted()
            mapOf(
                "id" to id,
                "name" to name(id),
                "diet" to (prefs.getString(key("diet", id), null) ?: Diet.EVERYTHING.name).lowercase(),
                "glutenFree" to prefs.getBoolean(key("glutenFree", id), false),
                "plan" to LunchPicker.DAYS.mapNotNull { day ->
                    prefs.getString(key("plan_$day", id), null)?.let { day to it }
                }.toMap(),
                "dayCuisine" to LunchPicker.DAYS.mapNotNull { day ->
                    prefs.getString(key("dayc_$day", id), null)?.let { day to it }
                }.toMap(),
            ) + LISTS.associateWith { list(it) }
        },
    )

    /** Replaces what is on this device with a copy from the account. */
    fun restore(data: Map<String, Any?>) {
        val saved = (data["kids"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
        if (saved.isEmpty()) return
        fun strings(value: Any?) = (value as? List<*>).orEmpty().filterIsInstance<String>().toSet()
        val edit = prefs.edit()
        clear(edit)
        for (kid in saved) {
            val id = (kid["id"] as? Number)?.toInt() ?: continue
            (kid["name"] as? String)?.let { edit.putString("name_$id", it) }
            (kid["diet"] as? String)?.let { edit.putString(key("diet", id), it.uppercase()) }
            edit.putBoolean(key("glutenFree", id), kid["glutenFree"] == true)
            LISTS.forEach { edit.putStringSet(key(it, id), strings(kid[it])) }
            (kid["plan"] as? Map<*, *>)?.forEach { (day, dish) -> edit.putString(key("plan_$day", id), dish as? String) }
            (kid["dayCuisine"] as? Map<*, *>)?.forEach { (day, c) -> edit.putString(key("dayc_$day", id), c as? String) }
        }
        edit.putStringSet("kids", saved.mapNotNull { (it["id"] as? Number)?.toInt()?.toString() }.toSet())
        edit.putStringSet("shopping", strings(data["shopping"]))
        edit.putStringSet("bought", strings(data["bought"]))
        edit.putBoolean("setUp", data["setUp"] == true)
        edit.apply()
    }

    /** Empties the saved kids and lists, so one account's family never lands in another's. */
    fun forget() {
        val edit = prefs.edit()
        clear(edit)
        edit.apply()
    }

    private fun clear(edit: android.content.SharedPreferences.Editor) {
        for (id in kids) {
            (PER_KID + LunchPicker.DAYS.flatMap { listOf("plan_$it", "dayc_$it") }).forEach { edit.remove(key(it, id)) }
            edit.remove("name_$id")
        }
        listOf("kids", "kid", "shopping", "bought", "setUp").forEach { edit.remove(it) }
    }

    /** "Name: dish" for each kid with a safe lunch planned that day. */
    fun lunches(day: String): List<String> = kids.mapNotNull { id ->
        val planned = prefs.getString(key("plan_$day", id), null) ?: return@mapNotNull null
        fun list(name: String) = prefs.getStringSet(key(name, id), emptySet()).orEmpty()
        val diet = Diet.entries.firstOrNull { it.name == prefs.getString(key("diet", id), null) } ?: Diet.EVERYTHING
        val rules = Rules(diet, list("blockedFoods"), list("blockedAllergens"))
        // A dish that can't be checked against the allergies isn't shown.
        val dish = Catalog.dishes.firstOrNull { it.name == planned } ?: return@mapNotNull null
        if (!LunchPicker.isSafe(dish, rules)) null else if (kids.size > 1) "${name(id)}: $planned" else planned
    }

    /** Whether this device reminds you at 6 pm about tomorrow's lunch. */
    var remind: Boolean
        get() = prefs.getBoolean("remind", false)
        set(value) = prefs.edit().putBoolean("remind", value).apply()

    // ---- trying new foods ----

    fun tries(): Map<String, Tried> = set("tries").mapNotNull(Tried::decode).toMap()

    fun offered(food: String, ate: Boolean, today: Long = today()) {
        val now = (tries()[food] ?: Tried(0, 0, 0)).offer(ate, today)
        put("tries", set("tries").filterNot { it.startsWith("$food:") }.toSet() + now.encode(food))
    }

    fun stopTrying(food: String) = put("tries", set("tries").filterNot { it.startsWith("$food:") }.toSet())

    fun today() = LunchPicker.localDay(System.currentTimeMillis())

    /** Household-wide: only show the cheaper dishes. */
    var budget: Boolean
        get() = prefs.getBoolean("budget", false)
        set(value) = prefs.edit().putBoolean("budget", value).apply()

    /** The lunchbox items ticked today; yesterday's ticks are forgotten. */
    fun packed(): Set<String> = if (prefs.getLong("packedDay", -1) == today()) prefs.getStringSet("packed", emptySet()).orEmpty() else emptySet()

    fun pack(item: String, on: Boolean) {
        val now = if (on) packed() + item else packed() - item
        prefs.edit().putLong("packedDay", today()).putStringSet("packed", now).apply()
    }

    val rules get() = Rules(diet, set("blockedFoods"), set("blockedAllergens"))

    private companion object {
        val LISTS = listOf("blockedFoods", "blockedAllergens", "usual", "favorites", "liked", "disliked", "tries")
        val PER_KID = setOf("diet", "glutenFree", "blockedFoods", "blockedAllergens", "usual", "favorites", "liked", "disliked", "tries")
    }
}
