/*
 * Copyright (C) 2026 twixxty
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package app.vitune.android.canvas

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Grabs the first frame of a (progressive MP4) canvas straight from the file, independent of the
 * player / TextureView, so the bottom blur can be built from the canvas even before it starts
 * playing. Returns null for HLS or when the frame can't be decoded; callers then fall back to the
 * live player sample.
 */
suspend fun fetchCanvasFirstFrame(url: String, maxSide: Int = 256): Bitmap? {
    if (url.isBlank() || url.contains("m3u8", ignoreCase = true)) return null
    return withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            if (url.startsWith("http", ignoreCase = true)) {
                retriever.setDataSource(
                    url,
                    mapOf(
                        "User-Agent" to
                            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                    )
                )
            } else {
                retriever.setDataSource(url)
            }
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            if (w <= 0 || h <= 0) return@withContext null
            val longest = maxOf(w, h).toFloat()
            val factor = minOf(1f, maxSide / longest)
            val tw = (w * factor).toInt().coerceAtLeast(2)
            val th = (h * factor).toInt().coerceAtLeast(2)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, tw, th)
            } else {
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?.let { Bitmap.createScaledBitmap(it, tw, th, true) }
            }
        } catch (t: Throwable) {
            Log.w("CanvasFirstFrame", "first frame unavailable", t)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
