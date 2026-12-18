package com.blockbrowser.app.ui

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.util.Linkify
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import com.blockbrowser.app.settings.SettingsManager
import com.google.android.material.color.MaterialColors
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * In-app chat bot "Buffy". Shown as a docked side panel.
 * Works without an API key with free OpenAI-compatible services.
 * An own address, model and key can be set in the app settings.
 */
class BuffyChatController(
    private val activity: AppCompatActivity,
    private val panel: View,
    private val messagesLayout: LinearLayout,
    private val scrollView: ScrollView,
    private val inputField: EditText,
    private val sendButton: ImageButton,
    private val closeButton: View,
    private val newChatButton: View,
    private val statusView: TextView,
    private val suggestionsLayout: LinearLayout,
    private val pageContext: () -> String,
    private val onClose: () -> Unit
) {

    private data class Message(val role: String, val content: String)

    private data class Endpoint(val url: String, val model: String, val key: String)

    private data class Suggestion(val label: String, val prompt: String, val usePageContext: Boolean = false)

    private val history = mutableListOf<Message>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var sending = false
    private var viewsReady = false

    init {
        sendButton.setOnClickListener { sendMessage() }
        inputField.setOnEditorActionListener { _, actionId, event ->
            val isSend = actionId == EditorInfo.IME_ACTION_SEND ||
                actionId == EditorInfo.IME_ACTION_GO ||
                (event != null && event.keyCode == android.view.KeyEvent.KEYCODE_ENTER &&
                    event.action == android.view.KeyEvent.ACTION_DOWN && !event.isShiftPressed)
            if (isSend) {
                sendMessage()
                true
            } else {
                false
            }
        }
        closeButton.setOnClickListener { onClose() }
        newChatButton.setOnClickListener { clearHistory() }
    }

    /** Called by the activity after the panel became visible. */
    fun onShown() {
        if (!viewsReady) {
            viewsReady = true
            buildSuggestions()
            addBubble(
                false,
                "Hallo, ich bin Buffy. Frag mich etwas! " +
                    "Der Chat ist kostenlos und braucht keinen API-Schlüssel."
            )
        }
        updateStatus()
    }

    fun clearHistory() {
        history.clear()
        sending = false
        sendButton.isEnabled = true
        messagesLayout.removeAllViews()
        addBubble(false, "Neuer Chat. Was möchtest du wissen?")
        updateStatus()
    }

    private fun buildSuggestions() {
        suggestionsLayout.removeAllViews()
        val chips = listOf(
            Suggestion("Kurz erklären", "Erkläre das kurz und einfach."),
            Suggestion("Kernpunkte der Seite", "Fasse die wichtigsten Punkte dieser Seite zusammen.", true),
            Suggestion("Text verbessern", "Verbessere meinen Text: ")
        )
        chips.forEach { suggestion ->
            val chip = TextView(activity).apply {
                text = suggestion.label
                textSize = 12f
                setTextColor(onSurfaceColor())
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(6), dp(12), dp(6))
                background = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setColor(ColorUtils.setAlphaComponent(onSurfaceColor(), 22))
                }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (sending) return@setOnClickListener
                    val info = if (suggestion.usePageContext) pageContext().trim() else ""
                    inputField.setText(if (info.isBlank()) suggestion.prompt else "${suggestion.prompt} $info")
                    inputField.setSelection(inputField.text.length)
                    sendMessage()
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
            }
            suggestionsLayout.addView(chip)
        }
    }

    private fun sendMessage() {
        if (sending) return
        val text = inputField.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return
        inputField.setText("")
        history.add(Message("user", text))
        addBubble(true, text)
        sending = true
        sendButton.isEnabled = false
        updateStatus("Buffy schreibt …")
        val snapshot = history.takeLast(20)

        Thread {
            try {
                val reply = callApi(snapshot)
                mainHandler.post {
                    history.add(Message("assistant", reply))
                    finishReply(reply)
                }
            } catch (e: Exception) {
                val message = e.message ?: "Unbekannter Fehler"
                mainHandler.post {
                    finishReply(
                        "Keine Antwort von Buffy. Bitte Internet prüfen und erneut senden.\n($message)"
                    )
                }
            }
        }.start()
    }

    private fun finishReply(reply: String) {
        sending = false
        sendButton.isEnabled = true
        if (panel.visibility == View.VISIBLE) {
            addBubble(false, reply)
        }
        updateStatus()
    }

    private fun callApi(messages: List<Message>): String {
        val payload = JSONArray()
        payload.put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
        messages.forEach { msg ->
            payload.put(JSONObject().put("role", msg.role).put("content", msg.content))
        }
        var lastError: Exception? = null
        for (candidate in candidateEndpoints()) {
            try {
                return requestChat(candidate, payload)
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IOException("Kein Dienst erreichbar")
    }

    /**
     * Without an own API key Buffy uses free public services. The list is tried
     * in order, so a busy or rate-limited service falls back to the next one.
     */
    private fun candidateEndpoints(): List<Endpoint> {
        val key = SettingsManager.getBuffyApiKey(activity).trim()
        val endpoint = buildEndpoint(SettingsManager.getBuffyApiUrl(activity))
        val model = SettingsManager.getBuffyModel(activity).trim()
            .ifBlank { SettingsManager.DEFAULT_BUFFY_MODEL }

        val list = mutableListOf(Endpoint(endpoint, model, key))
        val kiloBase = buildEndpoint(SettingsManager.DEFAULT_BUFFY_API_URL)
        val ovhBase = buildEndpoint(SettingsManager.FALLBACK_BUFFY_API_URL)

        if (key.isBlank() && (endpoint == kiloBase || endpoint == ovhBase)) {
            list.add(Endpoint(kiloBase, "nvidia/nemotron-3.5-lightning:free", ""))
            list.add(Endpoint(kiloBase, "z-ai/glm-5.3:free", ""))
            list.add(Endpoint(ovhBase, "gpt-oss-120b", ""))
            list.add(Endpoint(ovhBase, "Mistral-Small-3.2-24B-Instruct-2506", ""))
            list.add(Endpoint(ovhBase, "Qwen3.5-9B", ""))
            list.add(Endpoint(ovhBase, "Meta-Llama-3_3-70B-Instruct", ""))
        }
        return list.distinctBy { it.url to it.model }
    }

    private fun requestChat(candidate: Endpoint, messages: JSONArray): String {
        val body = JSONObject()
            .put("model", candidate.model)
            .put("messages", messages)
            .toString()
        val connection = URL(candidate.url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 12000
            connection.readTimeout = 45000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Accept-Language", "de-DE,de;q=0.9,en;q=0.8")
            connection.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
            )
            if (candidate.key.isNotBlank()) {
                connection.setRequestProperty("Authorization", "Bearer ${candidate.key}")
            }
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else (connection.errorStream ?: connection.inputStream)
            val raw = stream.bufferedReader().use { it.readText() }
            if (code !in 200..299) {
                val errorMessage = runCatching {
                    JSONObject(raw).optJSONObject("error")?.optString("message")
                }.getOrNull()
                throw IOException("HTTP $code: ${errorMessage?.takeIf { it.isNotBlank() } ?: raw.take(160)}")
            }
            val content = JSONObject(raw)
                .optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
            val cleaned = cleanReply(content)
            if (cleaned.isBlank()) throw IOException("Keine Antwort erhalten")
            return cleaned
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Removes raw markup and model artifacts so the chat shows plain readable text.
     */
    private fun cleanReply(raw: String): String {
        var text = raw.trim()
        // Drop hidden reasoning blocks.
        text = Regex("(?is)<think>.*?</think>").replace(text, "")
        text = Regex("(?is)<reasoning>.*?</reasoning>").replace(text, "")
        text = Regex("(?is)<analysis>.*?</analysis>").replace(text, "")
        // Drop Markdown code fences but keep their text.
        text = Regex("```[a-zA-Z0-9_+-]*").replace(text, "")
        // Literal escape sequences from badly encoded answers.
        text = text.replace("\\n", "\n").replace("\\t", " ").replace("\\r", "")
        // Markdown emphasis, headings and inline code markers.
        text = Regex("(?m)^#{1,6}\\s*").replace(text, "")
        text = text.replace("**", "").replace("__", "").replace("`", "")
        // LaTeX delimiters such as \\( and \\).
        text = text.replace("\\(", "").replace("\\)", "").replace("\\[", "").replace("\\]", "")
        // If the model returned a JSON object as text, do not show it.
        val trimmed = text.trim()
        if (trimmed.startsWith("{") && (trimmed.contains("\"role\"") || trimmed.contains("\"error\""))) {
            return ""
        }
        return trimmed
    }

    private fun buildEndpoint(input: String): String {
        val base = input.trim().ifBlank { SettingsManager.DEFAULT_BUFFY_API_URL }
            .trimEnd('/')
        return if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
    }

    private fun updateStatus(overridden: String? = null) {
        val text = when {
            overridden != null -> overridden
            SettingsManager.getBuffyApiKey(activity).isBlank() ->
                "Kostenlos ohne API-Schlüssel · Modell: ${SettingsManager.getBuffyModel(activity)}"
            else -> "KI-Dienst: ${SettingsManager.getBuffyApiUrl(activity)}"
        }
        statusView.text = text
    }

    private fun addBubble(isUser: Boolean, text: String) {
        val onSurface = onSurfaceColor()
        val primary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.CYAN)
        val background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(if (isUser) primary else ColorUtils.setAlphaComponent(onSurface, 26))
        }
        val bubble = TextView(activity).apply {
            this.text = text
            textSize = 14f
            setTextIsSelectable(true)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setTextColor(if (isUser) Color.WHITE else onSurface)
            this.background = background
            maxWidth = dp(260)
            if (!isUser) {
                Linkify.addLinks(this, Linkify.WEB_URLS)
            }
        }
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (isUser) Gravity.END else Gravity.START
            setPadding(0, dp(4), 0, dp(4))
        }
        row.addView(
            bubble,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        messagesLayout.addView(row)
        scrollView.post { scrollView.fullScroll(View.FOCUS_DOWN) }
    }

    private fun onSurfaceColor(): Int =
        MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE)

    private fun dp(value: Int): Int =
        (value * activity.resources.displayMetrics.density).toInt()

    companion object {
        private const val SYSTEM_PROMPT =
            "Du bist Buffy, ein freundlicher KI-Assistent im Browser Gravity. " +
                "Antworte kurz, einfach und hilfreich auf Deutsch, " +
                "außer der Nutzer schreibt in einer anderen Sprache. " +
                "Antworte in normalem Text. Benutze kein Markdown, keine Codeblöcke, " +
                "keine Sternchen, keine Rauten und keine Sonderzeichen."
    }
}
