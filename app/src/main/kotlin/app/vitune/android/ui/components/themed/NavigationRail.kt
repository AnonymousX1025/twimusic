package app.vitune.android.ui.components.themed

import android.os.Parcelable
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import app.vitune.android.ui.theme.LocalIsExpressiveTheme
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import app.vitune.android.LocalPlayerAwareWindowInsets
import app.vitune.android.R
import app.vitune.android.preferences.DiscordPreferences
import app.vitune.android.preferences.ListenTogetherPreferences
import app.vitune.android.ui.screens.listenTogetherRoute
import app.vitune.android.ui.screens.settingsRoute
import app.vitune.android.ui.screens.settings.SwitchSettingsEntry
import app.vitune.android.utils.center
import app.vitune.android.utils.color
import app.vitune.android.utils.getAppIcon
import app.vitune.android.utils.semiBold
import app.vitune.core.ui.Dimensions
import app.vitune.core.ui.LocalAppearance
import app.vitune.core.ui.utils.isLandscape
import app.vitune.core.ui.utils.roundedShape
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.parcelize.IgnoredOnParcel
import kotlinx.parcelize.Parcelize

class TabsBuilder @PublishedApi internal constructor() {
    companion object {
        @Composable
        inline fun rememberTabs(crossinline content: TabsBuilder.() -> Unit) = rememberSaveable(
            saver = listSaver(
                save = { it },
                restore = { it.toImmutableList() }
            )
        ) {
            TabsBuilder().apply(content).tabs.values.toImmutableList()
        }
    }

    @PublishedApi
    internal val tabs = mutableMapOf<String, Tab>()

    fun tab(
        key: Int,
        @StringRes
        title: Int,
        @DrawableRes
        icon: Int,
        canHide: Boolean = true
    ): Tab = tab(key.toString(), title, icon, canHide)

    fun tab(
        key: String,
        @StringRes
        title: Int,
        @DrawableRes
        icon: Int,
        canHide: Boolean = true
    ): Tab {
        require(key.isNotBlank()) { "key cannot be blank" }
        require(!tabs.containsKey(key)) { "key already exists" }
        require(icon != 0) { "icon is 0" }

        val ret = Tab.ResourcesTab(
            key = key,
            titleRes = title,
            icon = icon,
            canHide = canHide
        )
        tabs += key to ret
        return ret
    }

    fun tab(
        key: Int,
        title: String,
        @DrawableRes
        icon: Int,
        canHide: Boolean = true
    ): Tab = tab(key.toString(), title, icon, canHide)

    fun tab(
        key: String,
        title: String,
        @DrawableRes
        icon: Int,
        canHide: Boolean = true
    ): Tab {
        require(key.isNotBlank()) { "key cannot be blank" }
        require(title.isNotBlank()) { "title cannot be blank" }
        require(!tabs.containsKey(key)) { "key already exists" }
        require(icon != 0) { "icon is 0" }

        val ret = Tab.StaticTab(
            key = key,
            titleText = title,
            icon = icon,
            canHide = canHide
        )
        tabs += key to ret
        return ret
    }
}

@Parcelize
sealed class Tab : Parcelable {
    abstract val key: String

    @IgnoredOnParcel
    abstract val title: @Composable () -> String

    @get:DrawableRes
    abstract val icon: Int
    abstract val canHide: Boolean

    data class ResourcesTab(
        override val key: String,
        @param:StringRes
        private val titleRes: Int,
        @param:DrawableRes
        override val icon: Int,
        override val canHide: Boolean
    ) : Tab() {
        @IgnoredOnParcel
        override val title: @Composable () -> String = { stringResource(titleRes) }
    }

    data class StaticTab(
        override val key: String,
        private val titleText: String,
        @param:DrawableRes
        override val icon: Int,
        override val canHide: Boolean
    ) : Tab() {
        @IgnoredOnParcel
        override val title: @Composable () -> String = { titleText }
    }
}

@Composable
inline fun NavigationRail(
    topIconButtonId: Int,
    noinline onTopIconButtonClick: () -> Unit,
    tabIndex: Int,
    crossinline onTabIndexChange: (Int) -> Unit,
    hiddenTabs: ImmutableList<String>,
    crossinline setHiddenTabs: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    tabsEditingTitle: String = stringResource(R.string.tabs),
    crossinline content: TabsBuilder.() -> Unit
) {
    val (colorPalette, typography) = LocalAppearance.current

    val tabs = TabsBuilder.rememberTabs(content)
    val isLandscape = isLandscape

    val paddingValues = LocalPlayerAwareWindowInsets.current
        .only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)
        .asPaddingValues()

    var editing by remember { mutableStateOf(false) }

    if (editing) DefaultDialog(
        onDismiss = { editing = false },
        horizontalPadding = 0.dp
    ) {
        BasicText(
            text = tabsEditingTitle,
            style = typography.s.center.semiBold,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        Spacer(Modifier.height(12.dp))

        LazyColumn {
            items(
                items = tabs,
                key = { it.key }
            ) { tab ->
                SwitchSettingsEntry(
                    title = tab.title(),
                    text = null,
                    isChecked = tab.key !in hiddenTabs,
                    onCheckedChange = {
                        if (!it && hiddenTabs.size == tabs.size - 1) return@SwitchSettingsEntry

                        setHiddenTabs(if (it) hiddenTabs - tab.key else hiddenTabs + tab.key)
                    },
                    isEnabled = tab.canHide && (tab.key in hiddenTabs || hiddenTabs.size < tabs.size - 1)
                )
            }
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(paddingValues)
    ) {
        val isExpressive = LocalIsExpressiveTheme.current

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .width(
                    if (isLandscape) Dimensions.navigationRail.widthLandscape
                    else Dimensions.navigationRail.width
                )
                .padding(
                    top = 16.dp,
                    bottom = 8.dp
                )
        ) {
            Image(
                painter = painterResource(getAppIcon(topIconButtonId)),
                contentDescription = null,
                colorFilter = ColorFilter.tint(colorPalette.textSecondary),
                modifier = Modifier
                    .let {
                        if (isExpressive) it.background(colorPalette.background1, CircleShape)
                        else it
                    }
                    .clip(CircleShape)
                    .clickable(onClick = onTopIconButtonClick)
                    .padding(all = 12.dp)
                    .size(22.dp)
            )

            if (topIconButtonId == R.drawable.settings) {
                if (ListenTogetherPreferences.showQuickAccess) {
                    Image(
                        painter = painterResource(getAppIcon(R.drawable.group)),
                        contentDescription = stringResource(R.string.listen_together),
                        colorFilter = ColorFilter.tint(colorPalette.textSecondary),
                        modifier = Modifier
                            .let {
                                if (isExpressive) it.background(colorPalette.background1, CircleShape)
                                else it
                            }
                            .clip(CircleShape)
                            .combinedClickable(
                                onClick = { listenTogetherRoute.global() },
                                onLongClick = {
                                    app.vitune.android.ui.screens.settings.SettingsNavigation.pendingTabIndex = 7
                                    settingsRoute.global()
                                }
                            )
                            .padding(all = 12.dp)
                            .size(22.dp)
                    )
                }

                if (app.vitune.android.preferences.DataPreferences.showIncognitoQuickToggle ||
                    app.vitune.android.preferences.DataPreferences.incognitoMode
                ) {
                    Image(
                        painter = painterResource(R.drawable.ms_incognito),
                        contentDescription = stringResource(R.string.incognito_mode),
                        colorFilter = ColorFilter.tint(
                            if (app.vitune.android.preferences.DataPreferences.incognitoMode) colorPalette.accent
                            else colorPalette.textDisabled
                        ),
                        modifier = Modifier
                            .let {
                                if (isExpressive) it.background(colorPalette.background1, CircleShape)
                                else it
                            }
                            .clip(CircleShape)
                            .combinedClickable(
                                onClick = {
                                    app.vitune.android.preferences.DataPreferences.incognitoAutoActivated = false
                                    app.vitune.android.preferences.DataPreferences.incognitoMode =
                                        !app.vitune.android.preferences.DataPreferences.incognitoMode
                                },
                                onLongClick = {
                                    app.vitune.android.ui.screens.settings.SettingsNavigation.pendingTabIndex = 4
                                    settingsRoute.global()
                                }
                            )
                            .padding(all = 12.dp)
                            .size(22.dp)
                    )
                }

                if (DiscordPreferences.showQuickToggle) {
                    Image(
                        painter = painterResource(R.drawable.discord),
                        contentDescription = stringResource(R.string.discord_rich_presence),
                        colorFilter = ColorFilter.tint(
                            if (DiscordPreferences.enabled) colorPalette.accent
                            else colorPalette.textDisabled
                        ),
                        modifier = Modifier
                            .let {
                                if (isExpressive) it.background(colorPalette.background1, CircleShape)
                                else it
                            }
                            .clip(CircleShape)
                            .combinedClickable(
                                onClick = {
                                    DiscordPreferences.enabled = !DiscordPreferences.enabled
                                },
                                onLongClick = {
                                    app.vitune.android.ui.screens.settings.SettingsNavigation.pendingTabIndex = 8
                                    settingsRoute.global()
                                }
                            )
                            .padding(all = 12.dp)
                            .size(22.dp)
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (isExpressive) Arrangement.spacedBy(6.dp) else Arrangement.SpaceBetween,
            modifier = Modifier.width(
                if (isLandscape) Dimensions.navigationRail.widthLandscape
                else Dimensions.navigationRail.width
            )
        ) {
            val transition = updateTransition(targetState = tabIndex, label = "tabTransition")

            tabs.fastForEachIndexed { index, tab ->
                AnimatedVisibility(
                    visible = tabIndex == index || tab.key !in hiddenTabs,
                    label = ""
                ) {
                    val isSelected = tabIndex == index
                    val dothAlpha by transition.animateFloat(
                        transitionSpec = { spring(dampingRatio = 0.8f, stiffness = 380f) },
                        label = "tabAlpha"
                    ) {
                        if (it == index) 1f else 0f
                    }

                    val textColor by transition.animateColor(
                        label = "tabColor"
                    ) {
                        if (it == index) {
                            if (isExpressive) colorPalette.accent else colorPalette.text
                        } else colorPalette.textDisabled
                    }

                    val contentModifier = if (isExpressive) {
                        Modifier
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .let {
                                if (dothAlpha > 0f) {
                                    it.background(colorPalette.accent.copy(alpha = 0.20f * dothAlpha), RoundedCornerShape(24.dp))
                                } else it
                            }
                            .combinedClickable(
                                onClick = { onTabIndexChange(index) },
                                onLongClick = { editing = true }
                            )
                    } else {
                        Modifier
                            .clip(24.dp.roundedShape)
                            .combinedClickable(
                                onClick = { onTabIndexChange(index) },
                                onLongClick = { editing = true }
                            )
                    }

                    if (isLandscape) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = contentModifier
                                .padding(vertical = 8.dp)
                                .fillMaxWidth()
                        ) {
                            if (dothAlpha > 0f) {
                                Image(
                                    painter = painterResource(getAppIcon(tab.icon)),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(
                                        if (isExpressive) colorPalette.accent else (if (isSelected) colorPalette.accent else colorPalette.text)
                                    ),
                                    modifier = Modifier
                                        .graphicsLayer { alpha = dothAlpha }
                                        .size(18.dp)
                                )
                                Spacer(Modifier.height(4.dp))
                            }

                            BasicText(
                                text = tab.title(),
                                style = typography.xs.semiBold.center.color(textColor),
                                modifier = Modifier.padding(horizontal = 8.dp),
                                overflow = TextOverflow.Ellipsis,
                                maxLines = 2
                            )
                        }
                    } else if (isExpressive) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = contentModifier
                                .width(48.dp)
                                .wrapContentHeight()
                                .heightIn(min = 68.dp)
                                .padding(vertical = 14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .vertical()
                                    .rotate(-90f)
                            ) {
                                Image(
                                    painter = painterResource(getAppIcon(tab.icon)),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(colorPalette.accent),
                                    modifier = Modifier
                                        .size(16.dp)
                                        .graphicsLayer {
                                            alpha = dothAlpha
                                        }
                                )

                                Spacer(Modifier.width(6.dp))

                                BasicText(
                                    text = tab.title(),
                                    style = typography.xs.semiBold.center.color(textColor),
                                    overflow = TextOverflow.Ellipsis,
                                    maxLines = 1,
                                    modifier = Modifier.graphicsLayer {
                                        translationX = -11.dp.toPx() * (1f - dothAlpha)
                                    }
                                )
                            }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = contentModifier.padding(horizontal = 8.dp)
                        ) {
                            Image(
                                painter = painterResource(getAppIcon(tab.icon)),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(
                                    if (tabIndex == index) colorPalette.text else colorPalette.textDisabled
                                ),
                                modifier = Modifier
                                    .vertical(enabled = true)
                                    .graphicsLayer {
                                        alpha = dothAlpha
                                        translationX = (1f - dothAlpha) * -48.dp.toPx()
                                        rotationZ = -90f
                                    }
                                    .size(Dimensions.navigationRail.iconOffset * 2)
                            )

                            BasicText(
                                text = tab.title(),
                                style = typography.xs.semiBold.center.color(textColor),
                                modifier = Modifier
                                    .vertical(enabled = true)
                                    .rotate(-90f)
                                    .padding(horizontal = 16.dp),
                                overflow = TextOverflow.Ellipsis,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }
    }
}

fun Modifier.vertical(enabled: Boolean = true) =
    if (enabled)
        layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(maxWidth = Int.MAX_VALUE))
            layout(placeable.height, placeable.width) {
                placeable.place(
                    x = -(placeable.width / 2 - placeable.height / 2),
                    y = -(placeable.height / 2 - placeable.width / 2)
                )
            }
        } else this
