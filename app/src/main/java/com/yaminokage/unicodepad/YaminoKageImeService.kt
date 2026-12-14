package com.yaminokage.unicodepad

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.preference.PreferenceManager

/**
 * YaminoKage Fancy Text Keyboard (InputMethodService).
 * Converts typed ASCII characters into the selected Unicode font style in real time,
 * supports prefix/suffix decorations (live wrap buffer or direct wrap/insert),
 * and provides a quick Symbols/Favorites drawer.
 */
class YaminoKageImeService : InputMethodService() {

    private enum class KeyboardPage { LETTERS, SYMBOLS, QUICK_GLYPHS }

    private lateinit var pref: SharedPreferences
    private val mainHandler = Handler(Looper.getMainLooper())

    private var activeStyleId: String = "bold"
    private var activeDecorationId: String = "none"
    private var customPrefix: String = ""
    private var customSuffix: String = ""
    private var wrapMode: Boolean = false
    private var currentPage: KeyboardPage = KeyboardPage.LETTERS
    private var shiftOn: Boolean = false
    private var capsLock: Boolean = false
    private var lastShiftTapMs: Long = 0L

    private val wrapBuffer = StringBuilder()

    private var rootLayout: LinearLayout? = null
    private var wrapBar: LinearLayout? = null
    private var wrapPreviewText: TextView? = null
    private var decorActionBar: LinearLayout? = null
    private var decorPrefixBtn: TextView? = null
    private var decorSuffixBtn: TextView? = null
    private var wrapToggleChip: TextView? = null
    private var symToggleChip: TextView? = null
    private var styleChipViews = mutableMapOf<String, TextView>()
    private var decorChipViews = mutableMapOf<String, TextView>()
    private var decorScrollView: HorizontalScrollView? = null
    private var decorChipRow: LinearLayout? = null
    private var keyAreaContainer: LinearLayout? = null
    private var letterKeyButtons = mutableListOf<Pair<Char, TextView>>()
    private var shiftKeyButton: TextView? = null
    private var spaceKeyButton: TextView? = null
    private var enterKeyButton: TextView? = null

    private var backspaceRunnable: Runnable? = null

    private val bgPrimary by lazy { ContextCompat.getColor(this, R.color.yk_bg_primary) }
    private val bgSurface by lazy { ContextCompat.getColor(this, R.color.yk_bg_surface) }
    private val bgElevated by lazy { ContextCompat.getColor(this, R.color.yk_bg_elevated) }
    private val goldPrimary by lazy { ContextCompat.getColor(this, R.color.yk_gold_primary) }
    private val goldBright by lazy { ContextCompat.getColor(this, R.color.yk_gold_bright) }
    private val textPrimary by lazy { ContextCompat.getColor(this, R.color.yk_text_primary) }
    private val textSecondary by lazy { ContextCompat.getColor(this, R.color.yk_text_secondary) }

    override fun onCreate() {
        super.onCreate()
        pref = PreferenceManager.getDefaultSharedPreferences(this)
        loadPreferences()
    }

    private fun loadPreferences() {
        activeStyleId = pref.getString(PREF_IME_STYLE, "bold") ?: "bold"
        activeDecorationId = pref.getString(PREF_IME_DECORATION, "none") ?: "none"
        customPrefix = pref.getString(PREF_CUSTOM_PREFIX, "") ?: ""
        customSuffix = pref.getString(PREF_CUSTOM_SUFFIX, "") ?: ""
        wrapMode = pref.getBoolean(PREF_IME_WRAP, false)
    }

    override fun onCreateInputView(): View {
        loadPreferences()
        val density = resources.displayMetrics.density
        val pad = (6 * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgPrimary)
            setPadding(0, pad, 0, pad)
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.updatePadding(left = insets.left, right = insets.right, bottom = pad + insets.bottom)
            windowInsets
        }
        rootLayout = root

        root.addView(buildToolbarRow(density))
        root.addView(buildStyleStrip(density))
        root.addView(buildDecorationStrip(density))
        root.addView(buildDecorationActionBar(density))
        root.addView(buildWrapBufferBar(density))

        val keyArea = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((3 * density).toInt(), (4 * density).toInt(), (3 * density).toInt(), 0)
        }
        keyAreaContainer = keyArea
        root.addView(keyArea, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        rebuildKeyArea()
        updateWrapBarState()
        updateDecorActionBarState()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        loadPreferences()
        rebuildDecorationChips()
        refreshChipSelections()
        updateWrapBarState()
        updateDecorActionBarState()
        updateLetterKeyLabels()
        updateEnterKeyLabel(info)
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        stopBackspaceRepeat()
        super.onFinishInputView(finishingInput)
    }

    private fun buildToolbarRow(density: Float): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((6 * density).toInt(), 0, (6 * density).toInt(), (4 * density).toInt())
        }

        val wrapChip = createImeChip(getString(R.string.ime_wrap_mode), wrapMode).apply {
            setOnClickListener {
                wrapMode = !wrapMode
                pref.edit { putBoolean(PREF_IME_WRAP, wrapMode) }
                styleImeChip(this, wrapMode)
                updateWrapBarState()
                updateDecorActionBarState()
            }
        }
        wrapToggleChip = wrapChip

        val symChip = createImeChip(getString(R.string.ime_sym_drawer), currentPage == KeyboardPage.QUICK_GLYPHS).apply {
            setOnClickListener {
                currentPage = if (currentPage == KeyboardPage.QUICK_GLYPHS) {
                    KeyboardPage.LETTERS
                } else {
                    KeyboardPage.QUICK_GLYPHS
                }
                styleImeChip(this, currentPage == KeyboardPage.QUICK_GLYPHS)
                rebuildKeyArea()
            }
        }
        symToggleChip = symChip

        val styleSelectionBtn = createImeChip(getString(R.string.ime_style_selection), false).apply {
            setOnClickListener { convertSelectionOrClipboard() }
        }

        val appBtn = createImeChip("⚙", false).apply {
            setOnClickListener {
                val intent = Intent(this@YaminoKageImeService, SettingActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            }
        }

        val pickerBtn = createImeChip("⌨", false).apply {
            setOnClickListener {
                (getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
                    ?.showInputMethodPicker()
            }
        }

        row.addView(wrapChip)
        row.addView(symChip)
        row.addView(styleSelectionBtn)
        row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        row.addView(appBtn)
        row.addView(pickerBtn)
        return row
    }

    private fun buildStyleStrip(density: Float): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding((6 * density).toInt(), (2 * density).toInt(), (6 * density).toInt(), (2 * density).toInt())
        }
        styleChipViews.clear()
        for (style in FancyStyleEngine.styles) {
            val chip = createImeChip(style.preview, style.id == activeStyleId).apply {
                setOnClickListener {
                    activeStyleId = style.id
                    pref.edit { putString(PREF_IME_STYLE, activeStyleId) }
                    refreshChipSelections()
                    updateLetterKeyLabels()
                    updateSpaceKeyLabel()
                    updateWrapBarState()
                }
            }
            styleChipViews[style.id] = chip
            row.addView(chip)
        }
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        }
    }

    private fun buildDecorationStrip(density: Float): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding((6 * density).toInt(), (2 * density).toInt(), (6 * density).toInt(), (4 * density).toInt())
        }
        decorChipRow = row
        rebuildDecorationChips()
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            decorScrollView = this
            addView(row)
        }
    }

    private fun rebuildDecorationChips() {
        val row = decorChipRow ?: return
        row.removeAllViews()
        decorChipViews.clear()

        for (preset in FancyStyleEngine.decorations) {
            val chip = createImeChip(preset.label, preset.id == activeDecorationId).apply {
                setOnClickListener { onDecorationSelected(preset.id) }
            }
            decorChipViews[preset.id] = chip
            row.addView(chip)
        }
        if (customPrefix.isNotEmpty() || customSuffix.isNotEmpty()) {
            val label = "${customPrefix.trim()} ★ ${customSuffix.trim()}".trim()
            val chip = createImeChip(label.ifEmpty { "Custom" }, activeDecorationId == "custom").apply {
                setOnClickListener { onDecorationSelected("custom") }
            }
            decorChipViews["custom"] = chip
            row.addView(chip)
        }
    }

    private fun onDecorationSelected(decorationId: String) {
        activeDecorationId = decorationId
        pref.edit { putString(PREF_IME_DECORATION, activeDecorationId) }
        refreshChipSelections()
        updateWrapBarState()
        updateDecorActionBarState()

        if (!wrapMode && decorationId != "none") {
            val ic = currentInputConnection ?: return
            val selected = ic.getSelectedText(0)?.toString()
            if (!selected.isNullOrEmpty()) {
                val converted = FancyStyleEngine.convertText(
                    selected, activeStyleId, activeDecorationId, customPrefix, customSuffix
                )
                ic.commitText(converted, 1)
            }
        }
    }

    private fun buildDecorationActionBar(density: Float): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(bgSurface)
            setPadding((8 * density).toInt(), (4 * density).toInt(), (8 * density).toInt(), (4 * density).toInt())
        }
        val prefixBtn = createImeChip("", false).apply {
            setOnClickListener {
                val (p, _) = currentPrefixSuffix()
                if (p.isNotEmpty()) currentInputConnection?.commitText(p, 1)
            }
        }
        val suffixBtn = createImeChip("", false).apply {
            setOnClickListener {
                val (_, s) = currentPrefixSuffix()
                if (s.isNotEmpty()) currentInputConnection?.commitText(s, 1)
            }
        }
        val wrapBoxBtn = createImeChip(getString(R.string.ime_open_wrap_box), false).apply {
            setOnClickListener {
                wrapMode = true
                pref.edit { putBoolean(PREF_IME_WRAP, true) }
                wrapToggleChip?.let { styleImeChip(it, true) }
                updateWrapBarState()
                updateDecorActionBarState()
            }
        }
        decorPrefixBtn = prefixBtn
        decorSuffixBtn = suffixBtn
        bar.addView(prefixBtn)
        bar.addView(suffixBtn)
        bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(wrapBoxBtn)
        decorActionBar = bar
        return bar
    }

    private fun buildWrapBufferBar(density: Float): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(bgSurface)
            setPadding((8 * density).toInt(), (6 * density).toInt(), (8 * density).toInt(), (6 * density).toInt())
        }
        val preview = TextView(this).apply {
            setTextColor(goldBright)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.START
        }
        wrapPreviewText = preview

        val clearBtn = createImeChip(getString(android.R.string.cancel), false).apply {
            setOnClickListener {
                wrapBuffer.setLength(0)
                updateWrapBarState()
            }
        }
        val insertBtn = createImeChip(getString(R.string.ime_insert_decorated), true).apply {
            setOnClickListener { commitWrapBuffer() }
        }

        bar.addView(preview, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(clearBtn)
        bar.addView(insertBtn)
        wrapBar = bar
        return bar
    }

    private fun currentPrefixSuffix(): Pair<String, String> {
        if (activeDecorationId == "none") return "" to ""
        if (activeDecorationId == "custom") return customPrefix to customSuffix
        val preset = FancyStyleEngine.findDecoration(activeDecorationId)
        return preset.prefix to preset.suffix
    }

    private fun updateDecorActionBarState() {
        val bar = decorActionBar ?: return
        val (p, s) = currentPrefixSuffix()
        if (wrapMode || (p.isEmpty() && s.isEmpty())) {
            bar.visibility = View.GONE
            return
        }
        bar.visibility = View.VISIBLE
        decorPrefixBtn?.text = getString(R.string.ime_prefix_btn, p.trim())
        decorSuffixBtn?.text = getString(R.string.ime_suffix_btn, s.trim())
    }

    private fun updateWrapBarState() {
        val bar = wrapBar ?: return
        if (!wrapMode) {
            bar.visibility = View.GONE
            return
        }
        bar.visibility = View.VISIBLE
        val preview = if (wrapBuffer.isEmpty()) {
            FancyStyleEngine.applyDecoration(
                FancyStyleEngine.convertText("Type here", activeStyleId),
                activeDecorationId,
                customPrefix,
                customSuffix,
            )
        } else {
            FancyStyleEngine.convertText(
                wrapBuffer.toString(),
                activeStyleId,
                activeDecorationId,
                customPrefix,
                customSuffix,
            )
        }
        wrapPreviewText?.text = preview
    }

    private fun commitWrapBuffer() {
        val raw = wrapBuffer.toString()
        if (raw.isEmpty()) {
            val (p, s) = currentPrefixSuffix()
            val emptyDecor = "$p$s"
            if (emptyDecor.isNotEmpty()) {
                currentInputConnection?.commitText(emptyDecor, 1)
            }
            return
        }
        val output = FancyStyleEngine.convertText(
            raw,
            activeStyleId,
            activeDecorationId,
            customPrefix,
            customSuffix,
        )
        currentInputConnection?.commitText(output, 1)
        wrapBuffer.setLength(0)
        updateWrapBarState()
    }

    private fun convertSelectionOrClipboard() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)?.toString()
        val source = if (!selected.isNullOrEmpty()) {
            selected
        } else {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
        }
        if (source.isNullOrEmpty()) return
        val converted = FancyStyleEngine.convertText(
            source, activeStyleId, activeDecorationId, customPrefix, customSuffix
        )
        ic.commitText(converted, 1)
    }

    private fun refreshChipSelections() {
        styleChipViews.forEach { (id, chip) ->
            styleImeChip(chip, id == activeStyleId)
        }
        decorChipViews.forEach { (id, chip) ->
            styleImeChip(chip, id == activeDecorationId)
        }
        wrapToggleChip?.let { styleImeChip(it, wrapMode) }
        symToggleChip?.let { styleImeChip(it, currentPage == KeyboardPage.QUICK_GLYPHS) }
    }

    private fun rebuildKeyArea() {
        val container = keyAreaContainer ?: return
        container.removeAllViews()
        letterKeyButtons.clear()
        shiftKeyButton = null
        spaceKeyButton = null
        enterKeyButton = null

        when (currentPage) {
            KeyboardPage.LETTERS -> buildLettersPage(container)
            KeyboardPage.SYMBOLS -> buildSymbolsPage(container)
            KeyboardPage.QUICK_GLYPHS -> buildQuickGlyphsPage(container)
        }
        updateEnterKeyLabel(currentInputEditorInfo)
    }

    private fun buildLettersPage(container: LinearLayout) {
        val density = resources.displayMetrics.density
        val rowHeight = (44 * density).toInt()

        // Number row
        container.addView(buildCharRow("1234567890".toList(), density, rowHeight))
        // QWERTY row 1
        container.addView(buildCharRow("qwertyuiop".toList(), density, rowHeight))
        // QWERTY row 2 (slightly indented)
        container.addView(buildCharRow("asdfghjkl".toList(), density, rowHeight, horizontalMarginDp = 16))

        // Row 3: Shift + zxcvbnm + Backspace
        val row3 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val shiftBtn = createKeyView(if (capsLock) "⇪" else "⇧", isFunction = true, weight = 1.4f, heightPx = rowHeight) {
            onShiftPressed()
        }
        shiftKeyButton = shiftBtn
        row3.addView(shiftBtn)
        for (ch in "zxcvbnm") {
            val btn = createLetterKey(ch, weight = 1f, heightPx = rowHeight)
            row3.addView(btn)
        }
        row3.addView(createBackspaceKey(weight = 1.4f, heightPx = rowHeight))
        container.addView(row3)

        // Row 4: ?123, comma, Space, period, Enter
        val row4 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row4.addView(createKeyView("?123", isFunction = true, weight = 1.4f, heightPx = rowHeight) {
            currentPage = KeyboardPage.SYMBOLS
            rebuildKeyArea()
        })
        row4.addView(createKeyView(",", isFunction = false, weight = 1f, heightPx = rowHeight) {
            commitCharacter(',')
        })
        val spaceBtn = createKeyView(FancyStyleEngine.findStyle(activeStyleId).preview, isFunction = false, weight = 4.6f, heightPx = rowHeight) {
            commitCharacter(' ')
        }
        spaceKeyButton = spaceBtn
        row4.addView(spaceBtn)
        row4.addView(createKeyView(".", isFunction = false, weight = 1f, heightPx = rowHeight) {
            commitCharacter('.')
        })
        val enterBtn = createKeyView("↵", isFunction = true, weight = 1.6f, heightPx = rowHeight, isGoldPrimary = true) {
            handleEnterKey()
        }
        enterKeyButton = enterBtn
        row4.addView(enterBtn)
        container.addView(row4)

        updateLetterKeyLabels()
    }

    private fun buildSymbolsPage(container: LinearLayout) {
        val density = resources.displayMetrics.density
        val rowHeight = (44 * density).toInt()

        container.addView(buildCharRow("1234567890".toList(), density, rowHeight))
        container.addView(buildCharRow("@#\$_&-+()/".toList(), density, rowHeight))

        val row3 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        for (ch in "*\"':;!?~") {
            row3.addView(createKeyView(ch.toString(), isFunction = false, weight = 1f, heightPx = rowHeight) {
                commitCharacter(ch)
            })
        }
        row3.addView(createBackspaceKey(weight = 1.4f, heightPx = rowHeight))
        container.addView(row3)

        val row4 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row4.addView(createKeyView("ABC", isFunction = true, weight = 1.4f, heightPx = rowHeight) {
            currentPage = KeyboardPage.LETTERS
            rebuildKeyArea()
        })
        row4.addView(createKeyView("★", isFunction = true, weight = 1f, heightPx = rowHeight) {
            currentPage = KeyboardPage.QUICK_GLYPHS
            symToggleChip?.let { styleImeChip(it, true) }
            rebuildKeyArea()
        })
        val spaceBtn = createKeyView(FancyStyleEngine.findStyle(activeStyleId).preview, isFunction = false, weight = 4.6f, heightPx = rowHeight) {
            commitCharacter(' ')
        }
        spaceKeyButton = spaceBtn
        row4.addView(spaceBtn)
        row4.addView(createKeyView("=", isFunction = false, weight = 1f, heightPx = rowHeight) {
            commitCharacter('=')
        })
        val enterBtn = createKeyView("↵", isFunction = true, weight = 1.6f, heightPx = rowHeight, isGoldPrimary = true) {
            handleEnterKey()
        }
        enterKeyButton = enterBtn
        row4.addView(enterBtn)
        container.addView(row4)
    }

    private fun buildQuickGlyphsPage(container: LinearLayout) {
        val density = resources.displayMetrics.density
        val heightPx = (180 * density).toInt()

        val glyphs = collectQuickGlyphs()
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heightPx)
        }
        val cols = 6
        val grid = GridLayout(this).apply {
            columnCount = cols
        }
        for (glyph in glyphs) {
            val isWide = glyph.codePointCount(0, glyph.length) > 2
            val btn = TextView(this).apply {
                text = glyph
                gravity = Gravity.CENTER
                setTextColor(textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isWide) 13f else 17f)
                background = buildKeyDrawable(isFunction = false, isGoldPrimary = false)
                setPadding((6 * density).toInt(), (10 * density).toInt(), (6 * density).toInt(), (10 * density).toInt())
                setOnClickListener { v ->
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    commitRawText(glyph)
                }
            }
            val span = if (isWide) 2 else 1
            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = ViewGroup.LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, span, span.toFloat())
                val m = (2 * density).toInt()
                setMargins(m, m, m, m)
            }
            grid.addView(btn, params)
        }
        scroll.addView(grid)
        container.addView(scroll)

        // Bottom control bar for glyph drawer
        val rowHeight = (40 * density).toInt()
        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        bottomRow.addView(createKeyView("ABC", isFunction = true, weight = 1.4f, heightPx = rowHeight) {
            currentPage = KeyboardPage.LETTERS
            symToggleChip?.let { styleImeChip(it, false) }
            rebuildKeyArea()
        })
        bottomRow.addView(createKeyView("Space", isFunction = false, weight = 3f, heightPx = rowHeight) {
            commitCharacter(' ')
        })
        bottomRow.addView(createBackspaceKey(weight = 1.4f, heightPx = rowHeight))
        val enterBtn = createKeyView("↵", isFunction = true, weight = 1.4f, heightPx = rowHeight, isGoldPrimary = true) {
            handleEnterKey()
        }
        enterKeyButton = enterBtn
        bottomRow.addView(enterBtn)
        container.addView(bottomRow)
    }

    private fun collectQuickGlyphs(): List<String> {
        val result = LinkedHashSet<String>()
        // User Custom Boards first
        val boardData = CustomBoardRepository.load(this, forceReload = true)
        for (board in boardData.boards) {
            for (entry in board.entries) {
                if (entry.text.isNotEmpty()) result.add(entry.text)
            }
        }
        // User Favorites
        val fav = pref.getString("fav", "") ?: ""
        var idx = 0
        while (idx < fav.length) {
            val cp = fav.codePointAt(idx)
            result.add(String(Character.toChars(cp)))
            idx += Character.charCount(cp)
        }
        // Curated CharacterTableRepository items (Symbols, Arrows, Decorative, Kaomoji)
        val categories = CharacterTableRepository.load(this)
        for (cat in categories) {
            for (group in cat.groups) {
                for (item in group.items) {
                    result.add(item)
                    if (result.size >= 120) return result.toList()
                }
            }
        }
        return result.toList()
    }

    private fun buildCharRow(
        chars: List<Char>,
        density: Float,
        rowHeight: Int,
        horizontalMarginDp: Int = 0,
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val side = (horizontalMarginDp * density).toInt()
            setPadding(side, 0, side, 0)
        }
        for (ch in chars) {
            row.addView(createLetterKey(ch, weight = 1f, heightPx = rowHeight))
        }
        return row
    }

    private fun createLetterKey(baseChar: Char, weight: Float, heightPx: Int): TextView {
        val tv = createKeyView(baseChar.toString(), isFunction = false, weight = weight, heightPx = heightPx) {
            val ch = if (baseChar in 'a'..'z' && (shiftOn || capsLock)) baseChar.uppercaseChar() else baseChar
            commitCharacter(ch)
            if (shiftOn && !capsLock && baseChar in 'a'..'z') {
                shiftOn = false
                updateLetterKeyLabels()
            }
        }
        letterKeyButtons.add(baseChar to tv)
        return tv
    }

    private fun createKeyView(
        label: String,
        isFunction: Boolean,
        weight: Float,
        heightPx: Int,
        isGoldPrimary: Boolean = false,
        onClick: () -> Unit,
    ): TextView {
        val density = resources.displayMetrics.density
        val margin = (2 * density).toInt()
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            isSingleLine = true
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (label.length > 2) 13f else 18f)
            setTextColor(if (isGoldPrimary) bgPrimary else textPrimary)
            setTypeface(null, if (isGoldPrimary) Typeface.BOLD else Typeface.NORMAL)
            background = buildKeyDrawable(isFunction, isGoldPrimary)
            layoutParams = LinearLayout.LayoutParams(0, heightPx, weight).apply {
                setMargins(margin, margin, margin, margin)
            }
            setOnClickListener { v ->
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createBackspaceKey(weight: Float, heightPx: Int): TextView {
        val key = createKeyView("⌫", isFunction = true, weight = weight, heightPx = heightPx) {}
        key.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    handleBackspace()
                    startBackspaceRepeat()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    stopBackspaceRepeat()
                    true
                }
                else -> false
            }
        }
        return key
    }

    private fun startBackspaceRepeat() {
        stopBackspaceRepeat()
        val r = object : Runnable {
            override fun run() {
                handleBackspace()
                mainHandler.postDelayed(this, 65L)
            }
        }
        backspaceRunnable = r
        mainHandler.postDelayed(r, 400L)
    }

    private fun stopBackspaceRepeat() {
        backspaceRunnable?.let { mainHandler.removeCallbacks(it) }
        backspaceRunnable = null
    }

    private fun onShiftPressed() {
        val now = System.currentTimeMillis()
        if (capsLock) {
            capsLock = false
            shiftOn = false
        } else if (shiftOn && now - lastShiftTapMs < 350L) {
            capsLock = true
            shiftOn = true
        } else {
            shiftOn = !shiftOn
        }
        lastShiftTapMs = now
        updateLetterKeyLabels()
    }

    private fun updateLetterKeyLabels() {
        val upper = shiftOn || capsLock
        for ((baseChar, tv) in letterKeyButtons) {
            val ch = if (baseChar in 'a'..'z' && upper) baseChar.uppercaseChar() else baseChar
            tv.text = FancyStyleEngine.convertChar(ch, activeStyleId)
        }
        shiftKeyButton?.apply {
            text = if (capsLock) "⇪" else "⇧"
            setTextColor(if (upper) goldBright else textPrimary)
        }
    }

    private fun updateSpaceKeyLabel() {
        spaceKeyButton?.text = FancyStyleEngine.findStyle(activeStyleId).preview
    }

    private fun updateEnterKeyLabel(info: EditorInfo?) {
        val btn = enterKeyButton ?: return
        val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        btn.text = when (action) {
            EditorInfo.IME_ACTION_GO -> "Go"
            EditorInfo.IME_ACTION_SEARCH -> "Search"
            EditorInfo.IME_ACTION_SEND -> "Send"
            EditorInfo.IME_ACTION_NEXT -> "Next"
            EditorInfo.IME_ACTION_DONE -> "Done"
            else -> "↵"
        }
    }

    private fun commitCharacter(ch: Char) {
        if (wrapMode) {
            wrapBuffer.append(ch)
            updateWrapBarState()
            return
        }
        val converted = FancyStyleEngine.convertChar(ch, activeStyleId)
        currentInputConnection?.commitText(converted, 1)
    }

    private fun commitRawText(text: String) {
        if (wrapMode) {
            wrapBuffer.append(text)
            updateWrapBarState()
            return
        }
        currentInputConnection?.commitText(text, 1)
    }

    private fun handleBackspace() {
        if (wrapMode) {
            if (wrapBuffer.isNotEmpty()) {
                val len = wrapBuffer.length
                val deleteCount = if (len >= 2 && Character.isSurrogatePair(wrapBuffer[len - 2], wrapBuffer[len - 1])) 2 else 1
                wrapBuffer.delete(len - deleteCount, len)
                updateWrapBarState()
            }
            return
        }
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
            return
        }
        deleteCodePointBeforeCursor(ic)
    }

    private fun deleteCodePointBeforeCursor(ic: InputConnection) {
        val before = ic.getTextBeforeCursor(2, 0)
        if (before.isNullOrEmpty()) {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            ic.deleteSurroundingTextInCodePoints(1, 0)
        } else {
            val count = if (before.length >= 2 && Character.isSurrogatePair(before[before.length - 2], before[before.length - 1])) 2 else 1
            ic.deleteSurroundingText(count, 0)
        }
    }

    private fun handleEnterKey() {
        if (wrapMode && wrapBuffer.isNotEmpty()) {
            commitWrapBuffer()
            return
        }
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo
        val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val multiLine = info != null && (info.inputType and android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        if (!multiLine && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action)
        } else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }

    private fun createImeChip(label: String, selected: Boolean): TextView {
        val density = resources.displayMetrics.density
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding((10 * density).toInt(), (5 * density).toInt(), (10 * density).toInt(), (5 * density).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                val m = (3 * density).toInt()
                setMargins(m, 0, m, 0)
            }
            styleImeChip(this, selected)
        }
    }

    private fun styleImeChip(view: TextView, selected: Boolean) {
        val density = resources.displayMetrics.density
        val bg = GradientDrawable().apply {
            cornerRadius = 14 * density
            if (selected) {
                setColor(ColorUtils.setAlphaComponent(goldPrimary, 52))
                setStroke((1.5f * density).toInt().coerceAtLeast(1), goldPrimary)
            } else {
                setColor(bgSurface)
                setStroke((1 * density).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(textSecondary, 55))
            }
        }
        view.background = bg
        view.setTextColor(if (selected) goldBright else textPrimary)
        view.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun buildKeyDrawable(isFunction: Boolean, isGoldPrimary: Boolean): StateListDrawable {
        val density = resources.displayMetrics.density
        val radius = 8 * density
        val normalColor = when {
            isGoldPrimary -> goldPrimary
            isFunction -> bgElevated
            else -> bgSurface
        }
        val pressedColor = when {
            isGoldPrimary -> goldBright
            else -> ColorUtils.setAlphaComponent(goldPrimary, 90)
        }
        val strokeColor = if (isGoldPrimary) goldBright else ColorUtils.setAlphaComponent(goldPrimary, 45)

        val normal = GradientDrawable().apply {
            cornerRadius = radius
            setColor(normalColor)
            setStroke((1 * density).toInt().coerceAtLeast(1), strokeColor)
        }
        val pressed = GradientDrawable().apply {
            cornerRadius = radius
            setColor(pressedColor)
            setStroke((1.5f * density).toInt().coerceAtLeast(1), goldBright)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(intArrayOf(), normal)
        }
    }

    companion object {
        const val PREF_IME_STYLE = "ime_fancy_style"
        const val PREF_IME_DECORATION = "ime_fancy_decoration"
        const val PREF_IME_WRAP = "ime_fancy_wrap"
        const val PREF_CUSTOM_PREFIX = "ime_custom_prefix"
        const val PREF_CUSTOM_SUFFIX = "ime_custom_suffix"
    }
}
