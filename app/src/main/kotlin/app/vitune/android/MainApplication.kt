package app.vitune.android

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.StrictMode
import android.os.StrictMode.VmPolicy
import android.provider.MediaStore
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.work.Configuration
import androidx.work.WorkManager
import app.vitune.android.preferences.AppearancePreferences
import app.vitune.android.preferences.DataPreferences
import app.vitune.android.service.PlayerService
import app.vitune.android.service.ServiceNotifications
import app.vitune.android.service.downloadState
import app.vitune.android.ui.components.BottomSheetMenu
import app.vitune.android.ui.components.rememberBottomSheetState
import android.widget.Toast
import app.vitune.android.service.toTrackInfo
import app.vitune.android.ui.components.themed.ConfirmationDialog
import app.vitune.android.ui.components.themed.LinearProgressIndicator
import app.vitune.android.ui.components.themed.UpdateDialog
import app.vitune.android.utils.AppUpdater
import app.vitune.providers.github.models.Release
import app.vitune.android.ui.screens.albumRoute
import app.vitune.android.ui.screens.artistRoute
import app.vitune.android.ui.screens.home.HomeScreen
import app.vitune.android.ui.screens.player.Player
import app.vitune.android.ui.screens.player.PlayerLyricsLine
import app.vitune.android.ui.screens.player.Thumbnail
import app.vitune.android.ui.screens.playlistRoute
import app.vitune.android.ui.screens.searchResultRoute
import app.vitune.android.ui.screens.settingsRoute
import app.vitune.android.utils.DisposableListener
import app.vitune.android.utils.KeyedCrossfade
import app.vitune.android.utils.LocalMonetCompat
import app.vitune.android.utils.asMediaItem
import app.vitune.android.utils.collectProvidedBitmapAsState
import app.vitune.android.utils.forcePlay
import app.vitune.android.ui.screens.settings.DiscordLoginFlow
import app.vitune.android.utils.intent
import app.vitune.android.utils.invokeOnReady
import app.vitune.android.utils.isInPip
import app.vitune.android.utils.maybeEnterPip
import app.vitune.android.utils.maybeExitPip
import app.vitune.android.utils.setDefaultPalette
import app.vitune.android.utils.shouldBePlaying
import app.vitune.android.utils.toast
import app.vitune.compose.persist.LocalPersistMap
import app.vitune.compose.persist.PersistMap
import app.vitune.compose.preferences.PreferencesHolder
import app.vitune.core.ui.Darkness
import app.vitune.core.ui.Dimensions
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.SystemBarAppearance
import app.vitune.core.ui.amoled
import app.vitune.core.ui.appearance
import app.vitune.core.ui.rippleConfiguration
import app.vitune.core.ui.shimmerTheme
import app.vitune.core.ui.utils.activityIntentBundle
import app.vitune.core.ui.utils.isAtLeastAndroid12
import app.vitune.core.ui.utils.isAtLeastAndroid17
import app.vitune.core.ui.utils.songBundle
import app.vitune.providers.innertube.Innertube
import app.vitune.providers.innertube.models.bodies.BrowseBody
import app.vitune.providers.innertube.requests.playlistPage
import app.vitune.providers.innertube.requests.song
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.bitmapFactoryExifOrientationStrategy
import coil3.decode.ExifOrientationStrategy
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.crossfade
import coil3.util.DebugLogger
import app.vitune.android.utils.innertube.InnerTubeXPlayer
import app.vitune.android.preferences.AccountPreferences
import app.vitune.android.utils.YouTubeSync
import com.metrolist.innertube.YouTube
import com.kieronquinn.monetcompat.core.MonetActivityAccessException
import com.kieronquinn.monetcompat.core.MonetCompat
import com.kieronquinn.monetcompat.interfaces.MonetColorsChangedListener
import com.valentinilk.shimmer.LocalShimmerTheme
import dev.kdrag0n.monet.theme.ColorScheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

private const val TAG = "MainActivity"
private val coroutineScope = CoroutineScope(Dispatchers.IO)

// Viewmodel in order to avoid recreating the entire Player state (WORKAROUND)
class MainViewModel : ViewModel() {
    var binder: PlayerService.Binder? by mutableStateOf(null)
    var startupUpdateRelease: Release? by mutableStateOf(null)
    var hasCheckedForUpdates: Boolean = false

    suspend fun awaitBinder(): PlayerService.Binder =
        binder ?: snapshotFlow { binder }.filterNotNull().first()
}

class MainActivity : ComponentActivity(), MonetColorsChangedListener {
    private val vm: MainViewModel by viewModels()

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service is PlayerService.Binder) {
                vm.binder = service
                service.listenTogether.ensureConnected()
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            vm.binder = null
            // Try to rebind, otherwise fail
            unbindService(this)
            bindService(intent<PlayerService>(), this, BIND_AUTO_CREATE)
        }
    }

    private var _monet: MonetCompat? by mutableStateOf(null)
    val monet get() = _monet ?: throw MonetActivityAccessException()

    override fun onStart() {
        super.onStart()
        vm.binder?.listenTogether?.ensureConnected()
        bindService(intent<PlayerService>(), serviceConnection, BIND_AUTO_CREATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (BuildConfig.DEBUG) {
            app.vitune.android.utils.LagDiagnostics.attachWindow(window)
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.decorView.isForceDarkAllowed = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        MonetCompat.setup(this)
        _monet = MonetCompat.getInstance()
        monet.setDefaultPalette()
        monet.addMonetColorsChangedListener(
            listener = this,
            notifySelf = false
        )
        monet.updateMonetColors()
        monet.invokeOnReady {
            setContent()
        }

        intent?.let { handleIntent(it) }
        addOnNewIntentListener(::handleIntent)
    }

    @Composable
    fun AppWrapper(
        modifier: Modifier = Modifier,
        content: @Composable BoxWithConstraintsScope.() -> Unit
    ) = with(AppearancePreferences) {
        val binder = vm.binder
        var hasActiveMedia by remember(binder) {
            mutableStateOf(binder?.player?.currentMediaItem != null)
        }
        DisposableEffect(binder) {
            val player = binder?.player
            hasActiveMedia = player?.currentMediaItem != null
            if (player == null) return@DisposableEffect onDispose {}
            val listener = object : Player.Listener {
                override fun onMediaItemTransition(
                    mediaItem: androidx.media3.common.MediaItem?,
                    reason: Int
                ) {
                    hasActiveMedia = mediaItem != null
                }

                override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                    hasActiveMedia = player.currentMediaItem != null
                }
            }
            player.addListener(listener)
            onDispose { player.removeListener(listener) }
        }
        val sampleBitmap = binder.collectProvidedBitmapAsState()
        val appearance = appearance(
            source = colorSource,
            mode = colorMode,
            darkness = darkness,
            fontFamily = fontFamily,
            materialAccentColor = Color(monet.getAccentColor(this@MainActivity)),
            sampleBitmap = sampleBitmap,
            applyFontPadding = applyFontPadding,
            thumbnailRoundness = thumbnailRoundness.dp,
            monochrome = app.vitune.android.preferences.DataPreferences.incognitoMode &&
                app.vitune.android.preferences.DataPreferences.incognitoMonochromePalette &&
                !app.vitune.android.preferences.DataPreferences.incognitoAutoActivated &&
                !hasActiveMedia
        )

        SystemBarAppearance(palette = appearance.colorPalette)

        BoxWithConstraints(
            modifier = Modifier.background(appearance.colorPalette.background0) then modifier.fillMaxSize()
        ) {
            CompositionLocalProvider(
                LocalAppearance provides appearance,
                LocalPlayerServiceBinder provides vm.binder,
                LocalCredentialManager provides Dependencies.credentialManager,
                LocalIndication provides ripple(),
                LocalRippleConfiguration provides rippleConfiguration(appearance = appearance),
                LocalShimmerTheme provides shimmerTheme(),
                LocalLayoutDirection provides LayoutDirection.Ltr,
                LocalPersistMap provides Dependencies.application.persistMap,
                LocalMonetCompat provides monet
            ) {
                app.vitune.android.ui.theme.Material3ExpressiveTheme(
                    appearance = appearance,
                    isExpressive = AppearancePreferences.themeMode == AppearancePreferences.ThemeMode.Material3Expressive
                ) {
                    content()
                }
            }
        }
    }

    @Suppress("CyclomaticComplexMethod")
    @OptIn(ExperimentalLayoutApi::class)
    fun setContent() = setContent {
        val windowInsets = WindowInsets.systemBars

        AppWrapper(
            modifier = Modifier.padding(
                WindowInsets
                    .displayCutout
                    .only(WindowInsetsSides.Horizontal)
                    .asPaddingValues()
            )
        ) {
            val density = LocalDensity.current
            val bottomDp = with(density) { windowInsets.getBottom(density).toDp() }

            val imeVisible = WindowInsets.isImeVisible
            val imeBottomDp = with(density) { WindowInsets.ime.getBottom(density).toDp() }
            val animatedBottomDp by animateDpAsState(
                targetValue = if (imeVisible) 0.dp else bottomDp,
                label = ""
            )

            val playerBottomSheetState = rememberBottomSheetState(
                key = vm.binder,
                dismissedBound = 0.dp,
                collapsedBound = Dimensions.items.collapsedPlayerHeight + bottomDp,
                expandedBound = maxHeight
            )

            val currentMediaItem = vm.binder?.player?.currentMediaItem
            LaunchedEffect(vm.binder, currentMediaItem) {
                if (currentMediaItem != null && playerBottomSheetState.dismissed) {
                    playerBottomSheetState.collapseSoft()
                }
            }

            val playerAwareWindowInsets = remember(
                bottomDp,
                animatedBottomDp,
                playerBottomSheetState.value,
                imeVisible,
                imeBottomDp
            ) {
                val bottom =
                    if (imeVisible) imeBottomDp.coerceAtLeast(playerBottomSheetState.value)
                    else playerBottomSheetState.value.coerceIn(
                        animatedBottomDp..playerBottomSheetState.collapsedBound
                    )

                windowInsets
                    .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                    .add(WindowInsets(bottom = bottom))
            }

            val pip = isInPip(
                onChange = {
                    if (!it || vm.binder?.player?.shouldBePlaying != true) return@isInPip
                    playerBottomSheetState.expandSoft()
                }
            )

            KeyedCrossfade(state = pip) { currentPip ->
                if (currentPip) Box(modifier = Modifier.fillMaxSize()) {
                    Thumbnail(
                        isShowingLyrics = false,
                        onShowLyrics = { },
                        isShowingStatsForNerds = false,
                        onShowStatsForNerds = { },
                        onOpenDialog = { },
                        likedAt = null,
                        setLikedAt = { },
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds,
                        shouldShowSynchronizedLyrics = false,
                        setShouldShowSynchronizedLyrics = { },
                        showLyricsControls = false
                    )
                    currentMediaItem?.mediaId?.let { pipMediaId ->
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        1f to Color.Black.copy(alpha = 0.72f)
                                    )
                                )
                                .padding(top = 18.dp, bottom = 6.dp)
                        ) {
                            PlayerLyricsLine(
                                mediaId = pipMediaId,
                                enabled = true,
                                ignorePreference = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else CompositionLocalProvider(
                    LocalPlayerAwareWindowInsets provides playerAwareWindowInsets
                ) {
                    val isDownloading by downloadState.collectAsState()

                    Box {
                        HomeScreen()
                    }

                    val pendingSuggest = vm.binder?.pendingSuggestMediaItem
                    if (pendingSuggest != null) {
                        val trackTitle = pendingSuggest.mediaMetadata.title?.toString() ?: stringResource(R.string.unknown)
                        val trackArtist = pendingSuggest.mediaMetadata.artist?.toString() ?: stringResource(R.string.unknown)
                        ConfirmationDialog(
                            text = stringResource(R.string.lt_suggest_prompt, trackTitle, trackArtist),
                            confirmText = stringResource(R.string.lt_suggest_button),
                            cancelText = stringResource(R.string.cancel),
                            onDismiss = { vm.binder?.pendingSuggestMediaItem = null },
                            onConfirm = {
                                val binder = vm.binder
                                vm.binder?.pendingSuggestMediaItem = null
                                pendingSuggest.toTrackInfo()?.let { track ->
                                    binder?.listenTogether?.suggestTrack(track)
                                    Toast.makeText(this@MainActivity, R.string.lt_suggestion_submitted, Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }

                    AnimatedVisibility(
                        visible = isDownloading,
                        modifier = Modifier.padding(playerAwareWindowInsets.asPaddingValues())
                    ) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                        )
                    }

                    CompositionLocalProvider(
                        LocalAppearance provides LocalAppearance.current.let {
                            if (it.colorPalette.isDark && AppearancePreferences.darkness == Darkness.AMOLED) {
                                it.copy(colorPalette = it.colorPalette.amoled())
                            } else it
                        }
                    ) {
                        Player(
                            layoutState = playerBottomSheetState,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    BottomSheetMenu(
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }

            vm.binder?.player.DisposableListener {
                object : Player.Listener {
                    override fun onMediaItemTransition(
                        mediaItem: MediaItem?,
                        reason: Int
                    ) = when {
                        mediaItem == null -> {
                            maybeExitPip()
                            playerBottomSheetState.dismissSoft()
                        }

                        reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                            mediaItem.mediaMetadata.extras?.songBundle?.isFromPersistentQueue != true -> {
                            if (AppearancePreferences.openPlayer) playerBottomSheetState.expandSoft()
                            else Unit
                        }

                        playerBottomSheetState.dismissed -> playerBottomSheetState.collapseSoft()

                        else -> Unit
                    }
                }
            }

            LaunchedEffect(Unit) {
                if (!vm.hasCheckedForUpdates) {
                    vm.hasCheckedForUpdates = true
                    if (DataPreferences.checkUpdatesOnStartup) {
                        withContext(Dispatchers.IO) {
                            AppUpdater.getNewerVersion()
                                .onSuccess { release ->
                                    if (release != null) {
                                        withContext(Dispatchers.Main) {
                                            vm.startupUpdateRelease = release
                                        }
                                    }
                                }
                                .onFailure { e ->
                                    Log.d(TAG, "Startup update check failed: ${e.message}")
                                }
                        }
                    }
                }
            }

            vm.startupUpdateRelease?.let { release ->
                UpdateDialog(
                    release = release,
                    onDismiss = { vm.startupUpdateRelease = null }
                )
            }
        }
    }

    @Suppress("CyclomaticComplexMethod")
    private fun handleIntent(intent: Intent) = lifecycleScope.launch(Dispatchers.IO) {
        if (DiscordLoginFlow.handleCallback(intent)) {
            intent.data = null
            return@launch
        }

        val extras = intent.extras?.activityIntentBundle

        when (intent.action) {
            Intent.ACTION_SEARCH -> {
                val query = extras?.query ?: return@launch
                extras.query = null

                searchResultRoute.ensureGlobal(query)
            }

            Intent.ACTION_APPLICATION_PREFERENCES -> settingsRoute.ensureGlobal()

            Intent.ACTION_VIEW, Intent.ACTION_SEND -> {
                val uri = intent.data
                    ?: runCatching { extras?.text?.toUri() }.getOrNull()
                    ?: return@launch

                intent.data = null
                extras?.text = null

                handleUrl(uri, vm.awaitBinder())
            }

            MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH -> {
                val query = when (extras?.mediaFocus) {
                    null, "vnd.android.cursor.item/*" -> extras?.query ?: extras?.text

                    MediaStore.Audio.Genres.ENTRY_CONTENT_TYPE -> extras.genre

                    MediaStore.Audio.Artists.ENTRY_CONTENT_TYPE -> extras.artist

                    MediaStore.Audio.Albums.ENTRY_CONTENT_TYPE -> extras.album

                    "vnd.android.cursor.item/audio" -> listOfNotNull(
                        extras.album,
                        extras.artist,
                        extras.genre,
                        extras.title
                    ).joinToString(separator = " ")

                    @Suppress("deprecation")
                    MediaStore.Audio.Playlists.ENTRY_CONTENT_TYPE -> extras.playlist

                    else -> null
                }

                if (!query.isNullOrBlank()) vm.awaitBinder().playFromSearch(query)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        monet.removeMonetColorsChangedListener(this)
        _monet = null

        removeOnNewIntentListener(::handleIntent)
    }

    override fun onStop() {
        unbindService(serviceConnection)
        super.onStop()
    }

    override fun onMonetColorsChanged(
        monet: MonetCompat,
        monetColors: ColorScheme,
        isInitialChange: Boolean
    ) {
        if (!isInitialChange) recreate()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()

        if (AppearancePreferences.autoPip && vm.binder?.player?.shouldBePlaying == true) maybeEnterPip()
    }
}

@Suppress("CyclomaticComplexMethod")
context(context: Context)
fun handleUrl(
    uri: Uri,
    binder: PlayerService.Binder?
) {
    val path = uri.pathSegments.firstOrNull()
    Log.d(TAG, "Opening url: $uri ($path)")

    coroutineScope.launch {
        when (path) {
            "search" -> uri.getQueryParameter("q")?.let { query ->
                searchResultRoute.ensureGlobal(query)
            }

            "playlist" -> uri.getQueryParameter("list")?.let { playlistId ->
                val browseId = "VL$playlistId"

                if (playlistId.startsWith("OLAK5uy_")) Innertube.playlistPage(
                    body = BrowseBody(browseId = browseId)
                )
                    ?.getOrNull()
                    ?.let { page ->
                        page.songsPage?.items?.firstOrNull()?.album?.endpoint?.browseId
                            ?.let { albumRoute.ensureGlobal(it) }
                    } ?: withContext(Dispatchers.Main) {
                    context.toast(context.getString(R.string.error_url, uri))
                }
                else playlistRoute.ensureGlobal(
                    p0 = browseId,
                    p1 = uri.getQueryParameter("params"),
                    p2 = null,
                    p3 = playlistId.startsWith("RDCLAK5uy_")
                )
            }

            "channel", "c" -> uri.lastPathSegment?.let { channelId ->
                artistRoute.ensureGlobal(channelId)
            }

            else -> when {
                path == "watch" -> uri.getQueryParameter("v")

                uri.host == "youtu.be" -> path

                else -> {
                    withContext(Dispatchers.Main) {
                        context.toast(context.getString(R.string.error_url, uri))
                    }
                    null
                }
            }?.let { videoId ->
                Innertube.song(videoId)?.getOrNull()?.let { song ->
                    withContext(Dispatchers.Main) {
                        binder?.player?.forcePlay(song.asMediaItem)
                    }
                }
            }
        }
    }
}

val LocalPlayerServiceBinder = staticCompositionLocalOf<PlayerService.Binder?> { null }
val LocalPlayerAwareWindowInsets =
    compositionLocalOf<WindowInsets> { error("No player insets provided") }
val LocalCredentialManager = staticCompositionLocalOf { Dependencies.credentialManager }

class MainApplication : Application(), SingletonImageLoader.Factory, Configuration.Provider {
    override fun onCreate() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = java.io.StringWriter()
                throwable.printStackTrace(java.io.PrintWriter(sw))
                val crashText = "CRASH on thread ${thread.name}:\n$sw"
                java.io.File("/storage/emulated/0/Download/twimusic_crash.txt").writeText(crashText)
                java.io.File(filesDir, "twimusic_crash.txt").writeText(crashText)
            } catch (ignored: Throwable) {}
            defaultHandler?.uncaughtException(thread, throwable)
        }

        if (BuildConfig.DEBUG) {
            StrictMode.setVmPolicy(
                VmPolicy.Builder()
                    .let {
                        if (isAtLeastAndroid12) it.detectUnsafeIntentLaunch()
                        else it
                    }
                    .let {
                        if (isAtLeastAndroid17) it.detectImplicitUriPermissionGrant()
                        else it
                    }
                    .penaltyLog()
                    .build()
            )
        }
        if (Timber.treeCount == 0) {
            Timber.plant(
                if (BuildConfig.DEBUG) {
                    Timber.DebugTree()
                } else {
                    object : Timber.Tree() {
                        override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
                            if (priority >= Log.ERROR) {
                                Log.println(priority, tag ?: "TwiMusic", message)
                            }
                        }
                    }
                }
            )
        }
        Dependencies.init(this)
        InnerTubeXPlayer.initialize(this)

        AccountPreferences.sanitizeStoredCredentials()
        if (AccountPreferences.innerTubeCookie.isNotBlank()) {
            YouTube.cookie = AccountPreferences.innerTubeCookie
            app.vitune.providers.innertube.Innertube.cookie = AccountPreferences.innerTubeCookie
        }
        if (AccountPreferences.visitorData.isNotBlank()) {
            YouTube.visitorData = AccountPreferences.visitorData
            app.vitune.providers.innertube.Innertube.visitorData = AccountPreferences.visitorData
        }
        if (AccountPreferences.dataSyncId.isNotBlank()) {
            YouTube.dataSyncId = AccountPreferences.dataSyncId
            app.vitune.providers.innertube.Innertube.dataSyncId = AccountPreferences.dataSyncId
        }
        YouTube.authUser = AccountPreferences.innerTubeAuthUser
        app.vitune.providers.innertube.Innertube.authUser = AccountPreferences.innerTubeAuthUser
        YouTube.useLoginForBrowse = AccountPreferences.useLoginForBrowse

        MonetCompat.debugLog = BuildConfig.DEBUG
        super.onCreate()

        if (BuildConfig.DEBUG) {
            app.vitune.android.utils.LagDiagnostics.init(this)
        }

        MonetCompat.enablePaletteCompat()
        ServiceNotifications.createAll()

        // Cancel legacy background version check worker from previous versions
        runCatching {
            WorkManager.getInstance(this).cancelUniqueWork("version_check_worker")
            WorkManager.getInstance(this).cancelAllWorkByTag("version_check_worker")
        }

        // Auto-sync library in background when logged in
        if (AccountPreferences.isLoggedIn) {
            YouTubeSync.schedulePeriodicSync(this)
            YouTubeSync.syncPlaylistsIfNeeded(this)
        }
    }

    override fun newImageLoader(context: PlatformContext) = ImageLoader.Builder(this)
        .crossfade(true)
        .memoryCache {
            MemoryCache.Builder()
                .maxSizePercent(context, 0.20)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(context.cacheDir.resolve("coil"))
                .maxSizeBytes(DataPreferences.coilDiskCacheMaxSize.bytes)
                .build()
        }
        .bitmapFactoryExifOrientationStrategy(ExifOrientationStrategy.IGNORE)
        .build()

    val persistMap = PersistMap()

    override val workManagerConfiguration = Configuration.Builder()
        .setMinimumLoggingLevel(if (BuildConfig.DEBUG) Log.DEBUG else Log.INFO)
        .build()
}

object Dependencies {
    lateinit var application: MainApplication
        private set

    val credentialManager by lazy { CredentialManager.create(application) }

    internal fun init(application: MainApplication) {
        this.application = application
    }
}

open class GlobalPreferencesHolder : PreferencesHolder(Dependencies.application, "preferences")
