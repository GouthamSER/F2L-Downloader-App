package com.f2l.downloader

import android.app.Application
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.net.URLDecoder

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = DownloadRepository(app)
    private val engine = DownloadEngine(app)
    val settings = SettingsRepository(app)
    private val _items = MutableStateFlow(repo.load())
    val items = _items.asStateFlow()

    companion object {
        const val WAIT_WIFI = "Waiting for Wi-Fi — resumes automatically"
    }

    // Auto-resume downloads that were waiting for Wi-Fi as soon as Wi-Fi comes back
    private val connectivity = app.getSystemService(ConnectivityManager::class.java)
    private val wifiCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            viewModelScope.launch {
                _items.value
                    .filter { it.status == DownloadItem.Status.PAUSED && it.error == WAIT_WIFI }
                    .forEach { start(it, skipWifiCheck = true) }
            }
        }
    }

    init {
        runCatching {
            connectivity?.registerNetworkCallback(
                NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build(),
                wifiCallback
            )
        }
    }

    init {
        reconcileStaleItems()
    }

    /**
     * App was closed from recents / process was killed while downloading: the saved list still says
     * DOWNLOADING (or QUEUED) but no download thread exists in this process. Resume them from their
     * part files (Auto-resume on) or mark them PAUSED so the buttons work and nothing looks fake-active.
     */
    private fun reconcileStaleItems() {
        val stale = _items.value.filter {
            (it.status == DownloadItem.Status.DOWNLOADING || it.status == DownloadItem.Status.QUEUED) &&
                !DownloadService.isRunning(it.id)
        }
        if (stale.isEmpty()) return
        stale.forEach { item ->
            update(item.id) { it.copy(status = DownloadItem.Status.PAUSED, speedBytesPerSec = 0, etaSeconds = -1) }
        }
        if (settings.autoResume) {
            stale.forEach { start(it) }
        }
    }

    override fun onCleared() {
        runCatching { connectivity?.unregisterNetworkCallback(wifiCallback) }
        super.onCleared()
    }

    fun add(
        url: String,
        folder: Uri,
        fileName: String? = null,
        connections: Int = 8,
        autoStart: Boolean = true,
        userAgent: String? = null,
        referer: String? = null,
        customHeaders: String? = null,
        forceRedownload: Boolean = false
    ) {
        val clean = url.trim()
        val userAgent = userAgent ?: settings.defaultUserAgent.trim().ifBlank { null }
        val referer = referer ?: settings.defaultReferer.trim().ifBlank { null }
        val isMagnet = DownloadEngine.isMagnet(clean)
        if (!isMagnet && !clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
            return
        }

        // Prevent duplicate downloads for the exact same URL
        if (!forceRedownload) {
            val existing = _items.value.find { it.url.equals(clean, ignoreCase = true) }
            if (existing != null) {
                when (existing.status) {
                    DownloadItem.Status.DOWNLOADING, DownloadItem.Status.QUEUED -> {
                        // Already active - do not create a duplicate download
                        return
                    }
                    DownloadItem.Status.PAUSED, DownloadItem.Status.FAILED -> {
                        // Resume or retry the existing download instead of creating a duplicate
                        if (autoStart) start(existing)
                        return
                    }
                    DownloadItem.Status.COMPLETED -> {
                        // Check if file still exists on disk
                        val tree = runCatching {
                            androidx.documentfile.provider.DocumentFile.fromTreeUri(getApplication(), Uri.parse(existing.folderUri))
                        }.getOrNull()
                        val file = tree?.findFile(existing.fileName)
                        if (file != null && file.exists() && (existing.totalBytes <= 0 || file.length() == existing.totalBytes)) {
                            // File already completely downloaded! Do not re-download
                            return
                        }
                    }
                    else -> {}
                }
            }
        }

        val requestedName = fileName?.trim().takeUnless { it.isNullOrBlank() }
        val id = System.currentTimeMillis()
        val magnetInfo = if (isMagnet) DownloadEngine.parseMagnetUri(clean) else null

        val defaultName = if (isMagnet) {
            val name = requestedName ?: magnetInfo?.displayName ?: "torrent-${magnetInfo?.infoHash?.take(8) ?: id}"
            if (name.endsWith(".torrent", ignoreCase = true) || name.endsWith(".magnet", ignoreCase = true)) name else "$name.torrent"
        } else {
            requestedName ?: guessName(clean)
        }

        val tree = runCatching {
            androidx.documentfile.provider.DocumentFile.fromTreeUri(getApplication(), folder)
        }.getOrNull()
        val uniqueName = if (tree != null) getUniqueFileName(tree, defaultName, clean) else defaultName

        val item = DownloadItem(
            id = id,
            url = clean,
            fileName = uniqueName,
            folderUri = folder.toString(),
            connections = 1, // single connection, single resumable file (server limits parallel streams per IP)
            status = if (autoStart) DownloadItem.Status.QUEUED else DownloadItem.Status.PAUSED,
            userAgent = userAgent?.trim()?.takeIf { it.isNotEmpty() },
            referer = referer?.trim()?.takeIf { it.isNotEmpty() },
            customHeaders = customHeaders?.trim()?.takeIf { it.isNotEmpty() },
            isTorrent = isMagnet,
            magnetHash = magnetInfo?.infoHash,
            speedHistory = emptyList()
        )
        setItems(listOf(item) + _items.value)

        if (requestedName == null && !isMagnet) {
            viewModelScope.launch {
                val resolved = runCatching {
                    engine.resolveFileName(clean, item.userAgent, item.referer, item.customHeaders)
                }.getOrNull()
                val current = _items.value.find { it.id == id } ?: return@launch
                var targetName = resolved ?: current.fileName
                if (tree != null) {
                    targetName = getUniqueFileName(tree, targetName, clean)
                }
                if (targetName != current.fileName) {
                    update(id) { it.copy(fileName = targetName) }
                }
                if (autoStart) start(_items.value.first { it.id == id })
            }
        } else if (autoStart) {
            start(item)
        }
    }

    private val ytWaiting = ArrayDeque<Long>()
    private val maxYtParallel = 2

    /** Playlist: add every picked video; only [maxYtParallel] run at once, the rest wait (QUEUED) and start as others finish. */
    fun addYoutubePlaylist(entries: List<YtDlpEngine.PlaylistEntry>, folder: Uri, option: YtDlpEngine.Option) {
        if (entries.isEmpty()) return
        val tree = runCatching {
            androidx.documentfile.provider.DocumentFile.fromTreeUri(getApplication(), folder)
        }.getOrNull()
        val ext = if (option.isAudio) (option.audioExt ?: "mp3") else "mp4"
        val base = System.currentTimeMillis()
        val used = HashSet<String>()
        val created = entries.mapIndexed { i, e ->
            val stem = YtDlpEngine.safeName(e.title) + if (option.isAudio) "" else " [${option.label}]"
            var name = if (tree != null) getUniqueFileName(tree, "$stem.$ext", e.url + option.label) else "$stem.$ext"
            if (!used.add(name.lowercase())) { name = "$stem (${i + 1}).$ext"; used.add(name.lowercase()) }
            DownloadItem(
                id = base + i,
                url = e.url,
                fileName = name,
                folderUri = folder.toString(),
                totalBytes = -1L,
                connections = 1,
                status = DownloadItem.Status.QUEUED,
                ytKind = if (option.isAudio) "audio" else "video",
                ytFormat = option.selector,
                ytAudioExt = option.audioExt,
                ytAudioQuality = option.audioQuality,
                ytSize = 0L
            )
        }
        setItems(created + _items.value)
        ytWaiting.addAll(created.map { it.id })
        pumpYtQueue()
    }

    /** Start waiting playlist items while fewer than [maxYtParallel] YouTube downloads are running. */
    fun pumpYtQueue() {
        pumpYtOnly()
        // generic queue: oldest waiting item first, as long as slots are free
        val waitingYt = ytWaiting.toSet()
        var free = settings.maxParallel.coerceAtLeast(1) - _items.value.count { it.status == DownloadItem.Status.DOWNLOADING }
        if (free <= 0) return
        _items.value
            .filter { it.status == DownloadItem.Status.QUEUED && it.id !in waitingYt }
            .sortedBy { it.id }
            .forEach { if (free > 0) { start(it); free-- } }
    }

    private fun pumpYtOnly() {
        var slots = maxYtParallel - _items.value.count { it.ytKind != null && it.status == DownloadItem.Status.DOWNLOADING }
        while (slots > 0 && ytWaiting.isNotEmpty()) {
            val id = ytWaiting.removeFirst()
            val item = _items.value.find { it.id == id } ?: continue
            if (item.status != DownloadItem.Status.QUEUED) continue
            start(item)
            slots--
        }
    }

    /** YouTube link: user picked a quality (video) or MP3/M4A (audio) in the YouTube panel. */
    fun addYoutube(url: String, folder: Uri, info: YtDlpEngine.Info, option: YtDlpEngine.Option, autoStart: Boolean = true) {
        val clean = url.trim()
        val ext = if (option.isAudio) (option.audioExt ?: "mp3") else "mp4"
        val base = YtDlpEngine.safeName(info.title) + if (option.isAudio) "" else " [${option.label}]"
        val tree = runCatching {
            androidx.documentfile.provider.DocumentFile.fromTreeUri(getApplication(), folder)
        }.getOrNull()
        val name = if (tree != null) getUniqueFileName(tree, "$base.$ext", clean + option.label) else "$base.$ext"
        val id = System.currentTimeMillis()
        val item = DownloadItem(
            id = id,
            url = clean,
            fileName = name,
            folderUri = folder.toString(),
            totalBytes = option.approxBytes.takeIf { it > 0 } ?: -1L,
            connections = 1,
            status = if (autoStart) DownloadItem.Status.QUEUED else DownloadItem.Status.PAUSED,
            ytKind = if (option.isAudio) "audio" else "video",
            ytFormat = option.selector,
            ytAudioExt = option.audioExt,
            ytAudioQuality = option.audioQuality,
            ytSize = option.approxBytes
        )
        setItems(listOf(item) + _items.value)
        if (autoStart) start(item)
    }

    /**
     * Server / Telegram names often hold characters Android storage refuses (": * ? " < > | / \\", control chars)
     * or are far too long -> createFile() returns null -> "Couldn't write the file to your folder".
     */
    private fun sanitizeFileName(raw: String): String {
        val n = raw.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim().trim('.', ' ')
        if (n.isEmpty()) return "download-${System.currentTimeMillis()}.bin"
        val dot = n.lastIndexOf('.')
        val ext = if (dot > 0 && n.length - dot <= 8) n.substring(dot) else ""
        var base = if (ext.isEmpty()) n else n.substring(0, dot)
        if (base.length > 120) base = base.substring(0, 120).trim()
        return base + ext
    }

    private fun getUniqueFileName(
        tree: androidx.documentfile.provider.DocumentFile,
        rawName: String,
        url: String
    ): String {
        val baseName = sanitizeFileName(rawName)
        val existingFile = tree.findFile(baseName) ?: return baseName
        val existingItem = _items.value.find { it.url.equals(url, ignoreCase = true) && it.fileName == baseName }
        if (existingItem != null) return baseName

        val dot = baseName.lastIndexOf('.')
        val namePart = if (dot != -1) baseName.substring(0, dot) else baseName
        val extPart = if (dot != -1) baseName.substring(dot) else ""
        var counter = 1
        while (true) {
            val candidate = "$namePart ($counter)$extPart"
            if (tree.findFile(candidate) == null) return candidate
            counter++
        }
    }

    fun addBatch(
        urls: List<String>,
        folder: Uri,
        connections: Int = 8,
        autoStart: Boolean = true,
        userAgent: String? = null,
        referer: String? = null,
        customHeaders: String? = null
    ) {
        val uniqueUrls = urls.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        uniqueUrls.forEach { clean ->
            add(
                url = clean,
                folder = folder,
                fileName = null,
                connections = connections,
                autoStart = autoStart,
                userAgent = userAgent,
                referer = referer,
                customHeaders = customHeaders
            )
        }
    }

    fun extractUrls(text: String): List<String> {
        val regex = Regex("""(https?://[^\s<>"'{}|\\^`]+|magnet:[^\s<>"'{}|\\^`]+)""", RegexOption.IGNORE_CASE)
        return regex.findAll(text).map { it.value.trim() }.filter { it.isNotEmpty() }.distinct().toList()
    }

    fun start(item: DownloadItem, skipWifiCheck: Boolean = false) {
        if (!skipWifiCheck && settings.wifiOnly && !isOnWifi()) {
            update(item.id) { it.copy(status = DownloadItem.Status.PAUSED, error = WAIT_WIFI, speedBytesPerSec = 0) }
            return
        }
        // Max parallel downloads: extra ones wait in the queue and start when a slot frees up
        val running = _items.value.count { it.id != item.id && it.status == DownloadItem.Status.DOWNLOADING }
        if (running >= settings.maxParallel.coerceAtLeast(1)) {
            update(item.id) { it.copy(status = DownloadItem.Status.QUEUED, error = null, speedBytesPerSec = 0) }
            return
        }
        // old items may still carry an illegal name (":" etc.) -> fix it before the engine tries to create the file
        val safeName = if (item.isTorrent) item.fileName else sanitizeFileName(item.fileName)
        update(item.id) { it.copy(status = DownloadItem.Status.DOWNLOADING, error = null, fileName = safeName) }
        val i = Intent(getApplication(), DownloadService::class.java).apply {
            action = DownloadService.ACTION_START
            putExtra("id", item.id)
            putExtra("url", item.url)
            putExtra("name", safeName)
            putExtra("tree", item.folderUri)
            putExtra("connections", item.connections)
            putExtra("retryAttempts", settings.retryAttempts)
            putExtra("notifications", settings.notifications)
            putExtra("userAgent", item.userAgent)
            putExtra("referer", item.referer)
            putExtra("customHeaders", item.customHeaders)
            putExtra("ytKind", item.ytKind)
            putExtra("ytFormat", item.ytFormat)
            putExtra("ytAudioExt", item.ytAudioExt)
            putExtra("ytAudioQuality", item.ytAudioQuality)
            putExtra("ytSize", item.ytSize)
        }
        try {
            ContextCompat.startForegroundService(getApplication(), i)
        } catch (e: Exception) {
            // Android blocks starting a foreground service while the app is in background
            update(item.id) { it.copy(status = DownloadItem.Status.PAUSED, error = "Tap Resume to continue", speedBytesPerSec = 0) }
        }
    }

    fun pause(item: DownloadItem) {
        getApplication<Application>().startService(
            Intent(getApplication(), DownloadService::class.java)
                .setAction(DownloadService.ACTION_PAUSE)
                .putExtra("id", item.id)
        )
        update(item.id) { it.copy(status = DownloadItem.Status.PAUSED, speedBytesPerSec = 0) }
        pumpYtQueue()
    }

    fun delete(item: DownloadItem) {
        getApplication<Application>().startService(
            Intent(getApplication(), DownloadService::class.java)
                .setAction(DownloadService.ACTION_CANCEL)
                .putExtra("id", item.id)
                .putExtra("tree", item.folderUri)
                .putExtra("name", item.fileName)
        )
        ytWaiting.remove(item.id)
        setItems(_items.value.filterNot { it.id == item.id })
        pumpYtQueue()
    }

    /** After a backup import: show what is now saved. */
    fun reloadFromRepo() { _items.value = repo.load() }

    /** Backup text for the download list. */
    fun exportDownloadsRaw(): String = repo.exportRaw()
    fun importDownloadsRaw(text: String): Boolean {
        if (!repo.importRaw(text)) return false
        // nothing is running after an import: show active ones as paused so the buttons work
        setItems(repo.load().map {
            if (it.status == DownloadItem.Status.DOWNLOADING || it.status == DownloadItem.Status.QUEUED)
                it.copy(status = DownloadItem.Status.PAUSED, speedBytesPerSec = 0) else it
        })
        return true
    }

    /** Space used by yt-dlp temp data of downloads that are finished or gone (safe to remove). */
    fun staleCacheDirs(): List<java.io.File> {
        val app = getApplication<Application>()
        val root = java.io.File(app.getExternalFilesDir(null) ?: app.filesDir, "ytdlp")
        val keep = _items.value.filter {
            it.status == DownloadItem.Status.DOWNLOADING || it.status == DownloadItem.Status.QUEUED || it.status == DownloadItem.Status.PAUSED
        }.map { it.id.toString() }.toSet()
        return root.listFiles()?.filter { it.isDirectory && it.name !in keep } ?: emptyList()
    }

    fun update(id: Long, transform: (DownloadItem) -> DownloadItem) =
        setItems(_items.value.map { if (it.id == id) transform(it) else it })

    fun applyProgress(
        id: Long,
        downloaded: Long,
        total: Long,
        speed: Long,
        resolvedName: String? = null
    ) {
        if (speed < 0) { // finalizing: joining parts into the final file
            update(id) { it.copy(downloadedBytes = downloaded, totalBytes = if (total > 0) total else it.totalBytes, speedBytesPerSec = -1, etaSeconds = -1) }
            return
        }
        update(id) {
            val updatedHistory = (it.speedHistory + speed).takeLast(30)
            it.copy(
                fileName = resolvedName ?: it.fileName,
                downloadedBytes = downloaded,
                totalBytes = if (total > 0) total else it.totalBytes,
                speedBytesPerSec = speed,
                speedHistory = updatedHistory,
                etaSeconds = if (total > downloaded && speed > 0) (total - downloaded) / speed else -1
            )
        }
    }

    private fun isOnWifi(): Boolean {
        val cm = getApplication<Application>().getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    private fun setItems(value: List<DownloadItem>) {
        _items.value = value
        repo.save(value)
    }

    private fun guessName(url: String): String = try {
        val last = java.net.URI(url).path.substringAfterLast('/', "")
        URLDecoder.decode(last, "UTF-8").ifBlank { "download-${System.currentTimeMillis()}.bin" }
    } catch (_: Exception) { "download-${System.currentTimeMillis()}.bin" }
}
