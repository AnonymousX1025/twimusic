package app.vitune.android.lyrics

import android.content.Context
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.WatchEndpoint
import app.vitune.android.preferences.LyricsPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object YouTubeLyricsProvider : LyricsProvider {
    override val name = "YouTube Music"

    override fun isEnabled(context: Context): Boolean = LyricsPreferences.enableYouTube

    override suspend fun getLyrics(
        context: Context,
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val nextResult = YouTube.next(WatchEndpoint(videoId = id)).getOrThrow()
            val (text, credit) = YouTube
                .lyricsWithCredit(
                    endpoint = nextResult.lyricsEndpoint
                        ?: throw IllegalStateException("Lyrics endpoint not found"),
                ).getOrThrow() ?: throw IllegalStateException("Lyrics unavailable")
            val sourceName = credit
                ?.removePrefix("Source:")
                ?.removePrefix("Lyrics provided by")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            val resultText = if (sourceName != null) {
                "[x-provider:${sourceName.replace("]", ")")}]\n$text"
            } else {
                text
            }
            Result.success(resultText)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(e)
        }
    }
}
