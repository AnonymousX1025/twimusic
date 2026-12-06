package app.vitune.android.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.vitune.android.Database
import app.vitune.android.LocalPlayerServiceBinder
import app.vitune.android.lyrics.LyricsEntry
import app.vitune.android.lyrics.LyricsUtils
import app.vitune.android.models.Lyrics
import app.vitune.android.preferences.PlayerPreferences
import app.vitune.android.utils.semiBold
import app.vitune.core.ui.LocalAppearance
import com.mocharealm.accompanist.lyrics.ui.internal.rendering.CaptionBlurCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A word that is sung for at least this long gets the glow treatment in the full lyrics view. */
private const val LONG_WORD_MS = 1000L

/** How long after a line's last word we keep it on screen before treating it as a gap. */
private const val LINE_LINGER_MS = 2500L

/**
 * One on-screen line: a run of words from a lyric line. Lines are split in front of every run of
 * long (glowing) words, so a held word starts a fresh line, and two long words in a row share
 * that single break.
 */
@Immutable
private class LineChunk(
    val key: Int,
    val text: String,
    val wordStart: IntArray,
    val wordEnd: IntArray,
    val wordTimeMs: LongArray
) {
    val wordCount get() = wordTimeMs.size
}

private class ParsedLines(
    val starts: LongArray,
    val ends: LongArray,
    val chunks: List<List<LineChunk>>
)

private data class LineCursor(val line: Int, val chunk: Int, val revealed: Int)

private class GhostLine(val chunk: LineChunk, val offsetX: Float)

private class RawWord(val text: String, val startMs: Long, val endMs: Long, val trailingSpace: Boolean)

private fun buildLines(source: List<LyricsEntry>): ParsedLines {
    val entries = source.filter { !it.isBackground }.sortedBy { it.time }
    var keyCounter = 0
    val starts = LongArray(entries.size)
    val ends = LongArray(entries.size)
    val chunks = ArrayList<List<LineChunk>>(entries.size)

    entries.forEachIndexed { index, entry ->
        val nextTime = entries.getOrNull(index + 1)?.time ?: (entry.time + 6000L)
        starts[index] = entry.time

        val hasRealTimings = !entry.words.isNullOrEmpty()
        val words: List<RawWord> = if (hasRealTimings) {
            entry.words!!.mapNotNull {
                if (it.text.isBlank()) null
                else RawWord(
                    text = it.text.trim(),
                    startMs = (it.startTime * 1000).toLong(),
                    endMs = maxOf((it.startTime * 1000).toLong(), (it.endTime * 1000).toLong()),
                    trailingSpace = it.hasTrailingSpace
                )
            }
        } else {
            // Plain line sync: spread the words over the line, weighted by length.
            val parts = entry.text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            val total = (nextTime - entry.time).coerceIn(600L, 8000L)
            val weight = parts.sumOf { it.length + 1 }.coerceAtLeast(1)
            var cursor = entry.time
            parts.map { part ->
                val span = total * (part.length + 1) / weight
                RawWord(part, cursor, cursor + span, true).also { cursor += span }
            }
        }

        if (words.isEmpty()) {
            ends[index] = nextTime
            chunks.add(emptyList())
            return@forEachIndexed
        }

        ends[index] = if (hasRealTimings) maxOf(words.last().endMs, entry.time) else nextTime

        val lineChunks = ArrayList<LineChunk>()
        var current = ArrayList<RawWord>()
        var previousLong = false

        fun flush() {
            if (current.isEmpty()) return
            val sb = StringBuilder()
            val wordStart = IntArray(current.size)
            val wordEnd = IntArray(current.size)
            val wordTime = LongArray(current.size)
            current.forEachIndexed { i, word ->
                wordStart[i] = sb.length
                sb.append(word.text)
                wordEnd[i] = sb.length
                wordTime[i] = word.startMs
                if (word.trailingSpace) sb.append(' ')
            }
            lineChunks.add(LineChunk(keyCounter++, sb.toString().trimEnd(), wordStart, wordEnd, wordTime))
            current = ArrayList()
        }

        for (word in words) {
            val isLong = hasRealTimings && word.endMs - word.startMs >= LONG_WORD_MS
            // Break once in front of a run of long words, never again inside the run.
            if (isLong && !previousLong) flush()
            current.add(word)
            previousLong = isLong
        }
        flush()
        chunks.add(lineChunks)
    }

    return ParsedLines(starts, ends, chunks)
}

private fun ParsedLines.cursorAt(position: Long): LineCursor? {
    var lo = 0
    var hi = starts.size - 1
    var index = -1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (starts[mid] <= position) {
            index = mid
            lo = mid + 1
        } else hi = mid - 1
    }
    if (index < 0) return null

    val lineChunks = chunks[index]
    if (lineChunks.isEmpty() || position > ends[index] + LINE_LINGER_MS) return null

    var chunkIndex = 0
    for (i in lineChunks.indices) {
        if (lineChunks[i].wordTimeMs[0] <= position) chunkIndex = i else break
    }

    val chunk = lineChunks[chunkIndex]
    var revealed = 0
    for (time in chunk.wordTimeMs) if (time <= position) revealed++ else break

    return LineCursor(index, chunkIndex, revealed.coerceAtLeast(1))
}

private fun TextLayoutResult.wordLeft(chunk: LineChunk, word: Int) =
    getHorizontalPosition(chunk.wordStart[word], usePrimaryDirection = true)

private fun TextLayoutResult.wordRight(chunk: LineChunk, word: Int) =
    getBoundingBox((chunk.wordEnd[word] - 1).coerceAtLeast(0)).right

private fun TextLayoutResult.isRtl() = getParagraphDirection(0) == ResolvedTextDirection.Rtl

/**
 * The active lyric line shown above the song title while the full lyrics page is closed.
 *
 * Words appear one by one around the centre; once the line is wider than the screen it slides left
 * so the newest word stays in view. A finished line is left behind blurred and dimmed while the
 * next one is drawn over it. The blur uses the same cached, off-thread blur as the lyrics view
 * instead of a live GPU blur, and nothing is redrawn between words, so it costs very little.
 *
 * Lyrics come from the local cache only (they are saved once fetched or preloaded), and the
 * whole thing is skipped when [enabled] is false or the setting is off.
 */
@Composable
fun PlayerLyricsLine(
    mediaId: String,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val active = enabled && PlayerPreferences.lyricsPlayerLine
    val binder = LocalPlayerServiceBinder.current
    val view = LocalView.current
    val density = LocalDensity.current
    val (colorPalette, typography) = LocalAppearance.current

    val lyrics by produceState<Lyrics?>(initialValue = null, mediaId, active) {
        if (!active) {
            value = null
            return@produceState
        }
        withContext(Dispatchers.IO) {
            Database.lyrics(mediaId).distinctUntilChanged().collect { value = it }
        }
    }

    val synced = lyrics?.synced
    val startTime = lyrics?.startTime ?: 0L
    val lines by produceState<ParsedLines?>(initialValue = null, synced) {
        value = withContext(Dispatchers.Default) {
            synced
                ?.takeIf { it.isNotBlank() }
                ?.let { runCatching { buildLines(LyricsUtils.parseLyrics(it)) }.getOrNull() }
                ?.takeIf { parsed -> parsed.chunks.any { it.isNotEmpty() } }
        }
    }

    var cursor by remember(mediaId) { mutableStateOf<LineCursor?>(null) }

    // Poll the position coarsely. Between words nothing is recomposed or redrawn.
    LaunchedEffect(binder, lines, active, startTime) {
        val parsed = lines
        val player = binder?.player
        if (!active || parsed == null || player == null) {
            cursor = null
            return@LaunchedEffect
        }
        while (isActive) {
            val visible = view.isShown
            if (visible) {
                val next = parsed.cursorAt(player.currentPosition - startTime)
                if (next != cursor) cursor = next
            }
            delay(
                when {
                    !visible -> 1000L
                    player.isPlaying -> 70L
                    else -> 350L
                }
            )
        }
    }

    val measurer = rememberTextMeasurer()
    val textStyle = typography.m.semiBold
    val textColor = colorPalette.text

    var shown by remember(mediaId) { mutableStateOf<LineChunk?>(null) }
    var ghost by remember(mediaId) { mutableStateOf<GhostLine?>(null) }
    var revealed by remember(mediaId) { mutableIntStateOf(0) }
    var widthPx by remember { mutableIntStateOf(0) }

    val offsetX = remember { Animatable(0f) }
    val reveal = remember { Animatable(1f) }
    val ghostProgress = remember { Animatable(1f) }
    val lastKey = remember { intArrayOf(-1) }

    LaunchedEffect(cursor) {
        val parsed = lines
        val chunk = cursor?.let { parsed?.chunks?.getOrNull(it.line)?.getOrNull(it.chunk) }
        if (chunk?.key != shown?.key) {
            shown?.let { ghost = GhostLine(it, offsetX.value) }
            shown = chunk
        }
        revealed = cursor?.revealed ?: 0
    }

    val currentLayout = remember(shown?.key, textStyle) {
        shown?.let {
            measurer.measure(
                text = it.text,
                style = textStyle,
                overflow = TextOverflow.Visible,
                softWrap = false,
                maxLines = 1
            )
        }
    }
    val ghostLayout = remember(ghost?.chunk?.key, textStyle) {
        ghost?.let {
            measurer.measure(
                text = it.chunk.text,
                style = textStyle,
                overflow = TextOverflow.Visible,
                softWrap = false,
                maxLines = 1
            )
        }
    }

    // Slide / re-centre as words arrive, and fade the newest word in.
    LaunchedEffect(shown?.key, revealed, widthPx, currentLayout) {
        val chunk = shown ?: return@LaunchedEffect
        val layout = currentLayout ?: return@LaunchedEffect
        if (widthPx <= 0) return@LaunchedEffect

        val count = if (layout.isRtl()) chunk.wordCount else revealed.coerceIn(1, chunk.wordCount)
        val right = layout.wordRight(chunk, count - 1)
        val target =
            if (right <= widthPx) (widthPx - right) / 2f // grows from the centre
            else widthPx - right // wider than the screen: keep the newest word at the edge
        val isNewLine = lastKey[0] != chunk.key
        lastKey[0] = chunk.key

        coroutineScope {
            launch {
                if (isNewLine) offsetX.snapTo(target)
                else offsetX.animateTo(target, tween(320, easing = FastOutSlowInEasing))
            }
            launch {
                reveal.snapTo(0f)
                reveal.animateTo(1f, tween(260, easing = LinearOutSlowInEasing))
            }
        }
    }

    LaunchedEffect(ghost) {
        if (ghost == null) return@LaunchedEffect
        ghostProgress.snapTo(0f)
        ghostProgress.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
    }

    val blurCache = remember { CaptionBlurCache() }
    val blurPx = with(density) { 5.dp.toPx() }
    val rise = with(density) { 6.dp.toPx() }
    val edgeFade = remember {
        Brush.horizontalGradient(
            0f to Color.Transparent,
            0.08f to Color.Black,
            0.92f to Color.Black,
            1f to Color.Transparent
        )
    }

    AnimatedVisibility(
        visible = active && lines != null,
        enter = fadeIn(tween(250)) + expandVertically(tween(250, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(200)) + shrinkVertically(tween(200, easing = FastOutSlowInEasing)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
                .height(38.dp)
                .onSizeChanged { widthPx = it.width }
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    // Soft edges only while text is actually running off the sides.
                    if (offsetX.value < 0f || (ghost?.offsetX ?: 0f) < 0f) {
                        drawRect(brush = edgeFade, blendMode = BlendMode.DstIn)
                    }
                }
        ) {
            // Finished line: blurred (cached, off-thread), dimmed and tucked slightly behind.
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val p = ghostProgress.value
                        alpha = 1f - 0.65f * p
                        translationY = rise * p
                        val s = 1f - 0.08f * p
                        scaleX = s
                        scaleY = s
                    }
            ) {
                val g = ghost ?: return@Canvas
                val layout = ghostLayout ?: return@Canvas
                val top = (size.height - layout.size.height) / 2f
                translate(left = g.offsetX, top = top) {
                    val drawn = with(blurCache) { drawBlurred(layout, textColor, blurPx) }
                    if (!drawn) drawText(layout, color = textColor)
                }
            }

            // Current line: words appear one at a time on top.
            Canvas(modifier = Modifier.matchParentSize()) {
                val chunk = shown ?: return@Canvas
                val layout = currentLayout ?: return@Canvas
                val x = offsetX.value
                val top = (size.height - layout.size.height) / 2f
                val count =
                    if (layout.isRtl()) chunk.wordCount else revealed.coerceIn(1, chunk.wordCount)
                val newest = count - 1
                val newLeft = x + layout.wordLeft(chunk, newest)
                val newRight = x + layout.wordRight(chunk, newest)
                val progress = reveal.value

                if (count > 1) {
                    clipRect(left = -size.width, top = 0f, right = newLeft, bottom = size.height) {
                        drawText(layout, color = textColor, topLeft = Offset(x, top))
                    }
                }
                clipRect(left = newLeft, top = 0f, right = newRight + 2f, bottom = size.height) {
                    drawText(
                        layout,
                        color = textColor,
                        topLeft = Offset(x, top + (1f - progress) * rise * 0.6f),
                        alpha = progress
                    )
                }
            }
        }
    }
}
