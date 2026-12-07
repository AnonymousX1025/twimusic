package com.mocharealm.accompanist.lyrics.ui.internal.rendering

import android.os.Build
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.text.TextLayoutInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.mocharealm.accompanist.lyrics.ui.internal.diagnostics.traceLyrics
import com.mocharealm.accompanist.lyrics.ui.preparation.PreparedLine
import com.mocharealm.accompanist.lyrics.ui.preparation.PreparedRow
import com.mocharealm.accompanist.lyrics.ui.profile.DefaultLyricsProfiles
import com.mocharealm.accompanist.lyrics.ui.profile.LyricsProfile
import com.mocharealm.accompanist.lyrics.ui.profile.ProfileTextUnit
import com.mocharealm.accompanist.lyrics.ui.internal.effects.LEGACY_BLUR_STEP_PX
import com.mocharealm.accompanist.lyrics.ui.internal.effects.blurAtlasRegion
import com.mocharealm.accompanist.lyrics.ui.internal.effects.tileBlurActive
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Fixed-origin raster tiles are prepared off the UI thread as lines enter the working set. */
internal class PreparedRowLayers(
    density: Density,
    layoutDirection: LayoutDirection,
    row: PreparedRow,
    color: Color,
    paints: RowPaints,
    tileCache: DisplayUnitRasterCache? = null,
) {
    private val atlas = TextAtlas(density, layoutDirection, tileCache)
    val runs =
        Array(row.runs.size) { runIndex ->
            val run = row.runs[runIndex]
            Array(run.groups.size) { groupIndex ->
                val group = run.groups[groupIndex]
                val combined =
                    group.staticText?.let { text -> atlas.text(run.profile, text, color) }
                GroupLayers(
                    combined,
                    Array(group.units.size) { unitIndex ->
                        val unit = group.units[unitIndex]
                        UnitLayers(
                            if (unit.text === group.staticText && combined != null) combined
                            else atlas.text(run.profile, unit.text, color),
                            group.effects.glow,
                            unit.phonetic?.let { layout ->
                                atlas.cached(
                                    PhoneticRasterKey(layout.layoutInput, paints.phoneticColor),
                                    layout.size.width.toFloat(),
                                    layout.size.height,
                                    2,
                                ) {
                                    drawText(layout, paints.phoneticColor)
                                }
                            },
                        )
                    },
                )
            }
        }

    val hasGlow = runs.any { run -> run.any { it.hasGlow } }
    val hasPhonetics =
        runs.any { run -> run.any { group -> group.units.any { it.phonetic != null } } }

    init {
        atlas.finish()
    }

    internal val pageCount
        get() = atlas.pageCount

    internal val pages: List<ImageBitmap>
        get() = buildSet {
            for (run in runs) for (group in run) {
                group.combined?.let { add(it.image) }
                for (unit in group.units) {
                    add(unit.text.image)
                    unit.phonetic?.let { add(it.image) }
                }
            }
        }.toList()
}

internal class GroupLayers(val combined: TextLayer?, val units: Array<UnitLayers>) {
    val hasGlow = units.any { it.glow }
}

internal class UnitLayers(val text: TextLayer, val glow: Boolean, val phonetic: TextLayer?)

/**
 * Only records references to already-rasterized pixels; never calls profiles or rasterizes text.
 * Layers are allocated on first animated use, rather than for every unit as a row enters the cache.
 */
internal class RowGlowLayers(
    private val scope: CacheDrawScope,
    private val raster: PreparedRowLayers,
) {
    private val glowLayers =
        Array(raster.runs.size) { r ->
            Array(raster.runs[r].size) { g ->
                arrayOfNulls<GraphicsLayer>(raster.runs[r][g].units.size)
            }
        }
    fun glow(runIndex: Int, groupIndex: Int, unitIndex: Int): GraphicsLayer? {
        val unit = raster.runs[runIndex][groupIndex].units[unitIndex]
        if (!unit.glow) return null
        return glowLayers[runIndex][groupIndex][unitIndex]
            ?: createLayer(unit.text, offscreen = true).also {
                glowLayers[runIndex][groupIndex][unitIndex] = it
            }
    }

    private fun createLayer(tile: TextLayer, offscreen: Boolean): GraphicsLayer =
        scope.obtainGraphicsLayer().apply {
            if (offscreen) compositingStrategy = CompositingStrategy.Offscreen
            record(scope, scope.layoutDirection, tile.dimensions) {
                translate(tile.padding.toFloat(), tile.padding.toFloat()) { with(tile) { draw() } }
            }
        }
}

internal fun DrawScope.drawUnit(
    unit: UnitLayers,
    glow: GraphicsLayer?,
    shadowIndex: Int,
    opacity: Float,
    paints: RowPaints,
) {
    if (shadowIndex > 0 && glow != null) {
        glow.renderEffect = paints.blurEffects[shadowIndex]
        glow.alpha = opacity * 0.4f * shadowIndex / 64f
        translate(-unit.text.padding.toFloat(), -unit.text.padding.toFloat()) { drawLayer(glow) }
    }
    with(unit.text) { draw(opacity) }
}

internal class TextLayer(val source: IntOffset, val dimensions: IntSize, val padding: Int) {
    lateinit var image: ImageBitmap
    private val destination = IntOffset(-padding, -padding)
    private val paint = Paint().apply { filterQuality = FilterQuality.Low }

    /** Blurred copies by blur bucket, built on first use. Only used before Android 12. */
    private var blurredCopies: HashMap<Int, ImageBitmap>? = null

    private val pendingBuckets = HashSet<Int>()

    private fun blurredCopy(blurPx: Float): ImageBitmap? {
        // Tiles only reserve [padding] pixels for the blur to spill into, so cap the radius.
        val sigma = minOf(blurPx, maxOf(2f, padding * 0.6f))
        val bucket = (sigma / LEGACY_BLUR_STEP_PX).roundToInt().coerceAtLeast(1)
        val copies = blurredCopies ?: HashMap<Int, ImageBitmap>().also { blurredCopies = it }
        copies[bucket]?.let { return it }
        // Never blur on the main thread (it stalls frames for 30-60ms): compute on a worker and
        // draw the sharp tile until the result lands, then invalidate draws via a tick.
        if (pendingBuckets.add(bucket)) {
            val atlas = image.asAndroidBitmap()
            val sx = source.x
            val sy = source.y
            val w = dimensions.width
            val h = dimensions.height
            BlurWorker.executor.execute {
                val result =
                    runCatching {
                        blurAtlasRegion(atlas, sx, sy, w, h, bucket * LEGACY_BLUR_STEP_PX)
                    }.getOrNull()
                BlurWorker.mainHandler.post {
                    pendingBuckets.remove(bucket)
                    if (result != null) {
                        // Drop the step furthest from this one, never everything: clearing the map
                        // made every line fall back to its sharp tile and flash.
                        while (copies.size >= MAX_BLURRED_COPIES) {
                            copies.remove(copies.keys.maxBy { kotlin.math.abs(it - bucket) })
                        }
                        copies[bucket] = result.asImageBitmap()
                        BlurWorker.tick.intValue++
                    }
                }
            }
        }
        // Until the exact step is ready keep showing the closest blurred copy. Falling back to the
        // sharp tile made a line pop unblurred and then blur again whenever its radius moved to a
        // new step (for example when focus moves to the next line).
        return copies.entries.minByOrNull { kotlin.math.abs(it.key - bucket) }?.value
    }

    fun DrawScope.draw(alpha: Float = 1f, blurPx: Float = 0f) {
        paint.alpha = alpha
        BlurWorker.tick.intValue
        if (blurPx >= LEGACY_BLUR_STEP_PX / 2f && tileBlurActive()) {
            val blurred = blurredCopy(blurPx)
            if (blurred != null) {
                drawContext.canvas.drawImageRect(
                    blurred,
                    IntOffset.Zero,
                    IntSize(blurred.width, blurred.height),
                    destination,
                    dimensions,
                    paint,
                )
                return
            }
        }
        drawContext.canvas.drawImageRect(image, source, dimensions, destination, dimensions, paint)
    }
}

/** Reuses display-unit tiles across rows while keeping shared texture pages under a byte budget. */
internal class DisplayUnitRasterCache(private val maxBytes: Long = 8L * 1024 * 1024) {
    private class PageEntry(val bytes: Long) {
        val keys = mutableSetOf<Any>()
    }

    private val tiles = mutableMapOf<Any, TextLayer>()
    private val pages = mutableMapOf<ImageBitmap, PageEntry>()
    private val pageOrder = mutableListOf<ImageBitmap>()
    private var bytes = 0L

    fun get(key: Any): TextLayer? {
        val tile = tiles[key] ?: return null
        return traceLyrics("Lyrics.displayUnitCacheHit") {
            touch(tile.image)
            tile
        }
    }

    fun add(entries: List<Pair<Any, TextLayer>>) {
        for ((key, tile) in entries) {
            val page = tile.image
            val pageEntry =
                pages.getOrPut(page) {
                    val entry = PageEntry(page.width.toLong() * page.height * 4L)
                    bytes += entry.bytes
                    entry
                }
            tiles.put(key, tile)?.let { old -> pages[old.image]?.keys?.remove(key) }
            pageEntry.keys.add(key)
            touch(page)
        }
        trim()
    }

    private fun touch(page: ImageBitmap) {
        pageOrder.remove(page)
        pageOrder.add(page)
    }

    private fun trim() {
        while (bytes > maxBytes && pageOrder.isNotEmpty()) {
            val page = pageOrder.removeAt(0)
            val entry = pages.remove(page) ?: continue
            bytes -= entry.bytes
            for (key in entry.keys) tiles.remove(key)
        }
    }
}

private data class DefaultTextRasterKey(
    val profile: LyricsProfile,
    val layout: TextLayoutInput,
    val left: Float,
    val right: Float,
    val sourceRange: TextRange?,
    val color: Color,
    val shadow: Shadow,
)

private data class PhoneticRasterKey(val layout: TextLayoutInput, val color: Color)

private fun rasterKey(
    profile: LyricsProfile,
    unit: ProfileTextUnit,
    color: Color,
    shadow: Shadow,
): Any? =
    if (DefaultLyricsProfiles.any { it === profile })
        DefaultTextRasterKey(
            profile,
            unit.layout.layoutInput,
            unit.left,
            unit.right,
            unit.sourceRange,
            color,
            shadow,
        )
    else null

/** Shelf packing is performed once during raster preparation, with bounded page dimensions. */
private class TextAtlas(
    private val density: Density,
    private val layoutDirection: LayoutDirection,
    private val tileCache: DisplayUnitRasterCache?,
) {
    private class Entry(
        val tile: TextLayer,
        val padding: Int,
        val cacheKey: Any?,
        val draw: DrawScope.() -> Unit,
    )

    private val entries = mutableListOf<Entry>()
    private val pendingTiles = mutableMapOf<Any, TextLayer>()
    private var x = 0
    private var y = 0
    private var shelfHeight = 0
    private var width = 0
    var pageCount = 0
        private set
    val pages = mutableListOf<ImageBitmap>()

    fun text(
        profile: LyricsProfile,
        text: ProfileTextUnit,
        color: Color,
        shadow: Shadow = Shadow.None,
    ): TextLayer {
        val key = rasterKey(profile, text, color, shadow)
        return if (key == null)
            add(text.width, kotlin.math.ceil(text.height).toInt(), 32) {
                with(profile) { draw(text, color, shadow) }
            }
        else
            cached(key, text.width, kotlin.math.ceil(text.height).toInt(), 32) {
                with(profile) { draw(text, color, shadow) }
            }
    }

    fun cached(
        key: Any,
        textWidth: Float,
        height: Int,
        padding: Int,
        draw: DrawScope.() -> Unit,
    ): TextLayer {
        tileCache?.get(key)?.let { return it }
        pendingTiles[key]?.let { return it }
        return add(textWidth, height, padding, key, draw)
    }

    fun add(
        textWidth: Float,
        height: Int,
        padding: Int,
        cacheKey: Any? = null,
        draw: DrawScope.() -> Unit,
    ): TextLayer {
        val size =
            IntSize(
                ceil(textWidth).toInt().coerceAtLeast(1) + 2 * padding,
                height.coerceAtLeast(1) + 2 * padding,
            )
        if (x > 0 && x + size.width > 2048) {
            y += shelfHeight
            x = 0
            shelfHeight = 0
        }
        if (y + size.height > 2048 && entries.isNotEmpty()) finish()
        val tile = TextLayer(IntOffset(x, y), size, padding)
        entries.add(Entry(tile, padding, cacheKey, draw))
        if (cacheKey != null) pendingTiles[cacheKey] = tile
        x += size.width
        width = maxOf(width, x)
        shelfHeight = maxOf(shelfHeight, size.height)
        return tile
    }

    fun finish() {
        if (entries.isEmpty()) return
        val image = ImageBitmap(width, y + shelfHeight)
        CanvasDrawScope().draw(
            density,
            layoutDirection,
            Canvas(image),
            Size(width.toFloat(), (y + shelfHeight).toFloat()),
        ) {
            for (entry in entries) {
                val tile = entry.tile
                tile.image = image
                clipRect(
                    tile.source.x.toFloat(),
                    tile.source.y.toFloat(),
                    (tile.source.x + tile.dimensions.width).toFloat(),
                    (tile.source.y + tile.dimensions.height).toFloat(),
                ) {
                    translate(
                        (tile.source.x + entry.padding).toFloat(),
                        (tile.source.y + entry.padding).toFloat(),
                        entry.draw,
                    )
                }
            }
        }
        // Upload near the viewport, not while rasterizing every line in the song.
        // Warming the entire song here evicts useful textures before they are drawn.
        pages.add(image)
        pageCount++
        tileCache?.add(
            entries.mapNotNull { entry ->
                entry.cacheKey?.let { it to entry.tile }
            }
        )
        entries.clear()
        pendingTiles.clear()
        x = 0
        y = 0
        shelfHeight = 0
        width = 0
    }
}

internal class PreparedLineRaster(
    val rows: List<PreparedRowLayers>,
) {
    val pages: List<ImageBitmap> = rows.flatMap { it.pages }.distinct()
    val byteCount: Long = pages.sumOf { it.width.toLong() * it.height * 4L }
}

/** Caller prepares off the UI thread and publishes the complete line only after all pages exist. */
internal fun prepareLineRaster(
    line: PreparedLine,
    color: Color,
    density: Density,
    direction: LayoutDirection,
    tileCache: DisplayUnitRasterCache? = null,
): PreparedLineRaster {
    val paints = RowPaints(color)
    return PreparedLineRaster(
        line.rows.map { PreparedRowLayers(density, direction, it, color, paints, tileCache) },
    )
}

private const val MAX_BLURRED_COPIES = 6

/** Transparent margin around a caption raster so the blur can spill past the glyph edges. */
private const val CAPTION_BLUR_PAD = 24

/**
 * Pre-blurred raster of one caption (translation or pronunciation line) for the optimised blur
 * path. Main lyric text is drawn from blurred atlas tiles, but captions are drawn as live text and
 * so stayed sharp. The caption is rendered once into a software bitmap and blurred on the shared
 * worker, exactly like the tiles, and the closest finished blur step is shown while a new one is
 * computed so the caption never pops back to sharp.
 */
internal class CaptionBlurCache {
    private var layoutRef: TextLayoutResult? = null
    private var colorRef: Color = Color.Unspecified
    private var source: ImageBitmap? = null
    private var copies = HashMap<Int, ImageBitmap>()
    private val pending = HashSet<Int>()
    private var generation = 0
    private val paint = Paint().apply { filterQuality = FilterQuality.Low }

    /** Draws the blurred caption and returns true, or false if none is available yet. */
    fun DrawScope.drawBlurred(
        layout: TextLayoutResult,
        color: Color,
        blurPx: Float,
        alpha: Float = 1f
    ): Boolean {
        BlurWorker.tick.intValue
        if (layoutRef !== layout || colorRef != color) {
            layoutRef = layout
            colorRef = color
            source = null
            copies = HashMap()
            pending.clear()
            generation++
        }
        val width = layout.size.width + 2 * CAPTION_BLUR_PAD
        val height = layout.size.height + 2 * CAPTION_BLUR_PAD
        if (layout.size.width <= 0 || layout.size.height <= 0) return false
        val sigma = minOf(blurPx, CAPTION_BLUR_PAD * 0.6f)
        val bucket = (sigma / LEGACY_BLUR_STEP_PX).roundToInt().coerceAtLeast(1)
        if (copies[bucket] == null && pending.add(bucket)) {
            val image =
                source
                    ?: ImageBitmap(width, height).also { target ->
                        CanvasDrawScope()
                            .draw(this, layoutDirection, Canvas(target), Size(width.toFloat(), height.toFloat())) {
                                translate(CAPTION_BLUR_PAD.toFloat(), CAPTION_BLUR_PAD.toFloat()) {
                                    drawText(layout, color)
                                }
                            }
                        source = target
                    }
            val atlas = image.asAndroidBitmap()
            val scheduledFor = generation
            val target = copies
            BlurWorker.executor.execute {
                val result =
                    runCatching {
                        blurAtlasRegion(atlas, 0, 0, width, height, bucket * LEGACY_BLUR_STEP_PX)
                    }.getOrNull()
                BlurWorker.mainHandler.post {
                    if (scheduledFor != generation) return@post
                    pending.remove(bucket)
                    if (result != null) {
                        while (target.size >= MAX_BLURRED_COPIES) {
                            target.remove(target.keys.maxBy { kotlin.math.abs(it - bucket) })
                        }
                        target[bucket] = result.asImageBitmap()
                        BlurWorker.tick.intValue++
                    }
                }
            }
        }
        val blurred =
            copies[bucket] ?: copies.entries.minByOrNull { kotlin.math.abs(it.key - bucket) }?.value
                ?: return false
        paint.alpha = alpha
        if (alpha > 0f) drawContext.canvas.drawImageRect(
            blurred,
            IntOffset.Zero,
            IntSize(blurred.width, blurred.height),
            IntOffset(-CAPTION_BLUR_PAD, -CAPTION_BLUR_PAD),
            IntSize(width, height),
            paint,
        )
        return true
    }
}

private object BlurWorker {
    val executor: java.util.concurrent.ExecutorService =
        java.util.concurrent.Executors.newSingleThreadExecutor { r ->
            Thread(r, "lyrics-blur").apply { priority = Thread.MIN_PRIORITY + 1; isDaemon = true }
        }
    val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    val tick = androidx.compose.runtime.mutableIntStateOf(0)
}
