package com.yaminokage.unicodepad

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class FontVariantEntry(
    val char: String,
    val styleName: String,
    val codePoint: Long,
    val hexString: String,
)

internal data class FontLetterTab(
    val letter: String,
    val variants: List<FontVariantEntry>,
)

internal object FontCategoryRepository {
    private const val ASSET_FILE = "font_variants.json"

    @Volatile
    private var cached: List<FontLetterTab>? = null

    fun load(context: Context, forceReload: Boolean = false): List<FontLetterTab> {
        if (!forceReload) {
            cached?.let { return it }
        }
        val parsed = try {
            val raw = context.assets.open(ASSET_FILE).bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseJson(raw)
        } catch (_: Exception) {
            emptyList()
        }
        cached = parsed
        return parsed
    }

    internal fun parseJson(raw: String): List<FontLetterTab> {
        val root = JSONObject(raw)
        val styles = mutableListOf<String>()
        root.optJSONArray("styles")?.let { arr ->
            for (i in 0 until arr.length()) {
                styles.add(arr.optString(i, ""))
            }
        }

        val lettersObj = root.optJSONObject("letters") ?: root
        val result = mutableListOf<FontLetterTab>()
        val keys = lettersObj.keys()
        while (keys.hasNext()) {
            val letter = keys.next()
            if (letter == "styles" && lettersObj === root) continue
            val arr = lettersObj.optJSONArray(letter) ?: continue
            val variants = parseVariantArray(arr, styles)
            if (variants.isNotEmpty()) {
                result.add(FontLetterTab(letter, variants))
            }
        }
        return result
    }

    private fun parseVariantArray(arr: JSONArray, defaultStyles: List<String>): List<FontVariantEntry> {
        val list = ArrayList<FontVariantEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.opt(i)
            val charText: String
            val styleName: String
            when (item) {
                is JSONObject -> {
                    charText = item.optString("char", item.optString("text", ""))
                    styleName = item.optString("style", defaultStyles.getOrNull(i) ?: "")
                }
                else -> {
                    charText = arr.optString(i, "")
                    styleName = defaultStyles.getOrNull(i) ?: ""
                }
            }
            if (charText.isEmpty()) continue
            val cpCount = charText.codePointCount(0, charText.length)
            val cp = if (cpCount == 1) charText.codePointAt(0).toLong() else -1L
            val hex = if (cp >= 0) {
                String.format("%04X", cp)
            } else {
                buildHexSequence(charText)
            }
            list.add(FontVariantEntry(charText, styleName, cp, hex))
        }
        return list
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
}
