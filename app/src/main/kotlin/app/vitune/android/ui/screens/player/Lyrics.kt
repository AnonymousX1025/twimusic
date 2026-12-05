package app.vitune.android.ui.screens.player

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.ScrollView
import androidx.compose.ui.viewinterop.AndroidView
import app.vitune.android.accord.lyrics.Lyric
import app.vitune.android.accord.lyrics.LyricBase
import app.vitune.android.accord.lyrics.LyricViewGroup
import app.vitune.android.accord.lyrics.SyncedLyric
import app.vitune.android.accord.lyrics.UiUtils
import androidx.compose.foundation.layout.heightIn
import app.vitune.android.lyrics.LyricsProviderRegistry
import app.vitune.android.preferences.LyricsPreferences
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.unit.Velocity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.derivedStateOf
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.KaraokeLyricsView
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.LyricsAnchor
import com.mocharealm.accompanist.lyrics.ui.composable.lyrics.LyricsFade
import com.mocharealm.accompanist.lyrics.ui.composable.list.rememberLyricsLazyListState
import com.mocharealm.accompanist.lyrics.ui.composable.list.LyricsScrollChain
import app.vitune.android.lyrics.toSyncedLyrics
import kotlinx.coroutines.isActive
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.vitune.android.lyrics.LyricsEntry
import app.vitune.android.lyrics.LyricsUtils
import app.vitune.android.lyrics.WordTimestamp
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import app.vitune.android.utils.shouldBePlaying
import app.vitune.android.Database
import app.vitune.android.LocalPlayerServiceBinder
import app.vitune.android.utils.getAppIcon
import app.vitune.android.R
import app.vitune.android.models.Lyrics
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.query
import app.vitune.android.service.LOCAL_KEY_PREFIX
import app.vitune.android.transaction
import app.vitune.android.ui.components.LocalMenuState
import app.vitune.android.ui.components.MetrolistLyricsLine
import app.vitune.android.ui.components.themed.CircularProgressIndicator
import app.vitune.android.ui.components.themed.DefaultDialog
import app.vitune.android.ui.components.themed.Menu
import app.vitune.android.ui.components.themed.MenuEntry
import app.vitune.android.ui.components.themed.MenuSection
import app.vitune.android.ui.components.themed.TextField
import app.vitune.android.ui.components.themed.TextFieldDialog
import app.vitune.android.ui.components.themed.TextPlaceholder
import app.vitune.android.ui.components.themed.ValueSelectorDialogBody
import app.vitune.android.ui.modifiers.verticalFadingEdge
import app.vitune.android.utils.SynchronizedLyrics
import app.vitune.android.utils.SynchronizedLyricsState
import app.vitune.android.utils.center
import app.vitune.android.utils.color
import app.vitune.android.utils.isInPip
import app.vitune.android.utils.medium
import app.vitune.android.utils.semiBold
import app.vitune.android.utils.toast
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.onOverlay
import app.vitune.core.ui.onOverlayShimmer
import app.vitune.core.ui.overlay
import app.vitune.core.ui.utils.dp
import app.vitune.android.lyrics.LyricsHelper
import app.vitune.providers.lrclib.LrcLib
import app.vitune.providers.lrclib.LrcParser
import app.vitune.providers.lrclib.models.Track
import app.vitune.providers.lrclib.toLrcFile
import com.valentinilk.shimmer.shimmer
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.cancellable
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val UPDATE_DELAY = 50L

@Composable
fun Lyrics(
    mediaId: String,
    isDisplayed: Boolean,
    onDismiss: () -> Unit,
    mediaMetadataProvider: () -> MediaMetadata,
    durationProvider: () -> Long,
    ensureSongInserted: () -> Unit,
    modifier: Modifier = Modifier,
    onMenuLaunch: () -> Unit = { },
    onOpenDialog: (() -> Unit)? = null,
    shouldShowSynchronizedLyrics: Boolean = PlayerPreferences.isShowingSynchronizedLyrics,
    setShouldShowSynchronizedLyrics: (Boolean) -> Unit = {
        PlayerPreferences.isShowingSynchronizedLyrics = it
    },
    shouldKeepScreenAwake: Boolean = PlayerPreferences.lyricsKeepScreenAwake,
    shouldUpdateLyrics: Boolean = true,
    showControls: Boolean = true,
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null,
    onSetFullscreen: ((Boolean) -> Unit)? = null,
    onMenuActionReady: (((() -> Unit)?) -> Unit)? = null,
    isActive: Boolean = isDisplayed
) = AnimatedVisibility(
    visible = isDisplayed,
    enter = fadeIn(),
    exit = fadeOut()
) {
    val currentEnsureSongInserted by rememberUpdatedState(ensureSongInserted)
    val currentMediaMetadataProvider by rememberUpdatedState(mediaMetadataProvider)
    val currentDurationProvider by rememberUpdatedState(durationProvider)

    val (colorPalette, typography) = LocalAppearance.current
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val binder = LocalPlayerServiceBinder.current
    val density = LocalDensity.current
    val view = LocalView.current

    val pip = isInPip()

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val shouldAutoHideFullscreen = PlayerPreferences.hideLyricsFullscreenButton &&
        (!isLandscape || PlayerPreferences.hideLyricsFullscreenButtonInLandscape)

    var lyrics by remember(mediaId) { mutableStateOf<Lyrics?>(null) }
    var isFetchingOnline by remember(mediaId, shouldShowSynchronizedLyrics) { mutableStateOf(false) }

    val showSynchronizedLyrics = remember(shouldShowSynchronizedLyrics, lyrics) {
        shouldShowSynchronizedLyrics && lyrics?.synced?.isBlank() != true
    }

    var editing by remember(mediaId, shouldShowSynchronizedLyrics) { mutableStateOf(false) }
    var picking by remember(mediaId, shouldShowSynchronizedLyrics) { mutableStateOf(false) }
    var error by remember(mediaId, shouldShowSynchronizedLyrics) { mutableStateOf(false) }

    val text = remember(lyrics, showSynchronizedLyrics, isFetchingOnline) {
        if (showSynchronizedLyrics) lyrics?.synced
        else if (isFetchingOnline) null
        else lyrics?.fixed
    }
    var invalidLrc by remember(text) { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            onSetFullscreen?.invoke(false)
        }
    }

    var isPlayerPlaying by remember(binder) { mutableStateOf(binder?.player?.isPlaying == true) }
    var shouldBePlaying by remember(binder) { mutableStateOf(binder?.player?.shouldBePlaying == true) }
    DisposableEffect(binder) {
        val player = binder?.player ?: return@DisposableEffect onDispose { }
        isPlayerPlaying = player.isPlaying
        shouldBePlaying = player.shouldBePlaying
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                isPlayerPlaying = isPlaying
                shouldBePlaying = player.shouldBePlaying
            }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                isPlayerPlaying = player.isPlaying
                shouldBePlaying = player.shouldBePlaying
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                isPlayerPlaying = player.isPlaying
                shouldBePlaying = player.shouldBePlaying
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
        }
    }

    LaunchedEffect(shouldBePlaying) {
        if (!shouldBePlaying && isFullscreen) {
            onSetFullscreen?.invoke(false)
        }
    }

    DisposableEffect(shouldKeepScreenAwake) {
        view.keepScreenOn = shouldKeepScreenAwake

        onDispose {
            view.keepScreenOn = false
        }
    }

    LaunchedEffect(mediaId, shouldShowSynchronizedLyrics) {
        lyrics = null
        error = false
        isFetchingOnline = shouldShowSynchronizedLyrics
        runCatching {
            withContext(Dispatchers.IO) {
                Database
                    .lyrics(mediaId)
                    .distinctUntilChanged()
                    .cancellable()
                    .collect { currentLyrics ->
                        val hasSufficientLyrics = currentLyrics != null && (
                            (!shouldShowSynchronizedLyrics && currentLyrics.fixed?.isNotBlank() == true) ||
                            (shouldShowSynchronizedLyrics && currentLyrics.synced?.isNotBlank() == true)
                        )

                        if (!shouldUpdateLyrics || hasSufficientLyrics) {
                            lyrics = currentLyrics
                            isFetchingOnline = false
                        } else {
                            isFetchingOnline = true
                            lyrics = null
                            error = false
                            val mediaMetadata = currentMediaMetadataProvider()
                            var duration =
                                withContext(Dispatchers.Main) { currentDurationProvider() }

                            while (duration == C.TIME_UNSET) {
                                delay(100.milliseconds)
                                duration =
                                    withContext(Dispatchers.Main) { currentDurationProvider() }
                            }

                            val album = mediaMetadata.albumTitle?.toString()
                            val artist = mediaMetadata.artist?.toString().orEmpty()
                            val title = mediaMetadata.title?.toString().orEmpty().let {
                                if (mediaId.startsWith(LOCAL_KEY_PREFIX)) it
                                    .substringBeforeLast('.')
                                    .trim()
                                else it
                            }

                            val fetched = LyricsHelper.getLyrics(
                                context = context,
                                videoId = mediaId,
                                title = title,
                                artist = artist,
                                durationSeconds = (duration / 1000).toInt(),
                                album = album
                            )

                            val rawLyrics = fetched.lyrics
                            val isSynced = rawLyrics.contains(Regex("\\[\\d+:\\d+"))
                            val plainBody = if (isSynced) {
                                LyricsUtils.stripMetadataTags(
                                    rawLyrics.lines()
                                        .map { it.replace(Regex("\\[\\d+:\\d+[^]]*\\]|<[^>]+>"), "").trim() }
                                        .filter { it.isNotBlank() }
                                        .joinToString("\n")
                                )
                            } else LyricsUtils.stripMetadataTags(rawLyrics)
                            val metaHeader = buildList {
                                LyricsUtils.extractMetadata(rawLyrics).provider?.let { add("[x-provider:${it.replace("]", ")")}]") }
                                LyricsUtils.extractMetadata(rawLyrics).writers?.let { add("[x-writers:${it.replace("]", ")")}]") }
                            }.joinToString("\n")
                            val plainLyrics = if (plainBody.isBlank()) "" else if (metaHeader.isNotEmpty()) "$metaHeader\n$plainBody" else plainBody

                            val fixed = currentLyrics?.fixed?.takeIf { LyricsUtils.stripMetadataTags(it).isNotBlank() }
                                ?: plainLyrics.ifBlank { null }
                            val synced = if (isSynced) rawLyrics else currentLyrics?.synced?.takeIf { it.isNotBlank() }

                            val updatedLyrics = Lyrics(
                                songId = mediaId,
                                fixed = fixed.orEmpty(),
                                synced = synced.orEmpty()
                            )
                            lyrics = updatedLyrics
                            isFetchingOnline = false
                            this@withContext.ensureActive()

                            transaction {
                                runCatching {
                                    currentEnsureSongInserted()
                                    Database.upsert(updatedLyrics)
                                }
                            }
                        }

                        error =
                            (shouldShowSynchronizedLyrics && lyrics?.synced?.isBlank() == true) ||
                            (!shouldShowSynchronizedLyrics && LyricsUtils.stripMetadataTags(lyrics?.fixed.orEmpty()).isBlank())
                    }
            }
        }.exceptionOrNull()?.let {
            isFetchingOnline = false
            if (it is CancellationException) throw it
            else it.printStackTrace()
        }
    }

    if (editing) TextFieldDialog(
        hintText = stringResource(R.string.enter_lyrics),
        initialTextInput = LyricsUtils.stripMetadataTags(
            (if (shouldShowSynchronizedLyrics) lyrics?.synced else lyrics?.fixed).orEmpty()
        ),
        singleLine = false,
        maxLines = 10,
        isTextInputValid = { true },
        onDismiss = { editing = false },
        onAccept = {
            transaction {
                runCatching {
                    currentEnsureSongInserted()

                    Database.upsert(
                        if (shouldShowSynchronizedLyrics) Lyrics(
                            songId = mediaId,
                            fixed = lyrics?.fixed,
                            synced = it
                        ) else Lyrics(
                            songId = mediaId,
                            fixed = it,
                            synced = lyrics?.synced
                        )
                    )
                }
            }
        }
    )

    if (picking) {
        val meta = currentMediaMetadataProvider()
        val songTitle = meta.title?.toString().orEmpty().let {
            if (mediaId.startsWith(LOCAL_KEY_PREFIX)) it
                .substringBeforeLast('.')
                .trim()
            else it
        }
        val songArtist = meta.artist?.toString().orEmpty()
        val durationSecs = (currentDurationProvider() / 1000).toInt()

        MultiProviderSearchDialog(
            initialTitle = songTitle,
            initialArtist = songArtist,
            duration = durationSecs,
            mediaId = mediaId,
            onDismiss = { picking = false },
            onPick = { result ->
                runCatching {
                    transaction {
                        Database.upsert(
                            Lyrics(
                                songId = mediaId,
                                fixed = if (result.isSynced) lyrics?.fixed else result.lyrics,
                                synced = if (result.isSynced) result.lyrics else lyrics?.synced
                            )
                        )
                    }
                }
                if (result.isSynced) {
                    setShouldShowSynchronizedLyrics(true)
                }
                context.toast("Applied lyrics from ${result.provider}")
                picking = false
            }
        )
    }

    var interactionNonce by remember { mutableIntStateOf(0) }

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.pressed }) {
                            interactionNonce++
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    onSetFullscreen?.invoke(false)
                    onDismiss()
                })
            }
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        val containerMaxHeight = this.maxHeight
        val animatedHeight by animateDpAsState(
            targetValue = containerMaxHeight,
            label = ""
        )

        AnimatedVisibility(
            visible = error,
            enter = slideInVertically { -it },
            exit = slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            BasicText(
                text = stringResource(
                    if (shouldShowSynchronizedLyrics) R.string.synchronized_lyrics_not_available
                    else R.string.lyrics_not_available
                ),
                style = typography.xs.center.medium.color(colorPalette.onOverlay),
                modifier = Modifier
                    .background(Color.Black.copy(0.4f))
                    .padding(all = 8.dp)
                    .fillMaxWidth(),
                maxLines = if (pip) 1 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis
            )
        }

        AnimatedVisibility(
            visible = !text.isNullOrBlank() && !error && invalidLrc && shouldShowSynchronizedLyrics,
            enter = slideInVertically { -it },
            exit = slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            BasicText(
                text = stringResource(R.string.invalid_synchronized_lyrics),
                style = typography.xs.center.medium.color(colorPalette.onOverlay),
                modifier = Modifier
                    .background(Color.Black.copy(0.4f))
                    .padding(all = 8.dp)
                    .fillMaxWidth(),
                maxLines = if (pip) 1 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis
            )
        }

        val parsedEntries = remember(lyrics?.synced) {
            val synced = lyrics?.synced
            if (!synced.isNullOrBlank()) {
                LyricsUtils.parseLyrics(synced)
            } else {
                emptyList()
            }
        }

        val lyricsCredits = remember(lyrics?.synced, lyrics?.fixed, showSynchronizedLyrics) {
            val source = if (showSynchronizedLyrics) lyrics?.synced ?: lyrics?.fixed else lyrics?.fixed ?: lyrics?.synced
            source?.let(LyricsUtils::extractMetadata) ?: app.vitune.android.lyrics.LyricsCredits()
        }

        var metadataRevision by remember(parsedEntries) { mutableIntStateOf(0) }
        val showTranslationPref = PlayerPreferences.lyricsShowTranslation
        val autoTranslatePref = PlayerPreferences.lyricsAutoTranslate
        val showRomanizationPref = PlayerPreferences.lyricsShowRomanization
        LaunchedEffect(parsedEntries, showRomanizationPref, showTranslationPref, autoTranslatePref) {
            if (parsedEntries.isEmpty()) return@LaunchedEffect
            try {
                if (showRomanizationPref && LyricsUtils.applyRomanization(parsedEntries)) {
                    metadataRevision++
                }
                if (showTranslationPref && autoTranslatePref && LyricsUtils.autoTranslateLyrics(parsedEntries)) {
                    metadataRevision++
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Throwable) {
            }
        }

        invalidLrc = showSynchronizedLyrics && !lyrics?.synced.isNullOrBlank() && parsedEntries.isEmpty()

        var currentPositionMs by remember {
            mutableLongStateOf(
                ((binder?.player?.currentPosition ?: 0L) - (lyrics?.startTime ?: 0L)).coerceAtLeast(0L)
            )
        }
        LaunchedEffect(binder?.player, lyrics?.startTime, mediaId, isActive) {
            val player = binder?.player ?: return@LaunchedEffect
            val lyricsStart = lyrics?.startTime ?: 0L
            var smoothPositionMs = (player.currentPosition - lyricsStart).coerceAtLeast(0L)
            currentPositionMs = smoothPositionMs
            var lastFrameTimeMs = android.os.SystemClock.elapsedRealtime()
            var wasPlaying = false

            while (coroutineContext[kotlinx.coroutines.Job]?.isActive != false) {
                val isPlaying = player.isPlaying
                val rawPos = (player.currentPosition - lyricsStart).coerceAtLeast(0L)
                val now = android.os.SystemClock.elapsedRealtime()

                if (!isPlaying) {
                    wasPlaying = false
                    smoothPositionMs = rawPos
                    lastFrameTimeMs = now
                    currentPositionMs = rawPos
                    delay(250.milliseconds)
                    continue
                }

                if (!wasPlaying || lastFrameTimeMs == 0L) {
                    wasPlaying = true
                    smoothPositionMs = rawPos
                    lastFrameTimeMs = now
                    currentPositionMs = rawPos
                    withFrameMillis { }
                    continue
                }

                val dt = (now - lastFrameTimeMs).coerceIn(1L, 100L)
                lastFrameTimeMs = now

                val error = rawPos - smoothPositionMs
                if (kotlin.math.abs(error) > 400L) {
                    smoothPositionMs = rawPos
                } else {
                    val speed = player.playbackParameters.speed
                    val baseDelta = (dt * speed).toLong()
                    val correction = (error * 0.15f).toLong()
                    val maxAdjustment = (baseDelta * 0.5f).toLong().coerceAtLeast(1L)
                    val clampedCorrection = correction.coerceIn(-maxAdjustment, maxAdjustment)
                    val step = maxOf(1L, baseDelta + clampedCorrection)
                    smoothPositionMs += step
                }

                currentPositionMs = smoothPositionMs
                withFrameMillis { }
            }
        }

        val activeIndex by remember(parsedEntries) {
            derivedStateOf {
                if (parsedEntries.isEmpty()) -1
                else {
                    var low = 0
                    var high = parsedEntries.size - 1
                    var ans = -1
                    while (low <= high) {
                        val mid = (low + high) ushr 1
                        if (parsedEntries[mid].time <= currentPositionMs) {
                            ans = mid
                            low = mid + 1
                        } else {
                            high = mid - 1
                        }
                    }
                    ans
                }
            }
        }

        AnimatedContent(
            targetState = showSynchronizedLyrics && parsedEntries.isNotEmpty(),
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = ""
        ) { synchronized ->
            val lazyListState = rememberLazyListState()
            val accompanistListState = rememberLyricsLazyListState()
            val coroutineScope = rememberCoroutineScope()
            var isAnimating by remember { mutableStateOf(false) }
            var isAutoScrollEnabled by rememberSaveable { mutableStateOf(true) }
            var lastPreviewTime by remember { mutableLongStateOf(0L) }

            LaunchedEffect(synchronized, isActive, parsedEntries) {
                if (synchronized && isActive && parsedEntries.isNotEmpty()) {
                    val rawPos = ((binder?.player?.currentPosition ?: 0L) - (lyrics?.startTime ?: 0L)).coerceAtLeast(0L)
                    currentPositionMs = rawPos
                    isAutoScrollEnabled = true
                    lastPreviewTime = 0L
                    accompanistListState.resumeAutoScroll(rawPos.toInt(), activeIndex.coerceAtLeast(0))
                }
            }

            if (synchronized) {
                LaunchedEffect(lastPreviewTime) {
                    if (lastPreviewTime != 0L) {
                        delay(4000.milliseconds)
                        isAutoScrollEnabled = true
                        lastPreviewTime = 0L
                    }
                }

                val isDesynced = if (PlayerPreferences.lyricsAnimationStyle == PlayerPreferences.LyricsAnimationStyle.Accompanist) {
                    accompanistListState.isManualScrolling
                } else {
                    !isAutoScrollEnabled
                }

                LaunchedEffect(
                    interactionNonce,
                    isFullscreen,
                    isDesynced,
                    isPlayerPlaying,
                    shouldBePlaying,
                    shouldAutoHideFullscreen,
                    isActive,
                    mediaId,
                    onSetFullscreen
                ) {
                    if (onSetFullscreen == null) return@LaunchedEffect

                    if (isFullscreen && (!shouldBePlaying || isDesynced || !isActive)) {
                        onSetFullscreen(false)
                    } else if (isActive && shouldAutoHideFullscreen && !isFullscreen && !isDesynced && isPlayerPlaying) {
                        delay(5000L)
                        if (isActive && !isDesynced && isPlayerPlaying && !isFullscreen) {
                            onSetFullscreen(true)
                        }
                    }
                }

                // Counts our own animated scrolls. `isScrollInProgress` is also true for those, and
                // treating them as the user scrolling is what un-synced the lyrics after one line.
                val programmaticScrolls = remember { java.util.concurrent.atomic.AtomicInteger(0) }

                LaunchedEffect(lazyListState.isScrollInProgress) {
                    if (lazyListState.isScrollInProgress && programmaticScrolls.get() == 0) {
                        isAutoScrollEnabled = false
                        interactionNonce++
                        onSetFullscreen?.invoke(false)
                    }
                }

                LaunchedEffect(showSynchronizedLyrics) {
                    if (!showSynchronizedLyrics) {
                        onSetFullscreen?.invoke(false)
                    }
                }

                suspend fun performSmoothPageScroll(
                    targetIndex: Int,
                    duration: Int = 800
                ) {
                    if (parsedEntries.isEmpty()) return
                    val listTargetIndex = (targetIndex + 1).coerceIn(0, parsedEntries.size + 1)
                    val viewportHeight = lazyListState.layoutInfo.viewportEndOffset - lazyListState.layoutInfo.viewportStartOffset
                    val itemInfo = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == listTargetIndex }
                    val itemHeight = itemInfo?.size ?: (density.density * 50).toInt()
                    val centerFraction = if (PlayerPreferences.lyricsLocation == PlayerPreferences.LyricsLocation.Center) 0.5f else 0.28f
                    val center = lazyListState.layoutInfo.viewportStartOffset + (viewportHeight * centerFraction).toInt()

                    if (itemInfo != null) {
                        val itemCenter = itemInfo.offset + itemInfo.size / 2
                        val offset = itemCenter - center
                        if (kotlin.math.abs(offset) > 4) {
                            programmaticScrolls.incrementAndGet()
                            try {
                                lazyListState.animateScrollBy(
                                    value = offset.toFloat(),
                                    animationSpec = tween(durationMillis = duration, easing = FastOutSlowInEasing)
                                )
                            } catch (_: Throwable) {
                            } finally {
                                programmaticScrolls.decrementAndGet()
                            }
                        }
                    } else {
                        programmaticScrolls.incrementAndGet()
                        try {
                            lazyListState.animateScrollToItem(
                                index = listTargetIndex,
                                scrollOffset = -((viewportHeight * centerFraction).toInt() - (itemHeight / 2))
                            )
                        } catch (_: Throwable) {
                        } finally {
                            programmaticScrolls.decrementAndGet()
                        }
                    }
                }

                LaunchedEffect(activeIndex, isAutoScrollEnabled, PlayerPreferences.lyricsAnimationStyle) {
                    if (PlayerPreferences.lyricsAnimationStyle != PlayerPreferences.LyricsAnimationStyle.Accompanist) {
                        if (isAutoScrollEnabled && activeIndex >= 0 && activeIndex < parsedEntries.size) {
                            performSmoothPageScroll(activeIndex, duration = 800)
                        }
                    }
                }

                val nestedScrollConnection = remember {
                    object : NestedScrollConnection {
                        override fun onPostScroll(
                            consumed: Offset,
                            available: Offset,
                            source: NestedScrollSource
                        ): Offset {
                            if (source == NestedScrollSource.UserInput) {
                                isAutoScrollEnabled = false
                                lastPreviewTime = System.currentTimeMillis()
                            }
                            return super.onPostScroll(consumed, available, source)
                        }

                        override suspend fun onPostFling(
                            consumed: Velocity,
                            available: Velocity
                        ): Velocity {
                            isAutoScrollEnabled = false
                            lastPreviewTime = System.currentTimeMillis()
                            return super.onPostFling(consumed, available)
                        }
                    }
                }



                Box(modifier = Modifier.fillMaxSize()) {
                    if (PlayerPreferences.lyricsAnimationStyle == PlayerPreferences.LyricsAnimationStyle.Classic) {
                        LazyColumn(
                            state = lazyListState,
                            userScrollEnabled = true,
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .verticalFadingEdge()
                                .nestedScroll(nestedScrollConnection)
                                .fillMaxSize()
                        ) {
                            item(key = "header") {
                                Spacer(modifier = Modifier.height(containerMaxHeight * 0.35f))
                            }
                            itemsIndexed(
                                items = parsedEntries,
                                key = { index, entry -> "${entry.time}_$index" }
                            ) { index, entry ->
                                val isActive = index == activeIndex
                                val textColor = if (isActive) colorPalette.onOverlay else colorPalette.onOverlay.copy(alpha = 0.5f)
                                val subColor = if (isActive) colorPalette.onOverlay.copy(alpha = 0.8f) else colorPalette.onOverlay.copy(alpha = 0.42f)
                                val romanText by entry.romanizedTextFlow.collectAsState()
                                val translatedText by entry.translatedTextFlow.collectAsState()
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(
                                            indication = ripple(bounded = false),
                                            interactionSource = remember { MutableInteractionSource() },
                                            onClick = {
                                                if (binder?.listenTogether?.isGuestPlaybackLocked != true) {
                                                    binder?.player?.seekTo(entry.time)
                                                    coroutineScope.launch {
                                                        performSmoothPageScroll(index, duration = 800)
                                                    }
                                                }
                                            }
                                        )
                                        .padding(vertical = 10.dp, horizontal = 24.dp)
                                ) {
                                    if (PlayerPreferences.lyricsShowRomanization && !romanText.isNullOrBlank()) {
                                        BasicText(
                                            text = romanText.orEmpty(),
                                            style = TextStyle(
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = subColor,
                                                textAlign = TextAlign.Center,
                                                fontFamily = typography.m.fontFamily
                                            ),
                                            modifier = Modifier.padding(bottom = 2.dp)
                                        )
                                    }
                                    BasicText(
                                        text = entry.text,
                                        style = TextStyle(
                                            fontSize = 20.sp,
                                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                            color = textColor,
                                            textAlign = TextAlign.Center,
                                            fontFamily = if (PlayerPreferences.lyricsUseAppFont) typography.m.fontFamily else null
                                        )
                                    )
                                    if (PlayerPreferences.lyricsShowTranslation && !translatedText.isNullOrBlank()) {
                                        BasicText(
                                            text = translatedText.orEmpty(),
                                            style = TextStyle(
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = subColor,
                                                textAlign = TextAlign.Center,
                                                fontFamily = typography.m.fontFamily
                                            ),
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                }
                            }
                            if (lyricsCredits.writers != null || lyricsCredits.provider != null) {
                                item(key = "credits") {
                                    LyricsCreditsFooter(
                                        credits = lyricsCredits,
                                        textAlign = TextAlign.Center,
                                        color = colorPalette.onOverlay.copy(alpha = 0.6f),
                                        fontFamily = if (PlayerPreferences.lyricsUseAppFont) typography.m.fontFamily else null,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 20.dp)
                                    )
                                }
                            }
                            item(key = "footer") {
                                Spacer(modifier = Modifier.height(containerMaxHeight * 0.5f))
                            }
                        }
                    } else {
                        val lyricsTextPosition = PlayerPreferences.lyricsTextPosition
                        val syncedLyrics = remember(parsedEntries, metadataRevision, lyricsTextPosition) {
                            parsedEntries.toSyncedLyrics(textPosition = lyricsTextPosition)
                        }

                        // The lyric text styles derive from LocalTextStyle, i.e. the system font, unless
                        // the user asked them to follow the app font.
                        val baseLyricsTextStyle = LocalTextStyle.current
                        val lyricsAppFont = PlayerPreferences.lyricsUseAppFont
                        val lyricsFontFamily = typography.m.fontFamily
                        val lyricsTextStyle = remember(baseLyricsTextStyle, lyricsAppFont, lyricsFontFamily) {
                            if (lyricsAppFont) baseLyricsTextStyle.copy(fontFamily = lyricsFontFamily)
                            else baseLyricsTextStyle
                        }
                        val hasCredits = lyricsCredits.writers != null || lyricsCredits.provider != null
                        CompositionLocalProvider(LocalTextStyle provides lyricsTextStyle) {
                            KaraokeLyricsView(
                                listState = accompanistListState,
                                lyrics = syncedLyrics,
                                currentPosition = {
                                    currentPositionMs.toInt().coerceAtLeast(0)
                                },
                                onLineClicked = { line ->
                                    if (binder?.listenTogether?.isGuestPlaybackLocked != true) {
                                        binder?.player?.seekTo(line.start.toLong() + (lyrics?.startTime ?: 0L))
                                    }
                                },
                                onLinePressed = { line ->
                                    if (binder?.listenTogether?.isGuestPlaybackLocked != true) {
                                        binder?.player?.seekTo(line.start.toLong() + (lyrics?.startTime ?: 0L))
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                                textColor = colorPalette.text,
                                useBlurEffect = PlayerPreferences.lyricsLineBlur,
                                showTranslation = PlayerPreferences.lyricsShowTranslation,
                                showPhonetic = PlayerPreferences.lyricsShowRomanization,
                                anchor = if (PlayerPreferences.lyricsLocation == PlayerPreferences.LyricsLocation.Center) {
                                    LyricsAnchor.Fraction(0.46f)
                                } else {
                                    LyricsAnchor.Fixed(64.dp)
                                },
                                topFade = if (PlayerPreferences.lyricsLocation == PlayerPreferences.LyricsLocation.Center) {
                                    LyricsFade.Fraction(0.40f)
                                } else {
                                    LyricsFade.ToAnchor(16.dp)
                                },
                                scrollChain = remember(PlayerPreferences.lyricsBouncyScroll) {
                                    if (PlayerPreferences.lyricsBouncyScroll) LyricsScrollChain() else null
                                },
                                footer = if (hasCredits) {
                                    {
                                        LyricsCreditsFooter(
                                            credits = lyricsCredits,
                                            textAlign = TextAlign.Start,
                                            color = colorPalette.text.copy(alpha = 0.55f),
                                            fontFamily = if (lyricsAppFont) lyricsFontFamily else null,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 12.dp, bottom = 8.dp)
                                        )
                                    }
                                } else null,
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = if (PlayerPreferences.lyricsAnimationStyle == PlayerPreferences.LyricsAnimationStyle.Accompanist) accompanistListState.isManualScrolling else !isAutoScrollEnabled,
                        enter = fadeIn() + slideInVertically { it },
                        exit = fadeOut() + slideOutVertically { it },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(colorPalette.accent)
                                .clickable {
                                    if (PlayerPreferences.lyricsAnimationStyle == PlayerPreferences.LyricsAnimationStyle.Accompanist) {
                                        accompanistListState.resumeAutoScroll(currentPositionMs.toInt())
                                    } else {
                                        isAutoScrollEnabled = true
                                        lastPreviewTime = 0L
                                        coroutineScope.launch {
                                            performSmoothPageScroll(activeIndex, duration = 800)
                                        }
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Image(
                                painter = painterResource(getAppIcon(R.drawable.sync)),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(colorPalette.onAccent),
                                modifier = Modifier.size(16.dp)
                            )
                            BasicText(
                                text = "Sync",
                                style = typography.xs.semiBold.color(colorPalette.onAccent)
                            )
                        }
                    }
                }
            } else {
                if (!isFetchingOnline && (!shouldShowSynchronizedLyrics || lyrics?.synced?.isBlank() == true)) {
                    val plainBody = remember(lyrics?.fixed) {
                        LyricsUtils.stripMetadataTags(lyrics?.fixed.orEmpty())
                    }
                    val plainAlign = when (PlayerPreferences.lyricsTextPosition) {
                        PlayerPreferences.LyricsTextPosition.Left -> TextAlign.Start
                        PlayerPreferences.LyricsTextPosition.Center -> TextAlign.Center
                        PlayerPreferences.LyricsTextPosition.Right -> TextAlign.End
                    }
                    Column(
                        modifier = Modifier
                            .verticalFadingEdge()
                            .verticalScroll(rememberScrollState())
                            .fillMaxWidth()
                            .padding(vertical = containerMaxHeight * 0.3f, horizontal = 24.dp)
                    ) {
                        BasicText(
                            text = plainBody,
                            style = TextStyle(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 28.sp,
                                letterSpacing = (-0.5).sp,
                                textAlign = plainAlign,
                                color = colorPalette.onOverlay,
                                fontFamily = typography.m.fontFamily
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (lyricsCredits.writers != null || lyricsCredits.provider != null) {
                            Spacer(modifier = Modifier.height(24.dp))
                            LyricsCreditsFooter(
                                credits = lyricsCredits,
                                textAlign = plainAlign,
                                color = colorPalette.onOverlay.copy(alpha = 0.6f),
                                fontFamily = typography.m.fontFamily,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        if (text == null && !error) Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.shimmer()
        ) {
            repeat(4) {
                TextPlaceholder(
                    color = colorPalette.onOverlayShimmer,
                    modifier = Modifier.alpha(1f - it * 0.2f)
                )
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(tween(350, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(300, easing = FastOutSlowInEasing))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val expandAction = onToggleFullscreen ?: onOpenDialog
                if (!shouldAutoHideFullscreen && expandAction != null) {
                    AnimatedContent(
                        targetState = isFullscreen,
                        transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(200)) },
                        label = "FullscreenToggleIcon",
                        modifier = Modifier.align(Alignment.BottomStart)
                    ) { fullscreen ->
                        Image(
                            painter = painterResource(getAppIcon(if (fullscreen) R.drawable.contract else R.drawable.expand)),
                            contentDescription = if (fullscreen) "Exit fullscreen" else "Fullscreen lyrics",
                            colorFilter = ColorFilter.tint(colorPalette.onOverlay),
                            modifier = Modifier
                                .padding(all = 4.dp)
                                .clickable(
                                    indication = ripple(bounded = false),
                                    interactionSource = remember { MutableInteractionSource() },
                                    onClick = {
                                        expandAction()
                                    }
                                )
                                .padding(all = 8.dp)
                                .size(20.dp)
                        )
                    }
                }

                val isExpressive = PlayerPreferences.playerLayout == PlayerPreferences.PlayerLayout.Expressive
                val triggerLyricsMenu: () -> Unit = {
                    onMenuLaunch()
                    menuState.display {
                        Menu {
                            MenuSection {
                                entry(
                                    icon = R.drawable.time,
                                    text = stringResource(
                                        if (shouldShowSynchronizedLyrics) R.string.show_unsynchronized_lyrics
                                        else R.string.show_synchronized_lyrics
                                    ),
                                    secondaryText = if (shouldShowSynchronizedLyrics) null
                                    else stringResource(R.string.provided_lyrics_by),
                                    onClick = {
                                        menuState.hide()
                                        setShouldShowSynchronizedLyrics(!shouldShowSynchronizedLyrics)
                                    }
                                )

                                entry(
                                    icon = R.drawable.search,
                                    text = stringResource(R.string.search_lyrics_providers),
                                    onClick = {
                                        menuState.hide()
                                        picking = true
                                    }
                                )

                                entry(
                                    icon = R.drawable.pencil,
                                    text = stringResource(R.string.edit_lyrics),
                                    onClick = {
                                        menuState.hide()
                                        editing = true
                                    }
                                )

                                entry(
                                    icon = R.drawable.copy,
                                    text = stringResource(R.string.copy_lyrics),
                                    enabled = !text.isNullOrBlank(),
                                    onClick = {
                                        menuState.hide()
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val stripped = LyricsUtils.stripMetadataTags(text.orEmpty())
                                        val plainText = if (showSynchronizedLyrics && text != null) {
                                            stripped.lines().map { line ->
                                                line.replace(Regex("""\[\d+:\d+(\.\d+)?\]|<[^>]+>"""), "").trim()
                                            }.filter { it.isNotBlank() }.joinToString("\n")
                                        } else {
                                            stripped
                                        }
                                        clipboard.setPrimaryClip(ClipData.newPlainText("Lyrics", plainText))
                                        context.toast(context.getString(R.string.lyrics_copied))
                                    }
                                )

                                if (shouldShowSynchronizedLyrics) {
                                    entry(
                                        icon = R.drawable.play_skip_forward,
                                        text = stringResource(R.string.set_lyrics_start_offset),
                                        secondaryText = stringResource(
                                            R.string.set_lyrics_start_offset_description
                                        ),
                                        enabled = lyrics != null,
                                        onClick = {
                                            menuState.hide()
                                            lyrics?.let {
                                                val startTime = binder?.player?.currentPosition
                                                query {
                                                    Database.upsert(it.copy(startTime = startTime))
                                                }
                                            }
                                        }
                                    )
                                }
                            }

                            MenuSection {
                                val errorMsg = stringResource(R.string.no_browser_installed)
                                entry(
                                    icon = R.drawable.globe,
                                    text = stringResource(R.string.search_lyrics_online),
                                    onClick = {
                                        menuState.hide()
                                        val mediaMetadata = currentMediaMetadataProvider()

                                        try {
                                            context.startActivity(
                                                Intent(Intent.ACTION_WEB_SEARCH).apply {
                                                    putExtra(
                                                        SearchManager.QUERY,
                                                        "${mediaMetadata.title} ${mediaMetadata.artist} lyrics"
                                                    )
                                                }
                                            )
                                        } catch (_: ActivityNotFoundException) {
                                            context.toast(errorMsg)
                                        }
                                    }
                                )

                                entry(
                                    icon = R.drawable.sync,
                                    text = stringResource(R.string.refetch_lyrics),
                                    enabled = lyrics != null,
                                    onClick = {
                                        menuState.hide()

                                        transaction {
                                            runCatching {
                                                currentEnsureSongInserted()

                                                Database.upsert(
                                                    if (shouldShowSynchronizedLyrics) Lyrics(
                                                        songId = mediaId,
                                                        fixed = lyrics?.fixed,
                                                        synced = null
                                                    ) else Lyrics(
                                                        songId = mediaId,
                                                        fixed = null,
                                                        synced = lyrics?.synced
                                                    )
                                                )
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                DisposableEffect(triggerLyricsMenu) {
                    onMenuActionReady?.invoke(triggerLyricsMenu)
                    onDispose {
                        onMenuActionReady?.invoke(null)
                    }
                }

                if (!isExpressive) {
                    Image(
                        painter = painterResource(getAppIcon(R.drawable.ellipsis_horizontal)),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(colorPalette.onOverlay),
                        modifier = Modifier
                            .padding(all = 4.dp)
                            .clickable(
                                indication = ripple(bounded = false),
                                interactionSource = remember { MutableInteractionSource() },
                                onClick = triggerLyricsMenu
                            )
                            .padding(all = 8.dp)
                            .size(20.dp)
                            .align(Alignment.BottomEnd)
                    )
                }
            }
        }
    }
}

@Composable
fun LrcLibSearchDialog(
    query: String,
    setQuery: (String) -> Unit,
    onDismiss: () -> Unit,
    onPick: (Track) -> Unit,
    modifier: Modifier = Modifier
) = DefaultDialog(
    onDismiss = onDismiss,
    horizontalPadding = 0.dp,
    modifier = modifier
) {
    val [_, typography] = LocalAppearance.current

    val tracks = remember { mutableStateListOf<Track>() }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        loading = true
        error = false

        delay(1000.milliseconds)

        LrcLib.lyrics(
            query = query,
            synced = true
        )?.onSuccess { newTracks ->
            tracks.clear()
            tracks.addAll(newTracks.filter { !it.syncedLyrics.isNullOrBlank() })
            loading = false
            error = false
        }?.onFailure {
            loading = false
            error = true
            it.printStackTrace()
        } ?: run { loading = false }
    }

    TextField(
        value = query,
        onValueChange = setQuery,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        maxLines = 1,
        singleLine = true
    )
    Spacer(modifier = Modifier.height(8.dp))

    when {
        loading -> CircularProgressIndicator(
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        error || tracks.isEmpty() -> BasicText(
            text = stringResource(R.string.no_lyrics_found),
            style = typography.s.semiBold.center,
            modifier = Modifier
                .padding(all = 24.dp)
                .align(Alignment.CenterHorizontally)
        )

        else -> ValueSelectorDialogBody(
            onDismiss = onDismiss,
            title = stringResource(R.string.choose_lyric_track),
            selectedValue = null,
            values = tracks.toImmutableList(),
            onValueSelect = {
                transaction {
                    onPick(it)
                    onDismiss()
                }
            },
            valueText = {
                "${it.artistName} - ${it.trackName} (${
                    it.duration.seconds.toComponents { minutes, seconds, _ ->
                        "$minutes:${seconds.toString().padStart(2, '0')}"
                    }
                })"
            }
        )
    }
}

data class LyricsSearchResult(
    val provider: String,
    val title: String,
    val artist: String,
    val durationSeconds: Int = -1,
    val lyrics: String,
    val syncType: LyricsUtils.SyncType
) {
    val isSynced: Boolean get() = syncType != LyricsUtils.SyncType.NONE
}

@Composable
fun MultiProviderSearchDialog(
    initialTitle: String,
    initialArtist: String,
    duration: Int,
    mediaId: String,
    onDismiss: () -> Unit,
    onPick: (LyricsSearchResult) -> Unit,
    modifier: Modifier = Modifier
) = DefaultDialog(
    onDismiss = onDismiss,
    horizontalPadding = 0.dp,
    modifier = modifier
) {
    val (colorPalette, typography) = LocalAppearance.current
    val context = LocalContext.current

    var query by rememberSaveable {
        mutableStateOf(if (initialArtist.isNotBlank()) "$initialTitle $initialArtist" else initialTitle)
    }
    val results = remember { mutableStateListOf<LyricsSearchResult>() }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isBlank()) {
            results.clear()
            loading = false
            return@LaunchedEffect
        }

        loading = true
        results.clear()
        delay(500.milliseconds)

        val parts = q.split(" - ", limit = 2)
        val (rawTitle, parsedArtist) = if (parts.size == 2) {
            parts[0].trim() to parts[1].trim()
        } else {
            q to initialArtist
        }
        val cleanTitle = LyricsUtils.cleanTitleForSearch(rawTitle)
        val parsedTitle = cleanTitle.ifBlank { rawTitle }

        val allProviders = LyricsProviderRegistry.providerNames
            .mapNotNull { LyricsProviderRegistry.getProviderByName(it) }
            .distinctBy { it.name }

        withContext(Dispatchers.IO) {
            coroutineScope {
                // 1. Search LrcLib for tracks (both synced and plain)
                launch {
                    runCatching {
                        withTimeoutOrNull(8000L) {
                            val searchQuery = if (parsedArtist.isNotBlank()) "$parsedTitle $parsedArtist" else parsedTitle
                            val syncedTracks = (if (parsedArtist.isNotBlank()) {
                                runCatching { LrcLib.lyrics(artist = parsedArtist, title = parsedTitle, synced = true)?.getOrNull() }.getOrNull()
                            } else null) ?: runCatching {
                                LrcLib.lyrics(query = searchQuery, synced = true)?.getOrNull()
                                    ?: LrcLib.lyrics(query = q, synced = true)?.getOrNull()
                            }.getOrNull().orEmpty()

                            val plainTracks = (if (parsedArtist.isNotBlank()) {
                                runCatching { LrcLib.lyrics(artist = parsedArtist, title = parsedTitle, synced = false)?.getOrNull() }.getOrNull()
                            } else null) ?: runCatching {
                                LrcLib.lyrics(query = searchQuery, synced = false)?.getOrNull()
                                    ?: LrcLib.lyrics(query = q, synced = false)?.getOrNull()
                            }.getOrNull().orEmpty()

                            val allTracks = (syncedTracks + plainTracks).distinctBy { it.id }

                            val lrclibResults = allTracks.mapNotNull { track ->
                                val synced = track.syncedLyrics
                                val plain = track.plainLyrics
                                val text = if (!synced.isNullOrBlank()) synced else plain
                                if (!text.isNullOrBlank()) {
                                    val syncType = LyricsUtils.getSyncType(text)
                                    LyricsSearchResult(
                                        provider = "LrcLib",
                                        title = track.trackName,
                                        artist = track.artistName,
                                        durationSeconds = track.duration.toInt(),
                                        lyrics = text,
                                        syncType = syncType
                                    )
                                } else null
                            }
                            withContext(Dispatchers.Main) {
                                results.addAll(lrclibResults)
                            }
                        }
                    }
                }

                // 2. Query ALL registered providers concurrently
                allProviders.filter { it.name != "LrcLib" }.forEach { provider ->
                    launch {
                        runCatching {
                            withTimeoutOrNull(8000L) {
                                val foundLyrics = mutableListOf<String>()
                                provider.getAllLyrics(
                                    context = context,
                                    id = mediaId,
                                    title = parsedTitle,
                                    artist = parsedArtist,
                                    duration = duration,
                                    album = null
                                ) { lyricText ->
                                    if (lyricText.isNotBlank()) {
                                        synchronized(foundLyrics) {
                                            foundLyrics.add(lyricText)
                                        }
                                    }
                                }

                                if (foundLyrics.isEmpty()) {
                                    val single = provider.getLyrics(
                                        context = context,
                                        id = mediaId,
                                        title = parsedTitle,
                                        artist = parsedArtist,
                                        duration = duration,
                                        album = null
                                    ).getOrNull()
                                    if (!single.isNullOrBlank()) {
                                        foundLyrics.add(single)
                                    }
                                }

                                val mapped = synchronized(foundLyrics) {
                                    foundLyrics.distinct().map { lyricText ->
                                        LyricsSearchResult(
                                            provider = provider.name,
                                            title = parsedTitle,
                                            artist = if (parsedArtist.isNotBlank()) parsedArtist else provider.name,
                                            durationSeconds = duration,
                                            lyrics = lyricText,
                                            syncType = LyricsUtils.getSyncType(lyricText)
                                        )
                                    }
                                }

                                if (mapped.isNotEmpty()) {
                                    withContext(Dispatchers.Main) {
                                        mapped.forEach { item ->
                                            if (results.none { it.provider == item.provider && it.lyrics == item.lyrics }) {
                                                results.add(item)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
    ) {
        BasicText(
            text = stringResource(R.string.search_lyrics_providers),
            style = typography.m.semiBold.color(colorPalette.text),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
        )

        TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            maxLines = 1,
            singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (loading && results.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (!loading && results.isEmpty()) {
            BasicText(
                text = stringResource(R.string.no_lyrics_found),
                style = typography.s.semiBold.center.color(colorPalette.textSecondary),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(all = 24.dp)
            )
        } else {
            val sortedResults = remember(results.toList()) {
                results.sortedWith(
                    compareBy<LyricsSearchResult> {
                        when (it.syncType) {
                            LyricsUtils.SyncType.WORD -> 0
                            LyricsUtils.SyncType.LINE -> 1
                            LyricsUtils.SyncType.NONE -> 2
                        }
                    }.thenBy { it.provider }
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 350.dp)
            ) {
                items(sortedResults.size) { i ->
                    val item = sortedResults[i]
                    val previewLines = item.lyrics
                        .lines()
                        .map { it.replace(Regex("""\[\d+:\d+(\.\d+)?\]"""), "").replace(Regex("""<[^>]+>"""), "").trim() }
                        .filter { it.isNotBlank() }
                        .take(2)
                        .joinToString(" • ")

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                indication = ripple(bounded = true),
                                interactionSource = remember { MutableInteractionSource() },
                                onClick = { onPick(item) }
                            )
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BasicText(
                                    text = item.provider,
                                    style = typography.xxs.semiBold.color(colorPalette.text),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(colorPalette.background2)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                                when (item.syncType) {
                                    LyricsUtils.SyncType.WORD -> {
                                        BasicText(
                                            text = "WORD SYNCED",
                                            style = typography.xxs.semiBold.color(colorPalette.onAccent),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(colorPalette.accent)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    LyricsUtils.SyncType.LINE -> {
                                        BasicText(
                                            text = "SYNCED",
                                            style = typography.xxs.semiBold.color(colorPalette.accent),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(colorPalette.accent.copy(alpha = 0.15f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    LyricsUtils.SyncType.NONE -> {
                                        BasicText(
                                            text = "PLAIN",
                                            style = typography.xxs.semiBold.color(colorPalette.textSecondary),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(colorPalette.textSecondary.copy(alpha = 0.12f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (item.durationSeconds > 0) {
                                    val mins = item.durationSeconds / 60
                                    val secs = item.durationSeconds % 60
                                    BasicText(
                                        text = "%d:%02d".format(mins, secs),
                                        style = typography.xxs.color(colorPalette.textSecondary)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            BasicText(
                                text = "${item.artist} - ${item.title}",
                                style = typography.s.semiBold.color(colorPalette.text),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (previewLines.isNotBlank()) {
                                BasicText(
                                    text = previewLines,
                                    style = typography.xs.color(colorPalette.textSecondary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsCreditsFooter(
    credits: app.vitune.android.lyrics.LyricsCredits,
    textAlign: TextAlign,
    color: Color,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    modifier: Modifier = Modifier
) {
    val alignment = when (textAlign) {
        TextAlign.Center -> Alignment.CenterHorizontally
        TextAlign.End -> Alignment.End
        else -> Alignment.Start
    }
    Column(
        horizontalAlignment = alignment,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
    ) {
        credits.writers?.takeIf { it.isNotBlank() }?.let { writers ->
            BasicText(
                text = stringResource(R.string.lyrics_written_by, writers),
                style = TextStyle(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = color,
                    textAlign = textAlign,
                    fontFamily = fontFamily
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
        credits.provider?.takeIf { it.isNotBlank() }?.let { provider ->
            BasicText(
                text = stringResource(R.string.lyrics_provided_by, provider),
                style = TextStyle(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    color = color.copy(alpha = (color.alpha * 0.85f).coerceIn(0f, 1f)),
                    textAlign = textAlign,
                    fontFamily = fontFamily
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
