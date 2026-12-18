package com.blockbrowser.app.data

import android.content.Context
import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

data class SpeedDialItem(
    val id: String,
    val title: String,
    val url: String,
    val colorIndex: Int = 0
)

/** Local Speed Dial entries shown on the start page. Stored as JSON in SharedPreferences. */
object SpeedDialManager {
    private const val PREFS = "block_browser_speed_dial"
    private const val KEY_ITEMS = "speed_dial_list"

    private val COLOR_HEX = arrayOf(
        "#3B82F6", "#FF6F6F", "#22D3EE", "#34D399", "#FBBF24", "#A78BFA"
    )

    fun colorFor(index: Int): Int =
        Color.parseColor(COLOR_HEX[((index % COLOR_HEX.size) + COLOR_HEX.size) % COLOR_HEX.size])

    fun ensureSeeded(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.contains(KEY_ITEMS)) return
        val defaults = listOf(
            SpeedDialItem("sd_google", "Google", "https://www.google.com", 0),
            SpeedDialItem("sd_youtube", "YouTube", "https://www.youtube.com", 1),
            SpeedDialItem("sd_wikipedia", "Wikipedia", "https://de.wikipedia.org", 2),
            SpeedDialItem("sd_github", "GitHub", "https://github.com", 3),
            SpeedDialItem("sd_reddit", "Reddit", "https://www.reddit.com", 4),
            SpeedDialItem("sd_ddg", "DuckDuckGo", "https://duckduckgo.com", 5)
        )
        saveAll(context, defaults)
    }

    fun getAll(context: Context): List<SpeedDialItem> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ITEMS, "[]") ?: "[]"
        val list = mutableListOf<SpeedDialItem>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    SpeedDialItem(
                        id = obj.optString("id"),
                        title = obj.optString("title"),
                        url = obj.optString("url"),
                        colorIndex = obj.optInt("colorIndex", i)
                    )
                )
            }
        }
        return list
    }

    fun add(context: Context, title: String, url: String): SpeedDialItem {
        val items = getAll(context).toMutableList()
        val item = SpeedDialItem(
            id = "sd_${System.currentTimeMillis()}",
            title = title.ifBlank { url },
            url = url,
            colorIndex = items.size
        )
        items.add(item)
        saveAll(context, items)
        return item
    }

    fun update(context: Context, item: SpeedDialItem) {
        val items = getAll(context).toMutableList()
        val idx = items.indexOfFirst { it.id == item.id }
        if (idx >= 0) {
            items[idx] = item
            saveAll(context, items)
        }
    }

    fun remove(context: Context, id: String) {
        val items = getAll(context).toMutableList()
        items.removeAll { it.id == id }
        saveAll(context, items)
    }

    private fun saveAll(context: Context, items: List<SpeedDialItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("title", item.title)
            obj.put("url", item.url)
            obj.put("colorIndex", item.colorIndex)
            arr.put(obj)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ITEMS, arr.toString())
            .apply()
    }
}
