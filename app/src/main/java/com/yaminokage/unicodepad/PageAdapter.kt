/*
   Copyright 2018 Ryosuke839

   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
*/
package com.yaminokage.unicodepad

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.SharedPreferences
import android.content.res.Resources
import android.graphics.Typeface
import android.os.Build
import android.view.*
import android.widget.*
import android.widget.AdapterView.OnItemClickListener
import android.widget.AdapterView.OnItemLongClickListener
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager.widget.PagerAdapter
import androidx.viewpager.widget.PagerTabStrip
import androidx.viewpager.widget.ViewPager
import com.woxthebox.draglistview.DragListView
import kotlinx.coroutines.launch
import java.util.*
import kotlin.math.max
import kotlin.math.min
import androidx.core.content.edit
import androidx.core.view.updatePadding
import kotlinx.coroutines.MainScope

class PageAdapter(private val activity: UnicodeActivity, private val pref: SharedPreferences, private val edit: EditText) : PagerAdapter(), OnItemClickListener, OnItemLongClickListener {
    class DynamicDragListView(context: android.content.Context?, attrs: android.util.AttributeSet?) : DragListView(context, attrs) {
        init {
            super.onFinishInflate()
        }

        @SuppressLint("MissingSuperCall")
        override fun onFinishInflate() {
        }
    }

    private var numPage: Int
    private val layouts = arrayOfNulls<View>(MAX_VIEWS)
    private val views = arrayOfNulls<ViewGroup>(MAX_VIEWS)
    private val adapterList: ListAdapter
    private val adapterFind: FindAdapter
    private val adapterRecent: RecentAdapter
    private val adapterFavorite: FavoriteAdapter
    internal val adapterEdit: EditAdapter
    private val adapterEmoji: EmojiAdapter
    private val adapterRSIndex: RSIndexAdapter
    private val adapterSymbolTable: SymbolTableAdapter
    private val adapterFontCategory: FontCategoryAdapter
    private val adapterCustomBoard: CustomBoardAdapter
    private var adapterCharacter: CharacterAdapter? = null
    private var blist = false
    private var bfind = false
    private var brec = false
    private var bfav = false
    private var bedt = false
    private var bemoji = false
    private var brsindex = false
    private var bsym = false
    private var bfnt = false
    private var bbrd = false
    private val adapters: Array<UnicodeAdapter>
    private var recpage = -1
    private var listpage = -1
    private var page: Int
    private var tf: Typeface?
    private var locale = Locale.ROOT
    private val db: NameDatabase = NameDatabase(activity)
    val view: View?
        get() = views[page]
    val scope = MainScope()

    override fun getCount(): Int {
        return numPage
    }

    override fun getPageTitle(position: Int): CharSequence {
        return activity.resources.getString(adapters[position].name())
    }

    override fun notifyDataSetChanged() {
        numPage = TabsAdapter.getAdjustedShownCount(pref)
        assignAdaptersOrder()
        super.notifyDataSetChanged()
    }

    private fun assignAdaptersOrder() {
        val ordered = arrayOfNulls<UnicodeAdapter>(MAX_VIEWS)
        val entries = listOf(
            "rec" to (adapterRecent to 0),
            "list" to (adapterList to 1),
            "emoji" to (adapterEmoji to 2),
            "find" to (adapterFind to 3),
            "fav" to (adapterFavorite to 4),
            "edt" to (adapterEdit to 5),
            "rsindex" to (adapterRSIndex to 6),
            "sym" to (adapterSymbolTable to 7),
            "fnt" to (adapterFontCategory to 8),
            "brd" to (adapterCustomBoard to 9),
        )
        val overflow = mutableListOf<UnicodeAdapter>()
        for ((key, pair) in entries) {
            val slot = pref.getInt("ord_$key", pair.second)
            if (slot in 0 until MAX_VIEWS && ordered[slot] == null) {
                ordered[slot] = pair.first
            } else {
                overflow.add(pair.first)
            }
        }
        for (item in overflow) {
            val emptySlot = ordered.indexOfFirst { it == null }
            if (emptySlot >= 0) ordered[emptySlot] = item
        }
        for (i in 0 until MAX_VIEWS) {
            adapters[i] = ordered[i]!!
        }
        listpage = adapters.indexOf(adapterList)
        recpage = adapters.indexOf(adapterRecent)
        if (recpage >= numPage) recpage = -1
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun instantiateItem(collection: ViewGroup, position: Int): Any {
        brec = pref.getString("single_rec", "false") == "true"
        adapterRecent.single = brec
        blist = pref.getString("single_list", "false") == "true"
        adapterList.single = blist
        bfind = pref.getString("single_find", "true") == "true"
        adapterFind.single = bfind
        bfav = pref.getString("single_fav", "false") == "true"
        adapterFavorite.single = bfav
        bedt = pref.getString("single_edt", "true") == "true"
        adapterEdit.single = bedt
        bemoji = pref.getString("single_emoji", "false") == "true"
        adapterEmoji.single = bemoji
        brsindex = pref.getString("single_rsindex", "false") == "true"
        adapterRSIndex.single = brsindex
        bsym = pref.getString("single_sym", "false") == "true"
        adapterSymbolTable.single = bsym
        bfnt = pref.getString("single_fnt", "false") == "true"
        adapterFontCategory.single = bfnt
        bbrd = pref.getString("single_brd", "false") == "true"
        adapterCustomBoard.single = bbrd
        val (adapter, view) = adapters[position].let { adapter ->
            adapter.setListener(this@PageAdapter)
            adapter to if (adapter is DragListUnicodeAdapter<*> && adapter.single) {
                DynamicDragListView(activity, null).also { view ->
                    view.setLayoutManager(LinearLayoutManager(activity))
                    view.setDragListListener(adapter)
                    view.setAdapter(adapter, false)
                    view.setCanDragHorizontally(false)
                    view.setCanDragVertically(true)
                }
            } else {
                check(adapter is RecyclerView.Adapter<*>)
                RecyclerView(activity).also { view ->
                    view.adapter = adapter
                    view.layoutManager = adapter.getLayoutManager(activity, column)
                    view.adapter = adapter
                }
            }.let { view ->
                view.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                (if (view is DragListView) view.recyclerView else view).clipToPadding = false
                (if (view is DragListView) view.recyclerView else view).updatePadding(0, 0, 0, top + insetHeight + adHeight)
                views[position] = view
                view
            }
        }
        scope.launch {
            adapter.instantiate(view).also { layout ->
                val scaleDetector = ScaleGestureDetector(activity, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    override fun onScale(detector: ScaleGestureDetector): Boolean {
                        return (if (detector.scaleFactor > 1f) {
                            true
                        } else if (detector.scaleFactor < 1f) {
                            false
                        } else {
                            null
                        })?.let {
                            if (adapter.single != it) {
                                singlePrefKey(adapter)?.let { key ->
                                    pref.edit {
                                        putString(key, it.toString())
                                    }
                                    notifyDataSetChanged()
                                }
                            }
                            true
                        } ?: false
                    }
                })
                (if (view is DragListView) view.recyclerView else view).setOnTouchListener { _, event ->
                    adapter.onTouch()
                    scaleDetector.onTouchEvent(event)
                    scaleDetector.isInProgress
                }
                (layouts[position] as? LinearLayout)?.apply {
                    removeAllViews()
                    addView(layout, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                }
            }
        }
        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(ProgressBar(activity).apply {
                isIndeterminate = true
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            layouts[position] = this
            collection.addView(this, 0)
        }
    }

    override fun destroyItem(collection: ViewGroup, position: Int, view: Any) {
        collection.removeView(view as View)
        adapters[position].destroy()
        layouts[position] = null
        views[position] = null
    }

    override fun isViewFromObject(view: View, `object`: Any): Boolean {
        return view === `object`
    }

    override fun onItemClick(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
        onItemClick(parent?.adapter as? UnicodeAdapter, position, id)
    }

    fun onItemClick(adapter: UnicodeAdapter?, position: Int, id: Long) {
        if (adapter == null || id >= 0) {
            adapterRecent.add(id.toInt())
        }
        val start = edit.selectionStart
        val end = edit.selectionEnd
        if (start == -1) return
        edit.editableText.replace(min(start, end), max(start, end), if (adapter == null || id >= 0) String(Character.toChars(id.toInt())) else adapter.getItem(position))
    }

    override fun onItemLongClick(parent: AdapterView<*>, view: View, position: Int, id: Long): Boolean {
        onItemLongClick(parent.adapter as UnicodeAdapter, position)
        return true
    }

    fun onItemLongClick(adapter: UnicodeAdapter, position: Int) {
        showDesc(adapter, position, adapter)
    }

    fun showDesc(parentAdapter: UnicodeAdapter?, index: Int, ua: UnicodeAdapter) {
        activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)?.let {
            (it as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(edit.windowToken, 0)
        }
        val pager = ViewPager(activity)
        pager.addView(PagerTabStrip(activity).apply {
            id = R.id.TAB_ID
            applyYaminoKageTheme(activity)
        }, ViewPager.LayoutParams().apply {
            height = ViewGroup.LayoutParams.WRAP_CONTENT
            width = ViewGroup.LayoutParams.MATCH_PARENT
            gravity = Gravity.TOP
            isDecor = true
        })
        val adapter = CharacterAdapter(activity, ua.freeze(), tf, locale, db, adapterFavorite)
        adapterCharacter = adapter
        pager.adapter = adapter
        pager.setCurrentItem(index, false)
        pager.addOnPageChangeListener(object : ViewPager.OnPageChangeListener {
            override fun onPageScrolled(position: Int, positionOffset: Float, positionOffsetPixels: Int) {}
            override fun onPageSelected(position: Int) {
                pager.requestLayout()
            }
            override fun onPageScrollStateChanged(state: Int) {}
        })
        val layout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        layout.addView(pager, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        layout.addView(LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            if (parentAdapter === adapterRecent) addView(Button(activity, null, android.R.attr.buttonBarButtonStyle).apply {
                text = activity.getString(R.string.remrec)
                setOnClickListener {
                    adapterRecent.rem(adapter.id.toInt())
                    adapterRecent.notifyItemRemoved(adapter.index)
                }
            }, LinearLayout.LayoutParams(Resources.getSystem().displayMetrics.widthPixels / 4, ViewGroup.LayoutParams.WRAP_CONTENT))
            if (view is AbsListView && parentAdapter === adapterEdit) addView(Button(activity, null, android.R.attr.buttonBarButtonStyle).apply {
                text = activity.getString(R.string.delete)
                setOnClickListener {
                    val i = pager.currentItem
                    val s = edit.editableText.toString()
                    edit.editableText.delete(s.offsetByCodePoints(0, i), s.offsetByCodePoints(0, i + 1))
                }
            }, LinearLayout.LayoutParams(Resources.getSystem().displayMetrics.widthPixels / 4, ViewGroup.LayoutParams.WRAP_CONTENT))
            if (view is RecyclerView && parentAdapter === adapterList) addView(Button(activity, null, android.R.attr.buttonBarButtonStyle).apply {
                text = activity.getString(R.string.mark)
                setOnClickListener {
                    val edit = EditText(activity)
                    AlertDialog.Builder(activity)
                            .setTitle(R.string.mark)
                            .setView(edit)
                            .setPositiveButton(R.string.mark) { _, _ -> adapterList.mark(adapter.id.toInt(), edit.text.toString()) }
                            .create().show()
                }
            }, LinearLayout.LayoutParams(Resources.getSystem().displayMetrics.widthPixels / 4, ViewGroup.LayoutParams.WRAP_CONTENT))
            if (parentAdapter === adapterCustomBoard) addView(Button(activity, null, android.R.attr.buttonBarButtonStyle).apply {
                text = activity.getString(R.string.remrec)
                setOnClickListener {
                    adapterCustomBoard.removeAt(adapter.index)
                }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (parentAdapter === adapterCustomBoard) addView(Button(activity, null, android.R.attr.buttonBarButtonStyle).apply {
                text = activity.getString(R.string.board_rename)
                setOnClickListener {
                    adapterCustomBoard.promptRenameItem(adapter.index)
                }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (parentAdapter !== adapterCustomBoard) addView(Button(activity, null, android.R.attr.buttonBarButtonStyle).apply {
                text = activity.getString(R.string.board_add_to_board)
                setOnClickListener {
                    adapterCustomBoard.addSymbolToActiveBoard(ua.getItem(adapter.index))
                }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(Button(activity, null, android.R.attr.buttonBarButtonStyle).apply {
                text = activity.getString(R.string.find)
                isEnabled = adapter.getItemId(index) >= 0
                setOnClickListener { if (adapter.id >= 0) find(adapter.id.toInt()) }
                pager.addOnPageChangeListener(object : ViewPager.OnPageChangeListener {
                    override fun onPageScrolled(position: Int, positionOffset: Float, positionOffsetPixels: Int) {}
                    override fun onPageSelected(position: Int) {
                        isEnabled = adapter.getItemId(position) >= 0
                    }
                    override fun onPageScrollStateChanged(state: Int) {}
                })
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (view != null) {
                addView(Button(activity, null, android.R.attr.buttonBarButtonStyle).apply {
                    text = activity.getString(android.R.string.copy)
                    setOnClickListener {
                        val cm = activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText(null, ua.getItem(adapter.index)))
                        if (Build.VERSION.SDK_INT <= 32) {
                            Toast.makeText(activity, R.string.copied, Toast.LENGTH_SHORT).show()
                        }
                    }
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(Button(activity, null, android.R.attr.buttonBarButtonStyle).apply {
                    text = activity.getString(R.string.input)
                    setOnClickListener {
                        if (adapter.id >= 0) {
                            adapterRecent.add(adapter.id.toInt())
                        }
                        val start = edit.selectionStart
                        val end = edit.selectionEnd
                        if (start == -1) return@setOnClickListener
                        edit.editableText.replace(min(start, end), max(start, end), ua.getItem(adapter.index))
                    }
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        activity.setBottomSheetContent(layout, if (parentAdapter === adapterList) null else ua)
    }

    override fun setPrimaryItem(container: ViewGroup, position: Int, `object`: Any) {
        if (page == position) return
        if (page != -1) adapters[page].leave()
        adapters[position].show()
        page = position
    }

    override fun getItemPosition(`object`: Any): Int {
        return POSITION_NONE
    }

    private fun find(code: Int) {
        if (code < 0) return
        activity.setPage(listpage)
        adapterList.find(code)
    }

    private fun singlePrefKey(adapter: UnicodeAdapter): String? = when {
        adapter === adapterRecent -> "single_rec"
        adapter === adapterList -> "single_list"
        adapter === adapterFind -> "single_find"
        adapter === adapterFavorite -> "single_fav"
        adapter === adapterEdit -> "single_edt"
        adapter === adapterEmoji -> "single_emoji"
        adapter === adapterRSIndex -> "single_rsindex"
        adapter === adapterSymbolTable -> "single_sym"
        adapter === adapterFontCategory -> "single_fnt"
        adapter === adapterCustomBoard -> "single_brd"
        else -> null
    }

    fun save(edit: SharedPreferences.Editor) {
        adapterList.save(edit)
        adapterFind.save(edit)
        adapterRecent.save(edit)
        adapterFavorite.save(edit)
        adapterEdit.save(edit)
        adapterEmoji.save(edit)
        adapterRSIndex.save(edit)
        adapterSymbolTable.save(edit)
        adapterFontCategory.save(edit)
        adapterCustomBoard.save(edit)
    }

    fun setTypeface(tf: Typeface?, locale: Locale) {
        this.tf = tf
        this.locale = locale
        adapterList.setTypeface(tf, locale)
        adapterFind.setTypeface(tf, locale)
        adapterRecent.setTypeface(tf, locale)
        adapterFavorite.setTypeface(tf, locale)
        adapterEdit.setTypeface(tf, locale)
        adapterEmoji.setTypeface(tf, locale)
        adapterRSIndex.setTypeface(tf, locale)
        adapterSymbolTable.setTypeface(tf, locale)
        adapterFontCategory.setTypeface(tf, locale)
        adapterCustomBoard.setTypeface(tf, locale)
        adapterCharacter?.setTypeface(tf, locale)
    }

    private var adHeight = 0
    fun onAdHeightChanged(height: Int) {
        adHeight = height
        views.forEach { view ->
            (if (view is DragListView) view.recyclerView else view)?.updatePadding(0, 0, 0, top + insetHeight + adHeight)
        }
    }

    private var insetHeight = 0
    fun onInsetChanged(bottom: Int) {
        insetHeight = bottom
        views.forEach { view ->
            (if (view is DragListView) view.recyclerView else view)?.updatePadding(0, 0, 0, top + insetHeight + adHeight)
        }
    }

    private var top = 0
    fun onSizeChanged(top: Int) {
        this.top = top
        views.forEach { view ->
            (if (view is DragListView) view.recyclerView else view)?.updatePadding(0, 0, 0, top + insetHeight + adHeight)
        }
    }

    companion object {
        var column = 8
        private const val MAX_VIEWS: Int = 10
    }

    init {
        numPage = TabsAdapter.getAdjustedShownCount(pref)
        adapterList = ListAdapter(activity, pref, db, blist)
        adapterFind = FindAdapter(activity, pref, db, bfind)
        adapterRecent = RecentAdapter(activity, pref, db, brec)
        adapterFavorite = FavoriteAdapter(activity, pref, db, bfav)
        adapterEdit = EditAdapter(activity, pref, db, bedt, edit)
        adapterEmoji = EmojiAdapter(activity, pref, db, bemoji)
        adapterRSIndex = RSIndexAdapter(activity, pref, db, brsindex)
        adapterSymbolTable = SymbolTableAdapter(activity, pref, db, bsym)
        adapterFontCategory = FontCategoryAdapter(activity, pref, db, bfnt)
        adapterCustomBoard = CustomBoardAdapter(activity, pref, db, bbrd)
        this.adapters = Array(MAX_VIEWS) { adapterList }
        assignAdaptersOrder()
        page = -1
        tf = null
    }
}