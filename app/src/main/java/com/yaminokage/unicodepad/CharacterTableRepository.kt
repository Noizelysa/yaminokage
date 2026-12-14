package com.yaminokage.unicodepad

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class SymbolGroup(
    val name: String,
    val items: List<String>,
)

internal data class SymbolCategory(
    val id: String,
    val title: String,
    val wide: Boolean,
    val groups: List<SymbolGroup>,
)

internal object CharacterTableRepository {
    private const val ASSET_JSON = "character_table.json"
    private const val ASSET_CSV = "character_table.csv"

    @Volatile
    private var cached: List<SymbolCategory>? = null

    fun load(context: Context, forceReload: Boolean = false): List<SymbolCategory> {
        if (!forceReload) {
            cached?.let { return it }
        }
        val merged = mutableListOf<SymbolCategory>()
        try {
            val raw = context.assets.open(ASSET_JSON).bufferedReader(Charsets.UTF_8).use { it.readText() }
            merged.addAll(parseJson(raw))
        } catch (_: Exception) {
        }
        try {
            val csvRaw = context.assets.open(ASSET_CSV).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val csvCategories = parseCsv(csvRaw)
            if (csvCategories.isNotEmpty()) {
                merged.addAll(csvCategories)
            }
        } catch (_: Exception) {
        }
        cached = merged
        return merged
    }

    internal fun parseCsv(raw: String): List<SymbolCategory> {
        val catMap = LinkedHashMap<String, LinkedHashMap<String, MutableList<String>>>()
        val lines = raw.lineSequence()
        for ((index, rawLine) in lines.withIndex()) {
            val line = rawLine.trimEnd('\r')
            if (line.isBlank() || line.trimStart().startsWith("#")) continue
            val cols = parseCsvLine(line)
            if (cols.size < 2) continue
            if (index == 0 && cols[0].equals("category", ignoreCase = true)) continue
            val category = cols[0].trim().ifEmpty { "Symbols" }
            val group: String
            val item: String
            if (cols.size >= 3) {
                group = cols[1].trim()
                item = cols[2]
            } else {
                group = ""
                item = cols[1]
            }
            if (item.isEmpty()) continue
            val groups = catMap.getOrPut(category) { LinkedHashMap() }
            groups.getOrPut(group) { mutableListOf() }.add(item)
        }
        return catMap.entries.map { (catTitle, groupsMap) ->
            val groups = groupsMap.entries.map { (gName, items) -> SymbolGroup(gName, items) }
            val wide = catTitle.equals("kaomoji", ignoreCase = true) ||
                groups.any { g -> g.items.any { it.codePointCount(0, it.length) > 2 } }
            SymbolCategory(catTitle.lowercase().replace(' ', '_'), catTitle, wide, groups)
        }
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    sb.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        result.add(sb.toString())
                        sb.setLength(0)
                    }
                    else -> sb.append(ch)
                }
            }
            i++
        }
        result.add(sb.toString())
        return result
    }

    internal fun parseJson(raw: String): List<SymbolCategory> {
        val root = JSONObject(raw)
        val result = mutableListOf<SymbolCategory>()
        val categoriesArr = root.optJSONArray("categories")
        if (categoriesArr != null) {
            for (i in 0 until categoriesArr.length()) {
                val obj = categoriesArr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "cat_$i").ifBlank { "cat_$i" }
                val title = obj.optString("title", id).ifBlank { id }
                val wide = obj.optBoolean("wide", id.equals("kaomoji", ignoreCase = true))
                val groups = mutableListOf<SymbolGroup>()
                val groupsArr = obj.optJSONArray("groups")
                if (groupsArr != null) {
                    for (g in 0 until groupsArr.length()) {
                        val gObj = groupsArr.optJSONObject(g) ?: continue
                        val gName = gObj.optString("name", "")
                        val items = readStringArray(gObj.optJSONArray("items"))
                        if (items.isNotEmpty()) {
                            groups.add(SymbolGroup(gName, items))
                        }
                    }
                } else {
                    val flatItems = readStringArray(obj.optJSONArray("items"))
                    if (flatItems.isNotEmpty()) {
                        groups.add(SymbolGroup("", flatItems))
                    }
                }
                if (groups.isNotEmpty()) {
                    result.add(SymbolCategory(id, title, wide, groups))
                }
            }
            return result
        }

        // Fallback: allow simple {"Symbols": ["★", ...], "Arrows": ["→", ...]} format
        val keys = root.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val arr = root.optJSONArray(key) ?: continue
            val items = readStringArray(arr)
            if (items.isNotEmpty()) {
                val wide = key.equals("kaomoji", ignoreCase = true) || items.any { it.codePointCount(0, it.length) > 2 }
                result.add(SymbolCategory(key.lowercase(), key, wide, listOf(SymbolGroup("", items))))
            }
        }
        return result
    }

    private fun readStringArray(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val list = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.optString(i, "")
            if (item.isNotEmpty()) {
                list.add(item)
            }
        }
        return list
    }
}
