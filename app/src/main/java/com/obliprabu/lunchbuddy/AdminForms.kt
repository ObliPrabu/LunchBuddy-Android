package com.obliprabu.lunchbuddy

import android.text.InputType
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

// The admin's two pop-up forms. [saved] runs once the database has the new item.

private fun LinearLayout.input(label: String, lines: Int = 1): TextInputEditText {
    val box = TextInputLayout(context).apply { hint = label }
    val field = TextInputEditText(box.context).apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
            if (lines > 1) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0
        minLines = lines
    }
    box.addView(field)
    add(box, 8)
    return field
}

/** Shows a form that stays open until [save] is happy with what was typed. */
private fun AppCompatActivity.form(title: String, body: LinearLayout, save: (AlertDialog) -> Unit) {
    val dialog = AlertDialog.Builder(this)
        .setTitle(title)
        .setView(ScrollView(this).apply { addView(body) })
        .setNegativeButton("Cancel", null)
        .setPositiveButton("Save", null)
        .show()
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { save(dialog) }
}

private fun AppCompatActivity.say(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

private fun AppCompatActivity.finish(dialog: AlertDialog, ok: Boolean, saved: () -> Unit) {
    if (ok) {
        dialog.dismiss()
        saved()
    } else {
        say("Couldn't save. Are the newest rules published in Firebase?")
    }
}

fun AppCompatActivity.addFoodForm(saved: () -> Unit) {
    val body = column().apply { setPadding(dp(24), dp(8), dp(24), dp(8)) }
    val name = body.input("Food name")
    val emoji = body.input("Emoji (optional)")
    body.add(text("What is it?", 15f, bold = true), 12)
    var type: FoodType? = null
    body.add(RadioGroup(this).apply {
        for (option in FoodType.entries) {
            addView(RadioButton(context).apply {
                text = option.title
                setOnClickListener { type = option }
            })
        }
    }, 4)
    body.add(text("Contains (tap all that apply)", 15f, bold = true), 12)
    val allergens = mutableSetOf<String>()
    body.add(chips(Catalog.ALLERGENS.map { it to it }, emptySet()) { if (!allergens.remove(it)) allergens.add(it) }, 4)

    form("Add a food", body) { dialog ->
        val value = name.text.toString().trim()
        val chosen = type
        when {
            value.isEmpty() -> say("Type the food's name.")
            Catalog.foods.any { it.name.equals(value, ignoreCase = true) } -> say("That food is already there.")
            chosen == null -> say("Choose what it is.")
            chosen == FoodType.DAIRY_EGG && "Dairy" !in allergens && "Egg" !in allergens -> say("Tap Dairy or Egg below.")
            chosen == FoodType.SEAFOOD && "Fish" !in allergens && "Shellfish" !in allergens -> say("Tap Fish or Shellfish below.")
            else -> Online.addFood(value, chosen, emoji.text.toString().trim(), allergens) { finish(dialog, it, saved) }
        }
    }
}

fun AppCompatActivity.addDishForm(saved: () -> Unit) {
    val body = column().apply { setPadding(dp(24), dp(8), dp(24), dp(8)) }
    val name = body.input("Dish name")
    val how = body.input("How to make it", lines = 3)
    body.add(text("How much work is it?", 15f, bold = true), 12)
    var effort = 2
    body.add(RadioGroup(this).apply {
        listOf(1 to "No cooking", 2 to "Quick", 3 to "Takes a while").forEach { (value, label) ->
            addView(RadioButton(context).apply {
                id = value
                text = label
                setOnClickListener { effort = value }
            })
        }
        check(effort)
    }, 4)
    body.add(text("Meals", 15f, bold = true), 12)
    val meals = mutableSetOf<String>()
    body.add(chips(Meal.entries.map { it.id to it.title }, emptySet()) { if (!meals.remove(it)) meals.add(it) }, 4)
    body.add(text("Foods it needs", 15f, bold = true), 12)
    body.add(text("Include everything that goes in, so allergies are caught.", 13f, color = R.color.ink_soft), 2)
    val needs = mutableSetOf<String>()
    body.add(
        chips(Catalog.foods.map { it.id to "${it.emoji} ${it.name}" }, emptySet()) { if (!needs.remove(it)) needs.add(it) },
        4,
    )

    form("Add a dish", body) { dialog ->
        val value = name.text.toString().trim()
        val steps = how.text.toString().trim()
        when {
            value.isEmpty() -> say("Type the dish's name.")
            Catalog.dishes.any { it.name.equals(value, ignoreCase = true) } -> say("That dish is already there.")
            steps.isEmpty() -> say("Say how to make it.")
            meals.isEmpty() -> say("Choose at least one meal.")
            needs.isEmpty() -> say("Choose the foods it needs.")
            else -> Online.addDish(value, needs.toList(), meals.toList(), steps, effort) { finish(dialog, it, saved) }
        }
    }
}
