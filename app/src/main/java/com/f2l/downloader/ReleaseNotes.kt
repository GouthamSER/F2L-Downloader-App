package com.f2l.downloader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.TimeUnit

data class ReleaseNote(
    val version: String,
    val title: String,
    val date: String,
    val body: String,
    val url: String,
    val preRelease: Boolean = false
)

/** Release history: loaded from GitHub Releases, with a built-in copy for when the phone is offline. */
object ReleaseNotes {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** Shown offline or when GitHub has no releases yet. Newest first. */
    val bundled = listOf(
        ReleaseNote(
            "3.11.1", "F2L Downloader 3.11.1", "", """
            ## Fixed
            - Removed the dark boxes inside glass cards, banner and tab bar
            - Last download is no longer hidden behind the tab bar
            ## Changed
            - Search bar and sort button removed from Home for a cleaner look
        """.trimIndent(), "https://github.com/GouthamSER/F2L-Downloader-App/releases", false
        ),
        ReleaseNote(
            "3.11.0", "F2L Downloader 3.11.0", "", """
            ## New
            - Liquid Glass look: frosted layered surfaces, bright glass edges, soft shadows
            - Floating glass tab bar with a sliding highlight
            - Live drifting background glow
            - Live card on Home: total speed, overall progress, active/queued/done counts
        """.trimIndent(), "https://github.com/GouthamSER/F2L-Downloader-App/releases", false
        ),
        ReleaseNote(
            "3.10.0", "F2L Downloader 3.10.0", "", """
            ## New
            - Simpler menu: Home, YouTube, Settings (Downloads and Files tabs removed)
            - Folder button on Home opens your download folder
            - Parallel downloads (1–5): extra downloads wait in the queue
            - YouTube default quality in Settings
            - Color themes: OceanMint, Aurora, Sunset + AMOLED black
            - Silent notifications, finished sound, and "only notify when finished"
            - Storage card, Clear cache, Backup and Restore
            - Default User-Agent / Referer for all downloads
            - Swipe right on a download to pause or resume
            - Developer links, Report bug, Request feature, Share app, Donate
            """.trimIndent(), "https://github.com/${UpdateChecker.REPO}/releases"
        ),
        ReleaseNote(
            "3.6.0", "F2L Downloader 3.6.0", "", """
            ## New
            - YouTube downloads: pick Video quality or Audio (MP3 / M4A)
            - New app logo and OceanMint colors
            ## Fixed
            - Downloads no longer restart from 0% after the app is closed
            - Pause then Resume always works
            - Finished files no longer fail at the last step after a kill
            """.trimIndent(), "https://github.com/${UpdateChecker.REPO}/releases"
        )
    )

    suspend fun fetch(): List<ReleaseNote> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://api.github.com/repos/${UpdateChecker.REPO}/releases?per_page=15")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "F2LDownloader/${BuildConfig.VERSION_NAME}")
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("HTTP ${res.code}")
            val arr = JSONArray(res.body?.string().orEmpty())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    if (o.optBoolean("draft")) continue
                    val tag = o.optString("tag_name")
                    if (tag.isBlank()) continue
                    add(
                        ReleaseNote(
                            version = tag.removePrefix("v").removePrefix("V"),
                            title = o.optString("name").ifBlank { tag },
                            date = o.optString("published_at").take(10),
                            body = o.optString("body"),
                            url = o.optString("html_url", "https://github.com/${UpdateChecker.REPO}/releases"),
                            preRelease = o.optBoolean("prerelease")
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun ReleaseNotesScreen(
    accent: Color,
    textPrimary: Color,
    textSecondary: Color,
    surface: Color,
    onBack: () -> Unit,
    onOpen: (String) -> Unit
) {
    var notes by remember { mutableStateOf<List<ReleaseNote>?>(null) }
    var offline by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(attempt) {
        notes = null
        val online = runCatching { ReleaseNotes.fetch() }.getOrNull()
        if (online.isNullOrEmpty()) { notes = ReleaseNotes.bundled; offline = true }
        else { notes = online; offline = false }
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = textPrimary) }
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                Text("What's new", color = textPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    if (offline) "Offline copy — connect to the internet for the full list" else "Release updates from GitHub",
                    color = textSecondary, style = MaterialTheme.typography.bodySmall
                )
            }
            TextButton(onClick = { attempt++ }) { Text("Refresh", color = accent) }
        }
        Spacer(Modifier.height(12.dp))

        val list = notes
        if (list == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = accent) }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(list, key = { it.version + it.date }) { n ->
                    val installed = n.version == BuildConfig.VERSION_NAME.removePrefix("v")
                    val isNew = UpdateChecker.isNewer(n.version, BuildConfig.VERSION_NAME)
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(surface).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("v${n.version}", color = textPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            if (installed) Badge("Installed", accent)
                            else if (isNew) Badge("New", Color(0xFF4ADE80))
                            if (n.preRelease) { Spacer(Modifier.width(6.dp)); Badge("Pre-release", Color(0xFFF2A93B)) }
                            Spacer(Modifier.weight(1f))
                            if (n.date.isNotBlank()) Text(n.date, color = textSecondary, style = MaterialTheme.typography.labelSmall)
                        }
                        NoteBody(n.body, accent, textPrimary, textSecondary)
                        TextButton(onClick = { onOpen(n.url) }, contentPadding = PaddingValues(0.dp)) {
                            Text("Open on GitHub", color = accent, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Badge(text: String, color: Color) {
    Text(
        text, color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

/** Tiny Markdown subset used by GitHub release text: headings, bullets, **bold**, `code`. */
@Composable
private fun NoteBody(body: String, accent: Color, textPrimary: Color, textSecondary: Color) {
    val lines = body.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("```") }
    if (lines.isEmpty()) {
        Text("No notes for this version.", color = textSecondary, style = MaterialTheme.typography.bodySmall)
        return
    }
    fun clean(s: String) = s.replace("**", "").replace("__", "").replace("`", "")
    lines.forEach { l ->
        when {
            l.startsWith("#") -> Text(
                clean(l.trimStart('#', ' ')), color = accent,
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 6.dp)
            )
            l.startsWith("- ") || l.startsWith("* ") || l.startsWith("• ") -> Text(
                "•  " + clean(l.drop(2).trim()), color = textPrimary, style = MaterialTheme.typography.bodyMedium
            )
            else -> Text(clean(l), color = textSecondary, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
