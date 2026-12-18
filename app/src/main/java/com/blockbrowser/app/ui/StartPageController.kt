package com.blockbrowser.app.ui

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.blockbrowser.app.R
import com.blockbrowser.app.data.HistoryItem
import com.blockbrowser.app.data.HistoryManager
import com.blockbrowser.app.data.SpeedDialItem
import com.blockbrowser.app.data.SpeedDialManager
import com.google.android.material.color.MaterialColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local start page (Speed Dial): search field, editable shortcut tiles and recently visited pages.
 * Clicking a tile or submitting a search calls [onNavigate] with a URL or search query.
 */
class StartPageController(
    private val activity: AppCompatActivity,
    root: View,
    private val onNavigate: (String) -> Unit
) {
    private val startScroll: ScrollView = root.findViewById(R.id.startPageContainer)
    private val searchInput: EditText = root.findViewById(R.id.startSearchInput)
    private val searchGo: View = root.findViewById(R.id.startSearchGo)
    private val speedDialGrid: GridLayout = root.findViewById(R.id.speedDialGrid)
    private val recentContainer: LinearLayout = root.findViewById(R.id.recentContainer)
    private val recentEmpty: TextView = root.findViewById(R.id.recentEmpty)
    private val hintView: TextView = root.findViewById(R.id.startHint)

    init {
        val uiMode = activity.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        if (uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) {
            hintView.text = "OK zum Öffnen, lange OK zum Bearbeiten"
        }
        searchInput.setOnEditorActionListener { _, actionId, event ->
            val isGo = actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_SEARCH ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            if (isGo) {
                submitSearch()
                true
            } else false
        }
        searchGo.setOnClickListener { submitSearch() }
    }

    fun refresh() {
        renderSpeedDial()
        renderRecent()
    }

    fun scrollToTop() {
        startScroll.smoothScrollTo(0, 0)
    }

    private fun submitSearch() {
        val query = searchInput.text?.toString()?.trim().orEmpty()
        if (query.isEmpty()) return
        searchInput.setText("")
        onNavigate(query)
    }

    // ---------- Speed Dial ----------

    private fun renderSpeedDial() {
        speedDialGrid.removeAllViews()
        val dials = SpeedDialManager.getAll(activity)
        var firstTile: View? = null
        dials.forEach { dial ->
            val tile = buildTile(
                title = dial.title,
                colorIndex = dial.colorIndex,
                isAdd = false,
                onClick = { onNavigate(dial.url) },
                onLongClick = { showEditDialog(dial); true }
            )
            if (firstTile == null) firstTile = tile
            speedDialGrid.addView(tile)
        }
        val addTile = buildTile(
            title = "Hinzufügen",
            colorIndex = 0,
            isAdd = true,
            onClick = { showEditDialog(null) },
            onLongClick = null
        )
        if (firstTile == null) firstTile = addTile
        speedDialGrid.addView(addTile)
        firstTile?.id = R.id.speedDialFirstTile
    }

    private fun buildTile(
        title: String,
        colorIndex: Int,
        isAdd: Boolean,
        onClick: () -> Unit,
        onLongClick: (() -> Boolean)?
    ): View {
        val onSurface = onSurfaceColor()
        val column = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(6), dp(4), dp(6))
            setBackgroundResource(R.drawable.bg_neon_card)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            if (onLongClick != null) setOnLongClickListener { onLongClick() }
            layoutParams = GridLayout.LayoutParams().apply {
                rowSpec = GridLayout.spec(GridLayout.UNDEFINED)
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                width = 0
                height = dp(90)
                setMargins(dp(4), dp(4), dp(4), dp(4))
            }
        }
        val circle = TextView(activity).apply {
            text = if (isAdd) "+" else title.trim().take(1).uppercase().ifBlank { "?" }
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (isAdd) Color.parseColor("#2F3438") else SpeedDialManager.colorFor(colorIndex))
            }
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply { bottomMargin = dp(8) }
        }
        val label = TextView(activity).apply {
            text = title
            textSize = 12f
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(onSurface)
            alpha = if (isAdd) 0.7f else 1f
        }
        column.addView(circle)
        column.addView(label)
        return column
    }

    private fun showEditDialog(existing: SpeedDialItem?) {
        val onSurface = onSurfaceColor()
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val titleInput = EditText(activity).apply {
            hint = "Name (z. B. YouTube)"
            inputType = InputType.TYPE_CLASS_TEXT
            setText(existing?.title.orEmpty())
            setTextColor(onSurface)
        }
        val urlInput = EditText(activity).apply {
            hint = "Adresse (z. B. youtube.com)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(existing?.url.orEmpty())
            setTextColor(onSurface)
        }
        container.addView(titleInput)
        container.addView(urlInput)

        val builder = AlertDialog.Builder(activity)
            .setTitle(if (existing == null) "Schnellzugriff hinzufügen" else "Schnellzugriff bearbeiten")
            .setView(container)
            .setPositiveButton("Speichern") { _, _ ->
                val rawUrl = urlInput.text?.toString()?.trim().orEmpty()
                if (rawUrl.isEmpty()) return@setPositiveButton
                val url = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl"
                val title = titleInput.text?.toString()?.trim().orEmpty().ifBlank {
                    url.removePrefix("https://").removePrefix("http://").substringBefore("/")
                }
                if (existing == null) {
                    SpeedDialManager.add(activity, title, url)
                } else {
                    SpeedDialManager.update(activity, existing.copy(title = title, url = url))
                }
                refresh()
            }
            .setNegativeButton("Abbrechen", null)
        if (existing != null) {
            builder.setNeutralButton("Entfernen") { _, _ ->
                SpeedDialManager.remove(activity, existing.id)
                refresh()
            }
        }
        builder.show()
    }

    // ---------- Recently visited ----------

    private fun renderRecent() {
        recentContainer.removeAllViews()
        val items = HistoryManager.getAll(activity).take(5)
        recentEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        val dateFormat = SimpleDateFormat("dd.MM. HH:mm", Locale.getDefault())
        items.forEach { item -> recentContainer.addView(buildRecentRow(item, dateFormat)) }
    }

    private fun buildRecentRow(item: HistoryItem, dateFormat: SimpleDateFormat): View {
        val onSurface = onSurfaceColor()
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(10), dp(6), dp(10))
            setBackgroundResource(selectableBackground())
            isClickable = true
            isFocusable = true
            setOnClickListener { onNavigate(item.url) }
        }
        row.addView(ImageView(activity).apply {
            setImageResource(R.drawable.ic_history)
            alpha = 0.6f
            layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(12) }
        })
        val col = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(activity).apply {
            text = item.title
            textSize = 14f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(onSurface)
        })
        col.addView(TextView(activity).apply {
            text = "${item.url} · ${dateFormat.format(Date(item.timestamp))}"
            textSize = 11f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(onSurface)
            alpha = 0.55f
        })
        row.addView(col)
        return row
    }

    // ---------- Helpers ----------

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).toInt()

    private fun onSurfaceColor(): Int =
        MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)

    private fun selectableBackground(): Int {
        val tv = TypedValue()
        activity.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
        return tv.resourceId
    }
}
