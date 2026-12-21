package com.obliprabu.lunchbuddy

/** The kinds of food the admin can add. One choice settles both the group and the diet rules. */
enum class FoodType(val title: String, val group: String, val kind: String, val emoji: String) {
    GRAIN("Grain", "Grains", "plant", "\uD83C\uDF3E"),
    MEAT("Meat", "Meat & seafood", "meat", "\uD83C\uDF56"),
    SEAFOOD("Fish or shellfish", "Meat & seafood", "fish", "\uD83D\uDC1F"),
    DAIRY_EGG("Dairy or egg", "Protein & dairy", "animal", "\uD83E\uDDC0"),
    PROTEIN("Plant protein or other", "Protein & dairy", "plant", "\uD83C\uDF72"),
    VEGETABLE("Vegetable", "Vegetables", "plant", "\uD83E\uDD57"),
    FRUIT("Fruit", "Fruit", "plant", "\uD83C\uDF4E"),
}

/**
 * The built-in foods and dishes plus the ones the admin added online. iOS has
 * the same checks in Catalog.swift.
 */
object Catalog {
    val ALLERGENS = listOf("Dairy", "Egg", "Fish", "Gluten", "Peanut", "Sesame", "Shellfish", "Soy", "Tree nuts")

    var extraFoods: List<Food> = emptyList()
        private set
    var extraDishes: List<Dish> = emptyList()
        private set

    val foods get() = LunchData.foods + extraFoods
    val dishes get() = LunchData.dishes + extraDishes

    /**
     * Takes in what came from the database, dropping anything incomplete. A food
     * with an allergen or kind this version doesn't know is left out, along with
     * its dishes, because the allergy and diet filters couldn't be trusted on it.
     * Returns true if anything changed.
     */
    fun replace(foods: List<Food>, dishes: List<Dish>): Boolean {
        val kinds = FoodType.entries.map { it.kind }.toSet()
        val goodFoods = foods.filter {
            it.name.isNotBlank() && it.kind in kinds && ALLERGENS.containsAll(it.allergens) &&
                LunchData.foods.none { built -> built.id == it.id }
        }
        val ids = (LunchData.foods + goodFoods).map { it.id }.toSet()
        val taken = LunchData.dishes.map { it.name.lowercase() }.toMutableSet()
        val goodDishes = dishes.filter { dish ->
            dish.name.isNotBlank() && dish.needs.isNotEmpty() && ids.containsAll(dish.needs) &&
                dish.meals.any { meal -> Meal.entries.any { it.id == meal } } && taken.add(dish.name.lowercase())
        }
        val changed = goodFoods != extraFoods || goodDishes != extraDishes
        extraFoods = goodFoods
        extraDishes = goodDishes
        return changed
    }
}
