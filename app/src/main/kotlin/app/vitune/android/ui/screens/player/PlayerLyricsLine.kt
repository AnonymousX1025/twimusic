package app.vitune.android.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import kotlin.math.min

/** A word that is sung for at least this long gets the glow treatment in the full lyrics view. */
private const val LONG_WORD_MS = 1000L

/** How long after a line's last word we keep it on screen before treating it as a gap. */
private const val LINE_LINGER_MS = 2500L

/**
 * One on-screen line: a run of words from a lyric line. Lines are split in front of every run of
 * long (glowing) words, so a held word starts a fresh line, and two long words in a row share
 * that single break.
 */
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

    /** When the next on-screen line (of this lane) starts; used to fit the fade-out in the gap. */
    var nextStartMs: Long = Long.MAX_VALUE

    val endMs get() = wordTimeMs[wordCount - 1] + wordDurMs[wordCount - 1]
}

private class ParsedLines(
    val starts: LongArray,
    val ends: LongArray,
    val chunks: List<List<LineChunk>>
)

private data class LineCursor(val line: Int, val chunk: Int, val revealed: Int, val done: Boolean)

private class GhostLine(val chunk: LineChunk, val offsetX: Float, val durMs: Int, val holdMs: Int)

private class RawWord(val text: String, val startMs: Long, val endMs: Long, val trailingSpace: Boolean)

private class ParsedPair(val main: ParsedLines, val background: ParsedLines?)

private fun buildLines(source: List<LyricsEntry>, background: Boolean): ParsedLines {
    val entries = source.filter { it.isBackground == background }.sortedBy { it.time }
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

    // Link every chunk to the one after it so a fade-out knows how much room it has.
    val flat = chunks.flatten()
    for (i in 0 until flat.size - 1) flat[i].nextStartMs = flat[i + 1].wordTimeMs[0]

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
    // Nothing is shown until a word has actually started.
    if (revealed == 0) return null
    return LineCursor(index, chunkIndex, revealed, done)
}

private fun TextLayoutResult.wordLeft(chunk: LineChunk, word: Int) =
    getHorizontalPosition(chunk.wordStart[word], usePrimaryDirection = true)

private fun TextLayoutResult.wordRight(chunk: LineChunk, word: Int) =
    getBoundingBox((chunk.wordEnd[word] - 1).coerceAtLeast(0)).right

private fun TextLayoutResult.isRtl() = getParagraphDirection(0) == ResolvedTextDirection.Rtl

/**
 * The active lyric line shown above the song title while the full lyrics page is closed.
 *
 * Each word is wiped in from left to right over the time it is sung, around the centre of the
 * screen. Once the line reaches the edges it keeps scrolling so the newest word stays in view.
 * A finished line is blurred and dimmed straight away and tucked behind the next one. Background
 * vocals get their own smaller line above the main one.
 *
 * The blur is the same cached, off-thread blur as the lyrics view (no live GPU blur), and nothing
 * redraws between words except the short animations.
 *
 * Lyrics come from the local cache only (they are saved once fetched or preloaded), and the whole
 * thing is skipped when [enabled] is false or the setting is off.
 */
@Composable
fun PlayerLyricsLine(
    mediaId: String,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val active = enabled && PlayerPreferences.lyricsPlayerLine
    val (_, typography) = LocalAppearance.current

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
    val parsed by produceState<ParsedPair?>(initialValue = null, synced) {
        value = withContext(Dispatchers.Default) {
            val entries = synced
                ?.takeIf { it.isNotBlank() }
                ?.let { runCatching { LyricsUtils.parseLyrics(it) }.getOrNull() }
                ?: return@withContext null
            val main = buildLines(entries, background = false)
                .takeIf { lines -> lines.chunks.any { it.isNotEmpty() } }
                ?: return@withContext null
            val background = buildLines(entries, background = true)
                .takeIf { lines -> lines.chunks.any { it.isNotEmpty() } }
            ParsedPair(main, background)
        }
    }

    AnimatedVisibility(
        visible = active && parsed != null,
        enter = fadeIn(tween(250)) + expandVertically(tween(250, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(200)) + shrinkVertically(tween(200, easing = FastOutSlowInEasing)),
        modifier = modifier
    ) {
        parsed?.let { pair ->
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                // The background-vocals row keeps its height for the whole song, so the player
                // layout never jumps when a background line starts or ends.
                if (pair.background != null) LyricsLane(
                    lines = pair.background,
                    startTime = startTime,
                    active = active,
                    mediaId = mediaId,
                    style = typography.xs.semiBold,
                    laneHeight = 24.dp,
                    laneAlpha = 0.7f,
                    ghostEndAlpha = 0f, // background lines vanish completely when done
                    ghostHoldMs = 500, // ...but only after staying readable for half a second
                    glowEnabled = false
                )
                LyricsLane(
                    lines = pair.main,
                    startTime = startTime,
                    active = active,
                    mediaId = mediaId,
                    style = typography.m.semiBold,
                    laneHeight = 38.dp,
                    laneAlpha = 1f,
                    ghostEndAlpha = 0.4f,
                    ghostHoldMs = 0,
                    glowEnabled = PlayerPreferences.lyricsGlow
                )
            }
        }
    }
}

@Composable
private fun LyricsLane(
    lines: ParsedLines,
    startTime: Long,
    active: Boolean,
    mediaId: String,
    style: TextStyle,
    laneHeight: Dp,
    laneAlpha: Float,
    ghostEndAlpha: Float,
    ghostHoldMs: Int,
    glowEnabled: Boolean
) {
    val binder = LocalPlayerServiceBinder.current
    val view = LocalView.current
    val density = LocalDensity.current
    val edgePad = with(density) { 20.dp.toPx() }
    val (colorPalette, _) = LocalAppearance.current

    var cursor by remember(mediaId, lines) { mutableStateOf<LineCursor?>(null) }

    // Poll the position coarsely. Between words nothing is recomposed or redrawn.
    LaunchedEffect(binder, lines, active, startTime) {
        val player = binder?.player
        if (!active || player == null) {
            cursor = null
            return@LaunchedEffect
        }
        while (isActive) {
            val visible = view.isShown
            if (visible) {
                val next = lines.cursorAt(player.currentPosition - startTime)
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
    val textColor = colorPalette.text.copy(alpha = laneAlpha)

    var shown by remember(mediaId, lines) { mutableStateOf<LineChunk?>(null) }
    var ghost by remember(mediaId, lines) { mutableStateOf<GhostLine?>(null) }
    var revealed by remember(mediaId, lines) { mutableIntStateOf(0) }
    var widthPx by remember { mutableIntStateOf(0) }

    val offsetX = remember { Animatable(0f) }
    val reveal = remember { Animatable(1f) }
    val ghostProgress = remember { Animatable(1f) }
    var ghostAnimFor by remember(mediaId, lines) { mutableStateOf<GhostLine?>(null) }
    val glow = remember { Animatable(0f) }
    var glowWord by remember(mediaId, lines) { mutableIntStateOf(-1) }
    val layerPaint = remember { Paint() }
    var animId by remember(mediaId, lines) { mutableIntStateOf(-1) }
    var retired by remember(mediaId, lines) { mutableIntStateOf(-1) }
    val lastKey = remember { intArrayOf(-1) }

    LaunchedEffect(cursor) {
        val c = cursor
        val chunk = c?.let { lines.chunks.getOrNull(it.line)?.getOrNull(it.chunk) }

        if (chunk != null && c != null && chunk.key == retired && c.done) {
            // Already handed over to the finished-line layer; wait for the next line.
            return@LaunchedEffect
        }
        if (chunk?.key != retired) retired = -1

        if (chunk?.key != shown?.key) {
            // Pushed out by the next line (or by a gap): fade the old one out quickly.
            shown?.let { ghost = GhostLine(it, offsetX.value, 320, 0) }
            shown = chunk
        }
        revealed = c?.revealed ?: 0

        // As soon as the last word has been sung the line starts deactivating (blur + dim),
        // sized to fit in the gap before the next line instead of waiting for it.
        if (chunk != null && c != null && c.done && shown?.key == chunk.key) {
            val gap = chunk.nextStartMs - chunk.endMs
            val duration = if (chunk.nextStartMs == Long.MAX_VALUE) 850
            else gap.coerceIn(320L, 850L).toInt()
            ghost = GhostLine(chunk, offsetX.value, duration, ghostHoldMs)
            retired = chunk.key
            shown = null
        }
    }

    val currentLayout = remember(shown?.key, style) {
        shown?.let {
            measurer.measure(
                text = it.text,
                style = style,
                overflow = TextOverflow.Visible,
                softWrap = false,
                maxLines = 1
            )
        }
    }
    val ghostLayout = remember(ghost?.chunk?.key, style) {
        ghost?.let {
            measurer.measure(
                text = it.chunk.text,
                style = style,
                overflow = TextOverflow.Visible,
                softWrap = false,
                maxLines = 1
            )
        }
    }

    // Scroll / re-centre as words arrive and wipe the newest word in.
    LaunchedEffect(shown?.key, revealed, widthPx, currentLayout, edgePad) {
        val chunk = shown ?: return@LaunchedEffect
        val layout = currentLayout ?: return@LaunchedEffect
        if (widthPx <= 0) return@LaunchedEffect

        val count = if (layout.isRtl()) chunk.wordCount else revealed.coerceIn(1, chunk.wordCount)
        val right = layout.wordRight(chunk, count - 1)
        val usable = widthPx - 2 * edgePad
        val target =
            if (right <= usable) edgePad + (usable - right) / 2f // grows from the centre
            else widthPx - edgePad - right // reached the edges: keep the newest word in view
        val isNewLine = lastKey[0] != chunk.key
        lastKey[0] = chunk.key

        val isLongWord = glowEnabled && chunk.wordLong[count - 1]
        // The wipe lasts as long as the word is sung. Starting it from the real position (not
        // from when we noticed the word) keeps it in sync despite the polling delay.
        val wordMs = chunk.wordDurMs[count - 1].coerceAtLeast(120L)
        val player = binder?.player
        val lag = if (player != null) {
            player.currentPosition - startTime - chunk.wordTimeMs[count - 1]
        } else 0L
        val startProgress = (lag.toFloat() / wordMs).coerceIn(0f, 0.9f)
        val remaining = (wordMs * (1f - startProgress)).toInt().coerceAtLeast(60)

        coroutineScope {
            launch {
                if (isNewLine) offsetX.snapTo(target)
                // A critically damped spring keeps its velocity when it is retargeted by the
                // next word, so fast lyrics glide instead of speeding up and braking per word.
                else offsetX.animateTo(
                    target,
                    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 90f)
                )
            }
            launch {
                reveal.snapTo(startProgress)
                animId = chunk.key * 4096 + (count - 1)
                reveal.animateTo(1f, tween(remaining, easing = LinearEasing))
            }
            launch {
                if (isLongWord) {
                    if (isNewLine || glowWord != count - 1) glow.snapTo(0f)
                    glowWord = count - 1
                    glow.animateTo(1f, tween(remaining, easing = FastOutSlowInEasing))
                } else if (glow.value > 0f) {
                    glow.animateTo(0f, tween(500, easing = FastOutSlowInEasing))
                }
            }
        }
    }

    LaunchedEffect(ghost) {
        val g = ghost ?: return@LaunchedEffect
        ghostProgress.snapTo(0f)
        ghostAnimFor = g
        if (g.holdMs > 0) delay(g.holdMs.toLong())
        ghostProgress.animateTo(1f, tween(g.durMs, easing = LinearEasing))
    }

    // Edge fade is needed whenever either line is wider than the lane (decided from the measured
    // widths, not from transient offsets, so the layer and the mask always agree).
    val overflowing = widthPx > 0 &&
        ((currentLayout?.size?.width ?: 0) > widthPx - 2 * edgePad ||
            (ghostLayout?.size?.width ?: 0) > widthPx - 2 * edgePad)

    val blurCache = remember { CaptionBlurCache() }
    val blurPx = with(density) { 5.dp.toPx() }
    val edgeFade = remember {
        Brush.horizontalGradient(
            0f to Color.Transparent,
            0.06f to Color.Black,
            0.94f to Color.Black,
            1f to Color.Transparent
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(laneHeight)
            .onSizeChanged { widthPx = it.width }
            .graphicsLayer {
                // An offscreen layer is only needed for the edge fade, i.e. while text overflows.
                compositingStrategy =
                    if (overflowing) CompositingStrategy.Offscreen else CompositingStrategy.Auto
            }
            .drawWithContent {
                drawContent()
                // Soft edges only while text is actually running off the sides.
                if (overflowing) {
                    drawRect(brush = edgeFade, blendMode = BlendMode.DstIn)
                }
            }
    ) {
        // Finished line: scales down a little and dims; halfway through, the sharp text is
        // swapped for the cached CPU blur (computed off-thread from the start, so it is ready).
        // Background lines dim all the way to nothing.
        Canvas(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    val p = if (ghostAnimFor === ghost) ghostProgress.value else 0f
                    val s = 1f - 0.06f * FastOutSlowInEasing.transform(p)
                    scaleX = s
                    scaleY = s
                    // Dims quickly (done by 40%) so two lines are never both bright for long.
                    alpha = 1f - (1f - ghostEndAlpha) * FastOutSlowInEasing.transform((p / 0.4f).coerceIn(0f, 1f))
                }
        ) {
            val g = ghost ?: return@Canvas
            val layout = ghostLayout ?: return@Canvas
            val p = if (ghostAnimFor === g) ghostProgress.value else 0f
            val top = (size.height - layout.size.height) / 2f
            translate(left = g.offsetX, top = top) {
                val useBlur = p >= 0.5f
                val blurred = with(blurCache) {
                    drawBlurred(layout, textColor, blurPx, if (useBlur) 1f else 0f)
                }
                if (!(useBlur && blurred)) drawText(layout, color = textColor)
            }
        }

        // Current line: finished words are lit; the newest one is wiped in left to right with a
        // soft edge and nothing of the following word is ever drawn.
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

            // Words that are already lit.
            if (count > 1) {
                clipRect(left = -size.width, top = 0f, right = newLeft, bottom = size.height) {
                    drawText(layout, color = textColor, topLeft = Offset(x, top))
                }
            }

            // A long word that was just left behind keeps its glow while it fades out.
            val gw = glowWord
            if (glowEnabled && gw in 0 until newest && glow.value > 0.01f) {
                val gl = x + layout.wordLeft(chunk, gw)
                val gr = x + layout.wordRight(chunk, gw)
                val k = glow.value
                clipRect(left = gl - 4f, top = 0f, right = gr + 4f, bottom = size.height) {
                    drawText(
                        layout,
                        color = textColor,
                        topLeft = Offset(x, top),
                        shadow = Shadow(textColor.copy(alpha = 0.55f * k), Offset.Zero, 22f * k)
                    )
                }
            }

            if (p > 0f && newRight > newLeft) {
                val isGlowing = glowEnabled && chunk.wordLong[newest]
                val edge = if (isGlowing) 4f else 0f
                val soft = min(14.dp.toPx(), (newRight - newLeft) * 0.6f).coerceAtLeast(4f)
                val span = newRight + soft - newLeft
                val wipe = newLeft + span * p
                val stopA = ((wipe - soft - newLeft) / span).coerceIn(0f, 1f)
                val stopB = ((wipe - newLeft) / span).coerceIn(0f, 1f)
                val bounds = Rect(newLeft - edge, 0f, newRight + edge, size.height)

                drawIntoCanvas { it.saveLayer(bounds, layerPaint) }
                clipRect(left = bounds.left, top = 0f, right = bounds.right, bottom = size.height) {
                    drawText(
                        layout,
                        color = textColor,
                        topLeft = Offset(x, top),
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
                        endX = newRight + soft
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
