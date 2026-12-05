package app.vitune.android.ui.components.themed

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Surface
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.Composable
import kotlinx.coroutines.delay
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.vitune.android.LocalPlayerAwareWindowInsets
import app.vitune.android.R
import app.vitune.android.ui.theme.LocalIsExpressiveTheme
import app.vitune.android.utils.ScrollingInfo
import app.vitune.android.utils.getAppIcon
import app.vitune.android.utils.scrollingInfo
import app.vitune.android.utils.smoothScrollToTop
import app.vitune.core.ui.LocalAppearance
import kotlinx.coroutines.launch

@Composable
fun BoxScope.FloatingActionsContainerWithScrollToTop(
    lazyGridState: LazyGridState,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    @DrawableRes icon: Int? = null,
    @DrawableRes scrollIcon: Int? = R.drawable.chevron_up,
    onClick: (() -> Unit)? = null,
    onScrollToTop: (suspend () -> Unit)? = lazyGridState::smoothScrollToTop,
    reverse: Boolean = false,
    insets: WindowInsets = LocalPlayerAwareWindowInsets.current
) = FloatingActions(
    state = if (visible) lazyGridState.scrollingInfo() else null,
    onScrollToTop = onScrollToTop,
    reverse = reverse,
    icon = icon,
    scrollIcon = scrollIcon,
    onClick = onClick,
    insets = insets,
    modifier = modifier
)

@Composable
fun BoxScope.FloatingActionsContainerWithScrollToTop(
    lazyListState: LazyListState,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    @DrawableRes icon: Int? = null,
    @DrawableRes scrollIcon: Int? = R.drawable.chevron_up,
    onClick: (() -> Unit)? = null,
    onScrollToTop: (suspend () -> Unit)? = lazyListState::smoothScrollToTop,
    reverse: Boolean = false,
    insets: WindowInsets = LocalPlayerAwareWindowInsets.current
) = FloatingActions(
    state = if (visible) lazyListState.scrollingInfo() else null,
    onScrollToTop = onScrollToTop,
    reverse = reverse,
    icon = icon,
    scrollIcon = scrollIcon,
    onClick = onClick,
    insets = insets,
    modifier = modifier
)

@Composable
fun BoxScope.FloatingActionsContainerWithScrollToTop(
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    @DrawableRes icon: Int? = null,
    @DrawableRes scrollIcon: Int? = R.drawable.chevron_up,
    onClick: (() -> Unit)? = null,
    onScrollToTop: (suspend () -> Unit)? = scrollState::smoothScrollToTop,
    reverse: Boolean = false,
    insets: WindowInsets = LocalPlayerAwareWindowInsets.current
) = FloatingActions(
    state = if (visible) scrollState.scrollingInfo() else null,
    onScrollToTop = onScrollToTop,
    reverse = reverse,
    icon = icon,
    scrollIcon = scrollIcon,
    onClick = onClick,
    insets = insets,
    modifier = modifier
)

@Composable
private fun BoxScope.FloatingActions(
    state: ScrollingInfo?,
    insets: WindowInsets,
    modifier: Modifier = Modifier,
    onScrollToTop: (suspend () -> Unit)? = null,
    reverse: Boolean = false,
    @DrawableRes icon: Int? = null,
    @DrawableRes scrollIcon: Int? = R.drawable.chevron_up,
    onClick: (() -> Unit)? = null
) {
    if (LocalIsExpressiveTheme.current) ExpressiveFloatingActions(
        state = state,
        insets = insets,
        modifier = modifier,
        onScrollToTop = onScrollToTop,
        reverse = reverse,
        icon = icon,
        scrollIcon = scrollIcon,
        onClick = onClick
    ) else LegacyFloatingActions(
        state = state,
        insets = insets,
        modifier = modifier,
        onScrollToTop = onScrollToTop,
        reverse = reverse,
        icon = icon,
        scrollIcon = scrollIcon,
        onClick = onClick
    )
}

/**
 * Material 3 Expressive actions. Nothing is hidden while scrolling down: the primary action
 * (usually search) shrinks to a small FAB, and the scroll-to-top FAB springs in beside it. Scrolling
 * back up grows the primary action again and expands scroll-to-top into an extended FAB with its
 * label. All motion comes from the expressive motion scheme so it matches the rest of M3E.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BoxScope.ExpressiveFloatingActions(
    state: ScrollingInfo?,
    insets: WindowInsets,
    modifier: Modifier,
    onScrollToTop: (suspend () -> Unit)?,
    reverse: Boolean,
    @DrawableRes icon: Int?,
    @DrawableRes scrollIcon: Int?,
    onClick: (() -> Unit)?
) {
    val (colorPalette, typography) = LocalAppearance.current
    val motion = remember { MotionScheme.expressive() }
    val coroutineScope = rememberCoroutineScope()

    val scrollingDown = state?.isScrollingDown == true
    val towardTop = state != null && state.isScrollingDown == reverse
    val showScrollToTop = onScrollToTop != null && state != null && state.isFar
    val showPrimary = icon != null && onClick != null && state != null

    // Debounce direction changes so brief scroll jitter doesn't make the button flap open/closed.
    var expanded by remember { mutableStateOf(towardTop) }
    LaunchedEffect(towardTop) {
        delay(60)
        expanded = towardTop
    }
    val labelPadding by animateDpAsState(
        targetValue = if (expanded) 20.dp else 0.dp,
        animationSpec = tween(300, easing = FastOutSlowInEasing),
        label = "labelPadding"
    )

    val spec = tween<androidx.compose.ui.unit.Dp>(300, easing = FastOutSlowInEasing)
    val primarySize by animateDpAsState(
        targetValue = if (scrollingDown) SMALL_FAB else BIG_FAB,
        animationSpec = spec,
        label = "primarySize"
    )
    // Circle when small (corner = half the size), rounded square when big.
    val primaryCorner by animateDpAsState(
        targetValue = if (scrollingDown) SMALL_FAB / 2 else 22.dp,
        animationSpec = spec,
        label = "primaryCorner"
    )

    // Anchored bottom-end; the scroll-to-top button sits right next to the search button, bottom
    // aligned, and never changes size so nothing reflows or clips.
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .align(Alignment.BottomEnd)
            .padding(end = 16.dp, bottom = 16.dp)
            .padding(
                insets
                    .only(WindowInsetsSides.End + WindowInsetsSides.Bottom)
                    .asPaddingValues()
            )
    ) {
        AnimatedVisibility(
            visible = showScrollToTop,
            enter = slideInVertically(tween(300, easing = FastOutSlowInEasing)) { it * 2 } +
                fadeIn(tween(120)),
            exit = slideOutVertically(tween(250, easing = FastOutSlowInEasing)) { it * 2 } +
                fadeOut(tween(200, delayMillis = 50))
        ) {
            Surface(
                onClick = { coroutineScope.launch { onScrollToTop?.invoke() } },
                shape = RoundedCornerShape(22.dp),
                color = colorPalette.background2,
                contentColor = colorPalette.text,
                shadowElevation = 3.dp,
                // Only the width animates, growing to the left away from the search button
                // (which stays anchored at the end), so the two never overlap or clip.
                modifier = Modifier.height(SMALL_FAB)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxHeight()
                        .defaultMinSize(minWidth = SMALL_FAB)
                        .padding(horizontal = labelPadding)
                ) {
                    Icon(
                        painter = painterResource(getAppIcon(scrollIcon ?: R.drawable.chevron_up)),
                        contentDescription = stringResource(R.string.scroll_to_top),
                        modifier = Modifier.size(24.dp)
                    )
                    AnimatedVisibility(
                        visible = expanded,
                        enter = expandHorizontally(tween(300, easing = FastOutSlowInEasing)) +
                            fadeIn(tween(250, delayMillis = 40)),
                        exit = shrinkHorizontally(tween(300, easing = FastOutSlowInEasing)) +
                            fadeOut(tween(150))
                    ) {
                        BasicText(
                            text = stringResource(R.string.scroll_to_top),
                            maxLines = 1,
                            softWrap = false,
                            style = typography.xs.copy(
                                color = colorPalette.text,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }
        }

        if (showPrimary) {
            FabSurface(
                icon = icon ?: R.drawable.search,
                onClick = { onClick?.invoke() },
                size = primarySize,
                corner = primaryCorner
            )
        }
    }
}

private val SMALL_FAB = 62.dp
private val BIG_FAB = 74.dp

@Composable
private fun FabSurface(
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp,
    corner: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val (colorPalette) = LocalAppearance.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(corner),
        color = colorPalette.accent,
        contentColor = colorPalette.onAccent,
        shadowElevation = 3.dp,
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
                painter = painterResource(getAppIcon(icon)),
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun BoxScope.LegacyFloatingActions(
    state: ScrollingInfo?,
    insets: WindowInsets,
    modifier: Modifier = Modifier,
    onScrollToTop: (suspend () -> Unit)? = null,
    reverse: Boolean = false,
    @DrawableRes icon: Int? = null,
    @DrawableRes scrollIcon: Int? = R.drawable.chevron_up,
    onClick: (() -> Unit)? = null
) = Row(
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalAlignment = Alignment.Bottom,
    modifier = modifier
        .align(Alignment.BottomEnd)
        .padding(end = 16.dp)
        .padding(
            insets
                .only(WindowInsetsSides.End)
                .asPaddingValues()
        )
) {
    val transition = updateTransition(state, "")
    val bottomPaddingValues = insets.only(WindowInsetsSides.Bottom).asPaddingValues()
    val coroutineScope = rememberCoroutineScope()

    onScrollToTop?.let {
        transition.AnimatedVisibility(
            visible = { it != null && it.isScrollingDown == reverse && it.isFar },
            enter = slideInVertically(tween(500, if (icon == null) 0 else 100)) { it },
            exit = slideOutVertically(tween(500, 0)) { it }
        ) {
            SecondaryButton(
                onClick = {
                    coroutineScope.launch { onScrollToTop() }
                },
                iconId = scrollIcon ?: R.drawable.chevron_up,
                modifier = Modifier
                    .padding(bottom = 16.dp)
                    .padding(bottomPaddingValues)
            )
        }
    }

    icon?.let {
        onClick?.let {
            transition.AnimatedVisibility(
                visible = { it?.isScrollingDown == false },
                enter = slideInVertically(
                    animationSpec = tween(durationMillis = 500, delayMillis = 0),
                    initialOffsetY = { it }
                ),
                exit = slideOutVertically(
                    animationSpec = tween(durationMillis = 500, delayMillis = 100),
                    targetOffsetY = { it }
                )
            ) {
                PrimaryButton(
                    icon = icon,
                    onClick = onClick,
                    enabled = transition.targetState?.isScrollingDown == false,
                    modifier = Modifier
                        .padding(bottom = 16.dp)
                        .padding(bottomPaddingValues)
                )
            }
        }
    }
}

/** Standalone primary FAB (resting size) for screens without a scrolling list, e.g. settings search. */
@Composable
fun PrimaryActionButton(
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (LocalIsExpressiveTheme.current) {
        FabSurface(icon = icon, onClick = onClick, size = BIG_FAB, corner = 22.dp, modifier = modifier)
    } else PrimaryButton(icon = icon, onClick = onClick, modifier = modifier)
}
