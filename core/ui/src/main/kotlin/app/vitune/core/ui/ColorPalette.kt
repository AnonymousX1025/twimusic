package app.vitune.core.ui

import android.graphics.Bitmap
import android.os.Parcel
import android.os.Parcelable
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import kotlinx.parcelize.Parceler
import kotlinx.parcelize.Parcelize
import kotlinx.parcelize.WriteWith
import kotlin.ranges.contains

typealias ParcelableColor = @WriteWith<ColorParceler> Color
typealias ParcelableDp = @WriteWith<DpParceler> Dp

@Parcelize
@Immutable
data class ColorPalette(
    val background0: ParcelableColor,
    val background1: ParcelableColor,
    val background2: ParcelableColor,
    val accent: ParcelableColor,
    val onAccent: ParcelableColor,
    val red: ParcelableColor = Color(0xffbf4040),
    val blue: ParcelableColor = Color(0xff4472cf),
    val yellow: ParcelableColor = Color(0xfffff176),
    val text: ParcelableColor,
    val textSecondary: ParcelableColor,
    val textDisabled: ParcelableColor,
    val isDefault: Boolean,
    val isDark: Boolean
) : Parcelable

private val defaultAccentColor = Color(0xff3e44ce).hsl

val defaultLightPalette = ColorPalette(
    background0 = Color(0xfffdfdfe),
    background1 = Color(0xfff8f8fc),
    background2 = Color(0xffeaeaf5),
    text = Color(0xff212121),
    textSecondary = Color(0xff656566),
    textDisabled = Color(0xff9d9d9d),
    accent = defaultAccentColor.color,
    onAccent = Color.White,
    isDefault = true,
    isDark = false
)

val defaultDarkPalette = ColorPalette(
    background0 = Color(0xff0b131f),
    background1 = Color(0xff121d2c),
    background2 = Color(0xff1d2a3c),
    text = Color(0xfff0f3fa),
    textSecondary = Color(0xffa2b0c6),
    textDisabled = Color(0xff68768d),
    accent = Color(0xffa8c8ff),
    onAccent = Color(0xff00315c),
    isDefault = true,
    isDark = true
)

private fun lightColorPalette(accent: Hsl) = lightColorPalette(
    hue = accent.hue,
    saturation = accent.saturation
)

private fun lightColorPalette(hue: Float, saturation: Float) = ColorPalette(
    background0 = Color.hsl(
        hue = hue,
        saturation = saturation.coerceIn(0.12f, 0.30f),
        lightness = 0.96f
    ),
    background1 = Color.hsl(
        hue = hue,
        saturation = saturation.coerceIn(0.18f, 0.38f),
        lightness = 0.92f
    ),
    background2 = Color.hsl(
        hue = hue,
        saturation = saturation.coerceIn(0.24f, 0.48f),
        lightness = 0.86f
    ),
    text = Color.hsl(
        hue = hue,
        saturation = saturation.coerceAtMost(0.10f),
        lightness = 0.12f
    ),
    textSecondary = Color.hsl(
        hue = hue,
        saturation = saturation.coerceAtMost(0.25f),
        lightness = 0.38f
    ),
    textDisabled = Color.hsl(
        hue = hue,
        saturation = saturation.coerceAtMost(0.30f),
        lightness = 0.65f
    ),
    accent = Color.hsl(
        hue = hue,
        saturation = saturation.coerceIn(0.40f, 0.70f),
        lightness = 0.42f
    ),
    onAccent = Color.White,
    isDefault = false,
    isDark = false
)

private fun darkColorPalette(accent: Hsl, darkness: Darkness) = darkColorPalette(
    hue = accent.hue,
    saturation = accent.saturation,
    darkness = darkness
)

private fun darkColorPalette(
    hue: Float,
    saturation: Float,
    darkness: Darkness
) = ColorPalette(
    background0 = if (darkness == Darkness.Normal) Color.hsl(
        hue = hue,
        saturation = saturation.coerceIn(0.16f, 0.32f),
        lightness = 0.08f
    ) else Color.Black,
    background1 = if (darkness == Darkness.Normal) Color.hsl(
        hue = hue,
        saturation = saturation.coerceIn(0.20f, 0.38f),
        lightness = 0.12f
    ) else Color.Black,
    background2 = if (darkness == Darkness.Normal) Color.hsl(
        hue = hue,
        saturation = saturation.coerceIn(0.24f, 0.44f),
        lightness = 0.18f
    ) else Color.Black,
    text = Color.hsl(
        hue = hue,
        saturation = saturation.coerceAtMost(0.08f),
        lightness = 0.94f
    ),
    textSecondary = Color.hsl(
        hue = hue,
        saturation = saturation.coerceAtMost(0.20f),
        lightness = 0.70f
    ),
    textDisabled = Color.hsl(
        hue = hue,
        saturation = saturation.coerceAtMost(0.22f),
        lightness = 0.46f
    ),
    accent = Color.hsl(
        hue = hue,
        saturation = saturation.coerceIn(0.35f, 0.60f),
        lightness = if (darkness == Darkness.AMOLED) 0.72f else 0.78f
    ),
    onAccent = Color.hsl(
        hue = hue,
        saturation = saturation.coerceIn(0.40f, 0.80f),
        lightness = 0.14f
    ),
    isDefault = false,
    isDark = true
)

fun accentColorOf(
    source: ColorSource,
    isDark: Boolean,
    materialAccentColor: Color?,
    sampleBitmap: Bitmap?
) = when (source) {
    ColorSource.Default -> defaultAccentColor

    ColorSource.Dynamic -> sampleBitmap?.let { dynamicAccentColorOf(it, isDark) }
        ?: materialAccentColor?.hsl ?: defaultAccentColor

    ColorSource.MaterialYou -> materialAccentColor?.hsl ?: defaultAccentColor
}

private val dynamicColorCache = LruCache<Int, Hsl>(24)

fun dynamicAccentColorOf(
    bitmap: Bitmap,
    isDark: Boolean
): Hsl? {
    val cacheKey = bitmap.hashCode() * 31 + if (isDark) 1 else 0
    dynamicColorCache.get(cacheKey)?.let { return it }

    val quantizeBitmap = if (bitmap.width > 64 || bitmap.height > 64) {
        Bitmap.createScaledBitmap(bitmap, 64, 64, false)
    } else {
        bitmap
    }

    try {
        val palette = Palette
            .from(quantizeBitmap)
            .maximumColorCount(8)
            .let {
                if (isDark) it.addFilter { _, hsl -> hsl[0] !in 36f..100f } else it
            }
            .generate()

        val hsl = if (isDark) {
            palette.dominantSwatch ?: Palette
                .from(quantizeBitmap)
                .maximumColorCount(8)
                .generate()
                .dominantSwatch
        } else {
            palette.dominantSwatch
        }?.hsl ?: return null

        val arr = if (hsl[1] < 0.08)
            palette.swatches
                .map(Palette.Swatch::getHsl)
                .sortedByDescending(FloatArray::component2)
                .find { it[1] != 0f }
                ?: hsl
        else hsl

        val result = arr.hsl
        dynamicColorCache.put(cacheKey, result)
        return result
    } finally {
        if (quantizeBitmap != bitmap) {
            quantizeBitmap.recycle()
        }
    }
}

fun ColorPalette.amoled() = if (isDark) {
    val (hue, saturation) = accent.hsl

    copy(
        background0 = Color.hsl(
            hue = hue,
            saturation = saturation.coerceAtMost(0.1f),
            lightness = 0.10f
        ),
        background1 = Color.hsl(
            hue = hue,
            saturation = saturation.coerceAtMost(0.3f),
            lightness = 0.15f
        ),
        background2 = Color.hsl(
            hue = hue,
            saturation = saturation.coerceAtMost(0.4f),
            lightness = 0.2f
        )
    )
} else this

private fun monochromeColorPalette(isDark: Boolean, darkness: Darkness): ColorPalette =
    if (isDark) ColorPalette(
        background0 = if (darkness == Darkness.Normal) Color(0xff101010) else Color.Black,
        background1 = if (darkness == Darkness.Normal) Color(0xff181818) else Color.Black,
        background2 = if (darkness == Darkness.Normal) Color(0xff242424) else Color.Black,
        text = Color(0xfff4f4f4),
        textSecondary = Color(0xffb0b0b0),
        textDisabled = Color(0xff6e6e6e),
        accent = if (darkness == Darkness.AMOLED) Color(0xffc8c8c8) else Color(0xffd8d8d8),
        onAccent = Color(0xff141414),
        isDefault = false,
        isDark = true
    ) else ColorPalette(
        background0 = Color(0xfffafafa),
        background1 = Color(0xfff0f0f0),
        background2 = Color(0xffe2e2e2),
        text = Color(0xff141414),
        textSecondary = Color(0xff5a5a5a),
        textDisabled = Color(0xff9e9e9e),
        accent = Color(0xff303030),
        onAccent = Color.White,
        isDefault = false,
        isDark = false
    )

private val monochromeBitmapCache = LruCache<Int, Boolean>(24)

private fun isMonochromeBitmap(bitmap: Bitmap): Boolean {
    if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return false
    val key = bitmap.hashCode()
    monochromeBitmapCache.get(key)?.let { return it }

    val size = 32
    val scaled = if (bitmap.width > size || bitmap.height > size) {
        Bitmap.createScaledBitmap(bitmap, size, size, false)
    } else {
        bitmap
    }
    return try {
        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        var coloredPixels = 0
        var visiblePixels = 0
        for (pixel in pixels) {
            val a = (pixel ushr 24) and 0xff
            if (a < 32) continue
            visiblePixels++
            val r = (pixel ushr 16) and 0xff
            val g = (pixel ushr 8) and 0xff
            val b = pixel and 0xff
            val maxChannel = maxOf(r, g, b)
            val minChannel = minOf(r, g, b)
            if (maxChannel - minChannel > 20) {
                coloredPixels++
            }
        }
        val isMono = visiblePixels > 0 && (coloredPixels.toFloat() / visiblePixels.toFloat()) < 0.03f
        monochromeBitmapCache.put(key, isMono)
        isMono
    } catch (_: Throwable) {
        false
    } finally {
        if (scaled != bitmap) {
            scaled.recycle()
        }
    }
}

fun colorPaletteOf(
    source: ColorSource,
    darkness: Darkness,
    isDark: Boolean,
    materialAccentColor: Color?,
    sampleBitmap: Bitmap?,
    monochrome: Boolean = false
): ColorPalette {
    if (monochrome || (source == ColorSource.Dynamic && sampleBitmap != null && isMonochromeBitmap(sampleBitmap))) {
        return monochromeColorPalette(isDark = isDark, darkness = darkness)
    }

    val accentColor = accentColorOf(
        source = source,
        isDark = isDark,
        materialAccentColor = materialAccentColor,
        sampleBitmap = sampleBitmap
    )

    return (if (isDark) darkColorPalette(accentColor, darkness) else lightColorPalette(accentColor))
        .copy(isDefault = accentColor == defaultAccentColor)
}

inline val ColorPalette.isPureBlack get() = background0 == Color.Black
inline val ColorPalette.collapsedPlayerProgressBar
    get() = if (isPureBlack) defaultDarkPalette.background0 else background2
inline val ColorPalette.favoritesIcon get() = if (isDefault) red else accent
inline val ColorPalette.shimmer get() = if (isDefault) Color(0xff838383) else accent
inline val ColorPalette.surface get() = if (isPureBlack) Color(0xff272727) else background2

@Suppress("UnusedReceiverParameter")
inline val ColorPalette.overlay get() = Color.Black.copy(alpha = 0.75f)

@Suppress("UnusedReceiverParameter")
inline val ColorPalette.onOverlay get() = defaultDarkPalette.text

@Suppress("UnusedReceiverParameter")
inline val ColorPalette.onOverlayShimmer get() = defaultDarkPalette.shimmer

object ColorParceler : Parceler<Color> {
    override fun Color.write(parcel: Parcel, flags: Int) = parcel.writeLong(value.toLong())
    override fun create(parcel: Parcel) = Color(parcel.readLong().toULong())
}

object DpParceler : Parceler<Dp> {
    override fun Dp.write(parcel: Parcel, flags: Int) = parcel.writeFloat(value)
    override fun create(parcel: Parcel) = parcel.readFloat().dp
}
