package app.vitune.android.utils

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow

data class ScrollingInfo(
    val isScrollingDown: Boolean = false,
    val isFar: Boolean = false,
    val isReversed: Boolean = false
)

private data class ScrollSample(
    val index: Int,
    val offset: Int,
    val isFar: Boolean,
    val isReversed: Boolean
)

/**
 * Tracks scroll direction off the composition path: the sampling runs in a coroutine and the
 * returned state only changes when the direction / far flag actually flips, so scrolling doesn't
 * recompose the floating buttons every frame. The last direction is kept while the list is
 * standing still (it used to flip to "up" on any frame without movement, which made the buttons
 * flap).
 */
@Composable
private fun rememberScrollingInfo(
    owner: Any,
    key: Any,
    sample: () -> ScrollSample
): ScrollingInfo {
    val info = remember(owner, key) { mutableStateOf(ScrollingInfo()) }

    LaunchedEffect(owner, key) {
        var previousIndex = Int.MIN_VALUE
        var previousOffset = 0
        var down = false

        snapshotFlow(sample).collect { current ->
            if (previousIndex != Int.MIN_VALUE) {
                if (current.index != previousIndex) down = current.index > previousIndex
                else if (current.offset != previousOffset) down = current.offset > previousOffset
            }
            previousIndex = current.index
            previousOffset = current.offset

            val next = ScrollingInfo(
                isScrollingDown = down,
                isFar = current.isFar,
                isReversed = current.isReversed
            )
            if (next != info.value) info.value = next
        }
    }

    return (info as State<ScrollingInfo>).value
}

@Composable
fun LazyListState.scrollingInfo(key: Any = Unit): ScrollingInfo =
    rememberScrollingInfo(this, key) {
        val index = firstVisibleItemIndex
        ScrollSample(
            index = index,
            offset = firstVisibleItemScrollOffset,
            // Cap the threshold: on pages with many small rows after big shelves the visible
            // count grows and the button used to vanish until scrolling much further.
            isFar = index > 1 && index > layoutInfo.visibleItemsInfo.size.coerceAtMost(3),
            isReversed = layoutInfo.reverseLayout
        )
    }

@Composable
fun LazyGridState.scrollingInfo(key: Any = Unit): ScrollingInfo =
    rememberScrollingInfo(this, key) {
        val index = firstVisibleItemIndex
        ScrollSample(
            index = index,
            offset = firstVisibleItemScrollOffset,
            isFar = index > 1 && index > layoutInfo.visibleItemsInfo.size.coerceAtMost(3),
            isReversed = layoutInfo.reverseLayout
        )
    }

@Composable
fun ScrollState.scrollingInfo(key: Any = Unit): ScrollingInfo =
    rememberScrollingInfo(this, key) {
        ScrollSample(index = 0, offset = value, isFar = false, isReversed = false)
    }
