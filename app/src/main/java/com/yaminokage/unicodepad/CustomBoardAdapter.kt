package com.yaminokage.unicodepad

import android.app.Activity
import android.app.AlertDialog
import android.content.SharedPreferences
import android.graphics.Color
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.woxthebox.draglistview.DragListView

/**
 * Custom Board page adapter allowing users to create named boards,
 * add/remove/rename symbols or strings, and reorder via drag-and-drop in both grid and list modes.
 */
internal class CustomBoardAdapter(
    activity: Activity,
    private val pref: SharedPreferences,
    private val db: NameDatabase,
    single: Boolean,
) : DragListUnicodeAdapter<CustomBoardAdapter.BoardItem>(activity, db, single) {

    data class BoardItem(
        val uid: Long,
        val entry: CustomBoardEntry,
        val codePoint: Long,
        val hexString: String,
    )

    private var storeData: CustomBoardStoreData = CustomBoardStoreData()
    private var nextUid = 1L
    private var reorderMode = false
    private var boardChipRow: LinearLayout? = null
    private var reorderChip: TextView? = null
    private var emptyView: TextView? = null
    private var gridTouchHelper: ItemTouchHelper? = null

    init {
        mItemList = ArrayList()
    }

    override fun name(): Int = R.string.custom_board

    override suspend fun instantiate(view: View): View {
        super.instantiate(view)
        storeData = CustomBoardRepository.load(activity, forceReload = true)
        rebuildItemList()

        val density = activity.resources.displayMetrics.density
        val pad = (6 * density).toInt()
        val surfaceColor = activity.resolveThemeColor(R.attr.ykSurfaceColor, Color.TRANSPARENT)

        // Row 1: Board switcher chips + "+ New Board"
        val chipRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(pad, pad, pad, pad / 2)
        }
        boardChipRow = chipRow
        rebuildBoardChips()

        val boardScroller = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(surfaceColor)
            addView(chipRow)
        }

        // Row 2: Actions (+ Add, Rename, Reorder)
        val actionBar = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, 0, pad, pad)
            setBackgroundColor(surfaceColor)
        }

        val addBtn = ThemeChipHelper.createChip(activity, activity.getString(R.string.board_add_item), true).apply {
            setOnClickListener { showAddItemDialog() }
        }
        val renameBtn = ThemeChipHelper.createChip(activity, activity.getString(R.string.board_rename), false).apply {
            setOnClickListener { showBoardManageDialog(currentBoard()) }
        }
        val reorderBtn = ThemeChipHelper.createChip(activity, activity.getString(R.string.board_reorder), reorderMode).apply {
            visibility = if (single) View.GONE else View.VISIBLE
            setOnClickListener {
                reorderMode = !reorderMode
                ThemeChipHelper.applyChipStyle(this, reorderMode)
                if (reorderMode) {
                    Toast.makeText(activity, R.string.board_reorder_hint, Toast.LENGTH_SHORT).show()
                }
            }
        }
        reorderChip = reorderBtn

        actionBar.addView(addBtn)
        actionBar.addView(renameBtn)
        actionBar.addView(reorderBtn)

        val emptyHint = TextView(activity).apply {
            setText(R.string.board_empty_hint)
            gravity = Gravity.CENTER
            setPadding(pad * 2, pad * 3, pad * 2, pad * 2)
            setTextColor(activity.resolveThemeColor(android.R.attr.textColorSecondary, Color.GRAY))
            visibility = if (mItemList.isEmpty()) View.VISIBLE else View.GONE
        }
        emptyView = emptyHint

        attachGridReorderHelperIfNeeded(view)

        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(boardScroller, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(actionBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(emptyHint, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
    }

    private fun attachGridReorderHelperIfNeeded(view: View) {
        if (single) return
        val recycler = (view as? DragListView)?.recyclerView ?: (view as? RecyclerView) ?: return
        gridTouchHelper?.attachToRecyclerView(null)
        val callback = object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
            0
        ) {
            override fun isLongPressDragEnabled(): Boolean = reorderMode

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder,
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
                val board = currentBoard()
                if (!CustomBoardRepository.moveEntry(board, from, to)) return false
                val moved = mItemList.removeAt(from)
                mItemList.add(to, moved)
                notifyItemMoved(from, to)
                return true
            }

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                CustomBoardRepository.save(activity, storeData)
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}
        }
        gridTouchHelper = ItemTouchHelper(callback).also { it.attachToRecyclerView(recycler) }
    }

    private fun currentBoard(): CustomBoard = CustomBoardRepository.activeBoard(storeData)

    private fun rebuildBoardChips() {
        val row = boardChipRow ?: return
        row.removeAllViews()
        val activeId = storeData.activeBoardId
        for (board in storeData.boards) {
            val chip = ThemeChipHelper.createChip(activity, board.name, board.id == activeId).apply {
                setOnClickListener {
                    if (storeData.activeBoardId == board.id) return@setOnClickListener
                    storeData.activeBoardId = board.id
                    CustomBoardRepository.save(activity, storeData)
                    rebuildBoardChips()
                    rebuildItemList()
                    notifyDataSetChanged()
                }
                setOnLongClickListener {
                    showBoardManageDialog(board)
                    true
                }
            }
            row.addView(chip)
        }
        val newChip = ThemeChipHelper.createChip(activity, activity.getString(R.string.board_new), false).apply {
            setOnClickListener { showNewBoardDialog() }
        }
        row.addView(newChip)
    }

    private fun rebuildItemList() {
        val board = currentBoard()
        mItemList.clear()
        for (entry in board.entries) {
            mItemList.add(toBoardItem(entry))
        }
        emptyView?.visibility = if (mItemList.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun toBoardItem(entry: CustomBoardEntry): BoardItem {
        val cpCount = entry.text.codePointCount(0, entry.text.length)
        val cp = if (cpCount == 1) entry.text.codePointAt(0).toLong() else -1L
        val hex = if (cp >= 0) {
            String.format("%04X", cp)
        } else {
            buildHexSequence(entry.text)
        }
        return BoardItem(nextUid++, entry, cp, hex)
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

    fun addSymbolToActiveBoard(text: String, label: String = "") {
        if (storeData.boards.isEmpty()) {
            storeData = CustomBoardRepository.load(activity)
        }
        val board = currentBoard()
        if (CustomBoardRepository.addEntry(board, text, label)) {
            CustomBoardRepository.save(activity, storeData)
            if (view != null) {
                val item = toBoardItem(board.entries.last())
                mItemList.add(item)
                notifyItemInserted(mItemList.lastIndex)
                emptyView?.visibility = View.GONE
            }
            Toast.makeText(activity, activity.getString(R.string.board_added_toast, board.name), Toast.LENGTH_SHORT).show()
        }
    }

    fun removeAt(index: Int) {
        val board = currentBoard()
        if (CustomBoardRepository.removeEntry(board, index)) {
            CustomBoardRepository.save(activity, storeData)
            mItemList.removeAt(index)
            notifyItemRemoved(index)
            emptyView?.visibility = if (mItemList.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    fun promptRenameItem(index: Int) {
        val board = currentBoard()
        val entry = board.entries.getOrNull(index) ?: return
        val input = EditText(activity).apply {
            setText(entry.label)
            hint = activity.getString(R.string.board_item_label_hint)
            setSingleLine()
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.board_rename_item)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                if (CustomBoardRepository.renameEntry(board, index, input.text.toString())) {
                    CustomBoardRepository.save(activity, storeData)
                    notifyItemChanged(index)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showAddItemDialog() {
        val density = activity.resources.displayMetrics.density
        val pad = (12 * density).toInt()
        val symbolInput = EditText(activity).apply {
            hint = activity.getString(R.string.board_symbol_hint)
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine()
        }
        val labelInput = EditText(activity).apply {
            hint = activity.getString(R.string.board_item_label_hint)
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine()
        }
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
            addView(symbolInput)
            addView(labelInput)
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.board_add_item)
            .setView(container)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                addSymbolToActiveBoard(symbolInput.text.toString(), labelInput.text.toString())
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showNewBoardDialog() {
        val input = EditText(activity).apply {
            hint = activity.getString(R.string.board_name_hint)
            setSingleLine()
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.board_new)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                CustomBoardRepository.addBoard(storeData, input.text.toString())
                CustomBoardRepository.save(activity, storeData)
                rebuildBoardChips()
                rebuildItemList()
                notifyDataSetChanged()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showBoardManageDialog(board: CustomBoard) {
        val input = EditText(activity).apply {
            setText(board.name)
            hint = activity.getString(R.string.board_name_hint)
            setSingleLine()
        }
        val builder = AlertDialog.Builder(activity)
            .setTitle(R.string.board_rename)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                if (CustomBoardRepository.renameBoard(board, input.text.toString())) {
                    CustomBoardRepository.save(activity, storeData)
                    rebuildBoardChips()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
        if (storeData.boards.size > 1) {
            builder.setNeutralButton(R.string.delete) { _, _ ->
                if (CustomBoardRepository.deleteBoard(storeData, board.id)) {
                    CustomBoardRepository.save(activity, storeData)
                    rebuildBoardChips()
                    rebuildItemList()
                    notifyDataSetChanged()
                }
            }
        }
        builder.show()
    }

    override fun getLayoutManager(context: android.content.Context, spanCount: Int): GridLayoutManager {
        return super.getLayoutManager(context, spanCount).also { gm ->
            gm.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int {
                    if (single) return 1
                    val item = mItemList.getOrNull(position) ?: return 1
                    val cpCount = item.textLen()
                    return if (cpCount > 2) kotlin.math.min(spanCount, 3) else 1
                }
            }
        }
    }

    private fun BoardItem.textLen(): Int = entry.text.codePointCount(0, entry.text.length)

    override fun destroy() {
        gridTouchHelper?.attachToRecyclerView(null)
        gridTouchHelper = null
        boardChipRow = null
        reorderChip = null
        emptyView = null
        super.destroy()
    }

    override fun getUniqueItemId(position: Int): Long = mItemList[position].uid

    override fun onItemDragStarted(position: Int) {}

    override fun onItemDragging(itemPosition: Int, x: Float, y: Float) {}

    override fun onItemDragEnded(fromPosition: Int, toPosition: Int) {
        val board = currentBoard()
        if (CustomBoardRepository.moveEntry(board, fromPosition, toPosition)) {
            CustomBoardRepository.save(activity, storeData)
        }
    }

    override fun getItemCodePoint(i: Int): Long = mItemList.getOrNull(i)?.codePoint ?: -1L

    override fun getItemString(i: Int): String = mItemList.getOrNull(i)?.hexString ?: ""

    override fun getItem(i: Int): String = mItemList.getOrNull(i)?.entry?.text ?: ""

    override fun getItemLabel(i: Int): String? {
        val item = mItemList.getOrNull(i) ?: return null
        return item.entry.label.ifEmpty { currentBoard().name }
    }

    override fun onBindViewHolder(holder: UnicodeAdapter.ViewHolder, position: Int) {
        super.onBindViewHolder(holder, position)
        if (holder is UnicodeAdapter.CharacterViewHolder) {
            val item = mItemList.getOrNull(position) ?: return
            holder.characterView.drawSlash(false)
            holder.characterView.setValid(true)
            if (holder is UnicodeAdapter.RowViewHolder) {
                if (item.entry.label.isNotEmpty()) {
                    holder.nameView.text = item.entry.label
                } else if (item.codePoint < 0) {
                    holder.codePointView.text = currentBoard().name
                    holder.nameView.text = item.entry.text
                }
            }
        }
    }
}
