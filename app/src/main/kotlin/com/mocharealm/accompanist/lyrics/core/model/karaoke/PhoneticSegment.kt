package com.mocharealm.accompanist.lyrics.core.model.karaoke

/**
 * A timed piece of a line-level phonetic (romanized) caption. The caption is laid out as its own
 * text line, independent of the original lyrics, and each segment is highlighted over
 * [start]..[end] across the segment's own width in that caption.
 */
data class PhoneticSegment(
    val text: String,
    val start: Int,
    val end: Int,
)
