package com.obliprabu.lunchbuddy

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.chip.ChipDrawable

// The few building blocks every screen is made from, so they all look alike.

fun Context.dp(value: Int) = (value * resources.displayMetrics.density).toInt()

fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

fun Context.text(value: String, size: Float = 15f, bold: Boolean = false, color: Int = R.color.ink) =
    TextView(this).apply {
        text = value
        textSize = size
        setTextColor(getColor(color))
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

/** Adds [view] full width with a gap above it. */
fun LinearLayout.add(view: View, gap: Int = 8, width: Int = MATCH_PARENT) {
    addView(view, LinearLayout.LayoutParams(width, WRAP_CONTENT).apply { topMargin = context.dp(gap) })
}

/** A white rounded box; put things in the column it hands to [fill]. */
fun Context.card(fill: LinearLayout.() -> Unit) = MaterialCardView(this).apply {
    radius = dp(16).toFloat()
    cardElevation = 0f
    strokeWidth = dp(1)
    setStrokeColor(getColor(R.color.line))
    setCardBackgroundColor(getColor(R.color.card))
    addView(column().apply {
        setPadding(dp(16), dp(14), dp(16), dp(16))
        fill()
    })
}

fun Context.primaryButton(value: String, action: () -> Unit) = MaterialButton(this).apply {
    text = value
    textSize = 16f
    minimumHeight = dp(52)
    setOnClickListener { action() }
}

fun Context.plainButton(value: String, action: () -> Unit) =
    MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
        text = value
        minimumHeight = dp(48)
        setOnClickListener { action() }
    }

/** Tappable pills. [items] are id to label; [onTap] is told which one changed. */
fun Context.chips(items: List<Pair<String, String>>, selected: Set<String>, onTap: (String) -> Unit) =
    ChipGroup(this).apply {
        for ((id, label) in items) {
            addView(Chip(context).apply {
                setChipDrawable(
                    ChipDrawable.createFromAttributes(
                        context,
                        null,
                        0,
                        com.google.android.material.R.style.Widget_Material3_Chip_Filter,
                    ),
                )
                text = label
                textSize = 17f
                isCheckable = true
                isChecked = id in selected
                setOnClickListener { onTap(id) }
            })
        }
    }

/** A big choice with a title and a line of explanation, outlined in blue when picked. */
fun Context.option(title: String, detail: String, on: Boolean, action: () -> Unit) =
    card {
        addView(text(title, 21f, bold = true))
        addView(text(detail, 17f, color = R.color.ink_soft))
    }.apply {
        if (on) {
            strokeWidth = dp(2)
            setStrokeColor(getColor(R.color.brand))
            setCardBackgroundColor(getColor(R.color.brand_soft))
        }
        isSelected = on
        setOnClickListener { action() }
    }

fun Context.centered(value: String, size: Float, bold: Boolean = false, color: Int = R.color.ink) =
    text(value, size, bold, color).apply { gravity = Gravity.CENTER_HORIZONTAL }
