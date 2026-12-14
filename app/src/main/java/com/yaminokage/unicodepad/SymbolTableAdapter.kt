package com.yaminokage.unicodepad

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.max
import kotlin.math.min

internal class SymbolTableAdapter(
    activity: Activity,
    private val pref: SharedPreferences,
    private val db: NameDatabase,
    single: Boolean,
) : RecyclerUnicodeAdapter(activity, db, single) {

    private data class ItemEntry(
        val text: String,
        val groupName: String,
        val codePoint: Long,
        val hexString: String,
    )

    private var categories: List<SymbolCategory> = emptyList()
    private var currentCategory = pref.getInt("sym_cat", 0)
    private val items = ArrayList<ItemEntry>()
    private val groupTitles = ArrayList<String>()
    private val groupPositions = ArrayList<Int>()
    private val chipViews = ArrayList<TextView>()
    private var wideCategory = false

    override fun name(): Int = R.string.symbol_table

    override suspend fun instantiate(view: View): View {
        super.instantiate(view)
        categories = CharacterTableRepository.load(activity)
        if (categories.isNotEmpty()) {
            currentCategory = currentCategory.coerceIn(0, categories.lastIndex)
        } else {
            currentCategory = 0
        }
        rebuildCategoryItems()

        val density = activity.resources.displayMetrics.density
        val pad = (6 * density).toInt()
        val chipRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(pad, pad, pad, pad)
        }
        chipViews.clear()
        categories.forEachIndexed { index, category ->
            val chip = ThemeChipHelper.createChip(activity, category.title, index == currentCategory)
            chip.setOnClickListener {
                if (currentCategory == index) return@setOnClickListener
                currentCategory = index
                updateChipSelection()
                rebuildCategoryItems()
                layoutManager?.spanSizeLookup?.invalidateSpanIndexCache()
                notifyDataSetChanged()
                (this.view as? RecyclerView)?.scrollToPosition(0)
            }
            chipViews.add(chip)
            chipRow.addView(chip)
        }

        val hsv = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(activity.resolveThemeColor(R.attr.ykSurfaceColor, Color.TRANSPARENT))
            addView(chipRow)
        }

        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(hsv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
    }

    private fun updateChipSelection() {
        chipViews.forEachIndexed { index, chip ->
            ThemeChipHelper.applyChipStyle(chip, index == currentCategory)
        }
    }

    private fun rebuildCategoryItems() {
        items.clear()
        groupTitles.clear()
        groupPositions.clear()
        val category = categories.getOrNull(currentCategory) ?: return
        wideCategory = category.wide
        for (group in category.groups) {
            if (group.items.isEmpty()) continue
            if (group.name.isNotEmpty()) {
                groupPositions.add(items.size)
                groupTitles.add(group.name)
            }
            for (raw in group.items) {
                val cpCount = raw.codePointCount(0, raw.length)
                val cp = if (cpCount == 1) raw.codePointAt(0).toLong() else -1L
                val hex = if (cp >= 0) {
                    String.format("%04X", cp)
                } else {
                    buildHexSequence(raw)
                }
                items.add(ItemEntry(raw, group.name, cp, hex))
            }
        }
    }

    private fun buildHexSequence(str: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < str.length) {
            val cp = str.codePointAt(i)
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(String.format("%04X", cp))
            i += Character.charCount(cp)
        }
        return sb.toString()
    }

    override fun destroy() {
        chipViews.clear()
        super.destroy()
    }

    override fun save(edit: SharedPreferences.Editor) {
        edit.putInt("sym_cat", currentCategory)
    }

    override fun getTitleCount(): Int = groupTitles.size

    override fun getTitlePosition(i: Int): Int = groupPositions[i]

    override fun getTitleString(i: Int): String = groupTitles[i]

    override fun getCount(): Int = items.size

    override fun getItemCodePoint(i: Int): Long = items.getOrNull(i)?.codePoint ?: -1L

    override fun getItemString(i: Int): String = items.getOrNull(i)?.hexString ?: ""

    override fun getItem(i: Int): String = items.getOrNull(i)?.text ?: ""

    override fun getItemLabel(i: Int): String? {
        val entry = items.getOrNull(i) ?: return null
        val catTitle = categories.getOrNull(currentCategory)?.title ?: ""
        return listOf(catTitle, entry.groupName).filter { it.isNotEmpty() }.joinToString(" — ")
    }

    override fun instantiateSpanSizeLookup(context: Context, spanCount: Int): GridLayoutManager.SpanSizeLookup {
        return object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int {
                if (single) return 1
                if (getItemViewType(position) == 1) return spanCount
                val itemIndex = getItemIndex(position).first
                val entry = items.getOrNull(itemIndex) ?: return 1
                val cpCount = entry.text.codePointCount(0, entry.text.length)
                return if (wideCategory && cpCount > 1 || cpCount > 2) {
                    min(spanCount, max(2, min(4, spanCount / 2)))
                } else {
                    1
                }
            }
        }.also {
            it.isSpanIndexCacheEnabled = true
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        super.onBindViewHolder(holder, position)
        if (holder is GroupViewHolder) {
            val density = activity.resources.displayMetrics.density
            holder.textView.setPadding(
                (10 * density).toInt(),
                (10 * density).toInt(),
                (10 * density).toInt(),
                (4 * density).toInt(),
            )
            holder.textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            holder.textView.setTypeface(null, Typeface.BOLD)
            holder.textView.setTextColor(activity.resolveThemeColor(R.attr.ykGoldAccent, Color.GRAY))
            return
        }
        if (holder is UnicodeAdapter.CharacterViewHolder) {
            val itemIndex = getItemIndex(position).first
            val entry = items.getOrNull(itemIndex) ?: return
            holder.characterView.drawSlash(false)
            if (entry.codePoint < 0 || db.getInt(entry.codePoint.toInt(), "version") == 0) {
                holder.characterView.setValid(true)
            }
            if (entry.codePoint < 0 && holder is UnicodeAdapter.RowViewHolder) {
                val catTitle = categories.getOrNull(currentCategory)?.title ?: ""
                holder.codePointView.text = entry.groupName.ifEmpty { catTitle }
                holder.nameView.text = entry.text
            }
        }
    }
}
