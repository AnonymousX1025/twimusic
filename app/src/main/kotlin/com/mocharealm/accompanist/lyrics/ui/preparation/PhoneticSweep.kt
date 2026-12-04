package com.mocharealm.accompanist.lyrics.ui.preparation

import androidx.compose.ui.text.TextLayoutResult
import com.mocharealm.accompanist.lyrics.core.model.karaoke.PhoneticSegment

private val Whitespace = Regex("\\s+")

/**
 * Where each timed segment of a line-level phonetic caption sits inside the caption's own layout.
 * Built once at preparation time so drawing only does arithmetic.
 *
 * A segment owns one or more pieces (one per visual caption line it touches); a piece is the
 * horizontal extent of the segment on that line.
 */
internal class PhoneticSweep(
    val starts: IntArray,
    val ends: IntArray,
    /** Segment i owns pieces `pieceFrom[i] until pieceFrom[i + 1]`. */
    val pieceFrom: IntArray,
    val pieceLine: IntArray,
    val pieceLeft: FloatArray,
    val pieceRight: FloatArray,
) {
    val count: Int get() = starts.size
}

/**
 * Maps [segments] onto [layout], whose text is [text]. Tokens are located sequentially, so any
 * whitespace/newline rewriting done by line balancing is irrelevant. Returns null when the caption
 * text no longer contains the segments, in which case the caption stays static.
 */
internal fun buildPhoneticSweep(
    text: String,
    layout: TextLayoutResult,
    segments: List<PhoneticSegment>,
): PhoneticSweep? {
    val starts = ArrayList<Int>(segments.size)
    val ends = ArrayList<Int>(segments.size)
    val pieceFrom = ArrayList<Int>(segments.size + 1)
    val pieceLine = ArrayList<Int>()
    val pieceLeft = ArrayList<Float>()
    val pieceRight = ArrayList<Float>()
    var cursor = 0
    for (segment in segments) {
        var first = -1
        var last = -1
        for (token in segment.text.split(Whitespace)) {
            if (token.isEmpty()) continue
            val index = text.indexOf(token, cursor)
            if (index < 0) return null
            if (first < 0) first = index
            last = index + token.length
            cursor = last
        }
        if (first < 0) continue
        pieceFrom.add(pieceLine.size)
        var line = -1
        var left = 0f
        var right = 0f
        for (offset in first until last) {
            if (text[offset].isWhitespace()) continue
            val box = layout.getBoundingBox(offset)
            val boxLine = layout.getLineForOffset(offset)
            if (boxLine != line) {
                if (line >= 0) {
                    pieceLine.add(line); pieceLeft.add(left); pieceRight.add(right)
                }
                line = boxLine
                left = box.left
                right = box.right
            } else {
                left = minOf(left, box.left)
                right = maxOf(right, box.right)
            }
        }
        if (line >= 0) {
            pieceLine.add(line); pieceLeft.add(left); pieceRight.add(right)
        }
        starts.add(segment.start)
        ends.add(maxOf(segment.start, segment.end))
    }
    if (starts.isEmpty()) return null
    pieceFrom.add(pieceLine.size)
    return PhoneticSweep(
        starts.toIntArray(),
        ends.toIntArray(),
        pieceFrom.toIntArray(),
        pieceLine.toIntArray(),
        pieceLeft.toFloatArray(),
        pieceRight.toFloatArray(),
    )
}
