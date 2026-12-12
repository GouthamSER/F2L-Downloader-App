package com.f2l.downloader

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class DownloadRepository(context: Context) {
    companion object { private val LOCK = Any() }

    private val prefs = context.getSharedPreferences("f2l_downloads", Context.MODE_PRIVATE)

    fun load(): List<DownloadItem> = synchronized(LOCK) { loadLocked() }

    /** Atomic read-modify-write for one item (service + UI both write this file). */
    fun update(id: Long, transform: (DownloadItem) -> DownloadItem) = synchronized(LOCK) {
        saveLocked(loadLocked().map { if (it.id == id) transform(it) else it })
    }

    fun exportRaw(): String = synchronized(LOCK) { prefs.getString("items", "[]") ?: "[]" }

    /** Replace the list with a backup. Returns false when the text is not a valid list. */
    fun importRaw(text: String): Boolean = synchronized(LOCK) {
        try {
            JSONArray(text) // validate
            prefs.edit().putString("items", text).apply()
            loadLocked() // make sure it parses into items
            true
        } catch (e: Exception) { false }
    }

    private fun loadLocked(): List<DownloadItem> {
        val a = JSONArray(prefs.getString("items", "[]") ?: "[]")
        return buildList {
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                add(DownloadItem(
                    id = o.getLong("id"),
                    url = o.getString("url"),
                    fileName = o.getString("fileName"),
                    folderUri = o.optString("folderUri", ""),
                    totalBytes = o.optLong("totalBytes", -1),
                    downloadedBytes = o.optLong("downloadedBytes", 0),
                    status = runCatching {
                        DownloadItem.Status.valueOf(o.optString("status", "QUEUED"))
                    }.getOrDefault(DownloadItem.Status.QUEUED),
                    error = if (o.has("error") && !o.isNull("error")) o.getString("error") else null,
                    connections = o.optInt("connections", 8),
                    userAgent = if (o.has("userAgent") && !o.isNull("userAgent")) o.getString("userAgent") else null,
                    referer = if (o.has("referer") && !o.isNull("referer")) o.getString("referer") else null,
                    customHeaders = if (o.has("customHeaders") && !o.isNull("customHeaders")) o.getString("customHeaders") else null,
                    isTorrent = o.optBoolean("isTorrent", false),
                    magnetHash = if (o.has("magnetHash") && !o.isNull("magnetHash")) o.getString("magnetHash") else null,
                    ytKind = o.optString("ytKind", "").ifEmpty { null },
                    ytFormat = o.optString("ytFormat", "").ifEmpty { null },
                    ytAudioExt = o.optString("ytAudioExt", "").ifEmpty { null },
                    ytAudioQuality = o.optString("ytAudioQuality", "").ifEmpty { null },
                    ytSize = o.optLong("ytSize", 0L)
                ))
            }
        }
    }

    fun save(items: List<DownloadItem>) = synchronized(LOCK) { saveLocked(items) }

    private fun saveLocked(items: List<DownloadItem>) {
        val a = JSONArray()
        items.forEach { item ->
            a.put(JSONObject().apply {
                put("id", item.id)
                put("url", item.url)
                put("fileName", item.fileName)
                put("folderUri", item.folderUri)
                put("totalBytes", item.totalBytes)
                put("downloadedBytes", item.downloadedBytes)
                put("status", item.status.name)
                put("connections", item.connections)
                if (item.error != null) put("error", item.error)
                if (item.userAgent != null) put("userAgent", item.userAgent)
                if (item.referer != null) put("referer", item.referer)
                if (item.customHeaders != null) put("customHeaders", item.customHeaders)
                if (item.isTorrent) put("isTorrent", true)
                if (item.magnetHash != null) put("magnetHash", item.magnetHash)
                if (item.ytKind != null) put("ytKind", item.ytKind)
                if (item.ytFormat != null) put("ytFormat", item.ytFormat)
                if (item.ytAudioExt != null) put("ytAudioExt", item.ytAudioExt)
                if (item.ytAudioQuality != null) put("ytAudioQuality", item.ytAudioQuality)
                if (item.ytSize > 0) put("ytSize", item.ytSize)
            })
        }
        prefs.edit().putString("items", a.toString()).apply()
    }
}
