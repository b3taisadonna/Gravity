package com.blockbrowser.app.data

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream

data class DownloadRecord(
    val id: String,
    val fileName: String,
    val url: String,
    val timestamp: Long,
    val mimeType: String
)

object DownloadsManager {
    private const val PREFS = "block_browser_downloads"
    private const val KEY_ITEMS = "downloads_list"

    fun getAll(context: Context): List<DownloadRecord> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ITEMS, "[]") ?: "[]"
        val list = mutableListOf<DownloadRecord>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    DownloadRecord(
                        id = obj.getString("id"),
                        fileName = obj.getString("fileName"),
                        url = obj.getString("url"),
                        timestamp = obj.getLong("timestamp"),
                        mimeType = obj.optString("mimeType", "*/*")
                    )
                )
            }
        }
        return list
    }

    fun enqueueDownload(
        context: Context,
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?
    ) {
        runCatching {
            val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                if (!mimeType.isNullOrBlank()) {
                    setMimeType(mimeType)
                }
                if (!userAgent.isNullOrBlank()) {
                    addRequestHeader("User-Agent", userAgent)
                }
                val cookies = CookieManager.getInstance().getCookie(url)
                if (!cookies.isNullOrBlank()) {
                    addRequestHeader("Cookie", cookies)
                }
                setTitle(fileName)
                setDescription("Download über Gravity")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)

            addRecord(
                context,
                DownloadRecord(
                    id = System.currentTimeMillis().toString(),
                    fileName = fileName,
                    url = url,
                    timestamp = System.currentTimeMillis(),
                    mimeType = mimeType ?: "*/*"
                )
            )

            Toast.makeText(context, "Download gestartet: $fileName", Toast.LENGTH_SHORT).show()
        }.onFailure { e ->
            Toast.makeText(context, "Download-Fehler: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    /** Saves a download stream (also works for blob: URLs and authenticated Gecko downloads). */
    fun saveStream(
        context: Context,
        input: InputStream,
        fileName: String,
        mimeType: String?,
        sourceUrl: String?
    ) {
        val appContext = context.applicationContext
        val handler = Handler(Looper.getMainLooper())
        Thread {
            var savedName: String? = null
            var pendingUri: Uri? = null
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val resolver = appContext.contentResolver
                    val mime = mimeType?.substringBefore(';')?.trim()?.takeIf { it.isNotBlank() }
                        ?: "application/octet-stream"
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                        put(MediaStore.MediaColumns.MIME_TYPE, mime)
                        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    val itemUri = resolver.insert(collection, values)
                        ?: throw IllegalStateException("Download-Ordner nicht verfuegbar")
                    pendingUri = itemUri
                    resolver.openOutputStream(itemUri)?.use { out ->
                        input.copyTo(out, 64 * 1024)
                    } ?: throw IllegalStateException("Datei kann nicht geschrieben werden")
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                    pendingUri = null
                    savedName = fileName
                } else {
                    val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    val publicFile = runCatching {
                        if (!publicDir.exists()) publicDir.mkdirs()
                        uniqueFile(publicDir, fileName)
                    }.getOrNull()
                    if (publicFile != null) {
                        val out = runCatching { publicFile.outputStream() }.getOrNull()
                        if (out != null) {
                            out.use { input.copyTo(it, 64 * 1024) }
                            savedName = publicFile.name
                        }
                    }
                    if (savedName == null) {
                        val fallbackDir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                            ?: File(appContext.filesDir, "Downloads")
                        if (!fallbackDir.exists()) fallbackDir.mkdirs()
                        val file = uniqueFile(fallbackDir, fileName)
                        file.outputStream().use { input.copyTo(it, 64 * 1024) }
                        savedName = file.name
                    }
                }
            } catch (_: Throwable) {
                pendingUri?.let { uri -> runCatching { appContext.contentResolver.delete(uri, null, null) } }
                savedName = null
            } finally {
                runCatching { input.close() }
            }
            val resultName = savedName
            handler.post {
                if (resultName != null) {
                    addRecord(
                        appContext,
                        DownloadRecord(
                            id = System.currentTimeMillis().toString(),
                            fileName = resultName,
                            url = sourceUrl ?: resultName,
                            timestamp = System.currentTimeMillis(),
                            mimeType = mimeType ?: "*/*"
                        )
                    )
                    Toast.makeText(appContext, "Download gespeichert: $resultName", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(appContext, "Download fehlgeschlagen", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    /** Picks a file name from Content-Disposition, URL, or fallback values. */
    fun resolveFileName(url: String?, contentDisposition: String?, mimeType: String?): String {
        var name: String? = null
        if (!contentDisposition.isNullOrBlank()) {
            val star = Regex("filename\\*\\s*=\\s*[^']*''([^;]+)", RegexOption.IGNORE_CASE)
                .find(contentDisposition)?.groupValues?.getOrNull(1)
            if (!star.isNullOrBlank()) {
                name = runCatching {
                    java.net.URLDecoder.decode(star.trim().trim('"'), "UTF-8")
                }.getOrNull()
            }
            if (name.isNullOrBlank()) {
                val plain = Regex("filename\\s*=\\s*\"([^\"]+)\"|filename\\s*=\\s*([^;]+)", RegexOption.IGNORE_CASE)
                    .find(contentDisposition)
                name = plain?.groupValues?.let { it[1].ifBlank { it[2] } }?.trim()?.trim('"')
            }
        }
        if (name.isNullOrBlank() && !url.isNullOrBlank()) {
            val last = runCatching { Uri.parse(url).lastPathSegment }.getOrNull()
            if (!last.isNullOrBlank()) {
                name = runCatching { java.net.URLDecoder.decode(last, "UTF-8") }.getOrNull()
            }
        }
        if (name.isNullOrBlank()) {
            name = runCatching { URLUtil.guessFileName(url ?: "", contentDisposition, mimeType) }.getOrNull()
        }
        var clean = (name ?: "Download").replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").trim()
        if (clean.isBlank() || clean == "." || clean == "..") clean = "Download"
        return clean
    }

    private fun uniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($index)$ext")
            index++
        }
        return candidate
    }

    private fun addRecord(context: Context, record: DownloadRecord) {
        val items = getAll(context).toMutableList()
        items.add(0, record)
        saveAll(context, items)
    }

    fun removeRecord(context: Context, id: String) {
        val items = getAll(context).toMutableList()
        items.removeAll { it.id == id }
        saveAll(context, items)
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_ITEMS)
            .apply()
    }

    fun openSystemDownloads(context: Context) {
        runCatching {
            val intent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "Download-Ordner konnte nicht geöffnet werden", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveAll(context: Context, items: List<DownloadRecord>) {
        val arr = JSONArray()
        items.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("fileName", item.fileName)
            obj.put("url", item.url)
            obj.put("timestamp", item.timestamp)
            obj.put("mimeType", item.mimeType)
            arr.put(obj)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ITEMS, arr.toString())
            .apply()
    }
}
