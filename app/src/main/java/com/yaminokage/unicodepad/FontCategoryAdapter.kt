package com.yaminokage.unicodepad

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.edit
import androidx.recyclerview.widget.RecyclerView

/**
 * Page adapter for A–Z Unicode font style variants loaded from assets/font_variants.json.
 * Supports switching letters A–Z, single-column style names, and tap-to-type or tap-to-copy.
 */
internal class FontCategoryAdapter(
    activity: Activity,
    private val pref: SharedPreferences,
    private val db: NameDatabase,
    single: Boolean,
) : RecyclerUnicodeAdapter(activity, db, single) {

    private var letters: List<FontLetterTab> = emptyList()
    private var currentLetter = pref.getInt("fnt_letter", 0)
    private var tapToCopy = pref.getBoolean("fnt_tap_copy", false)
    private val letterChips = ArrayList<TextView>()
    private var modeChip: TextView? = null
    private var pageListener: PageAdapter? = null

    override fun name(): Int = R.string.font_category

    override fun setListener(listener: PageAdapter) {
        pageListener = listener
        onItemClickListener = View.OnClickListener { v ->
            val holder = v.tag as? UnicodeAdapter.ViewHolder ?: return@OnClickListener
            val position = getItemIndex(holder.absoluteAdapterPosition).first
            if (position < 0) return@OnClickListener
            if (tapToCopy) {
                val text = getItem(position)
                val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText(null, text))
                Toast.makeText(
                    activity,
                    activity.getString(R.string.font_copied_variant, text),
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                pageListener?.onItemClick(this, position, getItemCodePoint(position))
            }
        }
        onItemLongClickListener = View.OnLongClickListener { v ->
            val holder = v.tag as? UnicodeAdapter.ViewHolder ?: return@OnLongClickListener true
            val position = getItemIndex(holder.absoluteAdapterPosition).first
            if (position >= 0) {
                pageListener?.onItemLongClick(this, position)
            }
            true
        }
    }

    override suspend fun instantiate(view: View): View {
        super.instantiate(view)
        letters = FontCategoryRepository.load(activity)
        currentLetter = if (letters.isNotEmpty()) currentLetter.coerceIn(0, letters.lastIndex) else 0

        val density = activity.resources.displayMetrics.density
        val pad = (6 * density).toInt()
        val surfaceColor = activity.resolveThemeColor(R.attr.ykSurfaceColor, Color.TRANSPARENT)

        // Top mode toggle + hint bar
        val modeBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, pad / 2, pad, 0)
            setBackgroundColor(surfaceColor)
        }
        val modeBtn = ThemeChipHelper.createChip(
            activity,
            modeLabel(),
            tapToCopy,
        ).also { chip ->
            chip.setOnClickListener {
                tapToCopy = !tapToCopy
                pref.edit { putBoolean("fnt_tap_copy", tapToCopy) }
                chip.text = modeLabel()
                ThemeChipHelper.applyChipStyle(chip, tapToCopy)
            }
        }
        modeChip = modeBtn
        val hintView = TextView(activity).apply {
            setText(R.string.font_tap_hint)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(activity.resolveThemeColor(android.R.attr.textColorSecondary, Color.GRAY))
            setPadding(pad, 0, pad, 0)
        }
        modeBar.addView(modeBtn)
        modeBar.addView(hintView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        // A-Z letter chips bar
        val chipRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(pad, pad / 2, pad, pad)
        }
        letterChips.clear()
        letters.forEachIndexed { index, tab ->
            val chip = ThemeChipHelper.createChip(activity, tab.letter, index == currentLetter, minWidthDp = 36)
            chip.setOnClickListener {
                if (currentLetter == index) return@setOnClickListener
                currentLetter = index
                updateChipSelection()
                notifyDataSetChanged()
                (this.view as? RecyclerView)?.scrollToPosition(0)
            }
            letterChips.add(chip)
            chipRow.addView(chip)
        }

        val hsv = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(surfaceColor)
            addView(chipRow)
        }

        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(modeBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(hsv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
    }

    private fun modeLabel(): String = activity.getString(
        if (tapToCopy) R.string.font_tap_copy else R.string.font_tap_type
    )

    private fun updateChipSelection() {
        letterChips.forEachIndexed { index, chip ->
            ThemeChipHelper.applyChipStyle(chip, index == currentLetter)
        }
    }

    private fun currentVariants(): List<FontVariantEntry> =
        letters.getOrNull(currentLetter)?.variants ?: emptyList()

    override fun destroy() {
        letterChips.clear()
        modeChip = null
        super.destroy()
    }

    override fun save(edit: SharedPreferences.Editor) {
        edit.putInt("fnt_letter", currentLetter)
        edit.putBoolean("fnt_tap_copy", tapToCopy)
    }

    override fun getCount(): Int = currentVariants().size

    override fun getItemCodePoint(i: Int): Long = currentVariants().getOrNull(i)?.codePoint ?: -1L

    override fun getItemString(i: Int): String = currentVariants().getOrNull(i)?.hexString ?: ""

    override fun getItem(i: Int): String = currentVariants().getOrNull(i)?.char ?: ""

    override fun getItemLabel(i: Int): String? {
        val variant = currentVariants().getOrNull(i) ?: return null
        val letter = letters.getOrNull(currentLetter)?.letter ?: ""
        return if (variant.styleName.isNotEmpty()) {
            "$letter — ${variant.styleName}"
        } else {
            letter.ifEmpty { null }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        super.onBindViewHolder(holder, position)
        if (holder is UnicodeAdapter.CharacterViewHolder) {
            val itemIndex = getItemIndex(position).first
            val variant = currentVariants().getOrNull(itemIndex) ?: return
            holder.characterView.drawSlash(false)
            holder.characterView.setValid(true)
            if (holder is UnicodeAdapter.RowViewHolder) {
                if (variant.codePoint >= 0) {
                    val cpLabel = String.format("U+%04X", variant.codePoint)
                    holder.codePointView.text = if (variant.styleName.isNotEmpty()) "$cpLabel • ${variant.styleName}" else cpLabel
                    val dbName = db[variant.codePoint.toInt(), "name"]
                    holder.nameView.text = dbName ?: variant.styleName
                } else {
                    holder.codePointView.text = variant.styleName.ifEmpty { variant.hexString }
                    holder.nameView.text = variant.char
                }
            }
        }
    }
}
