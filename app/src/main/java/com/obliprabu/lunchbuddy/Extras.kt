package com.obliprabu.lunchbuddy

import android.content.Intent
import android.media.RingtoneManager
import android.os.SystemClock
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

// Kids, ratings, the week plan, the shopping list and recipe timers.

private fun MainActivity.confirm(message: String, yes: String, action: () -> Unit) {
    AlertDialog.Builder(this).setMessage(message).setNegativeButton("Cancel", null)
        .setPositiveButton(yes) { _, _ -> action() }.show()
}

private fun MainActivity.askName(title: String, current: String, save: (String) -> Unit) {
    val box = TextInputLayout(this).apply {
        hint = "Kid's first name"
        setPadding(dp(24), dp(8), dp(24), 0)
    }
    val input = TextInputEditText(box.context).apply { setText(current) }
    box.addView(input)
    AlertDialog.Builder(this).setTitle(title).setView(box).setNegativeButton("Cancel", null)
        .setPositiveButton("Save") { _, _ ->
            input.text.toString().trim().take(20).takeIf { it.isNotEmpty() }?.let(save)
        }
        .show()
}

/** Whose answers are showing. Only appears once there is more than one kid. */
fun MainActivity.kidPicker(page: LinearLayout) {
    if (store.kids.size < 2) return
    page.add(chips(store.kids.map { it.toString() to "🧒 ${store.name(it)}" }, setOf(store.kid.toString())) {
        store.kid = it.toInt()
        shown = null
        render()
    }, 8)
}

fun MainActivity.kidsCard(page: LinearLayout) {
    page.add(card {
        addView(text("Kids", 24f, bold = true))
        add(text("Each kid has their own diet, allergies and favorites.", 17f, color = R.color.ink_soft), 4)
        kidPicker(this)
        val id = store.kid
        add(plainButton("Rename ${store.name(id)}") {
            askName("Rename", store.name(id)) { store.rename(id, it); render() }
        }, 8, WRAP_CONTENT)
        add(plainButton("Add a kid") {
            askName("Add a kid", "") {
                store.addKid(it)
                shown = null
                render()
                toast("Now set $it's diet and allergies below.")
            }
        }, 4, WRAP_CONTENT)
        if (store.kids.size > 1) {
            add(plainButton("Remove ${store.name(id)}") {
                confirm("Remove ${store.name(id)} and everything saved for them?", "Remove") {
                    store.removeKid(id)
                    shown = null
                    render()
                }
            }, 4, WRAP_CONTENT)
        }
    }, 12)
}

/** The buttons under a dish for rating it, planning it and shopping for it. */
fun MainActivity.dishExtras(card: LinearLayout, dish: Dish, missing: List<String>?) = card.run {
    val rating = store.rating(dish.name)
    add(text("Did ${store.name(store.kid)} like it?", 15f, color = R.color.ink_soft), 10)
    add(chips(listOf("yes" to "👍 Liked it", "no" to "👎 Didn't"), setOfNotNull(rating?.let { if (it) "yes" else "no" })) {
        store.rate(dish.name, it == "yes")
        render()
    }, 2)
    add(plainButton(if (Photos.file(context, dish.name).exists()) "\uD83D\uDCF7 Change the photo" else "\uD83D\uDCF7 Add a photo") {
        AlertDialog.Builder(context).setTitle("Photo of ${dish.name}")
            .setItems(arrayOf("Take a photo", "Choose from my photos")) { _, which ->
                if (which == 0) launchCamera(dish.name)
                else {
                    photoFor = dish.name
                    choosePhoto.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            }
            .show()
    }, 6, WRAP_CONTENT)
    if (Meal.LUNCH.id in dish.meals) {
        add(plainButton("Add to my week") {
            AlertDialog.Builder(context).setTitle("Which day?")
                .setItems(LunchPicker.DAYS.toTypedArray()) { _, day ->
                    store.plan(LunchPicker.DAYS[day], dish.name)
                    toast("Planned for ${LunchPicker.DAYS[day]}.")
                }
                .show()
        }, 6, WRAP_CONTENT)
    }
    if (!missing.isNullOrEmpty()) {
        add(plainButton("Add missing to shopping list") {
            store.put("shopping", store.set("shopping") + missing)
            store.put("bought", store.set("bought") - missing.toSet())
            toast("Added to your shopping list.")
        }, 6, WRAP_CONTENT)
    }
}

fun MainActivity.askIfTheyLikedIt(dish: Dish) {
    AlertDialog.Builder(this)
        .setTitle("Did ${store.name(store.kid)} like it?")
        .setPositiveButton("👍 Yes") { _, _ -> if (store.rating(dish.name) != true) store.rate(dish.name, true) }
        .setNegativeButton("👎 No") { _, _ -> if (store.rating(dish.name) != false) store.rate(dish.name, false) }
        .setNeutralButton("Not sure yet", null)
        .show()
}

fun MainActivity.weekScreen(page: LinearLayout) {
    page.add(text("This week", 34f, bold = true))
    kidPicker(page)
    page.add(text("Lunches for every day, weekends too. Pick a cuisine for each day if you like.", 17f, color = R.color.ink_soft), 4)
    packingCard(page)
    page.add(primaryButton("Fill my week") {
        val fill = {
            val week = LunchPicker.planWeek(
                store.rules, store.set("usual"), store.set("liked"), store.set("disliked"),
                budget = store.budget, cuisines = LunchPicker.DAYS.map { store.dayCuisine(it) },
            )
            LunchPicker.DAYS.forEachIndexed { i, day -> store.plan(day, week.getOrNull(i)?.name) }
            render()
        }
        if (LunchPicker.DAYS.all { store.planned(it) == null }) fill()
        else confirm("Replace the whole week with new ideas? Days with no match for their cuisine are left empty.", "Replace", fill)
    }, 12)
    val needed = mutableSetOf<String>()
    for (day in LunchPicker.DAYS) {
        val dish = Catalog.dishes.firstOrNull { it.name == store.planned(day) }
        val safe = dish != null && LunchPicker.isSafe(dish, store.rules)
        if (safe) needed.addAll(dish!!.needs)
        page.add(card {
            addView(text(day, 15f, bold = true, color = R.color.brand))
            add(
                text(
                    when {
                        dish == null -> "Nothing planned"
                        !safe -> "⚠ ${dish.name} doesn't fit this profile anymore"
                        else -> dish.name
                    },
                    20f,
                    bold = dish != null,
                ),
                4,
            )
            if (safe) {
                add(plainButton("See the recipe") {
                    cooking = dish!!.name
                    ticked.clear()
                    returnTo = scroll?.scrollY ?: 0
                    render(toTop = true)
                }, 8, WRAP_CONTENT)
            }
            add(plainButton("Cuisine: ${store.dayCuisine(day).title}") {
                AlertDialog.Builder(context).setTitle("Cuisine for $day")
                    .setItems(Cuisine.entries.map { it.title }.toTypedArray()) { _, i ->
                        store.setDayCuisine(day, Cuisine.entries[i])
                        render()
                    }
                    .show()
            }, 4, WRAP_CONTENT)
            add(plainButton("Choose") {
                val cuisine = store.dayCuisine(day)
                val choices = Catalog.dishes
                    .filter { Meal.LUNCH.id in it.meals && LunchPicker.isSafe(it, store.rules) }
                    .filter { cuisine == Cuisine.ANY || cuisine.id in it.cuisines }
                    .sortedWith(compareBy<Dish> { it.name in store.set("disliked") }.thenBy { it.name })
                AlertDialog.Builder(context).setTitle(day)
                    .setItems(choices.map { it.name }.toTypedArray()) { _, i ->
                        store.plan(day, choices[i].name)
                        render()
                    }
                    .show()
            }, 4, WRAP_CONTENT)
            if (dish != null) {
                add(plainButton("Remove") { store.plan(day, null); render() }, 4, WRAP_CONTENT)
            }
        }, 10)
    }
    if (needed.isNotEmpty()) {
        page.add(primaryButton("Add this week's food to shopping list") {
            store.put("shopping", store.set("shopping") + needed)
            store.put("bought", store.set("bought") - needed)
            toast("Added. Tick off what you already have.")
        }, 16)
    }
}

fun MainActivity.shoppingScreen(page: LinearLayout) {
    page.add(text("Shopping list", 34f, bold = true))
    val list = store.set("shopping")
    val bought = store.set("bought")
    page.add(primaryButton("Add foods") {
        val foods = Catalog.foods.filter { it.id !in list }
        val chosen = BooleanArray(foods.size)
        AlertDialog.Builder(this).setTitle("Add to the list")
            .setMultiChoiceItems(foods.map { "${it.emoji} ${it.name}" }.toTypedArray(), chosen) { _, i, on -> chosen[i] = on }
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Add") { _, _ ->
                store.put("shopping", list + foods.filterIndexed { i, _ -> chosen[i] }.map { it.id })
                render()
            }
            .show()
    }, 12)
    if (list.isEmpty()) {
        page.add(text("Nothing to buy. Add foods here, or from a dish or your week.", 17f, color = R.color.ink_soft), 12)
        return
    }
    page.add(plainButton("Send the list") { sendShoppingList() }, 8)
    page.add(card {
        for (food in Catalog.foods.filter { it.id in list }) {
            add(MaterialCheckBox(context).apply {
                text = "${food.emoji} ${food.label(store.glutenFree)}"
                textSize = 19f
                isChecked = food.id in bought
                alpha = if (food.id in bought) 0.5f else 1f
                setPadding(dp(8), dp(10), 0, dp(10))
                setOnCheckedChangeListener { _, _ -> store.toggle("bought", food.id); render() }
            }, 2)
        }
    }, 12)
    if (list.any { it in bought }) {
        page.add(plainButton("Clear ticked items") {
            store.put("shopping", list - bought)
            store.put("bought", emptySet())
            render()
        }, 12)
    }
}

// ---- timers ----

private fun timerLabel(millisLeft: Long): String {
    val seconds = (millisLeft + 999) / 1000
    return "⏱ %d:%02d  (tap to stop)".format(seconds / 60, seconds % 60)
}

/** A button under a step that names a time. One timer runs at a time, while the recipe is open. */
fun MainActivity.timerButton(into: LinearLayout, key: String, minutes: Int) {
    val idle = "⏱ Start $minutes min timer"
    lateinit var button: MaterialButton
    val tick = object : Runnable {
        override fun run() {
            if (timerKey != key || !button.isAttachedToWindow) return
            val left = timerEndsAt - SystemClock.elapsedRealtime()
            if (left > 0) {
                button.text = timerLabel(left)
                button.postDelayed(this, 250)
                return
            }
            stopTimer()
            button.text = idle
            RingtoneManager.getRingtone(this@timerButton, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play()
            AlertDialog.Builder(this@timerButton).setTitle("Time's up!").setPositiveButton("OK", null).show()
        }
    }
    button = plainButton(idle) {
        if (timerKey == key) {
            stopTimer()
            button.text = idle
        } else {
            timerKey = key
            timerEndsAt = SystemClock.elapsedRealtime() + minutes * 60_000L
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            button.post(tick)
        }
    }
    into.add(button, 2, WRAP_CONTENT)
    // Carry on counting if the screen was redrawn while this timer was running.
    if (timerKey == key) button.post(tick)
}

fun MainActivity.stopTimer() {
    timerKey = null
    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
}

// ---- search, sending the list, sharing, deleting ----

fun MainActivity.openRecipe(dish: Dish) {
    stopTimer()
    cooking = dish.name
    ticked.clear()
    returnTo = scroll?.scrollY ?: 0
    render(toTop = true)
}

fun MainActivity.searchDishes() {
    val body = column().apply { setPadding(dp(24), dp(8), dp(24), dp(8)) }
    val box = TextInputLayout(this).apply { hint = "Dish or food" }
    val input = TextInputEditText(box.context).apply { isSingleLine = true }
    box.addView(input)
    body.add(box)
    val results = column()
    body.add(results)
    val dialog = AlertDialog.Builder(this).setTitle("Search")
        .setView(android.widget.ScrollView(this).apply { addView(body) })
        .setNegativeButton("Close", null)
        .show()
    input.doAfterTextChanged { typed ->
        results.removeAllViews()
        val found = LunchPicker.search(typed.toString(), store.rules)
        if (found.isEmpty() && !typed.isNullOrBlank()) results.add(text("Nothing found for this kid.", color = R.color.ink_soft))
        for (dish in found.take(25)) {
            results.add(plainButton(dish.name) { dialog.dismiss(); openRecipe(dish) }, 4)
        }
    }
}

fun MainActivity.sendShoppingList() {
    val wanted = store.set("shopping") - store.set("bought")
    val lines = Catalog.foods.filter { it.id in wanted }.joinToString("\n") { "- ${it.label(store.glutenFree)}" }
    if (lines.isEmpty()) return toast("Nothing left to buy.")
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Shopping list\n$lines")
    startActivity(Intent.createChooser(send, "Send the list"))
}

fun MainActivity.familyCard(page: LinearLayout) {
    if (Account.email(this) == null) return
    fun after(problem: String?) {
        if (problem != null) toast(problem)
        restartSync()
        render()
    }
    page.add(card {
        addView(text("Share with another parent", 22f, bold = true))
        val code = store.family
        if (code == null) {
            add(text("You'd both see and change the same kids, week and shopping list.", 16f, color = R.color.ink_soft), 4)
            add(plainButton("Get a family code") { startSharing(store, ::after) }, 8, WRAP_CONTENT)
            add(plainButton("I have a code") {
                val box = TextInputLayout(context).apply { hint = "Family code"; setPadding(dp(24), dp(8), dp(24), 0) }
                val input = TextInputEditText(box.context)
                box.addView(input)
                AlertDialog.Builder(context).setTitle("Join a family")
                    .setMessage("Their kids and lists replace the ones on this device.")
                    .setView(box).setNegativeButton("Cancel", null)
                    .setPositiveButton("Join") { _, _ -> joinFamily(store, input.text.toString(), ::after) }
                    .show()
            }, 4, WRAP_CONTENT)
        } else {
            add(text(code.chunked(4).joinToString("-"), 24f, bold = true, color = R.color.brand), 8)
            add(text("Anyone with this code can see and change your family, so only give it to the other parent.", 15f, color = R.color.ink_soft), 4)
            add(plainButton("Send the code") {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "Our Lunch Buddy family code: ${code.chunked(4).joinToString("-")}")
                startActivity(Intent.createChooser(send, "Send the code"))
            }, 8, WRAP_CONTENT)
            add(plainButton("Stop sharing") {
                confirm("Stop sharing? You keep a copy of the kids and lists.", "Stop") { stopSharing(store, ::after) }
            }, 4, WRAP_CONTENT)
        }
    }, 12)
}

fun MainActivity.deleteButton(page: LinearLayout) {
    val signedIn = Account.email(this) != null
    page.add(plainButton(if (signedIn) "Delete my account and data" else "Delete my data") {
        confirm("Delete your kids, allergies, favorites, week and shopping list? This can't be undone.", "Delete") {
            Sync.stop(store)
            fun finish(message: String) {
                Photos.deleteAll(this)
                store.forget()
                store.family = null
                Account.signOut(this)
                store.entered = false
                tab = R.id.tab_meals
                shown = null
                render(toTop = true)
                toast(message)
            }
            if (!signedIn) {
                finish("Your data is deleted.")
            } else {
                toast("Deleting\u2026")
                deleteAccount { message ->
                    if (message.startsWith("Couldn't")) {
                        toast(message)
                        restartSync()
                    } else {
                        finish(message)
                    }
                }
            }
        }
    }, 24)
}

fun MainActivity.reminderCard(page: LinearLayout) {
    page.add(card {
        addView(com.google.android.material.materialswitch.MaterialSwitch(context).apply {
            text = "Evening reminder"
            textSize = 19f
            isChecked = store.remind
            setOnCheckedChangeListener { _, on ->
                if (on && android.os.Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
                }
                store.remind = on
                Reminder.schedule(context, on)
            }
        })
        add(text("Around 6 pm: tomorrow's planned lunch.", 15f, color = R.color.ink_soft), 2)
    }, 12)
}

// ---- new foods, packing ----

/** Foods that are due to be offered again. */
fun MainActivity.dueBanner(page: LinearLayout) {
    val today = store.today()
    val foods = Catalog.foods.associateBy { it.id }
    val due = store.tries().filter { it.value.due(today) }.keys.mapNotNull(foods::get)
    if (due.isEmpty()) return
    page.add(card {
        addView(text("Time to offer again", 20f, bold = true))
        add(text(due.joinToString { "${it.emoji} ${it.name}" } + "\nTap Profile, then Trying new foods, to log how it went.", 16f, color = R.color.ink_soft), 4)
    }, 8)
}

fun MainActivity.triesCard(page: LinearLayout) {
    val today = store.today()
    val tries = store.tries()
    val foods = Catalog.foods.associateBy { it.id }
    page.add(card {
        addView(text("Trying new foods", 24f, bold = true))
        add(text("Kids often need 8 to 15 tries before they accept a new food. Offer it every few days, and we'll remind you.", 16f, color = R.color.ink_soft), 4)
        for ((id, tried) in tries) {
            val food = foods[id] ?: continue
            add(text("${food.emoji} ${food.name}", 19f, bold = true), 14)
            add(text("Offered ${tried.offered} time(s), ate some ${tried.ate}. " + when {
                tried.offered >= Tried.MAX_OFFERS -> "That's plenty of tries."
                tried.due(today) -> "Ready to offer again."
                else -> "Try again in a few days."
            }, 15f, color = R.color.ink_soft), 2)
            add(chips(listOf("ate" to "\uD83D\uDE0B Ate some", "no" to "\uD83D\uDE45 Not today"), emptySet()) {
                store.offered(id, it == "ate")
                render()
            }, 4)
            add(plainButton("Stop trying") { store.stopTrying(id); render() }, 2, WRAP_CONTENT)
        }
        add(plainButton("Add a food to try") {
            val unsafe = LunchPicker.unsafeFoods(store.rules)
            val choices = Catalog.foods.filter { it.id !in tries && it.id !in unsafe }
            AlertDialog.Builder(context).setTitle("Which food?")
                .setItems(choices.map { "${it.emoji} ${it.name}" }.toTypedArray()) { _, i ->
                    // Starts as if offered a few days ago, so it shows as ready today.
                    store.put("tries", store.set("tries") + Tried(0, 0, today - Tried.GAP_DAYS).encode(choices[i].id))
                    render()
                }
                .show()
        }, 12, WRAP_CONTENT)
    }, 12)
}

fun MainActivity.packingCard(page: LinearLayout) {
    val day = schoolDay(0)
    val main = day?.let { store.lunches(it) }.orEmpty()
    val packed = store.packed()
    page.add(card {
        addView(text("Pack the lunchbox", 22f, bold = true))
        add(text("Ticks reset every morning.", 15f, color = R.color.ink_soft), 2)
        val items = main.map { "\uD83C\uDF71 $it" } + LunchPicker.PACKING
        for (item in items) {
            add(MaterialCheckBox(context).apply {
                text = item
                textSize = 18f
                isChecked = item in packed
                setPadding(dp(8), dp(8), 0, dp(8))
                setOnCheckedChangeListener { _, on -> store.pack(item, on) }
            }, 2)
        }
    }, 12)
}
