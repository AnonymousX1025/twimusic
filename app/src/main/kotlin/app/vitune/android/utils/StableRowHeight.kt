package app.vitune.android.utils

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity

/**
 * A LazyRow is only as tall as the tallest item currently composed, so a row of short items that
 * later scrolls into taller ones (songs, then albums) used to snap its height. This remembers the
 * tallest height seen so it never shrinks again, and animates the one-off growth.
 */
fun Modifier.stableRowHeight(key: Any? = null): Modifier = composed {
    var maxHeight by remember(key) { mutableIntStateOf(0) }
    val density = LocalDensity.current

    Modifier
        .animateContentSize(tween(250, easing = FastOutSlowInEasing))
        .heightIn(min = with(density) { maxHeight.toDp() })
        .onSizeChanged { if (it.height > maxHeight) maxHeight = it.height }
        .then(this@stableRowHeight)
}
