/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package app.vitune.android.lyrics

import com.mocharealm.accompanist.lyrics.core.model.ISyncedLine
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import app.vitune.android.preferences.PlayerPreferences
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeSyllable
import com.mocharealm.accompanist.lyrics.core.model.karaoke.PhoneticSegment
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine
import kotlinx.coroutines.flow.MutableStateFlow

data class WordTimestamp(
    val text: String,
    val startTime: Double,
    val endTime: Double,
    val hasTrailingSpace: Boolean = true
)

data class LyricsEntry(
    val time: Long,
    val text: String,
    val words: List<WordTimestamp>? = null,
    val romanizedTextFlow: MutableStateFlow<String?> = MutableStateFlow(null),
    val wordRomanizationsFlow: MutableStateFlow<List<String?>?> = MutableStateFlow(null),
    val translatedTextFlow: MutableStateFlow<String?> = MutableStateFlow(null),
    val agent: String? = null,
    val isBackground: Boolean = false
) : Comparable<LyricsEntry> {
    val translation: String?
        get() = translatedTextFlow.value

    override fun compareTo(other: LyricsEntry): Int = (time - other.time).toInt()

    companion object {
        val HEAD_LYRICS_ENTRY = LyricsEntry(0L, "")
    }
}

/**
 * The user's alignment setting wins: Right and Center apply to every line. With Left (the default)
 * duets keep their layout: providers tag the second singer as v2 (the parsers normalise other ids
 * to v1/v2) and that singer's lines sit on the right like in Apple Music, while everything else,
 * including single-singer songs that carry no agent at all, stays on the left.
 */
private fun LyricsEntry.alignmentFor(position: PlayerPreferences.LyricsTextPosition) =
    when (position) {
        PlayerPreferences.LyricsTextPosition.Center -> KaraokeAlignment.Center
        PlayerPreferences.LyricsTextPosition.Right -> KaraokeAlignment.End
        PlayerPreferences.LyricsTextPosition.Left ->
            if (!isBackground && agent?.trim().equals("v2", ignoreCase = true)) KaraokeAlignment.End
            else KaraokeAlignment.Start
    }

fun List<LyricsEntry>.toSyncedLyrics(
    title: String = "",
    textPosition: PlayerPreferences.LyricsTextPosition = PlayerPreferences.LyricsTextPosition.Left
): SyncedLyrics {
    if (isEmpty()) return SyncedLyrics(emptyList(), title = title)

    val lines = mutableListOf<ISyncedLine>()
    val n = size
    for (i in 0 until n) {
        val entry = this[i]
        val startMs = entry.time.toInt()
        val nextStartMs = if (i + 1 < n) this[i + 1].time.toInt() else startMs + 6000
        val endMs = if (entry.words.isNullOrEmpty()) {
            maxOf(startMs + 1000, minOf(nextStartMs, startMs + 8000))
        } else {
            val lastWordEnd = (entry.words.last().endTime * 1000).toInt()
            maxOf(startMs + 500, maxOf(lastWordEnd, minOf(nextStartMs, lastWordEnd + 2000)))
        }

        val trans = entry.translatedTextFlow.value?.takeIf { it.isNotBlank() }
        val phonetic = entry.romanizedTextFlow.value?.takeIf { it.isNotBlank() }
        val wordPhonetics = entry.wordRomanizationsFlow.value
            ?.takeIf { it.size == entry.words?.size }

        if (entry.words.isNullOrEmpty()) {
            lines.add(
                SyncedLine(
                    content = entry.text,
                    translation = trans,
                    start = startMs,
                    end = endMs,
                    phonetic = phonetic,
                    alignment = entry.alignmentFor(textPosition),
                )
            )
        } else {
            val syllables = entry.words.map { word ->
                val wordStart = (word.startTime * 1000).toInt()
                KaraokeSyllable(
                    content = word.text + if (word.hasTrailingSpace) " " else "",
                    start = wordStart,
                    // Some providers return words whose end is before their start (fast rap
                    // sections, e.g. "We Don't Talk About Bruno"). KaraokeSyllable requires
                    // end >= start and crashed the whole screen, so clamp bad timings.
                    end = maxOf(wordStart, (word.endTime * 1000).toInt()),
                )
            }
            // Romanization is its own caption line with its own timing: each romanized word fills
            // across its own width as its source word is sung, rather than being pinned under (and
            // highlighted at the width of) the original word.
            var phoneticSegments: List<PhoneticSegment>? = null
            if (wordPhonetics != null) {
                val built = ArrayList<PhoneticSegment>(syllables.size)
                for (index in syllables.indices) {
                    val text = (wordPhonetics.getOrNull(index)?.takeIf { it.isNotBlank() }
                        ?: entry.words[index].text).trim()
                    if (text.none { it.isLetterOrDigit() }) continue
                    built.add(PhoneticSegment(text, syllables[index].start, syllables[index].end))
                }
                if (built.isNotEmpty()) phoneticSegments = built
            }
            val linePhonetic = phoneticSegments?.joinToString(" ") { it.text } ?: phonetic
            if (entry.isBackground) {
                lines.add(
                    KaraokeLine.AccompanimentKaraokeLine(
                        syllables = syllables,
                        translation = trans,
                        alignment =
                            if (textPosition == PlayerPreferences.LyricsTextPosition.Center) KaraokeAlignment.Center
                            else KaraokeAlignment.End,
                        start = startMs,
                        end = endMs,
                        phonetic = linePhonetic,
                        phoneticSegments = phoneticSegments,
                    )
                )
            } else {
                lines.add(
                    KaraokeLine.MainKaraokeLine(
                        syllables = syllables,
                        translation = trans,
                        alignment = entry.alignmentFor(textPosition),
                        start = startMs,
                        end = endMs,
                        phonetic = linePhonetic,
                        phoneticSegments = phoneticSegments,
                    )
                )
            }
        }
    }
    return SyncedLyrics(lines = lines, title = title)
}
