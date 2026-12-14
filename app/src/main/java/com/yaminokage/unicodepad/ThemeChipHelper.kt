package com.yaminokage.unicodepad

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils

internal object ThemeChipHelper {
    fun createChip(context: Context, label: String, selected: Boolean, minWidthDp: Int = 0): TextView {
        val density = context.resources.displayMetrics.density
        val padH = (12 * density).toInt()
        val padV = (6 * density).toInt()
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            if (minWidthDp > 0) {
                minWidth = (minWidthDp * density).toInt()
            }
            setPadding(padH, padV, padH, padV)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                val m = (4 * density).toInt()
                setMargins(m, m, m, m)
            }
            applyChipStyle(this, selected)
        }
    }

    fun applyChipStyle(view: TextView, selected: Boolean) {
        val context = view.context
        val density = context.resources.displayMetrics.density
        val gold = context.resolveThemeColor(R.attr.ykGoldAccent, Color.rgb(212, 175, 55))
        val surface = context.resolveThemeColor(R.attr.ykCanvasBackground, Color.DKGRAY)
        val textPrimary = context.resolveThemeColor(android.R.attr.textColorPrimary, Color.WHITE)
        val textSecondary = context.resolveThemeColor(android.R.attr.textColorSecondary, Color.LTGRAY)

        val bg = GradientDrawable().apply {
            cornerRadius = 16 * density
            if (selected) {
                setColor(ColorUtils.setAlphaComponent(gold, 48))
                setStroke((1.5f * density).toInt().coerceAtLeast(1), gold)
            } else {
                setColor(surface)
                setStroke((1 * density).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(textSecondary, 60))
            }
        }
        view.background = bg
        view.setTextColor(if (selected) gold else textPrimary)
        view.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
    }
}
