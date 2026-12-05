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

    val primarySize by animateDpAsState(
        targetValue = if (scrollingDown) 40.dp else 62.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "primarySize"
    )
    val primaryCorner by animateDpAsState(
        targetValue = if (scrollingDown) 12.dp else 16.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "primaryCorner"
    )
    val primaryIconSize by animateDpAsState(
        targetValue = if (scrollingDown) 20.dp else 22.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "primaryIconSize"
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
            enter = fadeIn(tween(220, easing = LinearOutSlowInEasing)) +
                scaleIn(tween(260, easing = LinearOutSlowInEasing), initialScale = 0.85f, transformOrigin = TransformOrigin(1f, 1f)) +
                slideInVertically(tween(280, easing = LinearOutSlowInEasing)) { it / 3 },
            exit = fadeOut(tween(160, easing = FastOutLinearInEasing)) +
                scaleOut(tween(180, easing = FastOutLinearInEasing), targetScale = 0.85f, transformOrigin = TransformOrigin(1f, 1f)) +
                slideOutVertically(tween(180, easing = FastOutLinearInEasing)) { it / 3 }
        ) {
            ExtendedFloatingActionButton(
                text = {
                    BasicText(
                        text = stringResource(R.string.scroll_to_top),
                        maxLines = 1,
                        style = typography.xs.copy(
                            color = colorPalette.text,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                },
                icon = {
                    Icon(
                        painter = painterResource(getAppIcon(scrollIcon ?: R.drawable.chevron_up)),
                        contentDescription = stringResource(R.string.scroll_to_top),
                        modifier = Modifier.size(24.dp)
                    )
                },
                onClick = { coroutineScope.launch { onScrollToTop?.invoke() } },
                expanded = towardTop,
                shape = RoundedCornerShape(18.dp),
                containerColor = colorPalette.background2,
                contentColor = colorPalette.text,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp),
                modifier = Modifier
                    .animateContentSize(motion.defaultSpatialSpec())
                    .padding(end = if (showPrimary) 12.dp else 0.dp)
            )
        }

        AnimatedVisibility(
            visible = showPrimary,
            enter = scaleIn(motion.fastSpatialSpec(), initialScale = 0.6f) +
                fadeIn(motion.fastEffectsSpec()),
            exit = scaleOut(motion.fastSpatialSpec(), targetScale = 0.6f) +
                fadeOut(motion.fastEffectsSpec())
        ) {
            SmallFloatingActionButton(
                onClick = { onClick?.invoke() },
                shape = RoundedCornerShape(primaryCorner),
                containerColor = colorPalette.accent,
                contentColor = colorPalette.onAccent,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp),
                modifier = Modifier.size(primarySize)
            ) {
                Icon(
                    painter = painterResource(getAppIcon(icon ?: R.drawable.search)),
                    contentDescription = null,
                    modifier = Modifier.size(primaryIconSize)
                )
            }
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
        val (colorPalette, _) = LocalAppearance.current
        SmallFloatingActionButton(
            onClick = onClick,
            shape = RoundedCornerShape(16.dp),
            containerColor = colorPalette.accent,
            contentColor = colorPalette.onAccent,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp),
            modifier = modifier.size(62.dp)
        ) {
            Icon(
                painter = painterResource(getAppIcon(icon)),
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
        }
    } else PrimaryButton(icon = icon, onClick = onClick, modifier = modifier)
}
