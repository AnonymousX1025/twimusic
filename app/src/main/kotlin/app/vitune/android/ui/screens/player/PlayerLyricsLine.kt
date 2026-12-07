package app.vitune.android.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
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
import androidx.compose.ui.graphics.drawscope.scale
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
    val wordLong: BooleanArray,
    /** True for lines without word timing: shown whole, scrolled across the line if too long. */
    val lineSynced: Boolean
) {
    val wordCount get() = wordTimeMs.size

    /** When the next on-screen line (of this lane) starts; used to fit the fade-out in the gap. */
    var nextStartMs: Long = Long.MAX_VALUE

    val endMs get() = wordTimeMs[wordCount - 1] + wordDurMs[wordCount - 1]
}

private class ParsedLines(
    val starts: LongArray,
    val ends: LongArray,
    val chunks: List<List<LineChunk>>,
    /** Long pauses as [start, end] in ms, where the three-dot loader is shown. */
    val gaps: List<LongArray>
)

private data class LineCursor(val line: Int, val chunk: Int, val revealed: Int, val done: Boolean)

private class GhostLine(
    val chunk: LineChunk,
    val fromX: Float,
    val toX: Float,
    val durMs: Int,
    val fromScale: Float = 0.98f
)

private class RawWord(val text: String, val startMs: Long, val endMs: Long, val trailingSpace: Boolean)

private class ParsedPair(
    val main: ParsedLines,
    val secondary: ParsedLines?,
    val background: ParsedLines?
)

private fun splitOverlappingMainLines(source: List<LyricsEntry>): Pair<List<LyricsEntry>, List<LyricsEntry>> {
    val mainEntries = source.filter { !it.isBackground }.sortedBy { it.time }
    val primary = ArrayList<LyricsEntry>(mainEntries.size)
    val secondary = ArrayList<LyricsEntry>()

    var hasPrimary = false
    var primaryStart = 0L
    var primaryEnd = 0L
    var hasSecondary = false
    var secondaryEnd = 0L

    mainEntries.forEachIndexed { index, entry ->
        val nextTime = mainEntries.getOrNull(index + 1)?.time ?: (entry.time + 6000L)
        val start = entry.words?.firstOrNull()?.let { (it.startTime * 1000).toLong() } ?: entry.time
        val end = entry.words?.lastOrNull()?.let {
            maxOf((it.startTime * 1000).toLong(), (it.endTime * 1000).toLong())
        } ?: (start + (nextTime - start).coerceIn(600L, 8000L))

        val primaryRemaining = primaryEnd - start
        val primaryDuration = (primaryEnd - primaryStart).coerceAtLeast(1L)
        if (
            hasPrimary &&
            primaryRemaining > 600L &&
            primaryRemaining.toFloat() / primaryDuration > 0.30f &&
            (!hasSecondary || start >= secondaryEnd)
        ) {
            secondary.add(entry)
            secondaryEnd = end
            hasSecondary = true
        } else {
            primary.add(entry)
            primaryStart = start
            primaryEnd = end
            hasPrimary = true
        }
    }
    return primary to secondary
}

private fun buildLines(
    entries: List<LyricsEntry>,
    background: Boolean,
    gapsOverride: List<LongArray>? = null
): ParsedLines {
    var keyCounter = 0
    val starts = LongArray(entries.size)
    val ends = LongArray(entries.size)
    val chunks = ArrayList<List<LineChunk>>(entries.size)

    entries.forEachIndexed { index, entry ->
        val nextTime = entries.getOrNull(index + 1)?.time ?: (entry.time + 6000L)
        starts[index] = entry.time

        val hasRealTimings = !entry.words.isNullOrEmpty()
        // Background vocals come wrapped in brackets; Apple Music-style display drops them.
        fun clean(text: String) =
            if (background) text.replace("(", "").replace(")", "") else text

        val words: List<RawWord> = if (hasRealTimings) {
            entry.words!!.mapNotNull {
                val text = clean(it.text).trim()
                if (text.isEmpty()) null
                else RawWord(
                    text = text,
                    startMs = (it.startTime * 1000).toLong(),
                    endMs = maxOf((it.startTime * 1000).toLong(), (it.endTime * 1000).toLong()),
                    trailingSpace = it.hasTrailingSpace
                )
            }
        } else {
            // Line sync only: one "word" spanning the whole line (no made-up word timing).
            val text = clean(entry.text).trim()
            if (text.isEmpty()) emptyList()
            else listOf(
                RawWord(text, entry.time, entry.time + (nextTime - entry.time).coerceIn(600L, 8000L), false)
            )
        }

        if (words.isEmpty()) {
            ends[index] = nextTime
            chunks.add(emptyList())
            return@forEachIndexed
        }

        if (hasRealTimings) {
            starts[index] = words.first().startMs
        }
        ends[index] = maxOf(words.last().endMs, starts[index])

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
            lineChunks.add(LineChunk(keyCounter++, sb.toString().trimEnd(), wordStart, wordEnd, wordTime, wordDur, wordLong, !hasRealTimings))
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

    // Long pauses (instrumental breaks) for the loader dots: from a moment after a line ends (or
    // right after the start) until the next line begins.
    val gaps = gapsOverride ?: ArrayList<LongArray>().also { list ->
        if (!background) {
            var previousEnd = -1L
            for (i in entries.indices) {
                if (chunks[i].isEmpty()) continue
                val from = if (previousEnd < 0) 300L else previousEnd + 800L
                if (starts[i] - from >= 3500L) list.add(longArrayOf(from, starts[i]))
                previousEnd = ends[i]
            }
        }
    }

    return ParsedLines(starts, ends, chunks, gaps)
}

private fun ParsedLines.gapAt(position: Long): LongArray? =
    gaps.firstOrNull { position >= it[0] && position < it[1] }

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

    while (index >= 0) {
        val lineChunks = chunks[index]
        if (lineChunks.isNotEmpty() && position <= ends[index] + LINE_LINGER_MS) {
            var chunkIndex = 0
            for (i in lineChunks.indices) {
                if (lineChunks[i].wordTimeMs[0] <= position) chunkIndex = i else break
            }
            val chunk = lineChunks[chunkIndex]
            var revealed = 0
            for (time in chunk.wordTimeMs) if (time <= position) revealed++ else break
            if (revealed > 0) {
                val last = chunk.wordCount - 1
                val done = position >= chunk.wordTimeMs[last] + chunk.wordDurMs[last]
                return LineCursor(index, chunkIndex, revealed, done)
            }
        }
        index--
    }
    return null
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
    modifier: Modifier = Modifier,
    ignorePreference: Boolean = false
) {
    val active = enabled && (ignorePreference || PlayerPreferences.lyricsPlayerLine)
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
            val allMain = entries.filter { !it.isBackground }.sortedBy { it.time }
            val (primaryEntries, secondaryEntries) = splitOverlappingMainLines(entries)
            val allMainGaps = if (secondaryEntries.isNotEmpty()) {
                buildLines(allMain, background = false).gaps
            } else {
                null
            }
            val main = buildLines(primaryEntries, background = false, gapsOverride = allMainGaps)
                .takeIf { lines -> lines.chunks.any { it.isNotEmpty() } }
                ?: return@withContext null
            val secondary = secondaryEntries
                .takeIf { it.isNotEmpty() }
                ?.let { buildLines(it, background = false) }
                ?.takeIf { lines -> lines.chunks.any { it.isNotEmpty() } }
            val background = buildLines(entries.filter { it.isBackground }.sortedBy { it.time }, background = true)
                .takeIf { lines -> lines.chunks.any { it.isNotEmpty() } }
            ParsedPair(main, secondary, background)
        }
    }

    AnimatedVisibility(
        visible = active && parsed != null,
        enter = fadeIn(tween(200)) + expandVertically(tween(150, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(200)) + shrinkVertically(tween(200, easing = FastOutSlowInEasing)),
        modifier = modifier
    ) {
        parsed?.let { pair ->
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                // The background-vocals row keeps its height for the whole song, so the player
                // layout never jumps when a background line starts or ends.
                val blur = PlayerPreferences.lyricsPlayerLineBlur
                val optimisedBlur = PlayerPreferences.lyricsPlayerLineOptimisedBlur
                val glowEnabled = PlayerPreferences.lyricsGlow
                val bounceEnabled = PlayerPreferences.lyricsBounce
                val endAlpha = if (blur) 0.4f else 0f
                if (pair.background != null) LyricsLane(
                    lines = pair.background,
                    startTime = startTime,
                    active = active,
                    mediaId = mediaId,
                    style = typography.xs.semiBold,
                    laneHeight = 24.dp,
                    laneAlpha = 0.7f,
                    ghostEndAlpha = endAlpha,
                    ghostVanishMs = 350, // blurred and dimmed briefly, then fades away
                    doneHoldMs = 350, // wait briefly before blurring/deactivating
                    blurEnabled = blur,
                    optimisedBlur = optimisedBlur,
                    showGapLoader = false,
                    glowEnabled = false,
                    bounceEnabled = false
                )
                var primaryVisible by remember(mediaId, pair.main) { mutableStateOf(false) }
                var secondaryVisible by remember(mediaId, pair.secondary) { mutableStateOf(false) }
                val bothVisible = secondaryVisible && primaryVisible
                val splitProgress by animateFloatAsState(
                    targetValue = if (bothVisible) 1f else 0f,
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                    label = "dualLineSplit"
                )
                val dualContainerHeight by animateDpAsState(
                    targetValue = if (secondaryVisible) 58.dp else 38.dp,
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                    label = "dualLineHeight"
                )
                val secondaryAlpha by animateFloatAsState(
                    targetValue = if (secondaryVisible) 1f else 0f,
                    animationSpec = tween(durationMillis = 200, easing = LinearEasing),
                    label = "secondaryAlpha"
                )
                val dualTextScale = 1f - 0.16f * splitProgress
                val splitOffsetPx = with(LocalDensity.current) { 13.dp.toPx() }

                Box(
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(dualContainerHeight)
                ) {
                    LyricsLane(
                        lines = pair.main,
                        startTime = startTime,
                        active = active,
                        mediaId = mediaId,
                        style = typography.m.semiBold,
                        laneHeight = 38.dp,
                        laneAlpha = 1f,
                        ghostEndAlpha = endAlpha,
                        ghostVanishMs = if (secondaryVisible) 0 else 1500,
                        doneHoldMs = 0,
                        blurEnabled = blur,
                        optimisedBlur = optimisedBlur,
                        showGapLoader = true,
                        glowEnabled = glowEnabled,
                        bounceEnabled = bounceEnabled,
                        fastVanish = secondaryVisible,
                        laneModifier = Modifier.graphicsLayer {
                            translationY = -splitOffsetPx * splitProgress
                            scaleX = dualTextScale
                            scaleY = dualTextScale
                        },
                        onActiveChanged = { primaryVisible = it }
                    )
                    if (pair.secondary != null) {
                        LyricsLane(
                            lines = pair.secondary,
                            startTime = startTime,
                            active = active,
                            mediaId = mediaId,
                            style = typography.m.semiBold,
                            laneHeight = 38.dp,
                            laneAlpha = 1f,
                            ghostEndAlpha = endAlpha,
                            ghostVanishMs = 0,
                            doneHoldMs = 0,
                            blurEnabled = blur,
                            optimisedBlur = optimisedBlur,
                            showGapLoader = false,
                            glowEnabled = glowEnabled,
                            bounceEnabled = bounceEnabled,
                            fastVanish = true,
                            laneModifier = Modifier.graphicsLayer {
                                translationY = splitOffsetPx * splitProgress
                                scaleX = dualTextScale
                                scaleY = dualTextScale
                                alpha = secondaryAlpha
                            },
                            onActiveChanged = { secondaryVisible = it }
                        )
                    }
                }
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
    ghostVanishMs: Int,
    doneHoldMs: Int,
    blurEnabled: Boolean,
    optimisedBlur: Boolean,
    showGapLoader: Boolean,
    glowEnabled: Boolean,
    bounceEnabled: Boolean,
    fastVanish: Boolean = false,
    laneModifier: Modifier = Modifier,
    onActiveChanged: ((Boolean) -> Unit)? = null
) {
    val binder = LocalPlayerServiceBinder.current
    val view = LocalView.current
    val density = LocalDensity.current
    val edgePad = with(density) { 24.dp.toPx() }
    val (colorPalette, _) = LocalAppearance.current

    var cursor by remember(mediaId, lines) { mutableStateOf<LineCursor?>(null) }
    var gap by remember(mediaId, lines) { mutableStateOf<LongArray?>(null) }
    var isPlaying by remember(binder, active) { mutableStateOf(binder?.player?.isPlaying == true) }

    // Poll the position coarsely. Between words nothing is recomposed or redrawn.
    LaunchedEffect(binder, lines, active, startTime) {
        val player = binder?.player
        if (!active || player == null) {
            cursor = null
            gap = null
            isPlaying = false
            return@LaunchedEffect
        }
        while (isActive) {
            val visible = view.isShown
            val playing = player.isPlaying
            if (isPlaying != playing) isPlaying = playing
            if (visible) {
                val position = player.currentPosition - startTime
                val next = lines.cursorAt(position)
                if (next != cursor) cursor = next
                val currentGap = if (showGapLoader) lines.gapAt(position) else null
                if (currentGap !== gap) gap = currentGap
            }
            delay(
                when {
                    !visible -> 1000L
                    playing -> 16L
                    else -> 80L
                }
            )
        }
    }

    val measurer = rememberTextMeasurer()
    val textColor = colorPalette.text.copy(alpha = laneAlpha)
    val dotColor = colorPalette.text

    val measureChunk = remember(style, measurer) {
        { chunk: LineChunk ->
            measurer.measure(
                text = chunk.text,
                style = style,
                overflow = TextOverflow.Visible,
                softWrap = false,
                maxLines = 1
            )
        }
    }

    var shown by remember(mediaId, lines) { mutableStateOf<LineChunk?>(null) }
    var ghost by remember(mediaId, lines) { mutableStateOf<GhostLine?>(null) }
    var revealed by remember(mediaId, lines) { mutableIntStateOf(0) }
    var widthPx by remember { mutableIntStateOf(0) }

    val offsetX = remember { Animatable(0f) }
    val activeScale = remember { Animatable(1.04f) }
    val reveal = remember { Animatable(1f) }
    val ghostProgress = remember { Animatable(1f) }
    val ghostFade = remember { Animatable(1f) }
    // Set by the draw pass once the CPU-blurred copy of the finished line is ready to show.
    val blurReady = remember { BooleanArray(1) }
    var ghostAnimFor by remember(mediaId, lines) { mutableStateOf<GhostLine?>(null) }
    val glow = remember { Animatable(0f) }
    var glowWord by remember(mediaId, lines) { mutableIntStateOf(-1) }
    // A long word keeps glowing (fading out slowly) after the next word has started.
    val glowOld = remember { Animatable(0f) }
    var glowOldWord by remember(mediaId, lines) { mutableIntStateOf(-1) }
    var glowOldTick by remember(mediaId, lines) { mutableIntStateOf(0) }
    val dots = remember { Animatable(0f) }
    val layerPaint = remember { Paint() }
    var animId by remember(mediaId, lines) { mutableIntStateOf(-1) }
    var positionedKey by remember(mediaId, lines) { mutableIntStateOf(-1) }
    var retired by remember(mediaId, lines) { mutableIntStateOf(-1) }
    val lastKey = remember { intArrayOf(-1) }

    // Where a finished line comes to rest: centred if it fits, otherwise showing its end.
    fun restingOffset(chunk: LineChunk): Float {
        if (widthPx <= 0) return offsetX.value
        val layout = measureChunk(chunk)
        val right = layout.wordRight(chunk, chunk.wordCount - 1)
        val usable = widthPx - 2 * edgePad
        return if (right <= usable) edgePad + (usable - right) / 2f
        else widthPx - edgePad - right
    }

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
            shown?.let { ghost = GhostLine(it, offsetX.value, restingOffset(it), 320, activeScale.value) }
            shown = chunk
        }
        revealed = c?.revealed ?: 0

        // As soon as the last word has been sung the line starts deactivating (blur + dim),
        // sized to fit in the gap before the next line instead of waiting for it. It also glides
        // to where a finished line rests, so long lines get to shift before they are blurred.
        if (chunk != null && c != null && c.done && shown?.key == chunk.key) {
            var room = chunk.nextStartMs - chunk.endMs
            // Background lines stay lit for doneHoldMs before blurring/deactivating.
            if (doneHoldMs > 0 && room > 0) {
                val hold = minOf(doneHoldMs.toLong(), room)
                delay(hold)
                room -= hold
            }
            val duration = when {
                fastVanish -> 220
                chunk.nextStartMs == Long.MAX_VALUE -> 850
                else -> room.coerceIn(240L, 850L).toInt()
            }
            ghost = GhostLine(chunk, offsetX.value, restingOffset(chunk), duration, activeScale.value)
            retired = chunk.key
            shown = null
        }
    }

    val currentLayout = remember(shown?.key, style) { shown?.let(measureChunk) }
    val ghostLayout = remember(ghost?.chunk?.key, style) { ghost?.let { measureChunk(it.chunk) } }

    LaunchedEffect(shown?.key, isPlaying) {
        val chunk = shown ?: return@LaunchedEffect
        val startMs = chunk.wordTimeMs[0]
        val endMs = chunk.endMs
        val totalMs = (endMs - startMs).coerceAtLeast(300L)
        val player = binder?.player
        val now = if (player != null) player.currentPosition - startTime else startMs
        val progress = ((now - startMs).toFloat() / totalMs).coerceIn(0f, 1f)
        val startScale = 1.04f - 0.06f * progress
        activeScale.snapTo(startScale)
        if (isPlaying) {
            val remainingMs = ((1f - progress) * totalMs).toInt().coerceAtLeast(1)
            activeScale.animateTo(0.98f, tween(remainingMs, easing = LinearEasing))
        }
    }

    // Scroll / re-centre as words arrive and wipe the newest word in.
    LaunchedEffect(shown?.key, revealed, widthPx, currentLayout, edgePad, isPlaying) {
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

        val player = binder?.player
        val now = if (player != null) player.currentPosition - startTime else chunk.wordTimeMs[0]

        if (chunk.lineSynced) {
            // Line-synced lyrics: the whole line is shown at once; long lines are scrolled
            // across over the length of the line instead.
            val lineMs = chunk.wordDurMs[0].coerceAtLeast(600L)
            val elapsed = (now - chunk.wordTimeMs[0]).coerceAtLeast(0L)
            coroutineScope {
                launch {
                    val lineFadeProgress = (elapsed.toFloat() / 250f).coerceIn(0f, 1f)
                    reveal.snapTo(if (isPlaying) 0f else lineFadeProgress)
                    animId = chunk.key * 4096
                    if (isPlaying) reveal.animateTo(1f, tween(250, easing = LinearEasing))
                }
                launch {
                    if (right <= usable) {
                        offsetX.snapTo(target)
                        positionedKey = chunk.key
                    } else {
                        val startX = edgePad
                        val endX = widthPx - edgePad - right
                        val scrollStart = (lineMs * 0.12f).toLong()
                        val scrollMs = (lineMs * 0.76f).toLong().coerceAtLeast(300L)
                        val done = ((elapsed - scrollStart).toFloat() / scrollMs).coerceIn(0f, 1f)
                        offsetX.snapTo(startX + (endX - startX) * done)
                        positionedKey = chunk.key
                        if (isPlaying) {
                            if (elapsed < scrollStart) delay(scrollStart - elapsed)
                            offsetX.animateTo(
                                endX,
                                tween(((1f - done) * scrollMs).toInt().coerceAtLeast(1), easing = LinearEasing)
                            )
                        }
                    }
                }
            }
            return@LaunchedEffect
        }

        val isLongWord = glowEnabled && chunk.wordLong[count - 1]
        // The wipe lasts as long as the word is sung. Starting it from the real position (not
        // from when we noticed the word) keeps it in sync despite the polling delay.
        val wordMs = chunk.wordDurMs[count - 1].coerceAtLeast(40L)
        val lag = now - chunk.wordTimeMs[count - 1]
        val startProgress = (lag.toFloat() / wordMs).coerceIn(0f, 0.95f)
        val remaining = (wordMs * (1f - startProgress)).toInt().coerceAtLeast(25)

        coroutineScope {
            launch {
                if (isNewLine || !isPlaying) {
                    offsetX.snapTo(target)
                    positionedKey = chunk.key
                } else {
                    positionedKey = chunk.key
                    offsetX.animateTo(
                        target,
                        spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            // Keep up with fast lyrics so the newest word is never clipped on the right edge.
                            stiffness = (180000f / wordMs.coerceIn(60L, 500L)).coerceIn(220f, 3000f)
                        )
                    )
                }
            }
            launch {
                reveal.snapTo(startProgress)
                animId = chunk.key * 4096 + (count - 1)
                if (isPlaying) reveal.animateTo(1f, tween(remaining, easing = LinearEasing))
            }
            launch {
                if (isNewLine) {
                    glow.snapTo(0f)
                    glowOld.snapTo(0f)
                    glowWord = -1
                    glowOldWord = -1
                }
                if (glowWord != count - 1) {
                    // Hand the previous word's glow to the slow fade-out layer.
                    if (glowWord >= 0 && glow.value > 0.01f) {
                        glowOldWord = glowWord
                        glowOld.snapTo(glow.value)
                        glowOldTick++
                    }
                    glow.snapTo(0f)
                    glowWord = if (isLongWord) count - 1 else -1
                }
                if (isLongWord && isPlaying) glow.animateTo(1f, tween(remaining, easing = FastOutSlowInEasing))
            }
        }
    }

    LaunchedEffect(glowOldTick) {
        if (glowOldTick > 0) glowOld.animateTo(0f, tween(1400, easing = FastOutSlowInEasing))
    }

    var ghostVisible by remember(mediaId, lines) { mutableStateOf(false) }

    LaunchedEffect(shown, ghostVisible) {
        onActiveChanged?.invoke(shown != null || ghostVisible)
    }

    LaunchedEffect(ghost) {
        val g = ghost
        if (g == null) {
            ghostVisible = false
            return@LaunchedEffect
        }
        ghostVisible = true
        ghostFade.snapTo(1f)
        ghostProgress.snapTo(0f)
        ghostAnimFor = g
        blurReady[0] = false
        if (blurEnabled && optimisedBlur && !fastVanish) {
            // Shrink and dim first. If the blurred copy is not ready by then, wait half-way (the
            // line is only slightly smaller) instead of finishing sharp and blurring afterwards.
            ghostProgress.animateTo(0.4f, tween((g.durMs * 0.4f).toInt().coerceAtLeast(1), easing = LinearEasing))
            var waited = 0
            while (!blurReady[0] && waited < 600) {
                delay(16)
                waited += 16
            }
            ghostProgress.animateTo(1f, tween((g.durMs * 0.6f).toInt().coerceAtLeast(1), easing = LinearEasing))
        } else {
            // Blur turned off, live GPU blur, or fast dual-line swap: animate smoothly over full duration.
            ghostProgress.animateTo(1f, tween(g.durMs, easing = LinearEasing))
        }
        // Fade away cleanly (immediately for fastVanish, or after ghostVanishMs).
        if (fastVanish || ghostVanishMs > 0) {
            if (!fastVanish && ghostVanishMs > 0) delay(ghostVanishMs.toLong())
            ghostFade.animateTo(
                0f,
                tween(if (fastVanish) 300 else 550, easing = LinearEasing)
            )
            ghostVisible = false
            ghost = null
        }
    }

    // Long pause: show the three-dot loader that fills up until the next line starts.
    LaunchedEffect(gap) {
        val g = gap
        if (g == null) {
            dots.snapTo(0f)
            return@LaunchedEffect
        }
        if (ghost != null) {
            ghostFade.animateTo(0f, tween(350, easing = LinearEasing))
            ghost = null
            ghostVisible = false
        }
        val player = binder?.player
        val total = (g[1] - g[0]).coerceAtLeast(1L)
        val elapsed = if (player != null) player.currentPosition - startTime - g[0] else 0L
        val start = (elapsed.toFloat() / total).coerceIn(0f, 1f)
        coroutineScope {
            // The previous line's blurred ghost makes way for the dots.
            launch { ghostFade.animateTo(0f, tween(350, easing = LinearEasing)) }
            launch {
                dots.snapTo(start)
                dots.animateTo(1f, tween(((1f - start) * total).toInt().coerceAtLeast(1), easing = LinearEasing))
            }
        }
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
        modifier = laneModifier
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
        Canvas(
            modifier = Modifier
                .matchParentSize()
                .let { mod ->
                    if (blurEnabled && !optimisedBlur) {
                        val own = ghostAnimFor === ghost
                        val p = if (own) ghostProgress.value else 0f
                        val radius = (3.5f * FastOutSlowInEasing.transform(p)).dp
                        if (radius > 0.dp) mod.blur(radius, BlurredEdgeTreatment.Unbounded) else mod
                    } else mod
                }
                .graphicsLayer {
                    val own = ghostAnimFor === ghost
                    val p = if (own) ghostProgress.value else 0f
                    val startScale = ghost?.fromScale ?: 0.98f
                    val s = startScale + (0.94f - startScale) * FastOutSlowInEasing.transform(p)
                    scaleX = s
                    scaleY = s
                    // Dims quickly (done by 40%) when blur is on; when blur is off, fade smoothly to 0.
                    val dimCurve = if (blurEnabled) {
                        FastOutSlowInEasing.transform((p / 0.4f).coerceIn(0f, 1f))
                    } else {
                        FastOutSlowInEasing.transform(p)
                    }
                    alpha = (1f - (1f - ghostEndAlpha) * dimCurve) *
                        (if (own) ghostFade.value else 1f)
                }
        ) {
            val g = ghost ?: return@Canvas
            val layout = ghostLayout ?: return@Canvas
            val p = if (ghostAnimFor === g) ghostProgress.value else 0f
            val top = (size.height - layout.size.height) / 2f
            // It glides from where it was to its resting place during the first part.
            val shift = FastOutSlowInEasing.transform((p / 0.6f).coerceIn(0f, 1f))
            val left = g.fromX + (g.toX - g.fromX) * shift
            val bounds = Rect(0f, 0f, size.width, size.height)

            // Long lines fade out at the lane edges here too (own layer + mask), so the blurred
            // copy never ends in a hard cut.
            if (overflowing) drawIntoCanvas { it.saveLayer(bounds, layerPaint) }
            translate(left = left, top = top) {
                if (blurEnabled && optimisedBlur) {
                    // Sharp text cross-fades into the cached blurred copy (no hard swap).
                    val mix = FastOutSlowInEasing.transform(((p - 0.4f) / 0.25f).coerceIn(0f, 1f))
                    val ready = with(blurCache) { drawBlurred(layout, textColor, blurPx, mix) }
                    if (ready) blurReady[0] = true
                    if (!ready || mix < 1f) {
                        drawText(layout, color = textColor, alpha = if (ready) 1f - mix else 1f)
                    }
                } else {
                    drawText(layout, color = textColor)
                }
            }
            if (overflowing) {
                drawRect(brush = edgeFade, blendMode = BlendMode.DstIn)
                drawIntoCanvas { it.restore() }
            }
        }

        // Current line: finished words are lit; the newest one is wiped in left to right with a
        // soft edge and nothing of the following word is ever drawn.
        Canvas(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    val s = activeScale.value
                    scaleX = s
                    scaleY = s
                }
        ) {
            val chunk = shown ?: return@Canvas
            val layout = currentLayout ?: return@Canvas
            if (widthPx <= 0 || positionedKey != chunk.key) return@Canvas
            val x = offsetX.value
            val top = (size.height - layout.size.height) / 2f

            if (chunk.lineSynced) {
                val fade = if (animId == chunk.key * 4096) reveal.value else 0f
                if (fade > 0f) drawText(layout, color = textColor, topLeft = Offset(x, top), alpha = fade)
                return@Canvas
            }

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

            // A long word that was just left behind keeps its glow while it fades out slowly.
            val gw = glowOldWord
            if (glowEnabled && gw in 0 until newest && glowOld.value > 0.01f) {
                val gl = x + layout.wordLeft(chunk, gw)
                val gr = x + layout.wordRight(chunk, gw)
                val k = glowOld.value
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
                val wordBounce = if (bounceEnabled && chunk.wordLong[newest]) {
                    1f + 0.12f * (4f * p * (1f - p))
                } else 1f

                scale(
                    scaleX = wordBounce,
                    scaleY = wordBounce,
                    pivot = Offset((newLeft + newRight) / 2f, size.height / 2f)
                ) {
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

        // Interlude loader: three dots that fill one after another across a long pause.
        if (gap != null) Canvas(modifier = Modifier.matchParentSize()) {
            val g = gap ?: return@Canvas
            val p = dots.value
            val total = (g[1] - g[0]).coerceAtLeast(1L).toFloat()
            // Shrink and fade over the last 400ms so the next line takes over cleanly.
            val tail = ((1f - p) * total / 400f).coerceIn(0f, 1f)
            val radius = 3.5.dp.toPx()
            val spacing = 16.dp.toPx()
            val cx = size.width / 2f
            val cy = size.height / 2f
            for (i in 0..2) {
                val fill = (p * 3f - i).coerceIn(0f, 1f)
                val alpha = (0.28f + 0.72f * fill) * tail
                val scale = (0.85f + 0.15f * fill) * (0.6f + 0.4f * tail)
                drawCircle(
                    color = dotColor.copy(alpha = dotColor.alpha * alpha),
                    radius = radius * scale,
                    center = Offset(cx + (i - 1) * spacing, cy)
                )
            }
        }
    }
}

private fun easeOut(t: Float): Float {
    val inv = 1f - t
    return 1f - inv * inv * inv
}
