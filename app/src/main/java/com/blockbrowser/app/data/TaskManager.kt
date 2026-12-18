package com.blockbrowser.app.data

import android.content.Context
import android.graphics.Color
import com.blockbrowser.app.devtools.UserAgentMode
import com.blockbrowser.app.settings.SettingsManager
import org.json.JSONArray
import org.json.JSONObject

/** A tab saved inside a task: enough to restore it when the task is selected again. */
data class TaskTab(
    val url: String,
    val title: String = "",
    val isDesktop: Boolean = false,
    val uaModeId: String = UserAgentMode.AUTO.id
)

/** A workspace/task with its own tabs, notes and sources. */
data class BrowserTask(
    val id: String,
    val name: String,
    val notes: String = "",
    val colorIndex: Int = 0,
    val tabs: List<TaskTab> = emptyList(),
    val activeTabIndex: Int = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
)

/** Locally stored tasks (workspaces). Each task keeps its own tabs, notes and sources. */
object TaskManager {
    private const val PREFS = "block_browser_tasks"
    private const val KEY_TASKS = "tasks_list"
    private const val KEY_ACTIVE = "active_task_id"

    private val COLOR_HEX = arrayOf(
        "#3B82F6", "#FF6F6F", "#22D3EE", "#34D399", "#FBBF24", "#A78BFA"
    )

    fun colorFor(index: Int): Int =
        Color.parseColor(COLOR_HEX[((index % COLOR_HEX.size) + COLOR_HEX.size) % COLOR_HEX.size])

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun newId(): String =
        "task_${System.currentTimeMillis().toString(36)}_${(Math.random() * 10000).toInt()}"

    fun ensureSeeded(context: Context) {
        val all = getAll(context)
        if (all.isEmpty()) {
            val now = System.currentTimeMillis()
            val seed = BrowserTask(
                id = newId(),
                name = "Allgemein",
                colorIndex = 0,
                createdAt = now,
                updatedAt = now
            )
            saveAll(context, listOf(seed))
            prefs(context).edit().putString(KEY_ACTIVE, seed.id).apply()
        } else if (all.none { it.id == prefs(context).getString(KEY_ACTIVE, null) }) {
            prefs(context).edit().putString(KEY_ACTIVE, all.first().id).apply()
        }
    }

    fun getAll(context: Context): List<BrowserTask> {
        val raw = prefs(context).getString(KEY_TASKS, "[]") ?: "[]"
        val list = mutableListOf<BrowserTask>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val tabs = mutableListOf<TaskTab>()
                val tabsArr = obj.optJSONArray("tabs") ?: JSONArray()
                for (t in 0 until tabsArr.length()) {
                    val tabObj = tabsArr.getJSONObject(t)
                    tabs.add(
                        TaskTab(
                            url = tabObj.optString("url", SettingsManager.START_PAGE_URL),
                            title = tabObj.optString("title", ""),
                            isDesktop = tabObj.optBoolean("isDesktop", false),
                            uaModeId = tabObj.optString("uaModeId", UserAgentMode.AUTO.id)
                        )
                    )
                }
                list.add(
                    BrowserTask(
                        id = obj.optString("id"),
                        name = obj.optString("name", "Task"),
                        notes = obj.optString("notes", ""),
                        colorIndex = obj.optInt("colorIndex", i),
                        tabs = tabs,
                        activeTabIndex = obj.optInt("activeTabIndex", 0),
                        createdAt = obj.optLong("createdAt", 0),
                        updatedAt = obj.optLong("updatedAt", 0)
                    )
                )
            }
        }
        return list
    }

    fun getActiveTaskId(context: Context): String =
        prefs(context).getString(KEY_ACTIVE, null) ?: getAll(context).firstOrNull()?.id.orEmpty()

    fun getActiveTask(context: Context): BrowserTask? {
        val id = getActiveTaskId(context)
        return getAll(context).firstOrNull { it.id == id } ?: getAll(context).firstOrNull()
    }

    fun setActiveTaskId(context: Context, taskId: String) {
        prefs(context).edit().putString(KEY_ACTIVE, taskId).apply()
    }

    fun createTask(context: Context, name: String): BrowserTask {
        val all = getAll(context).toMutableList()
        val now = System.currentTimeMillis()
        val task = BrowserTask(
            id = newId(),
            name = name.ifBlank { "Task ${all.size + 1}" },
            colorIndex = all.size,
            createdAt = now,
            updatedAt = now
        )
        all.add(task)
        saveAll(context, all)
        return task
    }

    fun updateNotes(context: Context, taskId: String, notes: String) {
        mutate(context, taskId) { it.copy(notes = notes, updatedAt = System.currentTimeMillis()) }
    }

    fun renameTask(context: Context, taskId: String, name: String) {
        if (name.isBlank()) return
        mutate(context, taskId) { it.copy(name = name.trim(), updatedAt = System.currentTimeMillis()) }
    }

    fun saveTabs(
        context: Context,
        taskId: String,
        tabs: List<TaskTab>,
        activeTabIndex: Int
    ) {
        mutate(context, taskId) {
            it.copy(
                tabs = tabs,
                activeTabIndex = activeTabIndex.coerceAtLeast(0),
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    /** Deletes a task. Returns false when it is the last remaining task. */
    fun deleteTask(context: Context, taskId: String): Boolean {
        val all = getAll(context).toMutableList()
        if (all.size <= 1) return false
        all.removeAll { it.id == taskId }
        saveAll(context, all)
        if (getActiveTaskId(context) == taskId) {
            prefs(context).edit().putString(KEY_ACTIVE, all.first().id).apply()
        }
        return true
    }

    private fun mutate(context: Context, taskId: String, transform: (BrowserTask) -> BrowserTask) {
        val all = getAll(context).toMutableList()
        val idx = all.indexOfFirst { it.id == taskId }
        if (idx >= 0) {
            all[idx] = transform(all[idx])
            saveAll(context, all)
        }
    }

    private fun saveAll(context: Context, tasks: List<BrowserTask>) {
        val arr = JSONArray()
        tasks.forEach { task ->
            val obj = JSONObject()
            obj.put("id", task.id)
            obj.put("name", task.name)
            obj.put("notes", task.notes)
            obj.put("colorIndex", task.colorIndex)
            obj.put("activeTabIndex", task.activeTabIndex)
            obj.put("createdAt", task.createdAt)
            obj.put("updatedAt", task.updatedAt)
            val tabsArr = JSONArray()
            task.tabs.forEach { tab ->
                val tabObj = JSONObject()
                tabObj.put("url", tab.url)
                tabObj.put("title", tab.title)
                tabObj.put("isDesktop", tab.isDesktop)
                tabObj.put("uaModeId", tab.uaModeId)
                tabsArr.put(tabObj)
            }
            obj.put("tabs", tabsArr)
            arr.put(obj)
        }
        prefs(context).edit().putString(KEY_TASKS, arr.toString()).apply()
    }
}
