@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.f2l.downloader

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.util.Locale

// ---- Palettes: ocean (cyan/teal), aurora (indigo/violet), sunset (orange/rose). Chosen in Settings. ----
private var BgDark = Color(0xFF04141C)
private var Surface1 = Color(0xFF082630)
private var Surface2 = Color(0xFF0C3340)
private var AccentBlue = Color(0xFF14C8D8)
private var TextPrimary = Color(0xFFECFEFF)
private var TextSecondary = Color(0xFF8FBFC4)
private var Blob1 = Color(0xFF0891B2)
private var Blob2 = Color(0xFF3B82F6)
private var Blob3 = Color(0xFF10B981)
private val GreenOk = Color(0xFF4ADE80)
private val AmberWarn = Color(0xFFF2A93B)
private val RedErr = Color(0xFFE0554F)
private val PurpleMagnet = Color(0xFFA855F7)
private var isLightMode = false

private class PaletteSpec(
    val accent: Long, val blobs: Triple<Long, Long, Long>,
    val dark: List<Long>,   // bg, surface1, surface2, textPrimary, textSecondary
    val light: List<Long>
)

private val PALETTES = mapOf(
    "ocean" to PaletteSpec(
        0xFF14C8D8, Triple(0xFF0891B2, 0xFF3B82F6, 0xFF10B981),
        listOf(0xFF04141C, 0xFF082630, 0xFF0C3340, 0xFFECFEFF, 0xFF8FBFC4),
        listOf(0xFFF0FAFA, 0xFFFFFFFF, 0xFFDDF1F2, 0xFF062027, 0xFF4B6B70)
    ),
    "aurora" to PaletteSpec(
        0xFF8B7CFF, Triple(0xFF4F46E5, 0xFFC026D3, 0xFF0EA5E9),
        listOf(0xFF0B1020, 0xFF121A36, 0xFF1B2347, 0xFFECEFFF, 0xFF9CA6D6),
        listOf(0xFFF4F3FF, 0xFFFFFFFF, 0xFFE7E5FB, 0xFF1A1740, 0xFF5B5890)
    ),
    "sunset" to PaletteSpec(
        0xFFFB923C, Triple(0xFFF97316, 0xFFE11D48, 0xFF7C3AED),
        listOf(0xFF1A0B1E, 0xFF2A1230, 0xFF3B1A40, 0xFFFFF1E6, 0xFFD1A89A),
        listOf(0xFFFFF6F0, 0xFFFFFFFF, 0xFFFDE6D8, 0xFF3A1A12, 0xFF8A5A4A)
    )
)

private fun applyPalette(mode: String, theme: String = "ocean", amoled: Boolean = false) {
    isLightMode = mode == "light"
    val spec = PALETTES[theme] ?: PALETTES.getValue("ocean")
    val c = if (isLightMode) spec.light else spec.dark
    BgDark = Color(c[0]); Surface1 = Color(c[1]); Surface2 = Color(c[2])
    TextPrimary = Color(c[3]); TextSecondary = Color(c[4])
    AccentBlue = Color(spec.accent)
    Blob1 = Color(spec.blobs.first); Blob2 = Color(spec.blobs.second); Blob3 = Color(spec.blobs.third)
    if (amoled && !isLightMode) {
        // true black: saves battery on OLED screens
        BgDark = Color(0xFF000000); Surface1 = Color(0xFF0A0A0A); Surface2 = Color(0xFF151515)
    }
}

private fun colorScheme() = if (isLightMode) {
    lightColorScheme(
        background = BgDark, surface = Surface1, surfaceVariant = Surface2,
        primary = AccentBlue, onPrimary = Color.White,
        onBackground = TextPrimary, onSurface = TextPrimary,
        secondary = TextSecondary, error = RedErr
    )
} else {
    darkColorScheme(
        background = BgDark, surface = Surface1, surfaceVariant = Surface2,
        primary = AccentBlue, onPrimary = Color.White,
        onBackground = TextPrimary, onSurface = TextPrimary,
        secondary = TextSecondary, error = RedErr
    )
}

// ---- Liquid Glass v2.5: blurred glow background + frosted translucent surfaces ----

@Composable
private fun GlassBackground(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(BgDark)) {
        val blobAlpha = if (isLightMode) 0.35f else 0.62f
        val drift = rememberInfiniteTransition(label = "drift")
        val d1 by drift.animateFloat(-30f, 30f, infiniteRepeatable(tween(9000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "d1")
        val d2 by drift.animateFloat(25f, -35f, infiniteRepeatable(tween(11000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "d2")
        val d3 by drift.animateFloat(-20f, 40f, infiniteRepeatable(tween(13000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "d3")
        Box(
            Modifier.size(260.dp).offset((-70 + d1).dp, (-60 + d2).dp).align(Alignment.TopStart)
                .graphicsLayer { alpha = blobAlpha; renderEffect = blurEffect(70f) }
                .background(Brush.radialGradient(listOf(Blob1, Color.Transparent)), CircleShape)
        )
        Box(
            Modifier.size(230.dp).offset((70 + d2).dp, (260 + d3).dp).align(Alignment.TopEnd)
                .graphicsLayer { alpha = blobAlpha; renderEffect = blurEffect(70f) }
                .background(Brush.radialGradient(listOf(Blob2, Color.Transparent)), CircleShape)
        )
        Box(
            Modifier.size(200.dp).offset((-40 + d3).dp, (60 + d1).dp).align(Alignment.BottomStart)
                .graphicsLayer { alpha = blobAlpha; renderEffect = blurEffect(70f) }
                .background(Brush.radialGradient(listOf(Blob3, Color.Transparent)), CircleShape)
        )
        content()
    }
}

private fun blurEffect(radiusPx: Float): androidx.compose.ui.graphics.RenderEffect? =
    if (android.os.Build.VERSION.SDK_INT >= 31) {
        android.graphics.RenderEffect
            .createBlurEffect(radiusPx, radiusPx, android.graphics.Shader.TileMode.DECAL)
            .asComposeRenderEffect()
    } else null

private fun Modifier.glass(radius: androidx.compose.ui.unit.Dp = 20.dp, strong: Boolean = false): Modifier {
    val shape = RoundedCornerShape(radius)
    val hi = if (isLightMode) 0.75f else if (strong) 0.26f else 0.17f
    val lo = if (isLightMode) 0.40f else if (strong) 0.09f else 0.05f
    val fill = Brush.linearGradient(
        0f to Color.White.copy(alpha = hi), 1f to Color.White.copy(alpha = lo),
        start = Offset(0f, 0f), end = Offset(600f, 900f)
    )
    // specular rim: bright top-left edge, faint middle, soft bounce light bottom-right
    val rim = Brush.linearGradient(
        0f to Color.White.copy(alpha = if (isLightMode) 0.95f else 0.60f),
        0.45f to Color.White.copy(alpha = if (isLightMode) 0.25f else 0.06f),
        1f to Color.White.copy(alpha = if (isLightMode) 0.60f else 0.28f),
        start = Offset(0f, 0f), end = Offset(500f, 700f)
    )
    return this
        .shadow(
            elevation = if (strong) 14.dp else 8.dp, shape = shape, clip = false,
            ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = AccentBlue.copy(alpha = 0.25f)
        )
        .clip(shape)
        .background(fill)
        .drawWithContent {
            drawContent()
            // top sheen: soft light band along the upper edge like curved glass
            drawRect(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (isLightMode) 0.35f else 0.12f),
                    1f to Color.Transparent,
                    endY = size.height * 0.42f
                ),
                size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.42f)
            )
        }
        .border(1.2.dp, rim, shape)
}

class MainActivity : ComponentActivity() {
    private val vm by viewModels<MainViewModel>()
    private var incomingUrl = ""

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val id = intent.getLongExtra("id", 0L)
            when (intent.action) {
                DownloadService.ACTION_PROGRESS -> {
                    if (intent.getBooleanExtra("paused", false)) {
                        vm.update(id) { it.copy(status = DownloadItem.Status.PAUSED, speedBytesPerSec = 0) }
                    } else {
                        val name = intent.getStringExtra("name")
                        vm.applyProgress(
                            id = id,
                            downloaded = intent.getLongExtra("downloaded", 0),
                            total = intent.getLongExtra("total", -1),
                            speed = intent.getLongExtra("speed", 0),
                            resolvedName = name
                        )
                        vm.update(id) { it.copy(status = DownloadItem.Status.DOWNLOADING, error = null) }
                    }
                }
                DownloadService.ACTION_FINISHED ->
                    vm.update(id) {
                        it.copy(
                            status = DownloadItem.Status.COMPLETED,
                            downloadedBytes = if (it.totalBytes > 0) it.totalBytes else it.downloadedBytes,
                            speedBytesPerSec = 0,
                            etaSeconds = -1
                        )
                    }.also { vm.pumpYtQueue() }
                DownloadService.ACTION_FAILED ->
                    vm.update(id) { it.copy(status = DownloadItem.Status.FAILED, error = intent.getStringExtra("error"), speedBytesPerSec = 0) }.also { vm.pumpYtQueue() }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SettingsRepository(application).let { applyPalette(it.themeMode, it.accentTheme, it.amoled) }
        if (intent?.action == Intent.ACTION_SEND) {
            incomingUrl = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        } else if (intent?.action == Intent.ACTION_VIEW) {
            incomingUrl = intent.dataString?.trim().orEmpty()
        }
        val filter = IntentFilter().apply {
            addAction(DownloadService.ACTION_PROGRESS)
            addAction(DownloadService.ACTION_FINISHED)
            addAction(DownloadService.ACTION_FAILED)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent {
            MaterialTheme(colorScheme = colorScheme(), typography = AppTypography) {
                F2LApp(vm, incomingUrl)
            }
        }
    }

    override fun onDestroy() {
        unregisterReceiver(receiver)
        super.onDestroy()
    }
}

private enum class Tab { HOME, YOUTUBE, SETTINGS }
private enum class StatusFilter { ALL, ACTIVE, COMPLETED, FAILED }
private enum class SortMode(val label: String) { NEWEST("Newest first"), OLDEST("Oldest first"), NAME("Name A–Z"), SIZE("Size (largest)") }

@Composable
fun F2LApp(vm: MainViewModel, sharedUrl: String) {
    var showSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(1800); showSplash = false }

    // Update check on startup (max once per 12h, silent when up to date / offline)
    var startupUpdate by remember { mutableStateOf<UpdateChecker.UpdateInfo?>(null) }
    LaunchedEffect(Unit) {
        delay(4000)
        val st = vm.settings
        if (st.autoUpdateCheck && System.currentTimeMillis() - st.lastUpdateCheck > 12 * 3600_000L) {
            when (val r = UpdateChecker.check()) {
                is UpdateChecker.Result.Available -> { st.lastUpdateCheck = System.currentTimeMillis(); startupUpdate = r.info }
                is UpdateChecker.Result.UpToDate -> st.lastUpdateCheck = System.currentTimeMillis()
                is UpdateChecker.Result.Error -> {}
            }
        }
    }

    // Clipboard link banner: offer to download a copied link
    val clipboard = LocalClipboardManager.current
    var clipUrl by remember { mutableStateOf<String?>(null) }
    var dismissedClip by remember { mutableStateOf("") }
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeTick++ }
    LaunchedEffect(resumeTick) {
        delay(600) // clipboard is only readable once the window has focus
        if (!vm.settings.clipboardBanner) { clipUrl = null; return@LaunchedEffect }
        val found = vm.extractUrls(clipboard.getText()?.text.orEmpty()).firstOrNull()
        clipUrl = if (found != null && found != dismissedClip && vm.items.value.none { it.url.equals(found, true) }) found else null
    }

    if (showSplash) {
        SplashScreen()
        return
    }

    val items by vm.items.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val appContext = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()
    val statusMemo = remember { mutableMapOf<Long, DownloadItem.Status>() }
    // Live feedback: buzz + snackbar when a download finishes or fails
    LaunchedEffect(items) {
        items.forEach { d ->
            val prev = statusMemo[d.id]
            if (prev == DownloadItem.Status.DOWNLOADING && d.status != prev) {
                if (d.status == DownloadItem.Status.COMPLETED) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    uiScope.launch {
                        val r = snackbar.showSnackbar("Done: ${d.fileName}", actionLabel = "Open", duration = SnackbarDuration.Short)
                        if (r == SnackbarResult.ActionPerformed) openDownloadedFile(appContext, d)
                    }
                } else if (d.status == DownloadItem.Status.FAILED) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    uiScope.launch { snackbar.showSnackbar("Failed: ${d.fileName}", duration = SnackbarDuration.Short) }
                }
            }
            statusMemo[d.id] = d.status
        }
    }
    // A YouTube link shared into F2L opens the YouTube tab (quality picker); anything else opens the Add screen.
    val sharedYt = remember(sharedUrl) {
        vm.extractUrls(sharedUrl).firstOrNull()?.takeIf { YtDlpEngine.isYoutube(it) }
    }
    var tab by remember { mutableStateOf(if (sharedYt != null) Tab.YOUTUBE else Tab.HOME) }
    var showAddScreen by remember { mutableStateOf(sharedUrl.isNotBlank() && sharedYt == null) }
    var prefillUrl by remember { mutableStateOf(sharedUrl) }
    var ytPrefill by remember { mutableStateOf(sharedYt.orEmpty()) }

    var showOnboarding by remember { mutableStateOf(vm.settings.defaultFolderUri == null) }
    if (showOnboarding) {
        OnboardingScreen(
            onDone = { folderUri ->
                folderUri?.let { vm.settings.defaultFolderUri = it.toString() }
                showOnboarding = false
            }
        )
        return
    }

    if (showAddScreen) {
        BackHandler { showAddScreen = false }
        AddDownloadScreen(
            vm = vm,
            initialUrl = prefillUrl,
            defaultFolder = vm.settings.defaultFolderUri?.let { runCatching { Uri.parse(it) }.getOrNull() },
            onBack = { showAddScreen = false },
            onStart = { url, name, folder, connections, autoStart, userAgent, referer, customHeaders ->
                vm.add(
                    url = url,
                    folder = folder,
                    fileName = name.takeIf { it.isNotBlank() },
                    connections = connections,
                    autoStart = autoStart,
                    userAgent = userAgent,
                    referer = referer,
                    customHeaders = customHeaders
                )
                showAddScreen = false
                tab = Tab.HOME
            },
            onBatchStart = { urls, folder, connections, autoStart, userAgent, referer, customHeaders ->
                vm.addBatch(
                    urls = urls,
                    folder = folder,
                    connections = connections,
                    autoStart = autoStart,
                    userAgent = userAgent,
                    referer = referer,
                    customHeaders = customHeaders
                )
                showAddScreen = false
                tab = Tab.HOME
            }
        )
        return
    }

    var showExitDialog by remember { mutableStateOf(false) }
    val activeCount = items.count { it.status == DownloadItem.Status.DOWNLOADING || it.status == DownloadItem.Status.QUEUED }

    BackHandler {
        if (tab != Tab.HOME) tab = Tab.HOME else showExitDialog = true
    }

    if (showExitDialog) {
        val activity = (LocalContext.current as? android.app.Activity)
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("Exit F2L Downloader?") },
            text = {
                Text(
                    if (activeCount > 0) "$activeCount download${if (activeCount > 1) "s" else ""} will keep running in the background."
                    else "Are you sure you want to exit?"
                )
            },
            confirmButton = { TextButton(onClick = { activity?.finish() }) { Text("Yes", color = RedErr) } },
            dismissButton = { TextButton(onClick = { showExitDialog = false }) { Text("No") } }
        )
    }

    startupUpdate?.let { info -> UpdateDialog(info) { startupUpdate = null } }

    GlassBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(top = 6.dp, start = 14.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        Modifier.glass(radius = 50.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Download, null, tint = AccentBlue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("F2L", color = TextPrimary, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    if (tab == Tab.HOME) {
                        // shortcut to the download folder (replaces the old Files tab)
                        Box(
                            Modifier.glass(radius = 50.dp).clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                openDefaultFolder(appContext, vm.settings.defaultFolderUri)
                            }.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.FolderOpen, "Open download folder", tint = AccentBlue, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Folder", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbar) },
            floatingActionButton = {
                AnimatedVisibility(
                    visible = tab == Tab.HOME,
                    enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
                    exit = scaleOut() + fadeOut()
                ) {
                    FloatingActionButton(
                        onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); prefillUrl = ""; showAddScreen = true },
                        containerColor = Color.Transparent,
                        modifier = Modifier.glass(radius = 20.dp)
                    ) {
                        Icon(Icons.Default.Add, "Add download", tint = AccentBlue)
                    }
                }
            },
            bottomBar = {
                BottomBar(tab) {
                    if (it != tab) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    tab = it
                }
            }
        ) { pad ->
            Column(Modifier.padding(pad).fillMaxSize()) {
                val copied = clipUrl
                if (tab == Tab.HOME && copied != null) {
                    ClipboardBanner(
                        url = copied,
                        onDownload = {
                            dismissedClip = copied; clipUrl = null
                            if (YtDlpEngine.isYoutube(copied)) { ytPrefill = copied; tab = Tab.YOUTUBE }
                            else { prefillUrl = copied; showAddScreen = true }
                        },
                        onDismiss = { dismissedClip = copied; clipUrl = null }
                    )
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Crossfade(targetState = tab, animationSpec = tween(220), label = "tab") { t ->
                        when (t) {
                            Tab.HOME -> DownloadListScreen(items, showFilters = true, filterDefault = StatusFilter.ALL, vm = vm)
                            Tab.YOUTUBE -> YouTubeScreen(vm, items, ytPrefill)
                            Tab.SETTINGS -> SettingsScreen(vm)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingScreen(onDone: (Uri?) -> Unit) {
    val context = LocalContext.current
    var step by remember { mutableStateOf(0) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    val guideRepo = remember { SettingsRepository(context.applicationContext) }
    fun afterFolder(uri: Uri?) {
        pickedUri = uri
        if (guideRepo.guideSeen) onDone(uri) else step = 2
    }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { step = 1 }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
        afterFolder(uri)
    }

    GlassBackground {
        Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.fillMaxWidth().glass(radius = 24.dp).padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(R.drawable.f2l_logo),
                    contentDescription = null,
                    modifier = Modifier.size(72.dp).clip(RoundedCornerShape(18.dp))
                )
                Spacer(Modifier.height(20.dp))
                if (step == 0) {
                    Icon(Icons.Default.Notifications, null, tint = AccentBlue, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("Stay updated on your downloads", color = TextPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "F2L Downloader shows progress, speed, and completion in a notification while it downloads in the background.",
                        color = TextSecondary, style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = {
                            if (android.os.Build.VERSION.SDK_INT >= 33) {
                                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else step = 1
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                    ) { Text("Allow notifications") }
                    TextButton(onClick = { step = 1 }) { Text("Skip", color = TextSecondary) }
                } else if (step == 2) {
                    Icon(Icons.Default.Lightbulb, null, tint = AccentBlue, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("How to download", color = TextPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    listOf(
                        "1. Copy a link in your browser — F2L offers to download it.",
                        "2. Or tap Share in any app and choose F2L Downloader.",
                        "3. Or tap the + button and paste one or many links.",
                        "Pause and resume any time — progress is never lost."
                    ).forEach {
                        Text(it, color = TextSecondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp))
                    }
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = { guideRepo.guideSeen = true; onDone(pickedUri) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                    ) { Text("Get started") }
                } else {
                    Icon(Icons.Default.Folder, null, tint = AccentBlue, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("Choose where to save files", color = TextPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Pick a default download folder. You grant F2L access to just this folder — nothing else on your device.",
                        color = TextSecondary, style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = { folderPicker.launch(null) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                    ) { Text("Choose folder") }
                    TextButton(onClick = { afterFolder(null) }) { Text("Skip for now", color = TextSecondary) }
                }
            }
        }
    }
}

@Composable
private fun SplashScreen() {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val logoScale by animateFloatAsState(
        if (shown) 1f else 0.55f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow), label = "logoScale"
    )
    val logoAlpha by animateFloatAsState(if (shown) 1f else 0f, tween(600), label = "logoAlpha")
    Box(
        Modifier.fillMaxSize().background(BgDark),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(R.drawable.f2l_logo),
                contentDescription = "F2L Downloader",
                modifier = Modifier.size(120.dp)
                    .graphicsLayer { scaleX = logoScale; scaleY = logoScale; alpha = logoAlpha }
                    .clip(RoundedCornerShape(28.dp))
            )
            Spacer(Modifier.height(20.dp))
            Text("F2L Downloader", color = TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.tagline), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(32.dp))
            LinearProgressIndicator(
                color = AccentBlue, trackColor = Surface2,
                modifier = Modifier.width(160.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
            )
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.loading), color = TextSecondary, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun YouTubeScreen(vm: MainViewModel, items: List<DownloadItem>, initialUrl: String = "") {
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    var section by remember { mutableIntStateOf(0) } // 0 = Download, 1 = My YouTube downloads
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }
    var submitting by remember { mutableStateOf(false) }
    val folder = remember { vm.settings.defaultFolderUri?.let { runCatching { Uri.parse(it) }.getOrNull() } }
    val ytItems = remember(items) { items.filter { it.ytKind != null } }
    val activeYt = ytItems.count { it.status == DownloadItem.Status.DOWNLOADING || it.status == DownloadItem.Status.QUEUED }
    val clean = url.trim()
    val isYt = clean.isNotBlank() && YtDlpEngine.isYoutube(clean)
    val hasList = isYt && YtDlpEngine.isPlaylistUrl(clean)
    var wholePlaylist by remember(clean) { mutableStateOf(YtDlpEngine.isPurePlaylist(clean)) }

    Column(Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = section,
            containerColor = Color.Transparent,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().glass(radius = 16.dp)
        ) {
            Tab(
                selected = section == 0, onClick = { section = 0 },
                text = { Text(stringResource(R.string.yt_tab_download)) },
                selectedContentColor = AccentBlue, unselectedContentColor = TextSecondary
            )
            Tab(
                selected = section == 1, onClick = { section = 1 },
                text = { Text(stringResource(R.string.yt_tab_mine) + if (activeYt > 0) " ($activeYt)" else "") },
                selectedContentColor = AccentBlue, unselectedContentColor = TextSecondary
            )
        }

        if (section == 1) {
            DownloadListScreen(ytItems, showFilters = false, filterDefault = StatusFilter.ALL, vm = vm)
            return@Column
        }

        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PlayCircle, null, tint = Color(0xFFFF3B30), modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.yt_title), color = TextPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.yt_hint), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = url, onValueChange = { url = it },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("https://youtube.com/watch?v=…") },
                leadingIcon = {
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        clipboard.getText()?.text?.let { t ->
                            url = vm.extractUrls(t).firstOrNull() ?: t.trim()
                        }
                    }) { Icon(Icons.Default.ContentPaste, stringResource(R.string.yt_paste), tint = AccentBlue) }
                },
                trailingIcon = {
                    if (url.isNotBlank()) IconButton(onClick = { url = "" }) { Icon(Icons.Default.Clear, null, tint = TextSecondary) }
                }
            )
            Spacer(Modifier.height(14.dp))

            when {
                folder == null -> Text(stringResource(R.string.yt_no_folder), color = RedErr, style = MaterialTheme.typography.bodySmall)
                hasList && wholePlaylist -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!YtDlpEngine.isPurePlaylist(clean)) {
                        TextButton(onClick = { wholePlaylist = false }) { Text(stringResource(R.string.yt_single_only), color = AccentBlue) }
                    }
                    PlaylistPanel(
                        url = clean,
                        accent = AccentBlue,
                        textPrimary = TextPrimary,
                        textSecondary = TextSecondary,
                        surface = Surface2,
                        onAdd = { entries, option ->
                            vm.addYoutubePlaylist(entries, folder, option)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            url = ""
                            section = 1
                        }
                    )
                }
                isYt -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasList) {
                        TextButton(onClick = { wholePlaylist = true }) { Text(stringResource(R.string.yt_whole_playlist), color = AccentBlue) }
                    }
                    YouTubePanel(
                    url = clean,
                    accent = AccentBlue,
                    textPrimary = TextPrimary,
                    textSecondary = TextSecondary,
                    surface = Surface2,
                    canAdd = !submitting,
                    defaultQuality = vm.settings.ytDefaultQuality,
                    onAdd = { info, option ->
                        submitting = true
                        vm.addYoutube(clean, folder, info, option, true)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        url = ""
                        submitting = false
                        section = 1
                    }
                    )
                }
                clean.isNotBlank() -> Text(stringResource(R.string.yt_not_youtube), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun BottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    val entries = listOf(
        Triple(Tab.HOME, Icons.Default.Home, stringResource(R.string.nav_home)),
        Triple(Tab.YOUTUBE, Icons.Default.PlayCircle, stringResource(R.string.nav_youtube)),
        Triple(Tab.SETTINGS, Icons.Default.Settings, stringResource(R.string.nav_settings))
    )
    val idx = entries.indexOfFirst { it.first == current }.coerceAtLeast(0)
    Box(
        Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)
            .fillMaxWidth().glass(radius = 32.dp, strong = true)
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(6.dp)) {
            val slot = maxWidth / entries.size
            val x by animateDpAsState(slot * idx, spring(dampingRatio = 0.72f, stiffness = 380f), label = "lens")
            // sliding glass lens behind the selected tab
            Box(
                Modifier.offset(x = x).width(slot).height(58.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(Brush.verticalGradient(listOf(AccentBlue.copy(alpha = 0.32f), AccentBlue.copy(alpha = 0.12f))))
                    .border(1.dp, Color.White.copy(alpha = if (isLightMode) 0.7f else 0.30f), RoundedCornerShape(26.dp))
            )
            Row(Modifier.fillMaxWidth().height(58.dp)) {
                entries.forEach { (t, icon, label) ->
                    val sel = current == t
                    val sc by animateFloatAsState(if (sel) 1.12f else 1f, spring(dampingRatio = 0.5f), label = "tabScale")
                    Column(
                        Modifier.weight(1f).fillMaxHeight()
                            .clip(RoundedCornerShape(26.dp))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(t) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(icon, label, tint = if (sel) AccentBlue else TextSecondary, modifier = Modifier.size(24.dp).graphicsLayer { scaleX = sc; scaleY = sc })
                        Text(label, color = if (sel) AccentBlue else TextSecondary, style = MaterialTheme.typography.labelSmall, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

private fun resolveContentUri(context: android.content.Context, item: DownloadItem): Uri? {
    return runCatching {
        val tree = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, Uri.parse(item.folderUri))
        tree?.findFile(item.fileName)?.takeIf { it.exists() }?.uri
    }.getOrNull()
}

private fun shareDownloadedFile(context: android.content.Context, item: DownloadItem) {
    try {
        val uri = resolveContentUri(context, item)
        if (uri == null) {
            android.widget.Toast.makeText(context, "File not found — it may have been moved or deleted", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val ext = item.fileName.substringAfterLast('.', "").lowercase()
        val mime = when (ext) {
            "torrent" -> "application/x-bittorrent"
            else -> android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: context.contentResolver.getType(uri)
                ?: "*/*"
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${item.fileName}"))
    } catch (e: SecurityException) {
        android.widget.Toast.makeText(context, "Storage permission issue. Check app folder access.", android.widget.Toast.LENGTH_LONG).show()
    } catch (e: Exception) {
        android.widget.Toast.makeText(context, "Couldn't share this file", android.widget.Toast.LENGTH_SHORT).show()
    }
}

private fun openDownloadedFile(context: android.content.Context, item: DownloadItem) {
    try {
        val uri = resolveContentUri(context, item)
        if (uri == null) {
            android.widget.Toast.makeText(context, "File not found — it may have been moved or deleted", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val ext = item.fileName.substringAfterLast('.', "").lowercase()
        val mime = when (ext) {
            "torrent" -> "application/x-bittorrent"
            "magnet" -> "text/plain"
            else -> android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: context.contentResolver.getType(uri)
                ?: "*/*"
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (e: SecurityException) {
        android.widget.Toast.makeText(context, "Storage permission revoked. Please re-pick download folder.", android.widget.Toast.LENGTH_LONG).show()
    } catch (e: ActivityNotFoundException) {
        android.widget.Toast.makeText(context, "No app found to open this file", android.widget.Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        android.widget.Toast.makeText(context, "Couldn't open file: ${e.localizedMessage ?: "Unknown error"}", android.widget.Toast.LENGTH_SHORT).show()
    }
}

private fun openDefaultFolder(context: android.content.Context, folderUri: String?) {
    if (folderUri.isNullOrBlank()) {
        android.widget.Toast.makeText(context, "Choose a download folder in Settings first", android.widget.Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val tree = Uri.parse(folderUri)
        val dirUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(
            tree, android.provider.DocumentsContract.getTreeDocumentId(tree)
        )
        context.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(dirUri, android.provider.DocumentsContract.Document.MIME_TYPE_DIR)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    } catch (e: Exception) {
        android.widget.Toast.makeText(context, "Couldn't open the folder: ${Uri.parse(folderUri).lastPathSegment ?: ""}", android.widget.Toast.LENGTH_LONG).show()
    }
}

private fun showInFolder(context: android.content.Context, item: DownloadItem) {
    try {
        val tree = Uri.parse(item.folderUri)
        val dirUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(
            tree, android.provider.DocumentsContract.getTreeDocumentId(tree)
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(dirUri, android.provider.DocumentsContract.Document.MIME_TYPE_DIR)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        android.widget.Toast.makeText(context, "Couldn't open the folder. Look in: ${Uri.parse(item.folderUri).lastPathSegment ?: "your download folder"}", android.widget.Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun ClipboardBanner(url: String, onDownload: () -> Unit, onDismiss: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .glass(radius = 16.dp).padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.ContentPaste, null, tint = AccentBlue, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Link copied — download it?", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
            Text(url, color = TextPrimary, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = onDownload) { Text("Download", color = AccentBlue) }
        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Dismiss", tint = TextSecondary) }
    }
}

/** Real-time download speed bandwidth chart with glowing gradient and smooth cubic Bézier curves */
@Composable
private fun SpeedGraph(
    history: List<Long>,
    modifier: Modifier = Modifier,
    lineColor: Color = AccentBlue,
    fillAlpha: Float = 0.3f
) {
    if (history.isEmpty()) return

    val maxSpeed = (history.maxOrNull() ?: 0L).coerceAtLeast(1024L)
    val points = remember(history) {
        if (history.size < 2) listOf(0L) + history else history
    }

    Box(modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height
            if (width <= 0 || height <= 0 || points.size < 2) return@Canvas

            // Subtle horizontal grid lines (25%, 50%, 75%)
            val gridColor = Color.White.copy(alpha = 0.08f)
            listOf(0.25f, 0.5f, 0.75f).forEach { fraction ->
                val y = height * (1f - fraction)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val stepX = width / (points.size - 1)
            val strokePath = Path()
            val fillPath = Path()

            val y0 = height * (1f - (points[0].toFloat() / maxSpeed).coerceIn(0.02f, 0.98f))
            strokePath.moveTo(0f, y0)
            fillPath.moveTo(0f, height)
            fillPath.lineTo(0f, y0)

            for (i in 0 until points.size - 1) {
                val x0 = i * stepX
                val p0 = points[i].toFloat()
                val curY = height * (1f - (p0 / maxSpeed).coerceIn(0.02f, 0.98f))

                val x1 = (i + 1) * stepX
                val p1 = points[i + 1].toFloat()
                val nextY = height * (1f - (p1 / maxSpeed).coerceIn(0.02f, 0.98f))

                val cx = (x0 + x1) / 2f
                strokePath.cubicTo(cx, curY, cx, nextY, x1, nextY)
                fillPath.cubicTo(cx, curY, cx, nextY, x1, nextY)
            }

            fillPath.lineTo(width, height)
            fillPath.close()

            // Vertical gradient fill
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    listOf(lineColor.copy(alpha = fillAlpha), Color.Transparent)
                )
            )

            // Neon stroke line
            drawPath(
                path = strokePath,
                color = lineColor,
                style = Stroke(
                    width = 2.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Indicator dot at the latest point
            val lastY = height * (1f - (points.last().toFloat() / maxSpeed).coerceIn(0.02f, 0.98f))
            drawCircle(
                color = lineColor.copy(alpha = 0.35f),
                radius = 6.dp.toPx(),
                center = Offset(width, lastY)
            )
            drawCircle(
                color = lineColor,
                radius = 3.dp.toPx(),
                center = Offset(width, lastY)
            )
        }
    }
}

@Composable
private fun DownloadListScreen(
    items: List<DownloadItem>,
    showFilters: Boolean,
    filterDefault: StatusFilter,
    vm: MainViewModel
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var filter by remember { mutableStateOf(filterDefault) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(SortMode.NEWEST) }
    var sortMenu by remember { mutableStateOf(false) }
    val filtered = items.filter {
        when (filter) {
            StatusFilter.ALL -> true
            StatusFilter.ACTIVE -> it.status == DownloadItem.Status.DOWNLOADING || it.status == DownloadItem.Status.PAUSED || it.status == DownloadItem.Status.QUEUED
            StatusFilter.COMPLETED -> it.status == DownloadItem.Status.COMPLETED
            StatusFilter.FAILED -> it.status == DownloadItem.Status.FAILED
        }
    }.filter { query.isBlank() || it.fileName.contains(query.trim(), ignoreCase = true) }
        .let { list ->
            when (sort) {
                SortMode.NEWEST -> list.sortedByDescending { it.id }
                SortMode.OLDEST -> list.sortedBy { it.id }
                SortMode.NAME -> list.sortedBy { it.fileName.lowercase() }
                SortMode.SIZE -> list.sortedByDescending { it.totalBytes }
            }
        }

    var selected by remember { mutableStateOf<DownloadItem?>(null) }
    var pendingDelete by remember { mutableStateOf<DownloadItem?>(null) }
    // "Ask before deleting" can be turned off in Settings
    fun askDelete(d: DownloadItem) {
        if (vm.settings.confirmDelete) pendingDelete = d
        else { vm.delete(d); if (selected?.id == d.id) selected = null }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete download?") },
            text = { Text("\"${target.fileName}\" will be permanently deleted from your device. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(target)
                    if (selected?.id == target.id) selected = null
                    pendingDelete = null
                }) { Text("Yes, delete", color = RedErr) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("No") }
            }
        )
    }

    selected?.let { sel ->
        val live = items.find { it.id == sel.id } ?: sel
        DownloadDetailScreen(
            live, onBack = { selected = null }, onPause = { vm.pause(live) }, onResume = { vm.start(live) },
            onDelete = { askDelete(live) },
            onOpen = { openDownloadedFile(context, live) },
            onShare = { shareDownloadedFile(context, live) }
        )
        return
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        if (showFilters) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusFilter.entries.forEach { f ->
                    val label = when (f) {
                        StatusFilter.ALL -> stringResource(R.string.filter_all)
                        StatusFilter.ACTIVE -> stringResource(R.string.filter_active)
                        StatusFilter.COMPLETED -> stringResource(R.string.filter_completed)
                        StatusFilter.FAILED -> stringResource(R.string.filter_failed)
                    }
                    FilterChip(
                        selected = filter == f,
                        onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); filter = f },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AccentBlue.copy(alpha = 0.85f), selectedLabelColor = Color.White,
                            containerColor = Color.White.copy(alpha = if (isLightMode) 0.5f else 0.09f), labelColor = TextSecondary
                        )
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // Search + sort
        if (items.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    modifier = Modifier.weight(1f), singleLine = true,
                    placeholder = { Text("Search downloads") },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = TextSecondary) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Clear, null, tint = TextSecondary) }
                    }
                )
                Box {
                    IconButton(onClick = { sortMenu = true }) { Icon(Icons.Default.SwapVert, "Sort", tint = AccentBlue) }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        SortMode.entries.forEach { m ->
                            DropdownMenuItem(
                                text = { Text(m.label + if (m == sort) "  ✓" else "") },
                                onClick = { sort = m; sortMenu = false }
                            )
                        }
                    }
                }
            }
        }

        // Live summary bar: appears while something is downloading
        val activeNow = items.filter { it.status == DownloadItem.Status.DOWNLOADING }
        AnimatedVisibility(visible = activeNow.isNotEmpty(), enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
            val totalSpeed = activeNow.sumOf { it.speedBytesPerSec.coerceAtLeast(0L) }
            val dot by rememberInfiniteTransition(label = "dot").animateFloat(
                0.3f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "dotAlpha"
            )
            val doneN = items.count { it.status == DownloadItem.Status.COMPLETED }
            val queuedN = items.count { it.status == DownloadItem.Status.QUEUED }
            val tot = activeNow.sumOf { it.totalBytes.coerceAtLeast(0L) }
            val got = activeNow.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
            val frac = if (tot > 0) (got.toFloat() / tot).coerceIn(0f, 1f) else 0f
            val fracAnim by animateFloatAsState(frac, tween(400), label = "heroProg")
            Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).glass(radius = 24.dp, strong = true).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).alpha(dot).clip(CircleShape).background(AccentBlue))
                    Spacer(Modifier.width(8.dp))
                    Text("Live", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.weight(1f))
                    Text("${activeNow.size} active · $queuedN queued · $doneN done", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(formatBytes(totalSpeed), color = TextPrimary, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                    Text(" /s", color = AccentBlue, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp))
                    Spacer(Modifier.weight(1f))
                    if (tot > 0) Text("${(frac * 100).toInt()}%", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                }
                if (tot > 0) {
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f))) {
                        Box(Modifier.fillMaxWidth(fracAnim).fillMaxHeight().clip(RoundedCornerShape(50))
                            .background(Brush.horizontalGradient(listOf(AccentBlue, Blob2))))
                    }
                }
            }
        }

        // Bulk actions: only the ones that apply right now
        val pausedNow = items.filter { it.status == DownloadItem.Status.PAUSED }
        val failedNow = items.filter { it.status == DownloadItem.Status.FAILED }
        if (activeNow.isNotEmpty() || pausedNow.isNotEmpty() || failedNow.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (activeNow.isNotEmpty()) {
                    OutlinedButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        activeNow.forEach { vm.pause(it) }
                    }) { Text("Pause all (${activeNow.size})") }
                }
                if (pausedNow.isNotEmpty()) {
                    OutlinedButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        pausedNow.forEach { vm.start(it) }
                    }) { Text("Resume all (${pausedNow.size})") }
                }
                if (failedNow.isNotEmpty()) {
                    OutlinedButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        failedNow.forEach { vm.start(it) }
                    }) { Text("Retry failed (${failedNow.size})") }
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val bob by rememberInfiniteTransition(label = "bob").animateFloat(
                    0f, 1f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bobY"
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.CloudDownload, null, tint = AccentBlue.copy(alpha = 0.75f),
                        modifier = Modifier.size(64.dp).graphicsLayer { translationY = -26f * bob }
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.no_downloads_yet), color = TextSecondary)
                    Spacer(Modifier.height(4.dp))
                    Text("Tap + or copy a link", color = TextSecondary.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filtered, key = { it.id }) { item ->
                    // swipe left to delete (asks for confirmation, card snaps back)
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { v ->
                            if (v == SwipeToDismissBoxValue.EndToStart) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                askDelete(item)
                            } else if (v == SwipeToDismissBoxValue.StartToEnd) {
                                // swipe right: pause a running download / resume a paused or failed one
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                when (item.status) {
                                    DownloadItem.Status.DOWNLOADING, DownloadItem.Status.QUEUED -> vm.pause(item)
                                    DownloadItem.Status.PAUSED, DownloadItem.Status.FAILED -> vm.start(item)
                                    else -> {}
                                }
                            }
                            false
                        }
                    )
                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = item.status != DownloadItem.Status.COMPLETED,
                        modifier = Modifier.animateItem(),
                        backgroundContent = {
                            // draw only while swiping, else it shows through the translucent glass card
                            if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                                Box(Modifier.fillMaxSize().padding(end = 24.dp), contentAlignment = Alignment.CenterEnd) {
                                    Icon(Icons.Default.Delete, null, tint = RedErr)
                                }
                            } else if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) {
                                Box(Modifier.fillMaxSize().padding(start = 24.dp), contentAlignment = Alignment.CenterStart) {
                                    val running = item.status == DownloadItem.Status.DOWNLOADING || item.status == DownloadItem.Status.QUEUED
                                    Icon(if (running) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = AccentBlue)
                                }
                            }
                        }
                    ) {
                        DownloadCard(
                            item,
                            onPause = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.pause(item) },
                            onResume = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.start(item) },
                            onDelete = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); askDelete(item) },
                            onClick = {
                                if (item.status == DownloadItem.Status.COMPLETED) openDownloadedFile(context, item)
                                else selected = item
                            },
                            onOpen = { openDownloadedFile(context, item) },
                            onShare = { shareDownloadedFile(context, item) },
                            onShowFolder = { showInFolder(context, item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun F2LProgressBar(progress: Float, color: Color, height: androidx.compose.ui.unit.Dp = 10.dp) {
    val animated by animateFloatAsState(targetValue = progress.coerceIn(0f, 1f), label = "progress")
    Box(
        Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(Surface2)
    ) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(animated.coerceIn(0.03f, 1f))
                .clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(
                    if (color == AccentBlue) listOf(color, androidx.compose.ui.graphics.lerp(color, Color(0xFFA3E635), 0.6f))
                    else listOf(color.copy(alpha = 0.75f), color)
                ))
        )
    }
}

@Composable
private fun DownloadCard(
    item: DownloadItem,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit,
    onOpen: () -> Unit = {},
    onShare: () -> Unit = {},
    onShowFolder: () -> Unit = {}
) {
    val progress = if (item.totalBytes > 0)
        (item.downloadedBytes.toFloat() / item.totalBytes).coerceIn(0f, 1f) else 0f

    val (statusColor, statusLabel) = when (item.status) {
        DownloadItem.Status.DOWNLOADING -> AccentBlue to stringResource(R.string.status_downloading)
        DownloadItem.Status.PAUSED -> AmberWarn to stringResource(R.string.status_paused)
        DownloadItem.Status.COMPLETED -> GreenOk to stringResource(R.string.status_completed)
        DownloadItem.Status.FAILED -> RedErr to stringResource(R.string.status_failed)
        DownloadItem.Status.QUEUED -> TextSecondary to stringResource(R.string.status_queued)
        DownloadItem.Status.CANCELED -> TextSecondary to stringResource(R.string.status_canceled)
    }

    // alive: card squishes when pressed, icon pulses while downloading
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        if (pressed) 0.97f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "press"
    )
    val iconPulse = if (item.status == DownloadItem.Status.DOWNLOADING) {
        rememberInfiniteTransition(label = "pulse").animateFloat(
            0.5f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulseA"
        ).value
    } else 1f

    Card(
        Modifier.fillMaxWidth()
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .glass(radius = 18.dp)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(38.dp).alpha(iconPulse).clip(RoundedCornerShape(10.dp)).background(
                        if (item.isTorrent) PurpleMagnet.copy(alpha = 0.22f) else statusColor.copy(alpha = 0.18f)
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (item.isTorrent) Icons.Default.CloudDownload else fileTypeIcon(item.fileName),
                        null,
                        tint = if (item.isTorrent) PurpleMagnet else statusColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            item.fileName,
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            modifier = Modifier.basicMarquee().weight(1f, fill = false)
                        )
                        if (item.isTorrent) {
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                color = PurpleMagnet.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    "MAGNET",
                                    color = PurpleMagnet,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        "${formatBytes(item.totalBytes)} · ${if (item.isTorrent) "BitTorrent" else "Single connection"}",
                        color = TextSecondary, style = MaterialTheme.typography.labelSmall
                    )
                }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, stringResource(R.string.action_delete), tint = TextSecondary) }
            }
            Spacer(Modifier.height(10.dp))
            F2LProgressBar(progress = progress, color = statusColor, height = 8.dp)

            // Real-time speed graph sparkline inside card when downloading
            if (item.status == DownloadItem.Status.DOWNLOADING && item.speedHistory.size >= 2) {
                Spacer(Modifier.height(8.dp))
                SpeedGraph(
                    history = item.speedHistory,
                    modifier = Modifier.fillMaxWidth().height(38.dp),
                    lineColor = statusColor,
                    fillAlpha = 0.25f
                )
            }

            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}",
                    color = TextSecondary, style = MaterialTheme.typography.labelSmall
                )
                Text(
                    if (item.status == DownloadItem.Status.DOWNLOADING && item.totalBytes > 0) "${(progress * 100).toInt()}% · $statusLabel" else statusLabel,
                    color = statusColor, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold
                )
            }
            if (item.status == DownloadItem.Status.DOWNLOADING) {
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val speedText = if (item.speedBytesPerSec < 0) {
                        "Finishing…"
                    } else if (item.speedBytesPerSec > 0) {
                        "${formatBytes(item.speedBytesPerSec)}/s"
                    } else if (item.downloadedBytes > 0) {
                        "0 B/s"
                    } else {
                        "Calculating speed…"
                    }
                    Text(speedText, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                    Text(
                        if (item.etaSeconds > 0) "ETA ${formatDuration(item.etaSeconds)}" else "",
                        color = TextSecondary, style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            if (item.error != null) {
                Spacer(Modifier.height(4.dp))
                Text(item.error, color = RedErr, style = MaterialTheme.typography.labelSmall)
            }
            when (item.status) {
                DownloadItem.Status.DOWNLOADING -> {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onPause, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Pause, null, tint = TextPrimary)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_pause), color = TextPrimary)
                    }
                }
                DownloadItem.Status.PAUSED, DownloadItem.Status.FAILED -> {
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onResume, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)) {
                        Icon(Icons.Default.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (item.status == DownloadItem.Status.FAILED) stringResource(R.string.action_retry) else stringResource(R.string.action_resume))
                    }
                }
                DownloadItem.Status.COMPLETED -> {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onOpen, modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                        ) { Text("Open", maxLines = 1) }
                        OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Icon(Icons.Default.Share, null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share", color = TextPrimary, maxLines = 1)
                        }
                        OutlinedButton(onClick = onShowFolder, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Icon(Icons.Default.FolderOpen, null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Folder", color = TextPrimary, maxLines = 1)
                        }
                    }
                }
                else -> {}
            }
        }
    }
}

private fun fileTypeIcon(name: String) = when (name.substringAfterLast('.', "").lowercase()) {
    "torrent", "magnet" -> Icons.Default.CloudDownload
    "mp4", "mkv", "mov", "avi" -> Icons.Default.Movie
    "mp3", "wav", "flac" -> Icons.Default.MusicNote
    "jpg", "jpeg", "png", "webp" -> Icons.Default.Image
    "apk" -> Icons.Default.Android
    "zip", "rar", "7z", "iso", "tar", "gz" -> Icons.Default.FolderZip
    "pdf" -> Icons.Default.PictureAsPdf
    "exe", "msi", "bat", "sh" -> Icons.Default.Terminal
    else -> Icons.Default.InsertDriveFile
}

@Composable
private fun AddDownloadScreen(
    vm: MainViewModel,
    initialUrl: String,
    defaultFolder: Uri? = null,
    onBack: () -> Unit,
    onStart: (url: String, name: String, folder: Uri, connections: Int, autoStart: Boolean, userAgent: String?, referer: String?, customHeaders: String?) -> Unit,
    onBatchStart: (urls: List<String>, folder: Uri, connections: Int, autoStart: Boolean, userAgent: String?, referer: String?, customHeaders: String?) -> Unit
) {
    var modeTab by remember { mutableIntStateOf(0) } // 0 = Single, 1 = Batch
    var url by remember { mutableStateOf(initialUrl) }
    var batchText by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf("") }
    var folder by remember { mutableStateOf(defaultFolder) }
    val connections = 1 // one resumable connection per file
    var autoStart by remember { mutableStateOf(true) }

    // Advanced HTTP options
    var showAdvancedHttp by remember { mutableStateOf(false) }
    var selectedUaIndex by remember { mutableIntStateOf(0) }
    var customUserAgent by remember { mutableStateOf("") }
    var referer by remember { mutableStateOf("") }
    var customHeaders by remember { mutableStateOf("") }
    var uaMenuExpanded by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            folder = uri
        }
    }

    val fileImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { content ->
                batchText = if (batchText.isBlank()) content else "$batchText\n$content"
            }
        }
    }

    val currentItems by vm.items.collectAsStateWithLifecycle()
    val existingItem = remember(url, currentItems) {
        val clean = url.trim()
        if (clean.isBlank()) null
        else currentItems.find { it.url.equals(clean, ignoreCase = true) }
    }
    var isSubmitting by remember { mutableStateOf(false) }

    val isMagnetUrl = remember(url) { DownloadEngine.isMagnet(url) }
    val magnetInfo = remember(url) { if (isMagnetUrl) DownloadEngine.parseMagnetUri(url) else null }
    val urlValid = isMagnetUrl || url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    val extractedBatchUrls = remember(batchText) { vm.extractUrls(batchText) }

    val uaPresets = listOf(
        stringResource(R.string.ua_default) to "",
        stringResource(R.string.ua_chrome_android) to "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36",
        stringResource(R.string.ua_chrome_pc) to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
        stringResource(R.string.ua_firefox_pc) to "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:125.0) Gecko/20100101 Firefox/125.0",
        stringResource(R.string.ua_safari_mac) to "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_4_1) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4.1 Safari/605.1.15",
        stringResource(R.string.ua_custom) to "custom"
    )

    val effectiveUserAgent = when {
        selectedUaIndex == uaPresets.lastIndex -> customUserAgent.trim().takeIf { it.isNotEmpty() }
        selectedUaIndex > 0 -> uaPresets[selectedUaIndex].second
        else -> null
    }

    GlassBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.add_download_title)) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = TextPrimary),
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back), tint = TextPrimary) }
                    }
                )
            }
        ) { pad ->
            Column(Modifier.padding(pad).padding(16.dp).fillMaxSize().verticalScroll(rememberScrollState())) {
                // Mode Selector Tabs (Single / Batch)
                TabRow(
                    selectedTabIndex = modeTab,
                    containerColor = Color.Transparent,
                    modifier = Modifier.fillMaxWidth().glass(radius = 16.dp)
                ) {
                    Tab(
                        selected = modeTab == 0,
                        onClick = { modeTab = 0 },
                        text = { Text(stringResource(R.string.tab_single)) },
                        selectedContentColor = AccentBlue,
                        unselectedContentColor = TextSecondary
                    )
                    Tab(
                        selected = modeTab == 1,
                        onClick = { modeTab = 1 },
                        text = { Text(stringResource(R.string.tab_batch)) },
                        selectedContentColor = AccentBlue,
                        unselectedContentColor = TextSecondary
                    )
                }

                Spacer(Modifier.height(16.dp))

                if (modeTab == 0) {
                    // ---- SINGLE DOWNLOAD FORM ----
                    Text(stringResource(R.string.label_url), color = TextSecondary, style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = url, onValueChange = { url = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        placeholder = { Text(stringResource(R.string.hint_url)) },
                        trailingIcon = {
                            if (url.isNotBlank()) {
                                IconButton(onClick = { url = "" }) { Icon(Icons.Default.Clear, null, tint = TextSecondary) }
                            }
                        }
                    )

                    // Magnet link banner if detected
                    if (isMagnetUrl && magnetInfo != null) {
                        Spacer(Modifier.height(8.dp))
                        Card(
                            modifier = Modifier.fillMaxWidth().glass(radius = 12.dp),
                            colors = CardDefaults.cardColors(containerColor = PurpleMagnet.copy(alpha = 0.15f))
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CloudDownload, null, tint = PurpleMagnet, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.magnet_detected), color = PurpleMagnet, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                }
                                if (magnetInfo.displayName != null) {
                                    Spacer(Modifier.height(4.dp))
                                    Text("Name: ${magnetInfo.displayName}", color = TextPrimary, style = MaterialTheme.typography.bodySmall)
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(stringResource(R.string.torrent_hash, magnetInfo.infoHash), color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                                if (magnetInfo.trackers.isNotEmpty()) {
                                    Text(stringResource(R.string.torrent_trackers, magnetInfo.trackers.size), color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    // Duplicate URL warning banner if detected
                    if (existingItem != null) {
                        Spacer(Modifier.height(8.dp))
                        val (statusBg, statusColor, statusLabel) = when (existingItem.status) {
                            DownloadItem.Status.COMPLETED -> Triple(GreenOk.copy(alpha = 0.15f), GreenOk, "Already downloaded: ${existingItem.fileName}")
                            DownloadItem.Status.DOWNLOADING -> Triple(AccentBlue.copy(alpha = 0.15f), AccentBlue, "Currently downloading (${if (existingItem.totalBytes > 0) (existingItem.downloadedBytes * 100 / existingItem.totalBytes).toInt() else 0}%): ${existingItem.fileName}")
                            DownloadItem.Status.PAUSED -> Triple(AmberWarn.copy(alpha = 0.15f), AmberWarn, "Paused download: ${existingItem.fileName}")
                            DownloadItem.Status.FAILED -> Triple(RedErr.copy(alpha = 0.15f), RedErr, "Previous failed download: ${existingItem.fileName}")
                            else -> Triple(Surface2, TextSecondary, "In queue: ${existingItem.fileName}")
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth().glass(radius = 12.dp),
                            colors = CardDefaults.cardColors(containerColor = statusBg)
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Info, null, tint = statusColor, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Duplicate Download", color = statusColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(statusLabel, color = TextPrimary, style = MaterialTheme.typography.bodySmall)
                                if (existingItem.status == DownloadItem.Status.COMPLETED) {
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = {
                                            openDownloadedFile(context, existingItem)
                                            onBack()
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.OpenInNew, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_open_file), style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Text(stringResource(R.string.label_filename), color = TextSecondary, style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = fileName, onValueChange = { fileName = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        placeholder = { Text(stringResource(R.string.hint_filename)) }
                    )
                } else {
                    // ---- BATCH IMPORT FORM ----
                    Text(stringResource(R.string.tab_batch), color = TextSecondary, style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = batchText,
                        onValueChange = { batchText = it },
                        modifier = Modifier.fillMaxWidth().height(140.dp),
                        placeholder = { Text(stringResource(R.string.batch_input_hint)) }
                    )
                    Spacer(Modifier.height(8.dp))

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val clip = clipboardManager.getText()?.text.orEmpty()
                                if (clip.isNotBlank()) {
                                    batchText = if (batchText.isBlank()) clip else "$batchText\n$clip"
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.ContentPaste, null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_paste_clipboard), color = TextPrimary, style = MaterialTheme.typography.labelSmall)
                        }

                        OutlinedButton(
                            onClick = { fileImportPicker.launch(arrayOf("text/*", "application/octet-stream", "*/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.UploadFile, null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import file", color = TextPrimary, style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    if (extractedBatchUrls.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            color = GreenOk.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                stringResource(R.string.batch_urls_found, extractedBatchUrls.size),
                                color = GreenOk,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Save To Folder
                Text(stringResource(R.string.label_save_to), color = TextSecondary, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                OutlinedButton(onClick = { folderPicker.launch(null) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Folder, null, tint = TextPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text(if (folder == null) stringResource(R.string.action_choose_folder) else stringResource(R.string.folder_selected), color = TextPrimary)
                }
                Spacer(Modifier.height(16.dp))


                // ---- ADVANCED HTTP HEADERS ACCORDION ----
                Card(
                    modifier = Modifier.fillMaxWidth().glass(radius = 16.dp).clickable { showAdvancedHttp = !showAdvancedHttp },
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Http, null, tint = AccentBlue, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.advanced_http_title), color = TextPrimary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            }
                            Icon(
                                if (showAdvancedHttp) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                null, tint = TextSecondary
                            )
                        }

                        if (showAdvancedHttp) {
                            Spacer(Modifier.height(12.dp))
                            HorizontalDivider(color = Surface2)
                            Spacer(Modifier.height(12.dp))

                            // User-Agent selector
                            Text(stringResource(R.string.label_user_agent), color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.height(4.dp))
                            Box {
                                OutlinedButton(onClick = { uaMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text(uaPresets[selectedUaIndex].first, color = TextPrimary, modifier = Modifier.weight(1f))
                                    Icon(Icons.Default.ArrowDropDown, null, tint = TextPrimary)
                                }
                                DropdownMenu(expanded = uaMenuExpanded, onDismissRequest = { uaMenuExpanded = false }) {
                                    uaPresets.forEachIndexed { idx, (label, _) ->
                                        DropdownMenuItem(
                                            text = { Text(label) },
                                            onClick = { selectedUaIndex = idx; uaMenuExpanded = false }
                                        )
                                    }
                                }
                            }

                            if (selectedUaIndex == uaPresets.lastIndex) {
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = customUserAgent,
                                    onValueChange = { customUserAgent = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    placeholder = { Text(stringResource(R.string.hint_user_agent)) }
                                )
                            }

                            Spacer(Modifier.height(12.dp))

                            // Referer
                            Text(stringResource(R.string.label_referer), color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.height(4.dp))
                            OutlinedTextField(
                                value = referer,
                                onValueChange = { referer = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                placeholder = { Text(stringResource(R.string.hint_referer)) }
                            )

                            Spacer(Modifier.height(12.dp))

                            // Custom Headers / Cookies
                            Text(stringResource(R.string.label_custom_headers), color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.height(4.dp))
                            OutlinedTextField(
                                value = customHeaders,
                                onValueChange = { customHeaders = it },
                                modifier = Modifier.fillMaxWidth().height(90.dp),
                                placeholder = { Text(stringResource(R.string.hint_custom_headers)) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Auto Start Switch
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.label_start_immediately), color = TextPrimary)
                    Switch(
                        checked = autoStart, onCheckedChange = { autoStart = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = AccentBlue)
                    )
                }

                Spacer(Modifier.height(24.dp))

                // Submit Button
                val isYoutubeUrl = modeTab == 0 && YtDlpEngine.isYoutube(url.trim())
                if (isYoutubeUrl) {
                    YouTubePanel(
                        url = url.trim(),
                        accent = AccentBlue,
                        textPrimary = TextPrimary,
                        textSecondary = TextSecondary,
                        surface = Surface2,
                        canAdd = folder != null && !isSubmitting,
                        defaultQuality = vm.settings.ytDefaultQuality,
                        onAdd = { info, option ->
                            isSubmitting = true
                            vm.addYoutube(url.trim(), folder ?: Uri.EMPTY, info, option, autoStart)
                            onBack()
                        }
                    )
                } else if (modeTab == 0) {
                    val isAlreadyDownloading = existingItem?.status == DownloadItem.Status.DOWNLOADING || existingItem?.status == DownloadItem.Status.QUEUED
                    Button(
                        onClick = {
                            if (isSubmitting) return@Button
                            isSubmitting = true
                            onStart(
                                url.trim(),
                                fileName,
                                folder ?: Uri.EMPTY,
                                connections,
                                autoStart,
                                effectiveUserAgent,
                                referer.trim().takeIf { it.isNotBlank() },
                                customHeaders.trim().takeIf { it.isNotBlank() }
                            )
                        },
                        enabled = !isSubmitting && urlValid && folder != null && !isAlreadyDownloading,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = if (isMagnetUrl) PurpleMagnet else AccentBlue)
                    ) {
                        Text(
                            if (isAlreadyDownloading) "Download Already In Progress"
                            else if (isMagnetUrl) "Download Magnet / Torrent"
                            else if (existingItem?.status == DownloadItem.Status.COMPLETED) "Download Copy"
                            else if (autoStart) stringResource(R.string.action_start_download)
                            else stringResource(R.string.action_add_to_queue)
                        )
                    }
                } else {
                    Button(
                        onClick = {
                            if (isSubmitting) return@Button
                            isSubmitting = true
                            onBatchStart(
                                extractedBatchUrls,
                                folder ?: Uri.EMPTY,
                                connections,
                                autoStart,
                                effectiveUserAgent,
                                referer.trim().takeIf { it.isNotBlank() },
                                customHeaders.trim().takeIf { it.isNotBlank() }
                            )
                        },
                        enabled = !isSubmitting && extractedBatchUrls.isNotEmpty() && folder != null,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                    ) {
                        Text(
                            if (autoStart) stringResource(R.string.batch_import_start, extractedBatchUrls.size)
                            else stringResource(R.string.batch_import_queue, extractedBatchUrls.size)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val settings = vm.settings

    var wifiOnly by remember { mutableStateOf(settings.wifiOnly) }
    var notifications by remember { mutableStateOf(settings.notifications) }
    var autoResume by remember { mutableStateOf(settings.autoResume) }
    var retryAttempts by remember { mutableIntStateOf(settings.retryAttempts) }
    var defaultFolder by remember { mutableStateOf(settings.defaultFolderUri) }

    var speedLimit by remember { mutableIntStateOf(settings.speedLimitKBps) }
    var speedMenu by remember { mutableStateOf(false) }
    var retryMenu by remember { mutableStateOf(false) }
    var appearanceMenu by remember { mutableStateOf(false) }
    var themeMode by remember { mutableStateOf(settings.themeMode) }

    var autoUpdate by remember { mutableStateOf(settings.autoUpdateCheck) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var updateInfo by remember { mutableStateOf<UpdateChecker.UpdateInfo?>(null) }
    var showHelp by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(false) }
    val updateScope = rememberCoroutineScope()

    // ---- v3.10 settings state ----
    var maxParallel by remember { mutableIntStateOf(settings.maxParallel) }
    var ytQuality by remember { mutableStateOf(settings.ytDefaultQuality) }
    var accentTheme by remember { mutableStateOf(settings.accentTheme) }
    var amoled by remember { mutableStateOf(settings.amoled) }
    var quiet by remember { mutableStateOf(settings.quietNotifications) }
    var onlyDone by remember { mutableStateOf(settings.notifyOnlyWhenDone) }
    var clipBanner by remember { mutableStateOf(settings.clipboardBanner) }
    var confirmDel by remember { mutableStateOf(settings.confirmDelete) }
    var cleanOnFail by remember { mutableStateOf(settings.cleanOnFail) }
    var defaultUa by remember { mutableStateOf(settings.defaultUserAgent) }
    var defaultRef by remember { mutableStateOf(settings.defaultReferer) }
    var editField by remember { mutableStateOf<String?>(null) }      // "ua" | "referer"
    var showLicenses by remember { mutableStateOf(false) }
    var confirmImport by remember { mutableStateOf<android.net.Uri?>(null) }
    var cacheTick by remember { mutableIntStateOf(0) }
    val downloadItems by vm.items.collectAsStateWithLifecycle()
    var cacheBytes by remember { mutableLongStateOf(0L) }
    var storage by remember { mutableStateOf<StorageInfo?>(null) }
    LaunchedEffect(cacheTick, settings.defaultFolderUri) {
        withContext(Dispatchers.IO) {
            cacheBytes = vm.staleCacheDirs().sumOf { dirSize(it) } + dirSize(context.cacheDir)
            storage = storageFor(settings.defaultFolderUri)
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val ok = runCatching {
                val o = org.json.JSONObject()
                o.put("app", "F2L Downloader")
                o.put("version", BuildConfig.VERSION_NAME)
                o.put("settings", settings.exportJson())
                o.put("downloads", org.json.JSONArray(vm.exportDownloadsRaw()))
                context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(o.toString(2).toByteArray()) }
            }.isSuccess
            android.widget.Toast.makeText(context, if (ok) "Backup saved" else "Backup failed", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) confirmImport = uri
    }

    if (showNotes) {
        BackHandler { showNotes = false }
        ReleaseNotesScreen(
            accent = AccentBlue, textPrimary = TextPrimary, textSecondary = TextSecondary, surface = Surface1,
            onBack = { showNotes = false }, onOpen = { openLink(context, it) }
        )
        return
    }
    if (showHelp) {
        BackHandler { showHelp = false }
        HelpScreen(onBack = { showHelp = false })
        return
    }
    updateInfo?.let { info -> UpdateDialog(info) { updateInfo = null } }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            settings.defaultFolderUri = uri.toString()
            defaultFolder = uri.toString()
        }
    }

    val folderLabel = defaultFolder?.let { Uri.parse(it).lastPathSegment ?: it } ?: "/storage/emulated/0/Download"

    editField?.let { which ->
        var text by remember(which) { mutableStateOf(if (which == "ua") defaultUa else defaultRef) }
        AlertDialog(
            onDismissRequest = { editField = null },
            title = { Text(if (which == "ua") "Default User-Agent" else "Default Referer") },
            text = {
                Column {
                    Text(
                        if (which == "ua") "Used for every download that has no User-Agent of its own. Leave empty for the app default."
                        else "Sent as Referer header for every download that has none. Leave empty to skip.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (which == "ua") { defaultUa = text.trim(); settings.defaultUserAgent = text.trim() }
                    else { defaultRef = text.trim(); settings.defaultReferer = text.trim() }
                    editField = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editField = null }) { Text("Cancel") } }
        )
    }

    confirmImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirmImport = null },
            title = { Text("Restore backup?") },
            text = { Text("Your settings and the download list will be replaced by the backup file. Files already in your folder are not touched.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmImport = null
                    val ok = runCatching {
                        val txt = context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
                        val o = org.json.JSONObject(txt)
                        o.optJSONObject("settings")?.let { settings.importJson(it) }
                        o.optJSONArray("downloads")?.let { vm.importDownloadsRaw(it.toString()) }
                    }.isSuccess
                    android.widget.Toast.makeText(context, if (ok) "Backup restored" else "This is not a valid F2L backup", android.widget.Toast.LENGTH_LONG).show()
                    if (ok) (context as? android.app.Activity)?.recreate()
                }) { Text("Restore", color = RedErr) }
            },
            dismissButton = { TextButton(onClick = { confirmImport = null }) { Text("Cancel") } }
        )
    }

    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = { Text("Open-source components") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    listOf(
                        "yt-dlp — github.com/yt-dlp/yt-dlp",
                        "youtubedl-android (junkfood02 fork) — github.com/JunkFood02/youtubedl-android",
                        "FFmpeg — ffmpeg.org",
                        "OkHttp — square.github.io/okhttp",
                        "Jetpack Compose & AndroidX — developer.android.com",
                        "Kotlin & kotlinx.coroutines — kotlinlang.org"
                    ).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 3.dp)) }
                    Spacer(Modifier.height(8.dp))
                    Text("Each project is under its own license; see its page for details.", style = MaterialTheme.typography.labelSmall)
                }
            },
            confirmButton = { TextButton(onClick = { showLicenses = false }) { Text("Close") } }
        )
    }

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text(stringResource(R.string.settings_title), color = TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))

        SettingsSection(title = stringResource(R.string.section_download_settings)) {
            Box {
                SettingsRow(
                    icon = Icons.Default.Speed, title = stringResource(R.string.row_speed_limit),
                    subtitle = speedLabel(speedLimit),
                    onClick = { speedMenu = true }
                )
                DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }) {
                    listOf(0, 256, 512, 1024, 2048, 5120, 10240).forEach { kb ->
                        DropdownMenuItem(text = { Text(speedLabel(kb)) }, onClick = {
                            speedLimit = kb; settings.speedLimitKBps = kb; speedMenu = false
                        })
                    }
                }
            }
            SettingsRow(icon = Icons.Default.Folder, title = stringResource(R.string.row_download_folder), subtitle = folderLabel, onClick = { folderPicker.launch(null) })
            SettingsToggleRow(icon = Icons.Default.Wifi, title = stringResource(R.string.row_wifi_only), subtitle = stringResource(R.string.row_wifi_only_desc), checked = wifiOnly, onCheckedChange = { wifiOnly = it; settings.wifiOnly = it })
            SettingsDropdownRow(
                icon = Icons.Default.Layers, title = "Parallel downloads",
                subtitle = "$maxParallel at a time — others wait in the queue",
                options = (1..5).map { it.toString() to "$it at a time" },
                onPick = { maxParallel = it.toInt(); settings.maxParallel = it.toInt(); vm.pumpYtQueue() }
            )
            SettingsDropdownRow(
                icon = Icons.Default.PlayCircle, title = "YouTube default quality",
                subtitle = ytQualityLabel(ytQuality),
                options = listOf("ask", "2160", "1440", "1080", "720", "480", "audio").map { it to ytQualityLabel(it) },
                onPick = { ytQuality = it; settings.ytDefaultQuality = it }
            )
        }

        Spacer(Modifier.height(20.dp))
        SettingsSection(title = stringResource(R.string.section_general)) {
            Box {
                SettingsRow(icon = Icons.Default.Palette, title = stringResource(R.string.row_appearance), subtitle = if (themeMode == "light") stringResource(R.string.theme_light) else stringResource(R.string.theme_dark), onClick = { appearanceMenu = true })
                DropdownMenu(expanded = appearanceMenu, onDismissRequest = { appearanceMenu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.theme_dark)) }, onClick = {
                        appearanceMenu = false
                        if (themeMode != "dark") { themeMode = "dark"; settings.themeMode = "dark"; (context as? android.app.Activity)?.recreate() }
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.theme_light)) }, onClick = {
                        appearanceMenu = false
                        if (themeMode != "light") { themeMode = "light"; settings.themeMode = "light"; (context as? android.app.Activity)?.recreate() }
                    })
                }
            }
            SettingsToggleRow(icon = Icons.Default.Notifications, title = stringResource(R.string.row_notifications), subtitle = stringResource(R.string.row_notifications_desc), checked = notifications, onCheckedChange = { notifications = it; settings.notifications = it })
            SettingsDropdownRow(
                icon = Icons.Default.ColorLens, title = "Color theme",
                subtitle = when (accentTheme) { "aurora" -> "Aurora — indigo & violet"; "sunset" -> "Sunset — orange & rose"; else -> "OceanMint — cyan & teal" },
                options = listOf("ocean" to "OceanMint — cyan & teal", "aurora" to "Aurora — indigo & violet", "sunset" to "Sunset — orange & rose"),
                onPick = { if (it != accentTheme) { accentTheme = it; settings.accentTheme = it; (context as? android.app.Activity)?.recreate() } }
            )
            SettingsToggleRow(
                icon = Icons.Default.DarkMode, title = "AMOLED black", subtitle = "Pure black background in dark mode — saves battery on OLED",
                checked = amoled, onCheckedChange = { amoled = it; settings.amoled = it; (context as? android.app.Activity)?.recreate() }
            )
            SettingsToggleRow(
                icon = Icons.Default.NotificationsOff, title = "Silent notifications", subtitle = "No sound or vibration when a download finishes or fails",
                checked = quiet, onCheckedChange = { quiet = it; settings.quietNotifications = it }
            )
            SettingsToggleRow(
                icon = Icons.Default.NotificationsNone, title = "Only notify when finished", subtitle = "Hide the live progress notification updates",
                checked = onlyDone, onCheckedChange = { onlyDone = it; settings.notifyOnlyWhenDone = it }
            )
            SettingsRow(
                icon = Icons.Default.MusicNote, title = "Notification sound", subtitle = "Pick the finished sound in Android settings",
                onClick = {
                    runCatching {
                        context.startActivity(Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                            putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                            putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, DownloadService.CH_DONE)
                        })
                    }
                }
            )
            SettingsToggleRow(
                icon = Icons.Default.ContentPaste, title = "Clipboard link banner", subtitle = "Offer to download a link you copied",
                checked = clipBanner, onCheckedChange = { clipBanner = it; settings.clipboardBanner = it }
            )
            SettingsToggleRow(
                icon = Icons.Default.DeleteOutline, title = "Confirm before delete", subtitle = "Ask first when you delete or swipe away a download",
                checked = confirmDel, onCheckedChange = { confirmDel = it; settings.confirmDelete = it }
            )
        }

        Spacer(Modifier.height(20.dp))
        SettingsSection(title = "Advanced") {
            SettingsToggleRow(icon = Icons.Default.Autorenew, title = stringResource(R.string.row_auto_resume), subtitle = stringResource(R.string.row_auto_resume_desc), checked = autoResume, onCheckedChange = { autoResume = it; settings.autoResume = it })
            Box {
                SettingsRow(icon = Icons.Default.Replay, title = stringResource(R.string.row_retry_on_failure), subtitle = stringResource(R.string.attempts_fmt, retryAttempts), onClick = { retryMenu = true })
                DropdownMenu(expanded = retryMenu, onDismissRequest = { retryMenu = false }) {
                    listOf(0, 1, 2, 3, 5).forEach { n ->
                        DropdownMenuItem(text = { Text(stringResource(R.string.attempts_fmt, n)) }, onClick = {
                            retryAttempts = n; settings.retryAttempts = n; retryMenu = false
                        })
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        SettingsSection(title = "Network & cleanup") {
            SettingsRow(
                icon = Icons.Default.Language, title = "Default User-Agent",
                subtitle = defaultUa.ifBlank { "App default" }, onClick = { editField = "ua" }
            )
            SettingsRow(
                icon = Icons.Default.Link, title = "Default Referer",
                subtitle = defaultRef.ifBlank { "None" }, onClick = { editField = "referer" }
            )
            SettingsToggleRow(
                icon = Icons.Default.CleaningServices, title = "Clean failed downloads",
                subtitle = "Remove half-downloaded data when a download fails (Retry then starts from 0)",
                checked = cleanOnFail, onCheckedChange = { cleanOnFail = it; settings.cleanOnFail = it }
            )
        }

        Spacer(Modifier.height(20.dp))
        SettingsSection(title = "Storage & backup") {
            val done = downloadItems.filter { it.status == DownloadItem.Status.COMPLETED }
            val doneBytes = done.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                val st = storage
                if (st != null && st.total > 0) {
                    val usedFrac = ((st.total - st.free).toFloat() / st.total.toFloat()).coerceIn(0f, 1f)
                    Text("${formatBytes(st.free)} free of ${formatBytes(st.total)}", color = TextPrimary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    F2LProgressBar(usedFrac, if (usedFrac > 0.9f) RedErr else AccentBlue, 8.dp)
                } else {
                    Text("Storage info not available for this folder", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "${done.size} finished downloads · ${formatBytes(doneBytes)} downloaded with F2L",
                    color = TextSecondary, style = MaterialTheme.typography.bodySmall
                )
            }
            SettingsRow(
                icon = Icons.Default.DeleteSweep, title = "Clear cache",
                subtitle = if (cacheBytes > 0) "${formatBytes(cacheBytes)} of temporary data — paused downloads are kept" else "Nothing to clear",
                onClick = {
                    updateScope.launch {
                        withContext(Dispatchers.IO) {
                            vm.staleCacheDirs().forEach { it.deleteRecursively() }
                            context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                        }
                        cacheTick++
                        android.widget.Toast.makeText(context, "Cache cleared", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            )
            SettingsRow(
                icon = Icons.Default.Upload, title = "Backup settings & list",
                subtitle = "Save to a file you can restore later",
                onClick = { exportLauncher.launch("f2l-backup-${java.text.SimpleDateFormat("yyyyMMdd", Locale.US).format(java.util.Date())}.json") }
            )
            SettingsRow(
                icon = Icons.Default.Download, title = "Restore from backup",
                subtitle = "Load a backup file",
                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
            )
        }

        Spacer(Modifier.height(20.dp))
        SettingsSection(title = "Help & updates") {
            SettingsRow(
                icon = Icons.Default.NewReleases, title = "What's new",
                subtitle = "Release notes for every version", onClick = { showNotes = true }
            )
            SettingsRow(
                icon = Icons.Default.SystemUpdate, title = "Check for updates",
                subtitle = if (checkingUpdate) "Checking…" else updateStatus ?: "Current version ${BuildConfig.VERSION_NAME}",
                onClick = {
                    if (!checkingUpdate) {
                        checkingUpdate = true
                        updateScope.launch {
                            when (val r = UpdateChecker.check()) {
                                is UpdateChecker.Result.Available -> {
                                    updateStatus = "Version ${r.info.version} available"
                                    updateInfo = r.info
                                    settings.lastUpdateCheck = System.currentTimeMillis()
                                }
                                is UpdateChecker.Result.UpToDate -> {
                                    updateStatus = "You're up to date"
                                    settings.lastUpdateCheck = System.currentTimeMillis()
                                }
                                is UpdateChecker.Result.Error -> updateStatus = "Couldn't check: ${r.message}"
                            }
                            checkingUpdate = false
                        }
                    }
                }
            )
            SettingsToggleRow(
                icon = Icons.Default.Autorenew, title = "Check on startup",
                subtitle = "Look for a new version when the app opens",
                checked = autoUpdate, onCheckedChange = { autoUpdate = it; settings.autoUpdateCheck = it }
            )
            SettingsRow(icon = Icons.Default.Info, title = "Help & FAQ", subtitle = "How to use F2L, fix common problems", onClick = { showHelp = true })
        }

        Spacer(Modifier.height(24.dp))
        AboutSection(onLicenses = { showLicenses = true }, onNotes = { showNotes = true })
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun HelpScreen(onBack: () -> Unit) {
    val faq = listOf(
        "How do I download a file?" to "Tap the + button and paste a link, or copy a link in your browser and tap the banner that appears on Home. You can also use Share in any app and pick F2L Downloader.",
        "How do I download many links at once?" to "On the Add screen open the Batch Import tab. Paste one link per line, or import a .txt / .m3u file.",
        "What happens when I pause and resume?" to "F2L keeps what is already downloaded and continues from there. The server must support resuming; if it does not, the file starts again.",
        "A download failed. What now?" to "Open the card and read the message — it tells you what to do. Then tap Retry. Common causes: no internet, no free space, or the folder permission was lost (pick the folder again in Settings).",
        "Where are my files?" to "In the folder you picked. Tap Folder on a finished download to open it, or use the Files tab.",
        "Why one connection?" to "Each file downloads over one resumable connection. No part files, and the server never limits you for opening many streams.",
        "What does Wi-Fi only do?" to "Downloads wait until you are on Wi-Fi, then start by themselves. Turn it off in Settings to use mobile data.",
        "Do magnet links work?" to "F2L saves the .torrent file (or a .magnet file) for your torrent app. It does not download the torrent contents itself.",
        "A site says access denied (403)." to "Open Add download, expand HTTP Headers & Network, and set the Referer, User-Agent, or Cookie the site expects.",
        "How do I update the app?" to "Settings → Check for updates. The new version downloads inside the app and Android asks you to install it. Allow 'install unknown apps' for F2L the first time."
    )
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back), tint = TextPrimary) }
            Text("Help & FAQ", color = TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(faq) { (q, a) ->
                var open by remember { mutableStateOf(false) }
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().glass(radius = 16.dp).clickable { open = !open }
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(q, color = TextPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = TextSecondary)
                        }
                        if (open) {
                            Spacer(Modifier.height(6.dp))
                            Text(a, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

private fun speedLabel(kb: Int): String = when {
    kb <= 0 -> "Unlimited"
    kb >= 1024 -> "${kb / 1024} MB/s"
    else -> "$kb KB/s"
}

private data class StorageInfo(val free: Long, val total: Long)

private fun storageFor(folderUri: String?): StorageInfo? = try {
    val vol = folderUri?.let { android.provider.DocumentsContract.getTreeDocumentId(Uri.parse(it)).substringBefore(':') }
    val dir = if (vol == null || vol == "primary") android.os.Environment.getExternalStorageDirectory() else java.io.File("/storage/$vol")
    val path = if (dir.exists()) dir.path else android.os.Environment.getExternalStorageDirectory().path
    val st = android.os.StatFs(path)
    StorageInfo(st.availableBytes, st.totalBytes)
} catch (e: Exception) { null }

private fun dirSize(f: java.io.File): Long =
    if (!f.exists()) 0L else f.walkTopDown().filter { it.isFile }.sumOf { it.length() }

private fun ytQualityLabel(q: String) = when (q) {
    "ask" -> "Ask every time (best preselected)"
    "audio" -> "Audio (MP3)"
    "2160" -> "4K (2160p)"
    "1440" -> "1440p"
    else -> "${q}p"
}

@Composable
private fun SettingsDropdownRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    options: List<Pair<String, String>>,
    onPick: (String) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box {
        SettingsRow(icon = icon, title = title, subtitle = subtitle, onClick = { open = true })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (value, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onPick(value) })
            }
        }
    }
}

private const val APP_REPO = "https://github.com/GouthamSER/F2L-Downloader-App"
private const val DEV_UPI = "gouthamjosh22-3@oksbi"
/** Developer contact address for the Email button. Fill in; the button is hidden while this is empty. */
private const val DEV_EMAIL = ""

private fun openLink(context: android.content.Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        android.widget.Toast.makeText(context, "No app found to open this link", android.widget.Toast.LENGTH_SHORT).show()
    }
}

private fun donateUpi(context: android.content.Context) {
    val uri = Uri.parse("upi://pay?pa=$DEV_UPI&pn=${Uri.encode("Goutham Josh")}&tn=${Uri.encode("F2L Downloader support")}&cu=INR")
    try {
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW, uri), "Pay with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        copyUpi(context)
    }
}

private fun copyUpi(context: android.content.Context) {
    val cm = context.getSystemService(ClipboardManager::class.java)
    cm?.setPrimaryClip(ClipData.newPlainText("UPI ID", DEV_UPI))
    android.widget.Toast.makeText(context, "UPI ID copied: $DEV_UPI", android.widget.Toast.LENGTH_LONG).show()
}

@Composable
private fun LinkChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = AccentBlue,
    onClick: () -> Unit
) {
    Row(
        modifier.glass(radius = 14.dp).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = TextPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
private fun AboutSection(onLicenses: () -> Unit, onNotes: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().glass(radius = 18.dp).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.f2l_logo), contentDescription = null,
                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(14.dp))
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text("F2L Downloader", color = TextPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.dev_version, BuildConfig.VERSION_NAME), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.dev_developed_by), color = TextSecondary, style = MaterialTheme.typography.labelSmall)
        Text("Goutham Josh", color = TextPrimary, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LinkChip(Icons.Default.Code, "GitHub", Modifier.weight(1f)) { openLink(context, "https://github.com/GouthamSER") }
            LinkChip(Icons.Default.Language, "Website", Modifier.weight(1f)) { openLink(context, "https://gouthamjosh.vercel.app") }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LinkChip(Icons.Default.CameraAlt, "Instagram", Modifier.weight(1f)) { openLink(context, "https://instagram.com/im_goutham_josh") }
            if (DEV_EMAIL.isNotBlank()) {
                LinkChip(Icons.Default.Email, "Email", Modifier.weight(1f)) {
                    openLink(context, "mailto:$DEV_EMAIL?subject=" + Uri.encode("F2L Downloader ${BuildConfig.VERSION_NAME}"))
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
        }

        Spacer(Modifier.height(18.dp))
        Text("Support & feedback", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LinkChip(Icons.Default.BugReport, "Report bug", Modifier.weight(1f)) {
                val body = "App: ${BuildConfig.VERSION_NAME}\nAndroid: ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})\nDevice: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n\nWhat happened:\n"
                openLink(context, "$APP_REPO/issues/new?title=" + Uri.encode("Bug: ") + "&body=" + Uri.encode(body))
            }
            LinkChip(Icons.Default.Lightbulb, "Request feature", Modifier.weight(1f)) {
                openLink(context, "$APP_REPO/issues/new?title=" + Uri.encode("Feature: ") + "&labels=enhancement")
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LinkChip(Icons.Default.Star, "Star on GitHub", Modifier.weight(1f)) { openLink(context, APP_REPO) }
            LinkChip(Icons.Default.Share, "Share app", Modifier.weight(1f)) {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "F2L Downloader — fast, resumable downloads with YouTube video & MP3.\n$APP_REPO/releases/latest")
                }
                context.startActivity(Intent.createChooser(send, "Share F2L Downloader").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LinkChip(Icons.Default.History, "What's new", Modifier.weight(1f)) { onNotes() }
            LinkChip(Icons.Default.Description, "Open-source", Modifier.weight(1f)) { onLicenses() }
        }

        Spacer(Modifier.height(18.dp))
        Text("Support the developer", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LinkChip(Icons.Default.Favorite, "Donate (UPI)", Modifier.weight(1f), tint = Color(0xFFF43F5E)) { donateUpi(context) }
            LinkChip(Icons.Default.ContentCopy, "Copy UPI ID", Modifier.weight(1f)) { copyUpi(context) }
        }
        Spacer(Modifier.height(6.dp))
        Text(DEV_UPI, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, color = TextSecondary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    Card(modifier = Modifier.fillMaxWidth().glass(radius = 18.dp), colors = CardDefaults.cardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(vertical = 4.dp), content = content)
    }
}

@Composable
private fun SettingsRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = AccentBlue, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary)
            Text(subtitle, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
        }
        if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = TextSecondary)
    }
}

@Composable
private fun SettingsToggleRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = AccentBlue, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary)
            Text(subtitle, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, colors = SwitchDefaults.colors(checkedTrackColor = AccentBlue))
    }
}

@Composable
private fun DownloadDetailScreen(
    item: DownloadItem,
    onBack: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit
) {
    BackHandler(onBack = onBack)
    val progress = if (item.totalBytes > 0)
        (item.downloadedBytes.toFloat() / item.totalBytes).coerceIn(0f, 1f) else 0f
    val (statusColor, statusLabel) = when (item.status) {
        DownloadItem.Status.DOWNLOADING -> AccentBlue to stringResource(R.string.status_downloading)
        DownloadItem.Status.PAUSED -> AmberWarn to stringResource(R.string.status_paused)
        DownloadItem.Status.COMPLETED -> GreenOk to stringResource(R.string.status_completed)
        DownloadItem.Status.FAILED -> RedErr to stringResource(R.string.status_failed)
        DownloadItem.Status.QUEUED -> TextSecondary to stringResource(R.string.status_queued)
        DownloadItem.Status.CANCELED -> TextSecondary to stringResource(R.string.status_canceled)
    }

    GlassBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = { Text(item.fileName, maxLines = 1, modifier = Modifier.basicMarquee()) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = TextPrimary),
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back), tint = TextPrimary) } },
                    actions = { IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, stringResource(R.string.action_delete), tint = RedErr) } }
                )
            }
        ) { pad ->
            Column(Modifier.padding(pad).padding(16.dp).fillMaxSize().verticalScroll(rememberScrollState())) {
                Box(
                    Modifier.fillMaxWidth().height(150.dp).glass(radius = 20.dp)
                        .background(Brush.verticalGradient(listOf((if (item.isTorrent) PurpleMagnet else statusColor).copy(alpha = 0.28f), Color.Transparent))),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(52.dp).glass(radius = 16.dp)
                                .background((if (item.isTorrent) PurpleMagnet else statusColor).copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (item.isTorrent) Icons.Default.CloudDownload else fileTypeIcon(item.fileName),
                                null,
                                tint = if (item.isTorrent) PurpleMagnet else statusColor,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("${(progress * 100).toInt()}%", color = TextPrimary, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(statusLabel, color = statusColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(Modifier.height(16.dp))
                F2LProgressBar(progress = progress, color = if (item.isTorrent) PurpleMagnet else statusColor, height = 10.dp)

                // Real-Time Speed & Bandwidth Graph Card
                if (item.status == DownloadItem.Status.DOWNLOADING || item.speedHistory.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth().glass(radius = 20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Speed, null, tint = AccentBlue, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        stringResource(R.string.speed_chart_title),
                                        color = TextPrimary,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                val peakSpeed = (item.speedHistory.maxOrNull() ?: item.speedBytesPerSec).coerceAtLeast(0L)
                                Text(
                                    stringResource(R.string.speed_chart_peak, "${formatBytes(peakSpeed)}/s"),
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            SpeedGraph(
                                history = item.speedHistory,
                                modifier = Modifier.fillMaxWidth().height(110.dp),
                                lineColor = statusColor,
                                fillAlpha = 0.28f
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Text(
                                    stringResource(R.string.speed_chart_current, "${formatBytes(item.speedBytesPerSec.coerceAtLeast(0L))}/s"),
                                    color = statusColor,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                Card(modifier = Modifier.fillMaxWidth().glass(radius = 20.dp), colors = CardDefaults.cardColors(containerColor = Color.Transparent), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        DetailRow(
                            stringResource(R.string.detail_downloaded),
                            "${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}"
                        )
                        if (item.status == DownloadItem.Status.DOWNLOADING) {
                            val detailSpeedText = if (item.speedBytesPerSec < 0) {
                                "Finishing file…"
                            } else if (item.speedBytesPerSec > 0) {
                                "${formatBytes(item.speedBytesPerSec)}/s"
                            } else if (item.downloadedBytes > 0) {
                                "0 B/s"
                            } else {
                                stringResource(R.string.calculating)
                            }
                            DetailRow(stringResource(R.string.detail_speed), detailSpeedText)
                            DetailRow(stringResource(R.string.detail_eta), if (item.etaSeconds > 0) formatDuration(item.etaSeconds) else stringResource(R.string.calculating))
                        }
                        DetailRow(
                            stringResource(R.string.detail_connections),
                            if (item.isTorrent) "BitTorrent protocol" else "Single connection"
                        )
                        DetailRow(stringResource(R.string.detail_filename), item.fileName)
                        DetailRow(stringResource(R.string.detail_save_folder), Uri.parse(item.folderUri).lastPathSegment ?: item.folderUri)
                        if (item.magnetHash != null) {
                            DetailRow("Info Hash", item.magnetHash)
                        }
                        if (item.userAgent != null) {
                            DetailRow("User-Agent", item.userAgent)
                        }
                        if (item.referer != null) {
                            DetailRow("Referer", item.referer)
                        }
                        DetailRow(stringResource(R.string.detail_source_url), item.url, isLast = item.error == null)
                        if (item.error != null) DetailRow(stringResource(R.string.detail_error), item.error, RedErr, isLast = true)
                    }
                }

                Spacer(Modifier.height(24.dp))
                when (item.status) {
                    DownloadItem.Status.DOWNLOADING -> OutlinedButton(onClick = onPause, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Pause, null, tint = TextPrimary)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_pause), color = TextPrimary)
                    }
                    DownloadItem.Status.PAUSED, DownloadItem.Status.FAILED -> Button(
                        onClick = onResume, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                    ) {
                        Icon(Icons.Default.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (item.status == DownloadItem.Status.FAILED) stringResource(R.string.action_retry) else stringResource(R.string.action_resume))
                    }
                    DownloadItem.Status.COMPLETED -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onOpen, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                        ) {
                            Icon(Icons.Default.OpenInNew, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_open_file))
                        }
                        OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Share, null, tint = TextPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text("Share", color = TextPrimary)
                        }
                    }
                    else -> {}
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, valueColor: Color = TextPrimary, isLast: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(label, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(2.dp))
        Text(value, color = valueColor, style = MaterialTheme.typography.bodyMedium)
    }
    if (!isLast) HorizontalDivider(color = Surface2)
}

private fun formatDuration(totalSeconds: Long): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 0) return "Unknown"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var i = 0
    while (value >= 1024 && i < units.lastIndex) { value /= 1024; i++ }
    return String.format(Locale.US, "%.1f %s", value, units[i])
}
