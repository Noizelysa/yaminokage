package com.yaminokage.unicodepad

/**
 * Converts plain ASCII text (A-Z, a-z, 0-9) into Unicode font styles and applies
 * optional prefix/suffix decorations for the Fancy Text Keyboard and previews.
 */
object FancyStyleEngine {

    data class FancyStyle(
        val id: String,
        val name: String,
        val preview: String,
        val upper: List<String>,
        val lower: List<String>,
        val digits: List<String> = emptyList(),
        val reverseText: Boolean = false,
    )

    data class DecorationPreset(
        val id: String,
        val label: String,
        val prefix: String,
        val suffix: String,
    )

    private const val UPPER_AZ = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val LOWER_AZ = "abcdefghijklmnopqrstuvwxyz"
    private const val DIGITS_09 = "0123456789"

    private fun rangeStrings(startCodePoint: Int, count: Int, overrides: Map<Int, String> = emptyMap()): List<String> {
        return List(count) { i ->
            overrides[i] ?: String(Character.toChars(startCodePoint + i))
        }
    }

    val styles: List<FancyStyle> = listOf(
        FancyStyle(
            id = "normal",
            name = "Normal",
            preview = "Normal",
            upper = UPPER_AZ.map { it.toString() },
            lower = LOWER_AZ.map { it.toString() },
            digits = DIGITS_09.map { it.toString() },
        ),
        FancyStyle(
            id = "bold",
            name = "Bold",
            preview = "𝐁𝐨𝐥𝐝",
            upper = rangeStrings(0x1D400, 26),
            lower = rangeStrings(0x1D41A, 26),
            digits = rangeStrings(0x1D7CE, 10),
        ),
        FancyStyle(
            id = "italic",
            name = "Italic",
            preview = "𝐼𝑡𝑎𝑙𝑖𝑐",
            upper = rangeStrings(0x1D434, 26),
            lower = rangeStrings(0x1D44E, 26, mapOf(7 to "\u210E")), // h -> ℎ
        ),
        FancyStyle(
            id = "bold_italic",
            name = "Bold Italic",
            preview = "𝑩𝒐𝒍𝒅 𝑰𝒕",
            upper = rangeStrings(0x1D468, 26),
            lower = rangeStrings(0x1D482, 26),
        ),
        FancyStyle(
            id = "script",
            name = "Script",
            preview = "𝒮𝒸𝓇𝒾𝓅𝓉",
            upper = rangeStrings(
                0x1D49C, 26,
                mapOf(
                    1 to "ℬ", 4 to "ℰ", 5 to "ℱ", 7 to "ℋ",
                    8 to "ℐ", 11 to "ℒ", 12 to "ℳ", 17 to "ℛ"
                )
            ),
            lower = rangeStrings(
                0x1D4B6, 26,
                mapOf(4 to "ℯ", 6 to "ℊ", 14 to "ℴ")
            ),
        ),
        FancyStyle(
            id = "bold_script",
            name = "Bold Script",
            preview = "𝓑𝓸𝓵𝓭 𝓢𝓬",
            upper = rangeStrings(0x1D4D0, 26),
            lower = rangeStrings(0x1D4EA, 26),
        ),
        FancyStyle(
            id = "fraktur",
            name = "Fraktur",
            preview = "𝔉𝔯𝔞𝔨𝔱𝔲𝔯",
            upper = rangeStrings(
                0x1D504, 26,
                mapOf(2 to "ℭ", 7 to "ℌ", 8 to "ℑ", 17 to "ℜ", 25 to "ℨ")
            ),
            lower = rangeStrings(0x1D51E, 26),
        ),
        FancyStyle(
            id = "bold_fraktur",
            name = "Bold Fraktur",
            preview = "𝕭𝖔𝖑𝖉 𝕱",
            upper = rangeStrings(0x1D56C, 26),
            lower = rangeStrings(0x1D586, 26),
        ),
        FancyStyle(
            id = "double_struck",
            name = "Double-Struck",
            preview = "𝔻𝕠𝕦𝕓𝕝𝕖",
            upper = rangeStrings(
                0x1D538, 26,
                mapOf(2 to "ℂ", 7 to "ℍ", 13 to "ℕ", 15 to "ℙ", 16 to "ℚ", 17 to "ℝ", 25 to "ℤ")
            ),
            lower = rangeStrings(0x1D552, 26),
            digits = rangeStrings(0x1D7D8, 10),
        ),
        FancyStyle(
            id = "sans",
            name = "Sans-Serif",
            preview = "𝖲𝖺𝗇𝗌",
            upper = rangeStrings(0x1D5A0, 26),
            lower = rangeStrings(0x1D5BA, 26),
            digits = rangeStrings(0x1D7E2, 10),
        ),
        FancyStyle(
            id = "sans_bold",
            name = "Sans Bold",
            preview = "𝗦𝗮𝗻𝘀 𝗕",
            upper = rangeStrings(0x1D5D4, 26),
            lower = rangeStrings(0x1D5EE, 26),
            digits = rangeStrings(0x1D7EC, 10),
        ),
        FancyStyle(
            id = "sans_italic",
            name = "Sans Italic",
            preview = "𝘚𝘢𝘯𝘴 𝘐",
            upper = rangeStrings(0x1D608, 26),
            lower = rangeStrings(0x1D622, 26),
        ),
        FancyStyle(
            id = "sans_bold_italic",
            name = "Sans Bold Italic",
            preview = "𝙎𝙖𝙣𝙨 𝘽𝙄",
            upper = rangeStrings(0x1D63C, 26),
            lower = rangeStrings(0x1D656, 26),
        ),
        FancyStyle(
            id = "monospace",
            name = "Monospace",
            preview = "𝙼𝚘𝚗𝚘",
            upper = rangeStrings(0x1D670, 26),
            lower = rangeStrings(0x1D68A, 26),
            digits = rangeStrings(0x1D7F6, 10),
        ),
        FancyStyle(
            id = "circled",
            name = "Circled",
            preview = "Ⓒⓘⓡⓒ",
            upper = rangeStrings(0x24B6, 26),
            lower = rangeStrings(0x24D0, 26),
            digits = listOf("⓪", "①", "②", "③", "④", "⑤", "⑥", "⑦", "⑧", "⑨"),
        ),
        FancyStyle(
            id = "negative_circled",
            name = "Neg Circled",
            preview = "🅝🅔🅖",
            upper = rangeStrings(0x1F150, 26),
            lower = rangeStrings(0x1F150, 26),
            digits = listOf("⓿", "❶", "❷", "❸", "❹", "❺", "❻", "❼", "❽", "❾"),
        ),
        FancyStyle(
            id = "squared",
            name = "Squared",
            preview = "🅂🅀🅄",
            upper = rangeStrings(0x1F130, 26),
            lower = rangeStrings(0x1F130, 26),
        ),
        FancyStyle(
            id = "negative_squared",
            name = "Neg Squared",
            preview = "🆂🆀🆄",
            upper = rangeStrings(0x1F170, 26),
            lower = rangeStrings(0x1F170, 26),
        ),
        FancyStyle(
            id = "small_caps",
            name = "Small Caps",
            preview = "Sᴍᴀʟʟ",
            upper = UPPER_AZ.map { it.toString() },
            lower = listOf(
                "ᴀ", "ʙ", "ᴄ", "ᴅ", "ᴇ", "ꜰ", "ɢ", "ʜ", "ɪ", "ᴊ", "ᴋ", "ʟ", "ᴍ",
                "ɴ", "ᴏ", "ᴘ", "ꞯ", "ʀ", "ꜱ", "ᴛ", "ᴜ", "ᴠ", "ᴡ", "᙭", "ʏ", "ᴢ"
            ),
        ),
        FancyStyle(
            id = "fullwidth",
            name = "Fullwidth",
            preview = "Ｆｕｌｌ",
            upper = rangeStrings(0xFF21, 26),
            lower = rangeStrings(0xFF41, 26),
            digits = rangeStrings(0xFF10, 10),
        ),
        FancyStyle(
            id = "superscript",
            name = "Superscript",
            preview = "ˢᵘᵖᵉʳ",
            upper = listOf(
                "ᴬ", "ᴮ", "ᶜ", "ᴰ", "ᴱ", "ᶠ", "ᴳ", "ᴴ", "ᴵ", "ᴶ", "ᴷ", "ᴸ", "ᴹ",
                "ᴺ", "ᴼ", "ᴾ", "ᵠ", "ᴿ", "ˢ", "ᵀ", "ᵁ", "ⱽ", "ᵂ", "ˣ", "ʸ", "ᶻ"
            ),
            lower = listOf(
                "ᵃ", "ᵇ", "ᶜ", "ᵈ", "ᵉ", "ᶠ", "ᵍ", "ʰ", "ⁱ", "ʲ", "ᵏ", "ˡ", "ᵐ",
                "ⁿ", "ᵒ", "ᵖ", "ᵠ", "ʳ", "ˢ", "ᵗ", "ᵘ", "ᵛ", "ʷ", "ˣ", "ʸ", "ᶻ"
            ),
            digits = listOf("⁰", "¹", "²", "³", "⁴", "⁵", "⁶", "⁷", "⁸", "⁹"),
        ),
        FancyStyle(
            id = "upside_down",
            name = "Upside Down",
            preview = "uʍop",
            upper = listOf(
                "∀", "𐐒", "Ɔ", "ᗡ", "Ǝ", "Ⅎ", "פ", "H", "I", "ſ", "ʞ", "˥", "W",
                "N", "O", "Ԁ", "Ό", "ᴚ", "S", "┴", "∩", "Λ", "M", "X", "⅄", "Z"
            ),
            lower = listOf(
                "ɐ", "q", "ɔ", "p", "ǝ", "ɟ", "ƃ", "ɥ", "ᴉ", "ɾ", "ʞ", "l", "ɯ",
                "u", "o", "d", "b", "ɹ", "s", "ʇ", "n", "ʌ", "ʍ", "x", "ʎ", "z"
            ),
            digits = listOf("0", "Ɩ", "ᄅ", "Ɛ", "ㄣ", "ϛ", "9", "ㄥ", "8", "6"),
            reverseText = true,
        ),
    )

    val decorations: List<DecorationPreset> = listOf(
        DecorationPreset("none", "Plain", "", ""),
        DecorationPreset("royal", "꧁༺ ༻꧂", "꧁༺ ", " ༻꧂"),
        DecorationPreset("stars", "★『 』★", "★『 ", " 』★"),
        DecorationPreset("sparkle", "✧･ﾟ ･ﾟ✧", "✧･ﾟ: * ", " *:･ﾟ✧"),
        DecorationPreset("brackets", "【 】", "【 ", " 】"),
        DecorationPreset("chevrons", "≪ ≫", "≪ ", " ≫"),
        DecorationPreset("hearts", "♡ ♡", "♡ ", " ♡"),
        DecorationPreset("floral", "✿•° °•✿", "✿•° ", " °•✿"),
        DecorationPreset("corner", "「 」", "「 ", " 」"),
        DecorationPreset("galaxy", "⋆｡°✩ ✩°｡⋆", "⋆｡°✩ ", " ✩°｡⋆"),
        DecorationPreset("crown", "♛ ♛", "♛ ", " ♛"),
        DecorationPreset("swords", "⚔ ⚔", "⚔ ", " ⚔"),
    )

    private val styleById: Map<String, FancyStyle> = styles.associateBy { it.id }
    private val decorationById: Map<String, DecorationPreset> = decorations.associateBy { it.id }

    fun findStyle(styleId: String): FancyStyle = styleById[styleId] ?: styles.first()

    fun findDecoration(decorationId: String): DecorationPreset =
        decorationById[decorationId] ?: decorations.first()

    fun convertChar(ch: Char, styleId: String): String {
        val style = findStyle(styleId)
        return when (ch) {
            in 'A'..'Z' -> style.upper.getOrElse(ch - 'A') { ch.toString() }
            in 'a'..'z' -> style.lower.getOrElse(ch - 'a') { ch.toString() }
            in '0'..'9' -> style.digits.getOrElse(ch - '0') { ch.toString() }
            else -> ch.toString()
        }
    }

    fun convertText(
        text: String,
        styleId: String,
        decorationId: String? = null,
        customPrefix: String = "",
        customSuffix: String = "",
    ): String {
        val style = findStyle(styleId)
        val convertedTokens = ArrayList<String>(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val charCount = Character.charCount(cp)
            if (charCount == 1) {
                convertedTokens.add(convertChar(text[i], styleId))
            } else {
                convertedTokens.add(text.substring(i, i + charCount))
            }
            i += charCount
        }
        val body = if (style.reverseText) {
            convertedTokens.asReversed().joinToString("")
        } else {
            convertedTokens.joinToString("")
        }
        return applyDecoration(body, decorationId, customPrefix, customSuffix)
    }

    fun applyDecoration(
        text: String,
        decorationId: String?,
        customPrefix: String = "",
        customSuffix: String = "",
    ): String {
        if (decorationId == null || decorationId == "none") return text
        if (decorationId == "custom") {
            return "$customPrefix$text$customSuffix"
        }
        val preset = findDecoration(decorationId)
        return "${preset.prefix}$text${preset.suffix}"
    }
}
