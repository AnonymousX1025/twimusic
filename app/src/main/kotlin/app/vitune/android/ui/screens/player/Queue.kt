package app.vitune.android.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import app.vitune.android.ui.theme.LocalIsExpressiveTheme
import app.vitune.android.ui.components.themed.MenuEntryPosition
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import app.vitune.android.Database
import app.vitune.android.R
import app.vitune.android.models.Playlist
import app.vitune.android.models.SongPlaylistMap
import app.vitune.android.preferences.AppearancePreferences
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.service.PlayerService
import app.vitune.android.transaction
import app.vitune.android.utils.getAppIcon
import app.vitune.android.ui.components.BottomSheet
import app.vitune.android.ui.components.BottomSheetState
import app.vitune.android.ui.components.LocalMenuState
import app.vitune.android.ui.components.MusicBars
import app.vitune.android.ui.components.themed.BaseMediaItemMenu
import app.vitune.android.ui.components.themed.FloatingActionsContainerWithScrollToTop
import app.vitune.android.ui.components.themed.HorizontalDivider
import app.vitune.android.ui.components.themed.IconButton
import app.vitune.android.ui.components.themed.Menu
import app.vitune.android.ui.components.themed.MenuEntry
import app.vitune.android.ui.components.themed.QueuedMediaItemMenu
import app.vitune.android.ui.components.themed.ReorderHandle
import app.vitune.android.ui.components.themed.SecondaryTextButton
import app.vitune.android.ui.components.themed.TextFieldDialog
import app.vitune.android.ui.components.themed.TextToggle
import app.vitune.android.ui.items.SongItem
import app.vitune.android.ui.items.SongItemPlaceholder
import app.vitune.android.ui.modifiers.swipeToClose
import app.vitune.android.utils.DisposableListener
import app.vitune.android.utils.addNext
import app.vitune.android.utils.asMediaItem
import app.vitune.android.utils.color
import app.vitune.android.utils.enqueue
import app.vitune.android.utils.medium
import app.vitune.android.utils.onFirst
import app.vitune.android.utils.semiBold
import app.vitune.android.utils.shouldBePlaying
import app.vitune.android.utils.shuffleQueue
import app.vitune.android.utils.smoothScrollToTop
import app.vitune.android.utils.windows
import app.vitune.compose.persist.persist
import app.vitune.compose.reordering.animateItemPlacement
import app.vitune.compose.reordering.draggedItem
import app.vitune.compose.reordering.rememberReorderingState
import app.vitune.core.data.enums.PlaylistSortBy
import app.vitune.core.data.enums.SortOrder
import app.vitune.core.ui.Dimensions
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.onOverlay
import app.vitune.core.ui.utils.roundedShape
import app.vitune.providers.innertube.Innertube
import app.vitune.providers.innertube.models.bodies.NextBody
import app.vitune.providers.innertube.requests.nextPage
import com.valentinilk.shimmer.shimmer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun Queue(
    layoutState: BottomSheetState,
    binder: PlayerService.Binder,
    beforeContent: @Composable RowScope.() -> Unit,
    afterContent: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(
        topStart = 12.dp,
        topEnd = 12.dp
    ),
    scrollConnection: NestedScrollConnection = remember(layoutState::preUpPostDownNestedScrollConnection),
    windowInsets: WindowInsets = WindowInsets.systemBars,
    isTranslucentBar: Boolean = false,
    customActionsContent: (@Composable RowScope.() -> Unit)? = null,
) {
    val [colorPalette, typography, _, thumbnailShape] = LocalAppearance.current
    val isExpressive = LocalIsExpressiveTheme.current
    val effectiveShape = if (isExpressive) RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp) else shape
    val menuState = LocalMenuState.current

    val horizontalBottomPaddingValues = windowInsets
        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
        .asPaddingValues()

    // Collapsed bar background: translucent frosted when over Bleed canvas, solid otherwise.
    // Cross-fades between the two instead of switching (read in the draw phase only).
    val barTranslucency by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isTranslucentBar) 1f else 0f,
        animationSpec = tween(350),
        label = "queueBarTranslucency"
    )
    val solidBarColor = colorPalette.background2
    val collapsedBarBackground: Modifier = Modifier.drawBehind {
        drawRect(
            androidx.compose.ui.graphics.lerp(
                solidBarColor,
                Color.White.copy(alpha = 0.14f),
                barTranslucency
            )
        )
    }

    var suggestions by persist<Result<List<MediaItem>?>?>(tag = "queue/suggestions")

    var mediaItemIndex by remember {
        mutableIntStateOf(if (binder.player.mediaItemCount == 0) -1 else binder.player.currentMediaItemIndex)
    }

    var windows by remember { mutableStateOf(binder.player.currentTimeline.windows) }
    var shouldBePlaying by remember { mutableStateOf(binder.player.shouldBePlaying) }
    var previousMediaId by remember { mutableStateOf(windows[mediaItemIndex].mediaItem.mediaId) }

    val lazyListState = rememberLazyListState()
    val roomRole by binder.listenTogether.role.collectAsState()
    val isInRoom by binder.listenTogether.isInRoom.collectAsState()
    val isGuestLocked = app.vitune.android.preferences.ListenTogetherPreferences.enabled &&
        isInRoom &&
        roomRole == app.vitune.android.listentogether.ListenTogetherRoomRole.GUEST
    val reorderingState = rememberReorderingState(
        lazyListState = lazyListState,
        key = windows,
        onDragEnd = { fromIndex, toIndex ->
            if (!isGuestLocked) binder.player.moveMediaItem(fromIndex, toIndex)
        }
    )

    val visibleSuggestions by remember {
        derivedStateOf {
            suggestions
                ?.getOrNull()
                .orEmpty()
                .filter { windows.none { window -> window.mediaItem.mediaId == it.mediaId } }
        }
    }

    val shouldLoadSuggestions by remember {
        derivedStateOf {
            lazyListState.layoutInfo.visibleItemsInfo.any { it.key == "loading" }
        }
    }

    LaunchedEffect(mediaItemIndex, shouldLoadSuggestions) {
        // TODO: I hate all of this
        runCatching {
            val newMediaId = windows[mediaItemIndex].mediaItem.mediaId
            if (previousMediaId == newMediaId && suggestions?.getOrNull()
                    ?.isNotEmpty() == true
            ) return@LaunchedEffect
            previousMediaId = newMediaId

            if (shouldLoadSuggestions) withContext(Dispatchers.IO) {
                suggestions = runCatching {
                    Innertube.nextPage(
                        NextBody(videoId = newMediaId)
                    )?.mapCatching { page ->
                        page.itemsPage?.items?.map { it.asMediaItem }
                    }
                }.also { it.exceptionOrNull()?.printStackTrace() }.getOrNull()
            }
        }
    }

    LaunchedEffect(mediaItemIndex) {
        suggestions = null
    }

    binder.player.DisposableListener {
        object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                mediaItemIndex =
                    if (binder.player.mediaItemCount == 0) -1 else binder.player.currentMediaItemIndex
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                windows = timeline.windows
                mediaItemIndex =
                    if (binder.player.mediaItemCount == 0) -1 else binder.player.currentMediaItemIndex
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                shouldBePlaying = binder.player.shouldBePlaying
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                shouldBePlaying = binder.player.shouldBePlaying
            }
        }
    }

    BottomSheet(
        state = layoutState,
        modifier = modifier.fillMaxSize(),
        collapsedContent = { innerModifier ->
            Box(
                modifier = Modifier
                    .clip(effectiveShape)
                    .then(collapsedBarBackground)
                    .fillMaxSize()
                    .then(innerModifier)
                    .padding(horizontalBottomPaddingValues)
            ) {
                if (PlayerPreferences.showQueueSwipeIndicator) {
                    val handleColor = if (isTranslucentBar) {
                        Color.White.copy(alpha = 0.4f)
                    } else {
                        colorPalette.textDisabled.copy(alpha = 0.4f)
                    }
                    Box(
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .align(Alignment.TopCenter)
                            .size(width = 36.dp, height = 4.dp)
                            .background(handleColor, CircleShape)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .let { if (PlayerPreferences.showQueueSwipeIndicator) it.padding(top = 10.dp) else it },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    if (customActionsContent != null) {
                        customActionsContent()
                    } else {
                        beforeContent()

                        IconButton(
                            icon = R.drawable.playlist,
                            color = colorPalette.text,
                            onClick = { layoutState.expandSoft() },
                            modifier = Modifier
                                .padding(vertical = 8.dp)
                                .size(20.dp)
                        )

                        afterContent()
                    }
                }
            }
        }
    ) {
        val musicBarsTransition = updateTransition(
            targetState = if (reorderingState.isDragging) -1L else mediaItemIndex,
            label = ""
        )

        LaunchedEffect(Unit) {
            lazyListState.scrollToItem(mediaItemIndex.coerceAtLeast(0))
        }

        Column {
            Box(
                modifier = Modifier
                    .clip(effectiveShape)
                    .background(colorPalette.background1)
                    .weight(1f)
            ) {
                if (isExpressive) {
                    Box(
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .align(Alignment.TopCenter)
                            .size(width = 36.dp, height = 4.dp)
                            .background(colorPalette.textDisabled.copy(alpha = 0.4f), CircleShape)
                    )
                }

                LookaheadScope {
                    LazyColumn(
                        state = lazyListState,
                        contentPadding = windowInsets
                            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                            .asPaddingValues(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.nestedScroll(scrollConnection)
                    ) {
                        if (isExpressive) {
                            item(key = "drag_handle_spacer") {
                                Spacer(Modifier.height(14.dp))
                            }
                        }

                        itemsIndexed(
                            items = windows,
                            key = { _, window -> window.uid.hashCode() },
                            contentType = { _, _ -> ContentType.Window }
                        ) { i, window ->
                            val isPlayingThisMediaItem = mediaItemIndex == window.firstPeriodIndex

                            SongItem(
                                song = window.mediaItem,
                                thumbnailSize = Dimensions.thumbnails.song,
                                onThumbnailContent = {
                                    musicBarsTransition.AnimatedVisibility(
                                        visible = { it == window.firstPeriodIndex },
                                        enter = fadeIn(tween(800)),
                                        exit = fadeOut(tween(800))
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .background(
                                                    color = Color.Black.copy(alpha = 0.25f),
                                                    shape = thumbnailShape
                                                )
                                                .size(Dimensions.thumbnails.song)
                                        ) {
                                            if (shouldBePlaying) MusicBars(
                                                color = colorPalette.onOverlay,
                                                modifier = Modifier.height(24.dp)
                                            ) else Image(
                                                painter = painterResource(getAppIcon(R.drawable.play)),
                                                contentDescription = null,
                                                colorFilter = ColorFilter.tint(colorPalette.onOverlay),
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                },
                                trailingContent = {
                                    if (!isGuestLocked) {
                                        ReorderHandle(
                                            reorderingState = reorderingState,
                                            index = i
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .animateItemPlacement(reorderingState)
                                    .let {
                                        if (isGuestLocked) it
                                        else it.draggedItem(
                                            reorderingState = reorderingState,
                                            index = i
                                        )
                                    }
                                    .then(
                                        if (isExpressive) {
                                            Modifier
                                                .padding(horizontal = 12.dp, vertical = 2.dp)
                                                .clip(RoundedCornerShape(18.dp))
                                                .background(
                                                    if (isPlayingThisMediaItem) colorPalette.accent.copy(alpha = 0.20f)
                                                    else colorPalette.background2.copy(alpha = 0.40f)
                                                )
                                        } else {
                                            Modifier.background(colorPalette.background1)
                                        }
                                    )
                                    .combinedClickable(
                                        onLongClick = {
                                            menuState.display {
                                                QueuedMediaItemMenu(
                                                    mediaItem = window.mediaItem,
                                                    indexInQueue = if (isPlayingThisMediaItem || isGuestLocked) null
                                                    else window.firstPeriodIndex,
                                                    onDismiss = menuState::hide
                                                )
                                            }
                                        },
                                        onClick = {
                                            if (isGuestLocked) return@combinedClickable
                                            if (isPlayingThisMediaItem) {
                                                if (shouldBePlaying) binder.player.pause() else binder.player.play()
                                            } else {
                                                binder.player.seekToDefaultPosition(window.firstPeriodIndex)
                                                binder.player.playWhenReady = true
                                            }
                                        }
                                    )
                                    .let {
                                        if (!isGuestLocked && PlayerPreferences.horizontalSwipeToRemoveItem && !isPlayingThisMediaItem)
                                            it.swipeToClose(
                                                key = windows,
                                                delay = 100.milliseconds,
                                                requireUnconsumed = true
                                            ) {
                                                binder.player.removeMediaItem(window.firstPeriodIndex)
                                            }
                                        else it
                                    },
                                clip = !reorderingState.isDragging,
                                hideExplicit = !isPlayingThisMediaItem && AppearancePreferences.hideExplicit
                            )
                        }

                        item(
                            key = "divider",
                            contentType = { ContentType.Divider }
                        ) {
                            if (visibleSuggestions.isNotEmpty()) HorizontalDivider(
                                modifier = Modifier.padding(start = 28.dp + Dimensions.thumbnails.song)
                            )
                        }

                        items(
                            items = visibleSuggestions,
                            key = { "suggestion_${it.mediaId}" },
                            contentType = { ContentType.Suggestion }
                        ) {
                            SongItem(
                                song = it,
                                thumbnailSize = Dimensions.thumbnails.song,
                                modifier = Modifier.clickable {
                                    menuState.display {
                                        BaseMediaItemMenu(
                                            onDismiss = { menuState.hide() },
                                            mediaItem = it,
                                            onEnqueue = if (isGuestLocked) null else { mediaItem -> binder.player.enqueue(mediaItem) },
                                            onPlayNext = if (isGuestLocked) null else { mediaItem -> binder.player.addNext(mediaItem) }
                                        )
                                    }
                                },
                                trailingContent = {
                                    if (!isGuestLocked) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(
                                                space = 12.dp,
                                                alignment = Alignment.End
                                            )
                                        ) {
                                            IconButton(
                                                icon = R.drawable.play_skip_forward,
                                                color = colorPalette.text,
                                                onClick = {
                                                    binder.player.addNext(it)
                                                },
                                                modifier = Modifier.size(18.dp)
                                            )
                                            IconButton(
                                                icon = R.drawable.enqueue,
                                                color = colorPalette.text,
                                                onClick = {
                                                    binder.player.enqueue(it)
                                                },
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            )
                        }

                        item(
                            key = "loading",
                            contentType = { ContentType.Placeholder }
                        ) {
                            if (binder.isLoadingRadio || suggestions == null)
                                Column(modifier = Modifier.shimmer()) {
                                    repeat(3) { index ->
                                        SongItemPlaceholder(
                                            thumbnailSize = Dimensions.thumbnails.song,
                                            modifier = Modifier
                                                .alpha(1f - index * 0.125f)
                                                .fillMaxWidth()
                                        )
                                    }
                                }
                        }
                    }
                }

                FloatingActionsContainerWithScrollToTop(
                    lazyListState = lazyListState,
                    icon = R.drawable.shuffle,
                    visible = !isGuestLocked && !reorderingState.isDragging,
                    insets = windowInsets.only(WindowInsetsSides.Horizontal),
                    onClick = {
                        if (isGuestLocked) return@FloatingActionsContainerWithScrollToTop
                        reorderingState.coroutineScope.launch {
                            lazyListState.smoothScrollToTop()
                        }.invokeOnCompletion {
                            binder.player.shuffleQueue()
                        }
                    }
                )
            }

            Row(
                modifier = Modifier
                    .clickable(onClick = layoutState::collapseSoft)
                    .background(colorPalette.background2)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(horizontalBottomPaddingValues)
                    .height(64.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextToggle(
                    state = PlayerPreferences.queueLoopEnabled,
                    toggleState = {
                        if (!isGuestLocked) {
                            PlayerPreferences.queueLoopEnabled = !PlayerPreferences.queueLoopEnabled
                        }
                    },
                    name = stringResource(R.string.queue_loop)
                )

                Spacer(modifier = Modifier.weight(1f))
                Image(
                    painter = painterResource(getAppIcon(R.drawable.chevron_down)),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(colorPalette.text),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.weight(1f))

                BasicText(
                    text = pluralStringResource(
                        id = R.plurals.song_count_plural,
                        count = windows.size,
                        windows.size
                    ),
                    style = typography.xxs.medium.color(if (isExpressive) colorPalette.accent else colorPalette.text),
                    modifier = Modifier
                        .clip(if (isExpressive) CircleShape else 16.dp.roundedShape)
                        .clickable {
                            fun addToPlaylist(playlist: Playlist, index: Int) = transaction {
                                val playlistId = Database
                                    .insert(playlist)
                                    .takeIf { it != -1L } ?: playlist.id

                                windows.forEachIndexed { i, window ->
                                    val mediaItem = window.mediaItem

                                    Database.insert(mediaItem)
                                    Database.insert(
                                        SongPlaylistMap(
                                            songId = mediaItem.mediaId,
                                            playlistId = playlistId,
                                            position = index + i
                                        )
                                    )
                                }
                            }

                            menuState.display {
                                var isCreatingNewPlaylist by rememberSaveable { mutableStateOf(false) }

                                val playlistPreviews by remember {
                                    Database
                                        .playlistPreviews(
                                            sortBy = PlaylistSortBy.DateAdded,
                                            sortOrder = SortOrder.Descending
                                        )
                                        .onFirst { isCreatingNewPlaylist = it.isEmpty() }
                                }.collectAsState(initial = null, context = Dispatchers.IO)

                                if (isCreatingNewPlaylist) TextFieldDialog(
                                    hintText = stringResource(R.string.enter_playlist_name_prompt),
                                    onDismiss = { isCreatingNewPlaylist = false },
                                    onAccept = { text ->
                                        menuState.hide()
                                        addToPlaylist(Playlist(name = text), 0)
                                    }
                                )

                                Menu {
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .padding(horizontal = 24.dp, vertical = 8.dp)
                                            .fillMaxWidth()
                                    ) {
                                        BasicText(
                                            text = stringResource(R.string.add_queue_to_playlist),
                                            style = typography.m.semiBold,
                                            overflow = TextOverflow.Ellipsis,
                                            maxLines = 2,
                                            modifier = Modifier.weight(weight = 2f, fill = false)
                                        )

                                        Spacer(modifier = Modifier.width(8.dp))

                                        SecondaryTextButton(
                                            text = stringResource(R.string.new_playlist),
                                            onClick = { isCreatingNewPlaylist = true },
                                            alternative = true,
                                            modifier = Modifier.weight(weight = 1f, fill = false)
                                        )
                                    }

                                    if (playlistPreviews?.isEmpty() == true)
                                        Spacer(modifier = Modifier.height(160.dp))

                                    playlistPreviews?.forEachIndexed { index, playlistPreview ->
                                        val position = when {
                                            playlistPreviews?.size == 1 -> MenuEntryPosition.Single
                                            index == 0 -> MenuEntryPosition.Top
                                            index == playlistPreviews?.lastIndex -> MenuEntryPosition.Bottom
                                            else -> MenuEntryPosition.Middle
                                        }
                                        MenuEntry(
                                            icon = R.drawable.playlist,
                                            text = playlistPreview.playlist.name,
                                            secondaryText = pluralStringResource(
                                                id = R.plurals.song_count_plural,
                                                count = playlistPreview.songCount,
                                                playlistPreview.songCount
                                            ),
                                            position = position,
                                            onClick = {
                                                menuState.hide()
                                                addToPlaylist(
                                                    playlistPreview.playlist,
                                                    playlistPreview.songCount
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        .background(if (isExpressive) colorPalette.accent.copy(alpha = 0.15f) else colorPalette.background1)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@JvmInline
private value class ContentType private constructor(val value: Int) {
    companion object {
        val Window = ContentType(value = 0)
        val Divider = ContentType(value = 1)
        val Suggestion = ContentType(value = 2)
        val Placeholder = ContentType(value = 3)
    }
}
