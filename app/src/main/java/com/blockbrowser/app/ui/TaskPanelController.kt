package com.blockbrowser.app.ui

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import com.blockbrowser.app.R
import com.blockbrowser.app.data.BrowserTask
import com.blockbrowser.app.data.TaskManager
import com.google.android.material.color.MaterialColors

/**
 * Task (workspace) panel: switch/create/rename/delete tasks, edit task notes and
 * jump to the tabs (sources) that belong to the active task.
 */
class TaskPanelController(
    private val activity: AppCompatActivity,
    private val scrim: View,
    private val panel: View,
    private val content: LinearLayout,
    private val closeButton: View,
    private val callbacks: Callbacks
) {
    interface Callbacks {
        fun getActiveTaskId(): String
        fun getCurrentTabs(): List<Pair<String, String>> // title to url
        fun getActiveTabIndex(): Int
        fun onSwitchTask(taskId: String)
        fun onCreateTask(name: String)
        fun onRenameTask(taskId: String, name: String)
        fun onDeleteTask(taskId: String)
        fun onSelectTab(index: Int)
    }

    var isOpen: Boolean = false
        private set

    private var loadingNotes = false

    fun open() {
        isOpen = true
        scrim.visibility = View.VISIBLE
        panel.visibility = View.VISIBLE
        refresh()
    }

    fun close() {
        isOpen = false
        scrim.visibility = View.GONE
        panel.visibility = View.GONE
    }

    fun toggle() {
        if (isOpen) close() else open()
    }

    fun refreshIfOpen() {
        if (isOpen) refresh()
    }

    fun refresh() {
        content.removeAllViews()
        val tasks = TaskManager.getAll(activity)
        val activeId = callbacks.getActiveTaskId()
        val activeTask = tasks.firstOrNull { it.id == activeId } ?: tasks.firstOrNull()

        addLabel("TASKS")
        tasks.forEach { task ->
            content.addView(buildTaskRow(task, task.id == activeTask?.id, tasks.size > 1))
        }
        content.addView(TextView(activity).apply {
            text = "＋  Neuer Task"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(primaryColor())
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundResource(selectableBackground())
            isClickable = true
            isFocusable = true
            setOnClickListener { showNewTaskDialog() }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        })

        addDivider()
        addLabel("NOTIZEN")
        val notesInput = EditText(activity).apply {
            hint = "Notizen zu diesem Task…"
            setText(activeTask?.notes.orEmpty())
            setSelection(text.length)
            textSize = 14f
            setTextColor(onSurfaceColor())
            setHintTextColor(ColorUtils.setAlphaComponent(onSurfaceColor(), 120))
            setBackgroundResource(R.drawable.bg_neon_card)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            gravity = Gravity.TOP
            minLines = 3
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        loadingNotes = true
        notesInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (!loadingNotes && activeTask != null) {
                    TaskManager.updateNotes(activity, activeTask.id, s?.toString().orEmpty())
                }
            }
        })
        loadingNotes = false
        content.addView(notesInput, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(10), dp(4), dp(10), dp(8)) })

        addDivider()
        addLabel("TABS & QUELLEN")
        val tabList = callbacks.getCurrentTabs()
        val activeIndex = callbacks.getActiveTabIndex()
        if (tabList.isEmpty()) {
            addMutedText("Keine Tabs in diesem Task")
        } else {
            tabList.forEachIndexed { index, (title, url) ->
                content.addView(buildTabRow(index, title, url, index == activeIndex))
            }
        }
    }

    // ---------- Rows ----------

    private fun buildTaskRow(task: BrowserTask, isActive: Boolean, canDelete: Boolean): View {
        val onSurface = onSurfaceColor()
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(46)
            setPadding(dp(12), dp(6), dp(4), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(4), dp(2), dp(4), dp(2)) }
            setBackgroundResource(if (isActive) R.drawable.bg_sidebar_active else selectableBackground())
            isClickable = true
            isFocusable = true
            setOnClickListener { if (!isActive) callbacks.onSwitchTask(task.id) }
            setOnLongClickListener { showTaskOptions(task); true }
        }
        row.addView(View(activity).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(TaskManager.colorFor(task.colorIndex))
            }
            layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(10) }
        })
        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(activity).apply {
            text = task.name
            textSize = 14f
            setTypeface(null, if (isActive) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(onSurface)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        val tabCount = if (isActive) callbacks.getCurrentTabs().size else task.tabs.size
        col.addView(TextView(activity).apply {
            text = "$tabCount ${if (tabCount == 1) "Tab" else "Tabs"}"
            textSize = 11f
            setTextColor(onSurface)
            alpha = 0.55f
        })
        row.addView(col)
        if (canDelete) {
            row.addView(ImageView(activity).apply {
                setImageResource(R.drawable.ic_delete)
                alpha = 0.6f
                setPadding(dp(8), dp(8), dp(8), dp(8))
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
                setOnClickListener { confirmDeleteTask(task) }
            })
        }
        return row
    }

    private fun buildTabRow(index: Int, title: String, url: String, isActive: Boolean): View {
        val onSurface = onSurfaceColor()
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(4), dp(2), dp(4), dp(2)) }
            setBackgroundResource(if (isActive) R.drawable.bg_neon_card else selectableBackground())
            isClickable = true
            isFocusable = true
            setOnClickListener { callbacks.onSelectTab(index) }
        }
        row.addView(TextView(activity).apply {
            text = if (isActive) "●" else "${index + 1}"
            textSize = 11f
            setTextColor(if (isActive) primaryColor() else onSurface)
            alpha = if (isActive) 1f else 0.5f
            layoutParams = LinearLayout.LayoutParams(dp(24), ViewGroup.LayoutParams.WRAP_CONTENT)
        })
        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(activity).apply {
            text = title
            textSize = 13f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(onSurface)
        })
        col.addView(TextView(activity).apply {
            text = url
            textSize = 10f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(onSurface)
            alpha = 0.5f
        })
        row.addView(col)
        return row
    }

    // ---------- Dialogs ----------

    private fun showNewTaskDialog() {
        val input = EditText(activity).apply {
            hint = "Name des Tasks"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setTextColor(onSurfaceColor())
            setSelection(text.length)
        }
        val container = LinearLayout(activity).apply {
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(input)
        }
        AlertDialog.Builder(activity)
            .setTitle("Neuer Task")
            .setView(container)
            .setPositiveButton("Erstellen") { _, _ ->
                callbacks.onCreateTask(input.text?.toString()?.trim().orEmpty())
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun showTaskOptions(task: BrowserTask) {
        val items = if (TaskManager.getAll(activity).size > 1) {
            arrayOf("Umbenennen", "Löschen")
        } else {
            arrayOf("Umbenennen")
        }
        AlertDialog.Builder(activity)
            .setTitle(task.name)
            .setItems(items) { _, which ->
                if (which == 0) showRenameDialog(task) else confirmDeleteTask(task)
            }
            .show()
    }

    private fun showRenameDialog(task: BrowserTask) {
        val input = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setText(task.name)
            setSelection(text.length)
            setTextColor(onSurfaceColor())
        }
        val container = LinearLayout(activity).apply {
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(input)
        }
        AlertDialog.Builder(activity)
            .setTitle("Task umbenennen")
            .setView(container)
            .setPositiveButton("Speichern") { _, _ ->
                callbacks.onRenameTask(task.id, input.text?.toString()?.trim().orEmpty())
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun confirmDeleteTask(task: BrowserTask) {
        AlertDialog.Builder(activity)
            .setTitle("Task löschen")
            .setMessage("Möchten Sie den Task \"${task.name}\" mit seinen Tabs und Notizen löschen?")
            .setPositiveButton("Löschen") { _, _ -> callbacks.onDeleteTask(task.id) }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    // ---------- Helpers ----------

    private fun addLabel(text: String) {
        content.addView(TextView(activity).apply {
            this.text = text
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            letterSpacing = 0.12f
            setTextColor(onSurfaceColor())
            alpha = 0.55f
            setPadding(dp(12), dp(16), dp(12), dp(6))
        })
    }

    private fun addMutedText(text: String) {
        content.addView(TextView(activity).apply {
            this.text = text
            textSize = 12f
            setTextColor(onSurfaceColor())
            alpha = 0.5f
            setPadding(dp(12), dp(8), dp(12), dp(8))
        })
    }

    private fun addDivider() {
        content.addView(View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(1)
            ).apply { setMargins(dp(8), dp(8), dp(8), dp(4)) }
            setBackgroundColor(ColorUtils.setAlphaComponent(onSurfaceColor(), 28))
        })
    }

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).toInt()

    private fun onSurfaceColor(): Int =
        MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)

    private fun primaryColor(): Int =
        MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.BLUE)

    private fun selectableBackground(): Int {
        val tv = TypedValue()
        activity.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
        return tv.resourceId
    }
}
