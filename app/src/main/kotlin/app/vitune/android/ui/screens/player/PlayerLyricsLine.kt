package app.vitune.android.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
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
    val wordTimeMs: LongArray,
    val wordDurMs: LongArray,
    val wordLong: BooleanArray
) {
    val wordCount get() = wordTimeMs.size
}

private class ParsedLines(
    val starts: LongArray,
    val ends: LongArray,
    val chunks: List<List<LineChunk>>
)

private data class LineCursor(val line: Int, val chunk: Int, val revealed: Int, val done: Boolean)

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
            val wordDur = LongArray(current.size)
            val wordLong = BooleanArray(current.size)
            current.forEachIndexed { i, word ->
                wordStart[i] = sb.length
                sb.append(word.text)
                wordEnd[i] = sb.length
                wordTime[i] = word.startMs
                wordDur[i] = (word.endMs - word.startMs).coerceAtLeast(0L)
                wordLong[i] = hasRealTimings && wordDur[i] >= LONG_WORD_MS
                if (word.trailingSpace) sb.append(' ')
            }
            lineChunks.add(LineChunk(keyCounter++, sb.toString().trimEnd(), wordStart, wordEnd, wordTime, wordDur, wordLong))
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

    val last = chunk.wordCount - 1
    val done = position >= chunk.wordTimeMs[last] + chunk.wordDurMs[last]
    return LineCursor(index, chunkIndex, revealed.coerceAtLeast(1), done)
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
    val glow = remember { Animatable(0f) }
    var glowWord by remember(mediaId) { mutableIntStateOf(-1) }
    val layerPaint = remember { Paint() }
    var animId by remember(mediaId) { mutableIntStateOf(-1) }
    var retired by remember(mediaId) { mutableIntStateOf(-1) }
    val lastKey = remember { intArrayOf(-1) }

    LaunchedEffect(cursor) {
        val parsed = lines
        val c = cursor
        val chunk = c?.let { parsed?.chunks?.getOrNull(it.line)?.getOrNull(it.chunk) }

        if (chunk != null && c != null && chunk.key == retired && c.done) {
            // Already handed over to the finished-line layer; wait for the next line.
            return@LaunchedEffect
        }
        if (chunk?.key != retired) retired = -1

        if (chunk?.key != shown?.key) {
            shown?.let { ghost = GhostLine(it, offsetX.value) }
            shown = chunk
        }
        revealed = c?.revealed ?: 0

        // As soon as the last word has been sung the line starts deactivating, instead of
        // waiting for the next line to push it out.
        if (chunk != null && c != null && c.done && shown?.key == chunk.key) {
            ghost = GhostLine(chunk, offsetX.value)
            retired = chunk.key
            shown = null
        }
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
    LaunchedEffect(shown?.key, revealed, widthPx, currentLayout, edgePad) {
        val chunk = shown ?: return@LaunchedEffect
        val layout = currentLayout ?: return@LaunchedEffect
        if (widthPx <= 0) return@LaunchedEffect

        val count = if (layout.isRtl()) chunk.wordCount else revealed.coerceIn(1, chunk.wordCount)
        val right = layout.wordRight(chunk, count - 1)
        val usable = widthPx - 2 * edgePad
        val target =
            if (right <= usable) edgePad + (usable - right) / 2f // grows from the centre
            else widthPx - edgePad - right // reached the edges: scroll so the newest word stays in view
        val isNewLine = lastKey[0] != chunk.key
        lastKey[0] = chunk.key

        val wordMs = chunk.wordDurMs[count - 1]
        val isLongWord = chunk.wordLong[count - 1] && PlayerPreferences.lyricsGlow
        // The newest word is wiped in over (about) the time it is sung, never faster than 240ms.
        val revealMs = (if (isLongWord) wordMs else wordMs * 9 / 10).toInt().coerceIn(240, 1400)

        coroutineScope {
            launch {
                if (isNewLine) offsetX.snapTo(target)
                else offsetX.animateTo(target, tween(700, easing = FastOutSlowInEasing))
            }
            launch {
                reveal.snapTo(0f)
                animId = chunk.key * 4096 + (count - 1)
                reveal.animateTo(1f, tween(revealMs, easing = LinearEasing))
            }
            launch {
                if (isLongWord) {
                    if (isNewLine || glowWord != count - 1) glow.snapTo(0f)
                    glowWord = count - 1
                    glow.animateTo(1f, tween(revealMs, easing = FastOutSlowInEasing))
                } else if (glow.value > 0f) {
                    glow.animateTo(0f, tween(500, easing = FastOutSlowInEasing))
                }
            }
        }
    }

    LaunchedEffect(ghost) {
        if (ghost == null) return@LaunchedEffect
        ghostProgress.snapTo(0f)
        ghostProgress.animateTo(1f, tween(850, easing = LinearEasing))
    }

    val blurCache = remember { CaptionBlurCache() }
    val blurPx = with(density) { 5.dp.toPx() }
    val rise = with(density) { 6.dp.toPx() }
    val edgePad = with(density) { 20.dp.toPx() }
    val edgeFade = remember {
        Brush.horizontalGradient(
            0f to Color.Transparent,
            0.06f to Color.Black,
            0.94f to Color.Black,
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
            // Finished line. Phase 1 (0-45%): slowly shrinks a touch while still sharp. Phase 2
            // (40-55%): the cached blur fades in. Phase 3 (50-100%): shrinks a little more and
            // dims, starting quick and settling. It never gets smaller than ~94%.
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val p = ghostProgress.value
                        val early = easeOut((p / 0.45f).coerceIn(0f, 1f))
                        val late = FastOutSlowInEasing.transform(((p - 0.5f) / 0.5f).coerceIn(0f, 1f))
                        val s = 1f - 0.02f * early - 0.035f * late
                        scaleX = s
                        scaleY = s
                        alpha = 1f - 0.62f * late
                        translationY = rise * 0.6f * late
                    }
            ) {
                val g = ghost ?: return@Canvas
                val layout = ghostLayout ?: return@Canvas
                val p = ghostProgress.value
                val mix = ((p - 0.4f) / 0.15f).coerceIn(0f, 1f)
                val top = (size.height - layout.size.height) / 2f
                translate(left = g.offsetX, top = top) {
                    // Always asks for the blur so it is ready (computed off-thread) by phase 2.
                    val blurred = with(blurCache) { drawBlurred(layout, textColor, blurPx, mix) }
                    val sharpAlpha = if (blurred) 1f - mix else 1f
                    if (sharpAlpha > 0f) drawText(layout, color = textColor, alpha = sharpAlpha)
                }
            }

            // Current line: each new word fades in dim, then is filled in left to right (the same
            // unlit -> lit sweep as the lyrics view), rising slightly. Long words get the glow.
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
                // Only animate the word the running animation belongs to; until it starts the
                // newest word stays hidden, which avoids a one-frame flash of the finished state.
                val p = if (animId == chunk.key * 4096 + newest) reveal.value else 0f
                val soft = 14.dp.toPx()

                // Words that are already lit.
                if (count > 1) {
                    clipRect(left = -size.width, top = 0f, right = newLeft, bottom = size.height) {
                        drawText(layout, color = textColor, topLeft = Offset(x, top))
                    }
                }

                // A long word that was just left behind keeps its glow while it fades out.
                val gw = glowWord
                if (gw in 0 until newest && glow.value > 0.01f) {
                    val gl = x + layout.wordLeft(chunk, gw)
                    val gr = x + layout.wordRight(chunk, gw)
                    val k = glow.value
                    clipRect(left = gl - 40f, top = 0f, right = gr + 40f, bottom = size.height) {
                        drawText(
                            layout,
                            color = textColor,
                            topLeft = Offset(x, top),
                            shadow = Shadow(textColor.copy(alpha = 0.55f * k), Offset.Zero, 22f * k)
                        )
                    }
                }

                val wordTop = top
                val right = newRight + soft
                val width = (right - newLeft).coerceAtLeast(1f)
                val bounds = Rect(newLeft - 2f, 0f, right + 40f, size.height)

                // Unlit (dim) newest word, fading in.
                clipRect(left = bounds.left, top = 0f, right = right, bottom = size.height) {
                    drawText(
                        layout,
                        color = textColor,
                        topLeft = Offset(x, wordTop),
                        alpha = 0.38f * (p * 4f).coerceAtMost(1f)
                    )
                }

                // Lit fill sweeping across the word with a soft edge.
                val wipe = newLeft + (newRight - newLeft + soft) * p
                val stopA = ((wipe - soft - newLeft) / width).coerceIn(0f, 1f)
                val stopB = ((wipe - newLeft) / width).coerceIn(0f, 1f)
                val isGlowing = chunk.wordLong[newest] && PlayerPreferences.lyricsGlow
                drawIntoCanvas { it.saveLayer(bounds, layerPaint) }
                clipRect(left = bounds.left, top = 0f, right = right, bottom = size.height) {
                    drawText(
                        layout,
                        color = textColor,
                        topLeft = Offset(x, wordTop),
                        shadow = if (isGlowing) {
                            Shadow(textColor.copy(alpha = 0.55f * glow.value), Offset.Zero, 22f * glow.value)
                        } else null
                    )
                }
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to Color.Black,
                        stopA to Color.Black,
                        stopB to Color.Transparent,
                        1f to Color.Transparent,
                        startX = newLeft,
                        endX = right
                    ),
                    topLeft = Offset(bounds.left, 0f),
                    size = androidx.compose.ui.geometry.Size(bounds.width, size.height),
                    blendMode = BlendMode.DstIn
                )
                drawIntoCanvas { it.restore() }
            }
        }
    }
}

private fun easeOut(t: Float): Float {
    val inv = 1f - t
    return 1f - inv * inv * inv
}
