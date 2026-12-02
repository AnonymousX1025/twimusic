package app.vitune.android.ui.components.themed

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import app.vitune.android.LocalPlayerAwareWindowInsets
import app.vitune.android.ui.theme.LocalIsExpressiveTheme
import app.vitune.core.ui.LocalAppearance

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PullToRefreshContainer(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    topIndicatorPadding: Dp = LocalPlayerAwareWindowInsets.current
        .only(WindowInsetsSides.Top)
        .asPaddingValues()
        .calculateTopPadding(),
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit
) {
    val (colorPalette) = LocalAppearance.current
    val isExpressive = LocalIsExpressiveTheme.current
    val state = rememberPullToRefreshState()

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = state,
        contentAlignment = contentAlignment,
        indicator = {
            val indicatorModifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topIndicatorPadding)
            if (isExpressive) {
                PullToRefreshDefaults.LoadingIndicator(
                    state = state,
                    isRefreshing = isRefreshing,
                    containerColor = colorPalette.background2,
                    color = colorPalette.accent,
                    modifier = indicatorModifier
                )
            } else {
                PullToRefreshDefaults.Indicator(
                    state = state,
                    isRefreshing = isRefreshing,
                    containerColor = colorPalette.background2,
                    color = colorPalette.accent,
                    modifier = indicatorModifier
                )
            }
        },
        modifier = modifier,
        content = content
    )
}
