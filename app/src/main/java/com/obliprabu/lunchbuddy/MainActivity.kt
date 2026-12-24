package com.obliprabu.lunchbuddy

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.net.toUri
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import com.google.android.gms.common.SignInButton
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

/**
 * One activity that draws whichever screen is due: sign in, then the setup
 * questions, then the three tabs. Each change just redraws from [Store].
 */
class MainActivity : AppCompatActivity() {

    internal lateinit var store: Store
    private var step = 0
    /** Null on the welcome page, "in" or "up" on the sign-in and sign-up forms. */
    private var form: String? = null
    internal var tab = R.id.tab_meals
    /** The dish names on show, or null before anyone has asked for ideas. */
    internal var shown: ArrayList<String>? = null
    private var showMore = false
    private var allFoods = false
    /** The dish whose recipe is open, and the lines ticked off on it. */
    internal var cooking: String? = null
    internal var ticked = HashSet<String>()
    internal var scroll: ScrollView? = null
    internal var returnTo = 0
    internal var timerKey: String? = null
    internal var useUp = false
    /** The dish a photo is being taken or chosen for. */
    internal var photoFor: String? = null
    private lateinit var shot: java.io.File
    internal val takePhoto = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { ok ->
        photoFor?.takeIf { ok }?.let { Photos.save(this, it, shot) }
        render()
    }
    internal val choosePhoto = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        val dish = photoFor
        if (uri != null && dish != null) {
            val copy = java.io.File(cacheDir, "picked.jpg")
            contentResolver.openInputStream(uri)?.use { input -> copy.outputStream().use { input.copyTo(it) } }
            Photos.save(this, dish, copy)
        }
        render()
    }

    /** Starts the camera for [dish]. */
    internal fun launchCamera(dish: String) {
        photoFor = dish
        val target = Photos.cameraTarget(this)
        shot = target.first
        takePhoto.launch(target.second)
    }
    internal var timerEndsAt = 0L
    private var onDashboard = false
    private var dashboard: Online.Dashboard? = null
    private var dashboardFailed = false
    private var draft = ""
    private var loading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        store = Store(this)
        AppCompatDelegate.setDefaultNightMode(store.theme)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        savedInstanceState?.let {
            step = it.getInt("step")
            onDashboard = it.getBoolean("onDashboard")
            form = it.getString("form")
            cooking = it.getString("cooking")
            ticked = HashSet(it.getStringArrayList("ticked").orEmpty())
            draft = it.getString("draft").orEmpty()
            tab = it.getInt("tab", R.id.tab_meals)
            shown = it.getStringArrayList("shown")
        }
        onBackPressedDispatcher.addCallback(this) {
            when {
                !store.entered && form != null -> { form = null; render(toTop = true) }
                cooking != null -> { stopTimer(); cooking = null; render(toTop = true) }
                onDashboard -> { onDashboard = false; render(toTop = true) }
                store.entered && !store.setUp && step > 0 -> { step--; render() }
                store.setUp && tab != R.id.tab_meals -> { tab = R.id.tab_meals; render() }
                else -> finish()
            }
        }
        render()
        Online.checkIn(this)
        startSync()
        reloadCatalog()
        if (store.remind) Reminder.schedule(this, true)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("step", step)
        outState.putBoolean("onDashboard", onDashboard)
        outState.putString("form", form)
        outState.putString("cooking", cooking)
        outState.putStringArrayList("ticked", ArrayList(ticked))
        outState.putString("draft", draft)
        outState.putInt("tab", tab)
        outState.putStringArrayList("shown", shown)
    }

    /** Redraws the current screen, staying at the same scroll position unless [toTop]. */
    internal fun render(toTop: Boolean = false) {
        val y = if (toTop) 0 else scroll?.scrollY ?: 0
        val page = column().apply { setPadding(dp(20), dp(12), dp(20), dp(28)) }
        page.addView(
            appearanceButton(),
            LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { gravity = Gravity.END },
        )
        when {
            !store.entered && form != null -> emailScreen(page, newAccount = form == "up")
            !store.entered -> welcomeScreen(page)
            !store.setUp -> setupScreen(page)
            Catalog.dishes.any { it.name == cooking } -> recipeScreen(page, Catalog.dishes.first { it.name == cooking })
            onDashboard && Account.isAdmin(this) -> dashboardScreen(page)
            tab == R.id.tab_week -> weekScreen(page)
            tab == R.id.tab_shopping -> shoppingScreen(page)
            tab == R.id.tab_favorites -> favoritesScreen(page)
            tab == R.id.tab_profile -> profileScreen(page)
            else -> mealsScreen(page)
        }

        val view = ScrollView(this).apply { isFillViewport = true; addView(page) }
        scroll = view
        val root = column().apply { addView(view, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f)) }
        if (store.entered && store.setUp) {
            root.addView(BottomNavigationView(this).apply {
                inflateMenu(R.menu.tabs)
                selectedItemId = tab
                setOnItemSelectedListener {
                    tab = it.itemId
                    onDashboard = false
                    cooking = null
                    stopTimer()
                    // Post so the bar isn't rebuilt while it is still handling the tap.
                    post { render(toTop = true) }
                    true
                }
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            // The bottom bar pads itself; without it the page has to.
            v.setPadding(bars.left, bars.top, bars.right, if (store.setUp && store.entered) 0 else bars.bottom)
            insets
        }
        setContentView(root)
        // A rebuilt screen is not always handed the system bar sizes again, so ask for them.
        ViewCompat.requestApplyInsets(root)
        view.post { view.scrollTo(0, y) }
    }

    /** The small button at the top right: it shows the mode, and a tap moves on to the next one. */
    private fun appearanceButton(): View {
        val modes = listOf(
            AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM to "\uD83C\uDF17 Auto",
            AppCompatDelegate.MODE_NIGHT_NO to "\u2600\uFE0F Light",
            AppCompatDelegate.MODE_NIGHT_YES to "\uD83C\uDF19 Dark",
        )
        val current = modes.indexOfFirst { it.first == store.theme }.coerceAtLeast(0)
        return plainButton(modes[current].second) {
            store.theme = modes[(current + 1) % modes.size].first
            // Redraw for the new label; Android rebuilds the screen itself if the colors change.
            render()
            AppCompatDelegate.setDefaultNightMode(store.theme)
        }.apply { minimumHeight = dp(40) }
    }

    // ---- sign in ----

    private fun welcomeScreen(page: LinearLayout) {
        page.addView(
            ImageView(this).apply { setImageResource(R.mipmap.ic_launcher) },
            LinearLayout.LayoutParams(dp(112), dp(112)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(48)
            },
        )
        page.add(centered("Welcome to Lunch Buddy", 30f, bold = true), 8)
        page.add(centered("Know what to feed your kid in seconds.", 16f, color = R.color.ink_soft), 4)
        page.add(primaryButton("Sign in") { form = "in"; render(toTop = true) }, 40)
        page.add(plainButton("Sign up") { form = "up"; render(toTop = true) })
        page.add(googleButton(), 8)
        page.add(plainButton("Continue without an account") { enter() }, 20)
        page.add(centered("Sign in to keep your choices on all your devices. Without an account they stay on this one.", 17f, color = R.color.ink_soft), 16)
    }

    /** Google's own button, so the logo and wording follow their branding rules. */
    private fun googleButton() = SignInButton(this).apply {
        setSize(SignInButton.SIZE_WIDE)
        setOnClickListener {
            Account.signIn(this@MainActivity) { problem ->
                if (problem == null) enter() else if (problem.isNotEmpty()) toast(problem)
            }
        }
    }

    private fun emailScreen(page: LinearLayout, newAccount: Boolean) {
        page.add(text(if (newAccount) "Create your account" else "Sign in", 28f, bold = true), 24)
        val email = field(page, "Email", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, View.AUTOFILL_HINT_EMAIL_ADDRESS)
        val password = field(
            page,
            if (newAccount) "Password (at least 6 characters)" else "Password",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            View.AUTOFILL_HINT_PASSWORD,
        )
        page.add(primaryButton(if (newAccount) "Sign up" else "Sign in") {
            Account.signInWithEmail(this, email.text.toString(), password.text.toString(), newAccount) { problem ->
                if (problem != null) {
                    toast(problem)
                } else {
                    if (newAccount) toast("Check your email to confirm your address.")
                    enter()
                }
            }
        }, 24)
        page.add(centered("or", 14f, color = R.color.ink_soft), 12)
        page.add(googleButton(), 12)
        if (!newAccount) {
            page.add(plainButton("Forgot password?") {
                Account.resetPassword(this, email.text.toString()) { toast(it) }
            })
        }
        page.add(plainButton("Back") { form = null; render(toTop = true) })
    }

    private fun field(page: LinearLayout, label: String, type: Int, autofill: String): TextInputEditText {
        val box = TextInputLayout(this).apply { hint = label }
        val input = TextInputEditText(box.context).apply {
            inputType = type
            if (android.os.Build.VERSION.SDK_INT >= 26) setAutofillHints(autofill)
        }
        box.addView(input)
        if (type and InputType.TYPE_TEXT_VARIATION_PASSWORD == InputType.TYPE_TEXT_VARIATION_PASSWORD) {
            box.endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
        }
        page.add(box, 16)
        return input
    }

    private fun enter() {
        store.entered = true
        form = null
        Online.checkIn(this)
        startSync()
        render(toTop = true)
    }

    // ---- setup questions ----

    private fun setupScreen(page: LinearLayout) {
        page.add(text("Step ${step + 1} of 4", 13f, bold = true, color = R.color.brand), 12)
        when (step) {
            0 -> {
                page.add(text("How does your kid eat?", 34f, bold = true), 4)
                dietChoices(page)
                glutenSwitch(page)
            }
            1 -> {
                page.add(text("Any allergies?", 34f, bold = true), 4)
                page.add(text("Tap all that apply. Skip this if there are none.", 18f, color = R.color.ink_soft), 4)
                page.add(allergyChips(), 16)
                page.add(labelWarning(), 16)
            }
            2 -> {
                page.add(text("What don't you eat?", 34f, bold = true), 4)
                page.add(text("Tap anything you don't eat. We'll leave it out of every idea.", 18f, color = R.color.ink_soft), 4)
                page.add(column().apply { addBlockedChips() }, 8)
            }
            else -> {
                page.add(text("What do you normally give?", 34f, bold = true), 4)
                page.add(text("Tap the foods you usually have. We'll start from these.", 18f, color = R.color.ink_soft), 4)
                page.add(column().apply { addUsualChips() }, 8)
            }
        }
        page.add(primaryButton(if (step == 3) "Finish" else "Next") {
            if (step == 3) store.setUp = true else step++
            render(toTop = true)
        }, 28)
        if (step > 0) page.add(plainButton("Back") { step--; render(toTop = true) })
    }

    private fun dietChoices(page: LinearLayout) {
        for (diet in Diet.entries) {
            page.add(option(diet.title, diet.detail, diet == store.diet) {
                store.diet = diet
                shown = null
                render()
            }, 12)
        }
    }

    private fun glutenSwitch(page: LinearLayout) {
        page.add(card {
            addView(MaterialSwitch(context).apply {
                text = "Gluten-free"
                textSize = 17f
                isChecked = store.glutenFree
                setOnCheckedChangeListener { _, on -> store.glutenFree = on }
            })
            addView(text("We'll tell you which things to buy gluten-free.", 14f, color = R.color.ink_soft))
        }, 12)
    }

    // Gluten has its own switch, so it isn't listed again as an allergy.
    private fun allergyChips() = chips(
        Catalog.foods.flatMap { it.allergens }.distinct().filter { it != "Gluten" }.sorted().map { it to it },
        store.set("blockedAllergens"),
    ) { change("blockedAllergens", it) }

    private fun LinearLayout.addBlockedChips() {
        val blocked = store.set("blockedFoods")
        for ((group, foods) in Catalog.foods.groupBy { it.group }) {
            add(context.text(group, 13f, bold = true, color = R.color.ink_soft), 12)
            add(chips(foods.map { it.id to "${it.emoji} ${it.name}" }, blocked) { change("blockedFoods", it) }, 4)
        }
    }

    private fun LinearLayout.addUsualChips() {
        val unsafe = LunchPicker.unsafeFoods(store.rules)
        val usual = store.set("usual")
        for ((group, foods) in Catalog.foods.filterNot { it.id in unsafe }.groupBy { it.group }) {
            add(context.text(group, 13f, bold = true, color = R.color.ink_soft), 12)
            add(chips(foods.map { it.id to "${it.emoji} ${it.label(store.glutenFree)}" }, usual) { change("usual", it) }, 4)
        }
    }

    private fun labelWarning() = text(
        "Always check food labels yourself. This app only knows typical ingredients.",
        13f,
        color = R.color.ink_soft,
    )

    private fun change(key: String, id: String) {
        store.toggle(key, id)
        // Old ideas may now be unsafe or out of date.
        shown = null
        render()
    }

    // ---- meals tab ----

    private fun mealsScreen(page: LinearLayout) {
        page.add(text("What's for ${store.meal.title.lowercase()}?", 34f, bold = true))
        val tags = listOfNotNull(
            store.diet.takeIf { it != Diet.EVERYTHING }?.title,
            "Gluten-free".takeIf { store.glutenFree },
        ) + store.set("blockedAllergens").sorted().map { "No ${it.lowercase()}" }
        if (tags.isNotEmpty()) page.add(text(tags.joinToString("  •  "), 13f, bold = true, color = R.color.brand), 4)

        kidPicker(page)
        page.add(plainButton("\uD83D\uDD0D Search dishes") { searchDishes() }, 8)
        dueBanner(page)
        page.add(chips(
            listOf("budget" to "\uD83D\uDCB0 Budget dishes", "useup" to "\uD83E\uDD61 Use up what I picked (any meal)"),
            setOfNotNull("budget".takeIf { store.budget }, "useup".takeIf { useUp }),
        ) {
            if (it == "budget") store.budget = !store.budget else useUp = !useUp
            shown = null
            render()
        }, 8)

        page.add(chips(Meal.entries.map { it.name to it.title }, setOf(store.meal.name)) { name ->
            store.meal = Meal.valueOf(name)
            shown = null
            render()
        }.apply { isSingleLine = true }, 8)

        page.add(plainButton("\uD83C\uDF0D Cuisine: ${store.cuisine.title}  \u25BE") {}.apply {
            textSize = 18f
            setOnClickListener { button ->
                val menu = PopupMenu(this@MainActivity, button)
                Cuisine.entries.forEach { menu.menu.add(0, it.ordinal, it.ordinal, it.title) }
                menu.setOnMenuItemClickListener { item ->
                    store.cuisine = Cuisine.entries[item.itemId]
                    shown = null
                    render()
                    true
                }
                menu.show()
            }
        }, 12)

        val unsafe = LunchPicker.unsafeFoods(store.rules)
        val picked = store.set("picked") - unsafe
        // The ordinary foods are in every cuisine; its own extras join them.
        val cuisine = store.cuisine
        fun offered(food: Food) = cuisine == Cuisine.ANY || food.cuisines.isEmpty() || cuisine.id in food.cuisines
        val usual = store.set("usual") - unsafe

        page.add(card {
            addView(text("Are you tired?", 26f, bold = true))
            val answers = listOf("1" to "Yes, no cooking", "2" to "A little, keep it quick", "3" to "No, I can cook")
            add(chips(answers, setOf(store.effort.toString())) {
                store.effort = it.toInt()
                shown = null
                render()
            })
        }, 14)

        // Only what is normally given, so the list stays short.
        val short = usual.isNotEmpty() && !allFoods
        page.add(card {
            addView(text(if (short) "What do you have today?" else "What do you want to use?", 26f, bold = true))
            if (usual.isNotEmpty()) {
                add(text("Tap some, or skip it to use what you normally give.", 17f, color = R.color.ink_soft), 4)
            }
            val foods = Catalog.foods.filter {
                it.id !in unsafe && offered(it) &&
                    (!short || it.id in usual || it.id in picked || (cuisine != Cuisine.ANY && cuisine.id in it.cuisines))
            }
            for ((group, members) in foods.groupBy { it.group }) {
                add(text(group, 13f, bold = true, color = R.color.ink_soft), 12)
                add(chips(members.map { it.id to "${it.emoji} ${it.label(store.glutenFree)}" }, picked) { change("picked", it) }, 4)
            }
            if (usual.isNotEmpty()) {
                add(plainButton(if (short) "Show all foods" else "Show only my usual foods") {
                    allFoods = !allFoods
                    render()
                }, 12, WRAP_CONTENT)
            }
        }, 12)

        page.add(primaryButton("What should I make?") {
            shown = ArrayList(findIdeas().map { it.dish.name })
            showMore = false
            render()
            showResults()
        }, 16)
        page.add(plainButton("Surprise me") {
            val ideas = findIdeas()
            val fewest = ideas.firstOrNull()?.missing?.size
            val best = ideas.filter { it.missing.size == fewest }
            val liked = best.filter { it.dish.name !in store.set("disliked") }.ifEmpty { best }
            shown = ArrayList(liked.shuffled().take(1).map { it.dish.name })
            render()
            showResults()
        })

        val names = shown ?: return
        val ideas = findIdeas().filter { it.dish.name in names }
        if (ideas.isEmpty()) {
            val message = when {
                cuisine != Cuisine.ANY ->
                    "No ${cuisine.title} ${store.meal.title.lowercase()} fits. Try another meal, or a different answer above."
                picked.isEmpty() && usual.isEmpty() -> "Pick at least one food first."
                store.effort < 3 -> "Nothing that easy with these foods. Try adding a food, or pick a different answer above."
                else -> "No ${store.meal.title.lowercase()} matches yet. Try another food or two."
            }
            page.add(text(message, 16f), 20)
        }
        val visible = if (showMore) ideas else ideas.take(3)
        visible.forEachIndexed { index, idea ->
            val card = dishCard(idea.dish, idea.missing)
            if (index == 0) card.tag = "results"
            page.add(card, if (index == 0) 20 else 12)
        }
        if (ideas.size > visible.size) {
            page.add(plainButton("Show more (${ideas.size - visible.size})") { showMore = true; render() }, 12)
        }
    }

    /** Today's taps, or what is normally given when nothing is tapped. */
    private fun findIdeas(): List<Idea> {
        val unsafe = LunchPicker.unsafeFoods(store.rules)
        val using = (store.set("picked") - unsafe).ifEmpty { store.set("usual") }
        if (useUp) {
            return LunchPicker.useUp(using, store.rules, store.effort, store.budget, store.set("liked"), store.set("disliked"))
        }
        return LunchPicker.ideas(
            store.meal, using, store.rules, store.effort, store.cuisine, store.set("liked"), store.set("disliked"), store.budget,
        )
    }

    /** Brings the first idea into view once the new screen has been laid out. */
    private fun showResults() {
        val view = scroll ?: return
        view.post {
            view.post {
                val first = view.findViewWithTag<View>("results") ?: return@post
                view.smoothScrollTo(0, first.top - dp(8))
            }
        }
    }

    private fun dishCard(dish: Dish, missing: List<String>?) = card {
        val foods = Catalog.foods.associateBy { it.id }
        fun label(id: String) = foods.getValue(id).label(store.glutenFree).lowercase()
        addView(text(dish.needs.joinToString(" ") { foods.getValue(it).emoji }, 24f))
        Photos.load(context, dish.name)?.let { photo ->
            add(
                android.widget.ImageView(context).apply {
                    setImageBitmap(photo)
                    scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                    contentDescription = "Photo of ${dish.name}"
                },
                8,
                width = android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            )
            (getChildAt(childCount - 1).layoutParams as LinearLayout.LayoutParams).height = dp(200)
        }
        add(text(dish.name, 20f, bold = true), 4)
        add(text("\u23F1 About ${LunchPicker.dishMinutes(dish)} min", 14f, color = R.color.ink_soft), 2)
        if (missing != null) {
            val extra = if (missing.isEmpty()) "✓ You have everything"
            else "You also need: " + missing.joinToString { label(it) }
            add(text(extra, 13f, bold = true, color = R.color.brand), 2)
        }
        val special = dish.needs.filter { store.glutenFree && foods.getValue(it).hasGluten }
        if (special.isNotEmpty()) {
            add(text("Use " + special.joinToString { label(it) } + ".", 13f, bold = true), 2)
        }
        add(text(dish.how, 15f, color = R.color.ink_soft), 6)
        add(primaryButton("I'm gonna make this!") {
            cooking = dish.name
            ticked.clear()
            returnTo = scroll?.scrollY ?: 0
            render(toTop = true)
        }, 10)
        val saved = dish.name in store.set("favorites")
        add(plainButton(if (saved) "♥ Saved" else "♡ Save to favorites") {
            store.toggle("favorites", dish.name)
            render()
        }, 10, WRAP_CONTENT)
        dishExtras(this, dish, missing)
    }

    // ---- recipe ----

    private fun recipeScreen(page: LinearLayout, dish: Dish) {
        fun back() {
            stopTimer()
            cooking = null
            render()
            scroll?.let { view -> view.post { view.post { view.scrollTo(0, returnTo) } } }
        }
        page.add(plainButton("Back") { back() }, 0, WRAP_CONTENT)
        page.add(text(dish.name, 28f, bold = true), 12)
        page.add(text("\u23F1 About ${LunchPicker.dishMinutes(dish)} min", 16f, color = R.color.ink_soft), 2)
        val foods = Catalog.foods.associateBy { it.id }
        fun tick(key: String, label: String) = MaterialCheckBox(this).apply {
            text = label
            textSize = 16f
            isChecked = key in ticked
            setPadding(dp(8), dp(8), 0, dp(8))
            setOnCheckedChangeListener { _, on -> if (on) ticked.add(key) else ticked.remove(key) }
        }
        page.add(card {
            addView(text("Ingredients", 18f, bold = true))
            add(text("For one kid", 17f, color = R.color.ink_soft), 2)
            for (id in dish.needs) {
                val food = foods.getValue(id)
                val amount = if (food.amount.isEmpty()) "" else "  (${food.amount})"
                add(tick("food:$id", "${food.emoji} ${food.label(store.glutenFree)}$amount"), 4)
            }
        }, 14)
        page.add(card {
            addView(text("Instructions", 18f, bold = true))
            dish.steps.forEachIndexed { index, step ->
                add(tick("step:$index", "${index + 1}. $step"), 4)
                LunchPicker.stepMinutes(step)?.let { timerButton(this, "${dish.name}:$index", it) }
            }
        }, 12)
        page.add(card {
            addView(text("Watch how it's made", 18f, bold = true))
            add(primaryButton("\u25B6 YouTube (best step-by-step)") { openVideo(VideoSite.YOUTUBE, dish) }, 8)
            for (site in listOf(VideoSite.TIKTOK, VideoSite.INSTAGRAM, VideoSite.FACEBOOK)) {
                add(plainButton(site.label) { openVideo(site, dish) }, 4)
            }
            add(text("Don't have TikTok? Switch to a YouTube, Instagram or Facebook video.", 14f, color = R.color.ink_soft), 6)
        }, 12)
        page.add(labelWarning(), 16)
        page.add(plainButton("All done!") {
            back()
            askIfTheyLikedIt(dish)
        }, 16)
        page.add(primaryButton("Got everything?") { checkIngredients(dish) }, 8)
    }

    private fun openVideo(site: VideoSite, dish: Dish) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, LunchPicker.videoLink(site, dish.name).toUri()))
        } catch (e: Exception) {
            Toast.makeText(this, "Couldn't open ${site.label}. Try another one.", Toast.LENGTH_SHORT).show()
        }
    }

    /** Cheers them on if every ingredient is ticked, otherwise kindly offers another dish. */
    private fun checkIngredients(dish: Dish) {
        val missing = dish.needs.filterNot { "food:$it" in ticked }.toSet()
        val dialog = AlertDialog.Builder(this)
        if (missing.isEmpty()) {
            dialog.setTitle("You're all set!").setMessage("Have fun cooking.").setPositiveButton("Thanks", null)
        } else {
            val foods = Catalog.foods.associateBy { it.id }
            val names = dish.needs.filter { it in missing }
                .joinToString { foods.getValue(it).label(store.glutenFree).lowercase() }
            dialog.setTitle("Want another idea?")
                .setMessage("Not ticked yet: $names. If you don't have it today, I can find something else.")
                .setNegativeButton("Keep this one", null)
                .setPositiveButton("Show me another") { _, _ -> openAnother(dish, missing) }
        }
        dialog.show()
    }

    private fun openAnother(dish: Dish, missing: Set<String>) {
        val meal = store.meal.takeIf { it.id in dish.meals }
            ?: Meal.entries.first { it.id in dish.meals }
        val have = store.set("picked") + store.set("usual") +
            dish.needs.filter { "food:$it" in ticked }
        val next = LunchPicker.another(dish, missing, meal, have, store.rules, store.effort, store.cuisine.takeIf { it.id in dish.cuisines } ?: Cuisine.ANY)
        if (next == null) {
            toast("I couldn't find another one with what you have. Try tapping more foods on Meals.")
            return
        }
        stopTimer()
        cooking = next.name
        ticked.clear()
        render(toTop = true)
    }

    // ---- favorites tab ----

    private fun favoritesScreen(page: LinearLayout) {
        page.add(text("Favorites", 28f, bold = true))
        kidPicker(page)
        val saved = Catalog.dishes.filter { it.name in store.set("favorites") }
        val safe = saved.filter { LunchPicker.isSafe(it, store.rules) }
        if (saved.isEmpty()) {
            page.add(text("Tap ♡ on any idea to keep it here.", 16f, color = R.color.ink_soft), 12)
        }
        for (dish in safe) page.add(dishCard(dish, null), 12)
        val hidden = saved.size - safe.size
        if (hidden > 0) {
            page.add(text("$hidden saved dish(es) hidden because they don't fit your kid's profile.", 17f, color = R.color.ink_soft), 16)
        }
    }

    // ---- profile tab ----

    private fun profileScreen(page: LinearLayout) {
        page.add(text("Profile", 28f, bold = true))
        page.add(card {
            val email = Account.email(context)
            addView(text(email ?: "Not signed in", 16f, bold = true))
            if (Account.isAdmin(context)) add(text("\u2605 Admin", 14f, bold = true, color = R.color.brand), 2)
            if (Account.needsConfirming(context)) {
                add(text("Confirm your email with the link we sent you.", 14f, color = R.color.ink_soft), 4)
                add(plainButton("Send it again") { Account.resendConfirmation(context) { toast(it) } }, 4, WRAP_CONTENT)
                add(plainButton("I've confirmed it") { Account.refresh(context) { render() } }, 4, WRAP_CONTENT)
            }
            add(plainButton(if (email == null) "Sign in" else "Sign out") {
                Sync.stop(store)
                Account.signOut(context)
                store.entered = false
                onDashboard = false
                dashboard = null
                tab = R.id.tab_meals
                render(toTop = true)
            }, 8, WRAP_CONTENT)
        }, 12)
        if (Account.isAdmin(this)) {
            page.add(card {
                addView(text("Admin", 17f, bold = true))
                add(text("${Catalog.foods.size} foods and ${Catalog.dishes.size} dishes in this version.", 14f, color = R.color.ink_soft), 4)
                add(primaryButton("Open admin dashboard") { openDashboard() }, 10)
            }, 12)
        }
        feedbackCard(page)
        triesCard(page)
        reminderCard(page)
        familyCard(page)
        kidsCard(page)
        page.add(text("How ${store.name(store.kid)} eats", 18f, bold = true), 24)
        dietChoices(page)
        glutenSwitch(page)
        page.add(card {
            addView(text("Allergies", 24f, bold = true))
            add(allergyChips())
            add(text("What don't you eat?", 24f, bold = true), 16)
            addBlockedChips()
            add(text("What do you normally give?", 24f, bold = true), 16)
            addUsualChips()
            add(labelWarning(), 12)
        }, 12)
        page.add(primaryButton("Done picking?") {
            AlertDialog.Builder(this)
                .setTitle("Done picking?")
                .setNegativeButton("Not yet", null)
                .setPositiveButton("Yes") { _, _ ->
                    AlertDialog.Builder(this)
                        .setMessage("Go to the Meals tab at the bottom.")
                        .setPositiveButton("OK", null)
                        .show()
                }
                .show()
        }, 20)
        deleteButton(page)
    }

    private fun feedbackCard(page: LinearLayout) {
        page.add(card {
            addView(text("Send feedback", 17f, bold = true))
            if (Account.email(context) == null) {
                add(text("Sign in to tell us what to improve.", 14f, color = R.color.ink_soft), 4)
                return@card
            }
            val box = TextInputLayout(context).apply {
                hint = "What should we add or fix?"
                isCounterEnabled = true
                counterMaxLength = 500
            }
            val input = TextInputEditText(box.context).apply {
                setText(draft)
                filters = arrayOf(InputFilter.LengthFilter(500))
                doAfterTextChanged { draft = it.toString() }
            }
            box.addView(input)
            add(box, 8)
            add(plainButton("Send") {
                if (draft.isBlank()) return@plainButton toast("Type something first.")
                Online.sendFeedback(context, draft) { ok ->
                    if (ok) {
                        draft = ""
                        input.setText("")
                        toast("Thank you!")
                    } else {
                        toast("Couldn't send it. Try again later.")
                    }
                }
            }, 8, WRAP_CONTENT)
        }, 12)
    }

    // ---- admin dashboard ----

    private fun openDashboard() {
        onDashboard = true
        dashboard = null
        dashboardFailed = false
        loading = true
        render(toTop = true)
        loadDashboard()
    }

    private fun loadDashboard() {
        loading = true
        // The token has to be fresh for a just-confirmed email to count.
        Account.refresh(this) {
            Online.dashboard { result ->
                loading = false
                if (isDestroyed) return@dashboard
                dashboard = result
                dashboardFailed = result == null
                if (onDashboard) render()
            }
        }
    }

    internal fun restartSync() = startSync()

    private fun startSync() {
        Sync.start(applicationContext, store) {
            if (!isDestroyed && form == null) {
                shown = null
                render()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        LunchWidget.refresh(this)
    }

    override fun onDestroy() {
        Sync.stop(store)
        super.onDestroy()
    }

    /** Picks up foods and dishes the admin added, redrawing only if there is something new. */
    private fun reloadCatalog() {
        Online.loadCatalog(this) { changed ->
            // Not while someone is typing on the sign-in form.
            if (changed && !isDestroyed && form == null) render()
        }
    }

    private fun addedItems(page: LinearLayout) {
        page.add(text("Foods and dishes", 18f, bold = true), 24)
        page.add(primaryButton("Add a food") { addFoodForm { reloadCatalog() } })
        page.add(primaryButton("Add a dish") { addDishForm { reloadCatalog() } })
        fun row(label: String, warning: String, remove: () -> Unit) = page.add(card {
            addView(text(label, 15f, bold = true))
            add(plainButton("Delete") {
                AlertDialog.Builder(context)
                    .setMessage(warning)
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Delete") { _, _ -> remove() }
                    .show()
            }, 6, WRAP_CONTENT)
        }, 8)
        for (food in Catalog.extraFoods) {
            row("${food.emoji} ${food.name}", "Delete ${food.name}? Dishes that use it disappear too.") {
                Online.removeFood(food.id) { reloadCatalog() }
            }
        }
        for (dish in Catalog.extraDishes) {
            row(dish.name, "Delete ${dish.name} for everyone?") { Online.removeDish(dish.name) { reloadCatalog() } }
        }
    }

    private fun dashboardScreen(page: LinearLayout) {
        page.add(plainButton("Back to profile") { onDashboard = false; render(toTop = true) }, 0, WRAP_CONTENT)
        page.add(text("Admin dashboard", 28f, bold = true), 12)
        addedItems(page)
        val data = dashboard
        if (data == null) {
            if (dashboardFailed) {
                page.add(text("Couldn't load. Check that the database is created and its rules are published in Firebase.", 16f), 12)
                page.add(plainButton("Try again") { openDashboard() }, 12)
            } else {
                // A recreated screen starts again with nothing loaded.
                page.add(text("Loading\u2026", 16f, color = R.color.ink_soft), 12)
                if (!loading) loadDashboard()
            }
            return
        }
        val week = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        fun count(n: Int) = if (n >= Online.MAX) "${Online.MAX}+" else "$n"
        fun stat(label: String, value: String) = page.add(card {
            addView(text(value, 32f, bold = true, color = R.color.brand))
            addView(text(label, 14f, color = R.color.ink_soft))
        }, 12)
        stat("Accounts", count(data.people.size))
        stat("Used in the last 7 days", count(data.people.count { (it.lastSeen?.time ?: 0) > week }))
        stat("Feedback messages", count(data.notes.size))

        page.add(text("Feedback", 18f, bold = true), 24)
        if (data.notes.isEmpty()) page.add(text("Nothing yet.", color = R.color.ink_soft))
        for (note in data.notes) {
            page.add(card {
                addView(text(note.text, 16f))
                add(text(note.email, 17f, color = R.color.ink_soft), 4)
                add(plainButton("Delete") {
                    AlertDialog.Builder(context)
                        .setMessage("Delete this message for good?")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete") { _, _ -> Online.deleteFeedback(note.id) { openDashboard() } }
                        .show()
                }, 6, WRAP_CONTENT)
            }, 10)
        }

        page.add(text("Accounts", 18f, bold = true), 24)
        // Everyone but yourself, hidden from each other in BCC.
        val others = data.people.map { it.email }
            .filter { it.isNotBlank() && !it.equals(Account.email(this), ignoreCase = true) }
        if (others.isNotEmpty()) page.add(primaryButton("Email everyone (${others.size})") { writeEmail(others, hidden = true) })
        val day = java.text.DateFormat.getDateInstance()
        for (person in data.people) {
            page.add(card {
                addView(text(person.email, 15f, bold = true))
                val joined = person.joined?.let { "Joined ${day.format(it)}" }
                val seen = person.lastSeen?.let { "last used ${day.format(it)}" }
                addView(text(listOfNotNull(joined, seen).joinToString("  \u2022  "), 17f, color = R.color.ink_soft))
                if (person.email.isNotBlank()) {
                    add(plainButton("Email") { writeEmail(listOf(person.email), hidden = false) }, 6, WRAP_CONTENT)
                }
            }, 8)
        }
        page.add(plainButton("Refresh") { openDashboard() }, 16)
    }

    /** Opens the phone's mail app with the addresses filled in; nothing is sent from here. */
    private fun writeEmail(to: List<String>, hidden: Boolean) {
        val intent = Intent(Intent.ACTION_SENDTO, "mailto:".toUri())
            .putExtra(if (hidden) Intent.EXTRA_BCC else Intent.EXTRA_EMAIL, to.toTypedArray())
            .putExtra(Intent.EXTRA_SUBJECT, "Lunch Buddy")
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            toast("No email app was found on this phone.")
        }
    }

    internal fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
