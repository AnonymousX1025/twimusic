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

    val spec = tween<androidx.compose.ui.unit.Dp>(200, easing = FastOutSlowInEasing)
    val primarySize by animateDpAsState(
        targetValue = if (scrollingDown) SMALL_FAB else BIG_FAB,
        animationSpec = spec,
        label = "primarySize"
    )
    // Circle when small (corner = half the size), rounded square when big.
    val primaryCorner by animateDpAsState(
        targetValue = if (scrollingDown) SMALL_FAB / 2 else 16.dp,
        animationSpec = spec,
        label = "primaryCorner"
    )
    val scrollHeight by animateDpAsState(
        targetValue = if (towardTop) BIG_FAB else SMALL_FAB,
        animationSpec = spec,
        label = "scrollHeight"
    )
    val scrollCorner by animateDpAsState(
        targetValue = if (towardTop) 16.dp else SMALL_FAB / 2,
        animationSpec = spec,
        label = "scrollCorner"
    )

    Row(
        verticalAlignment = Alignment.Bottom,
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
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150))
        ) {
            Surface(
                onClick = { coroutineScope.launch { onScrollToTop?.invoke() } },
                shape = RoundedCornerShape(scrollCorner),
                color = colorPalette.background2,
                contentColor = colorPalette.text,
                shadowElevation = 3.dp,
                modifier = Modifier
                    .padding(end = if (showPrimary) 12.dp else 0.dp)
                    .height(scrollHeight)
                    .animateContentSize(tween(200, easing = FastOutSlowInEasing))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxHeight()
                        .defaultMinSize(minWidth = scrollHeight)
                        .padding(horizontal = if (towardTop) 20.dp else 0.dp)
                ) {
                    Icon(
                        painter = painterResource(getAppIcon(scrollIcon ?: R.drawable.chevron_up)),
                        contentDescription = stringResource(R.string.scroll_to_top),
                        modifier = Modifier.size(22.dp)
                    )
                    if (towardTop) {
                        BasicText(
                            text = stringResource(R.string.scroll_to_top),
                            maxLines = 1,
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

        AnimatedVisibility(
            visible = showPrimary,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150))
        ) {
            FabSurface(
                icon = icon ?: R.drawable.search,
                onClick = { onClick?.invoke() },
                size = primarySize,
                corner = primaryCorner
            )
        }
    }
}

private val SMALL_FAB = 48.dp
private val BIG_FAB = 62.dp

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
        FabSurface(icon = icon, onClick = onClick, size = BIG_FAB, corner = 16.dp, modifier = modifier)
    } else PrimaryButton(icon = icon, onClick = onClick, modifier = modifier)
}
