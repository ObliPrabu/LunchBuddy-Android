package com.obliprabu.lunchbuddy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LunchPickerTest {
    private val everything = LunchData.foods.map { it.id }.toSet()

    private fun all(rules: Rules) = Meal.entries.flatMap { LunchPicker.ideas(it, everything, rules) }

    @Test
    fun nothingPickedGivesNothing() {
        assertTrue(LunchPicker.ideas(Meal.LUNCH, emptySet(), Rules()).isEmpty())
    }

    @Test
    fun fullMatchesComeFirst() {
        val ideas = LunchPicker.ideas(Meal.LUNCH, setOf("bread", "cheese"), Rules())
        assertEquals("Grilled cheese", ideas.first().dish.name)
        assertTrue(ideas.first().missing.isEmpty())
        assertTrue(ideas.all { it.missing.size <= LunchPicker.MAX_MISSING })
    }

    @Test
    fun allergensAreNeverSuggestedEvenAsExtras() {
        for (allergen in LunchData.foods.flatMap { it.allergens }.toSet()) {
            val bad = LunchData.foods.filter { allergen in it.allergens }.map { it.id }.toSet()
            val ideas = all(Rules(blockedAllergens = setOf(allergen)))
            assertTrue(allergen, ideas.none { idea -> idea.dish.needs.any(bad::contains) })
        }
    }

    @Test
    fun blockedFoodIsNeverSuggested() {
        for (food in everything) {
            assertTrue(food, all(Rules(blockedFoods = setOf(food))).none { food in it.dish.needs })
        }
    }

    @Test
    fun everyDietHasChoicesForEveryMeal() {
        val kinds = LunchData.foods.associate { it.id to it.kind }
        for (diet in Diet.entries) {
            for (meal in Meal.entries) {
                val ideas = LunchPicker.ideas(meal, everything, Rules(diet))
                assertTrue("${diet.title} ${meal.title}", ideas.size >= 3)
                assertTrue(ideas.none { idea -> idea.dish.needs.any { kinds.getValue(it) in diet.excluded } })
            }
        }
    }

    @Test
    fun glutenFoodsAreRelabelled() {
        val bread = LunchData.foods.first { it.id == "bread" }
        assertEquals("Gluten-free bread", bread.label(true))
        assertEquals("Bread", bread.label(false))
    }

    @Test
    fun addedFoodsAreCheckedAndFiltered() {
        val kiwi = Food("a1", "Kiwi", "Fruit", emptySet(), "plant", "K")
        val odd = Food("a2", "Odd", "Fruit", setOf("Moonbeams"), "plant", "O")
        val fine = Dish("Kiwi cup", listOf("a1"), setOf("snack"), "Cut it up.")
        val bad = Dish("Odd cup", listOf("a2"), setOf("snack"), "No.")
        try {
            Catalog.replace(listOf(kiwi, odd), listOf(fine, bad))
            val names = LunchPicker.ideas(Meal.SNACK, setOf("a1", "a2"), Rules()).map { it.dish.name }
            assertEquals(listOf("Kiwi cup"), names)
            assertTrue(LunchPicker.ideas(Meal.SNACK, setOf("a1"), Rules(blockedFoods = setOf("a1"))).isEmpty())
        } finally {
            Catalog.replace(emptyList(), emptyList())
        }
    }

    @Test
    fun tiredMeansNoCooking() {
        for (meal in Meal.entries) {
            val ideas = LunchPicker.ideas(meal, everything, Rules(), maxEffort = 1)
            assertTrue(meal.title, ideas.all { it.dish.effort == 1 })
            if (meal != Meal.DINNER) assertTrue(meal.title, ideas.size >= 3)
        }
    }

    @Test
    fun everyRecipeHasStepsAndAmounts() {
        assertTrue(LunchData.dishes.all { it.steps.isNotEmpty() })
        assertTrue(LunchData.foods.all { it.amount.isNotEmpty() })
    }

    @Test
    fun anotherIdeaLeavesOutWhatIsMissing() {
        val first = LunchData.dishes.first { it.name == "Grilled cheese" }
        val next = LunchPicker.another(first, setOf("bread"), Meal.LUNCH, everything, Rules(), 3)!!
        assertTrue("bread" !in next.needs)
        assertEquals(null, LunchPicker.another(first, everything, Meal.LUNCH, everything, Rules(), 3))
    }

    @Test
    fun everyCuisineHasADishForEveryMeal() {
        for (cuisine in Cuisine.entries.filter { it != Cuisine.ANY }) {
            for (meal in Meal.entries) {
                val ideas = LunchPicker.ideas(meal, emptySet(), Rules(), cuisine = cuisine)
                assertTrue("${cuisine.title} ${meal.title}", ideas.isNotEmpty())
                assertTrue(ideas.all { cuisine.id in it.dish.cuisines })
            }
        }
    }

    @Test
    fun ratingsChangeTheOrder() {
        val plain = LunchPicker.ideas(Meal.LUNCH, everything, Rules())
        val last = plain.last().dish.name
        val first = plain.first().dish.name
        val rated = LunchPicker.ideas(Meal.LUNCH, everything, Rules(), liked = setOf(last), disliked = setOf(first))
        assertEquals(last, rated.first().dish.name)
        assertEquals(first, rated.last().dish.name)
    }

    @Test
    fun weekHasSevenDifferentSafeLunches() {
        val rules = Rules(Diet.VEGAN, blockedAllergens = setOf("Peanut"))
        val week = LunchPicker.planWeek(rules, emptySet(), setOf("Chickpea salad"), setOf("Avocado toast"))
        assertEquals(7, week.map { it!!.name }.toSet().size)
        assertEquals("Chickpea salad", week.first()!!.name)
        assertTrue(week.none { it!!.name == "Avocado toast" })
        assertTrue(week.all { LunchPicker.isSafe(it!!, rules) && "lunch" in it.meals })
    }

    @Test
    fun eachDayCanHaveItsOwnCuisine() {
        val days = listOf(Cuisine.ITALIAN, Cuisine.ANY, Cuisine.MEXICAN, Cuisine.ANY, Cuisine.INDIAN, Cuisine.THAI, Cuisine.JAPANESE)
        val week = LunchPicker.planWeek(Rules(), emptySet(), emptySet(), emptySet(), cuisines = days)
        assertEquals(7, week.size)
        days.forEachIndexed { i, c ->
            if (c != Cuisine.ANY) assertTrue("${c.title} day: ${week[i]?.name}", c.id in week[i]!!.cuisines)
        }
        assertEquals(7, week.map { it!!.name }.toSet().size)
    }

    @Test
    fun timersComeFromTheStep() {
        assertEquals(8, LunchPicker.stepMinutes("Boil for the time on the box, usually 8 to 12 minutes."))
        assertEquals(2, LunchPicker.stepMinutes("Cook 2 more minutes."))
        assertEquals(60, LunchPicker.stepMinutes("Freeze for about 1 hour until firm."))
        assertEquals(null, LunchPicker.stepMinutes("Wait 30 seconds."))
    }

    @Test
    fun timesAndSearch() {
        assertEquals(5, LunchPicker.dishMinutes(LunchData.dishes.first { it.name == "Turkey sandwich" }))
        assertTrue(LunchPicker.dishMinutes(LunchData.dishes.first { it.name == "Lentil soup" }) >= 30)
        assertTrue(LunchPicker.search("grilled", Rules()).any { it.name == "Grilled cheese" })
        assertTrue(LunchPicker.search("cheese", Rules(blockedAllergens = setOf("Dairy"))).isEmpty())
        assertTrue(LunchPicker.search("  ", Rules()).isEmpty())
    }

    @Test
    fun budgetDishesExistForEveryMeal() {
        for (meal in Meal.entries) {
            val ideas = LunchPicker.ideas(meal, everything, Rules(), budget = true)
            assertTrue(meal.title, ideas.size >= 3)
            assertTrue(ideas.all { LunchPicker.isBudget(it.dish) })
        }
        assertEquals(7, LunchPicker.planWeek(Rules(), emptySet(), emptySet(), emptySet(), budget = true).size)
    }

    @Test
    fun useUpFavoursTheMostOfWhatIsPicked() {
        val ideas = LunchPicker.useUp(setOf("potato", "chicken", "carrot", "peas"), Rules())
        assertEquals("Chicken and potatoes", ideas.first().dish.name)
        assertTrue(ideas.isNotEmpty() && ideas.all { it.missing.size <= LunchPicker.MAX_MISSING })
        assertTrue(LunchPicker.useUp(setOf("chicken"), Rules(diet = Diet.VEGAN)).isEmpty())
    }

    @Test
    fun newFoodsComeBackAfterAFewDays() {
        val tried = Tried(1, 0, 100)
        assertEquals(false, tried.due(102))
        assertEquals(true, tried.due(103))
        assertEquals(false, Tried(10, 2, 0).due(1000))
        val again = tried.offer(true, 103)
        assertEquals(Tried(2, 1, 103), again)
        assertEquals("kiwi" to again, Tried.decode(again.encode("kiwi")))
    }

    @Test
    fun aNewDayStartsAtLocalMidnight() {
        val zone = java.util.TimeZone.getTimeZone("America/New_York")
        val evening = java.time.Instant.parse("2026-12-16T23:30:00Z").toEpochMilli() // 6:30 pm there
        val night = java.time.Instant.parse("2026-12-17T01:00:00Z").toEpochMilli() // 8 pm, same day
        val morning = java.time.Instant.parse("2026-12-17T05:30:00Z").toEpochMilli() // 12:30 am
        assertEquals(LunchPicker.localDay(evening, zone), LunchPicker.localDay(night, zone))
        assertEquals(LunchPicker.localDay(evening, zone) + 1, LunchPicker.localDay(morning, zone))
    }

    @Test
    fun dataIsConsistent() {
        assertEquals(LunchData.dishes.size, LunchData.dishes.map { it.name }.toSet().size)
        assertTrue(LunchData.dishes.all { dish -> dish.needs.all(everything::contains) })
    }

    @Test
    fun videoLinksSearchEachSite() {
        assertTrue(LunchPicker.videoLink(VideoSite.YOUTUBE, "Mac & cheese")
            .startsWith("https://www.youtube.com/results?search_query=Mac+%26+cheese+recipe"))
        assertEquals("https://www.instagram.com/explore/tags/maccheeserecipe/",
            LunchPicker.videoLink(VideoSite.INSTAGRAM, "Mac & cheese"))
    }
}
