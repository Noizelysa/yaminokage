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
import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Typeface
import androidx.preference.PreferenceManager
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.AdapterView.OnItemSelectedListener
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.edit

class FontChooser internal constructor(private val activity: Activity, val spinner: Spinner, private val listener: Listener) {
    class FontChooserAdapter(val activity: Activity) : ArrayAdapter<FontData.BaseFont?>(activity, android.R.layout.simple_spinner_item, android.R.id.text1) {
        init {
            setDropDownViewResource(android.R.layout.simple_list_item_2)
        }

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            return super.getView(position, convertView, parent).apply {
                getItem(position)?.let {
                    findViewById<TextView>(android.R.id.text1).text = it.name.ifEmpty { it.subtitle }
                }
            }
        }

        override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
            return super.getDropDownView(position, convertView, parent).apply {
                getItem(position)?.let {
                    findViewById<TextView>(android.R.id.text1).text =
                        it.name.ifEmpty { it.subtitle }
                    findViewById<TextView>(android.R.id.text2).apply {
                        if (it.name.isEmpty()) {
                            text = ""
                            visibility = View.GONE
                        } else {
                            text = it.subtitle
                            visibility = View.VISIBLE
                        }
                    }
                }
            }
        }
    }

    private val fontData = FontData()
    private var assetFonts: List<FontData.AssetFont> = emptyList()
    private val adapter = FontChooserAdapter(activity)
    private var selectedPosition = 0

    internal interface Listener {
        fun onTypefaceChosen(typeface: Typeface?)
    }

    fun save(edit: SharedPreferences.Editor) {
        val pos = spinner.selectedItemPosition
        val key = keyForPosition(pos)
        edit.putString(PREF_FONT_KEY, key)
        val userOffset = 2 + assetFonts.size
        edit.putInt("fontidx", if (pos >= userOffset) pos - userOffset + 1 else 0)
    }

    private fun keyForPosition(position: Int): String {
        if (position in 2 until 2 + assetFonts.size) {
            return "asset:${assetFonts[position - 2].assetPath}"
        }
        val userIndex = position - 2 - assetFonts.size
        if (userIndex in fontData.getFonts().indices) {
            return "user:$userIndex"
        }
        return "default"
    }

    fun load(pref: SharedPreferences) {
        val oldPaths = currentUserFontPaths(selectedPosition)
        assetFonts = FontData.discoverAssetFonts(activity)
        fontData.loadFromPreferences(pref)

        adapter.clear()
        adapter.add(FontData.DummyFont(activity.getString(R.string.normal)))
        adapter.add(FontData.DummyFont(activity.getString(R.string.font_manage)))
        for (font in assetFonts) {
            adapter.add(font)
        }
        for (font in fontData.getFonts()) {
            adapter.add(font)
        }

        val savedKey = pref.getString(PREF_FONT_KEY, null)
        var targetPos = when {
            savedKey == null -> {
                val legacyIdx = pref.getInt("fontidx", 0)
                if (legacyIdx > 0 && legacyIdx <= fontData.getFonts().size) {
                    1 + assetFonts.size + legacyIdx
                } else {
                    0
                }
            }
            savedKey == "default" -> 0
            savedKey.startsWith("asset:") -> {
                val path = savedKey.removePrefix("asset:")
                val idx = assetFonts.indexOfFirst { it.assetPath == path }
                if (idx >= 0) 2 + idx else 0
            }
            savedKey.startsWith("user:") -> {
                val idx = savedKey.removePrefix("user:").toIntOrNull() ?: -1
                if (idx in fontData.getFonts().indices) 2 + assetFonts.size + idx else 0
            }
            else -> 0
        }

        if (oldPaths.isNotEmpty() && currentUserFontPaths(targetPos) != oldPaths && savedKey?.startsWith("user:") == true) {
            targetPos = 0
        }
        selectedPosition = targetPos
        spinner.setSelection(targetPos)
    }

    private fun currentUserFontPaths(position: Int): List<String> {
        val userIdx = position - 2 - assetFonts.size
        return if (userIdx in fontData.getFonts().indices) {
            fontData.getFonts()[userIdx].iterPaths.asSequence().toList()
        } else {
            emptyList()
        }
    }

    companion object {
        var FONT_REQUEST_CODE = 42
        private const val PREF_FONT_KEY = "font_selected_key"
    }

    init {
        spinner.adapter = adapter
        val pref = PreferenceManager.getDefaultSharedPreferences(activity)
        spinner.onItemSelectedListener = object : OnItemSelectedListener {
            @SuppressLint("InlinedApi")
            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                if (parent !== spinner) return
                when (position) {
                    0 -> {
                        listener.onTypefaceChosen(Typeface.DEFAULT)
                        selectedPosition = 0
                        pref.edit {
                            putString(PREF_FONT_KEY, "default")
                            putInt("fontidx", 0)
                        }
                    }
                    1 -> {
                        activity.startActivityForResult(Intent(activity, FontManagerActivity::class.java), FONT_REQUEST_CODE)
                        spinner.setSelection(selectedPosition)
                    }
                    else -> {
                        val font = adapter.getItem(position) ?: return
                        val prevPos = selectedPosition
                        selectedPosition = position
                        pref.edit(true) {
                            // Commit default font in case of crash
                            putString(PREF_FONT_KEY, "default")
                            putInt("fontidx", 0)
                        }
                        try {
                            val tf = font.getTypeface(activity)
                            listener.onTypefaceChosen(tf)
                            val key = keyForPosition(position)
                            val userIdx = position - 2 - assetFonts.size
                            pref.edit {
                                putString(PREF_FONT_KEY, key)
                                putInt("fontidx", if (userIdx >= 0) userIdx + 1 else 0)
                            }
                        } catch (e: FontData.BaseFont.FontCouldNotBeLoadedException) {
                            Toast.makeText(activity, R.string.cantopen, Toast.LENGTH_SHORT).show()
                            selectedPosition = prevPos.coerceIn(0, adapter.count - 1).let { if (it == 1) 0 else it }
                            spinner.setSelection(selectedPosition)
                        }
                    }
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        load(pref)
    }
}