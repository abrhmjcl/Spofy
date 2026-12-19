package com.spofy.app.ui.lyrics

import androidx.compose.runtime.Immutable
import com.spofy.app.data.db.SyncTier

@Immutable
data class LyricWord(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

@Immutable
data class LyricLine(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList()
)

@Immutable
data class ParsedLyrics(
    val tier: SyncTier,
    val lines: List<LyricLine>
)

/**
 * Parses .elrc (word-synced), .lrc (line-synced), and plain text lyrics.
 * Enforces BR-07 limits: <= 512 KB, <= 2000 lines, safe handling of unordered timestamps & BOM.
 */
object LrcParser {
    const val MAX_LYRIC_BYTES = 512 * 1024
    const val MAX_LYRIC_LINES = 2000

    private val LINE_TAG = Regex("""^\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?](.*)$""")
    private val WORD_TAG = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>([^<]*)""")

    fun parse(rawContent: String): ParsedLyrics {
        val bytes = rawContent.toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_LYRIC_BYTES) { "413_LYRIC_TOO_LARGE" }

        val cleaned = rawContent.removePrefix("\uFEFF")
        val rawLines = cleaned.lineSequence().take(MAX_LYRIC_LINES).toList()

        val syncedLines = mutableListOf<LyricLine>()
        var hasWordTags = false

        for (rawLine in rawLines) {
            val match = LINE_TAG.matchEntire(rawLine.trim()) ?: continue
            val lineStart = toMs(match.groupValues[1], match.groupValues[2], match.groupValues[3])
            val body = match.groupValues[4].trim()

            val wordMatches = WORD_TAG.findAll(body).toList()
            if (wordMatches.isNotEmpty()) {
                hasWordTags = true
                val words = wordMatches.mapIndexed { idx, wm ->
                    val wStart = toMs(wm.groupValues[1], wm.groupValues[2], wm.groupValues[3])
                    val wEnd = wordMatches.getOrNull(idx + 1)?.let {
                        toMs(it.groupValues[1], it.groupValues[2], it.groupValues[3])
                    } ?: (wStart + 500L)
                    LyricWord(wStart, wEnd, wm.groupValues[4])
                }
                val plainText = words.joinToString("") { it.text }.trim()
                syncedLines.add(LyricLine(lineStart, words.last().endMs, plainText, words))
            } else if (body.isNotEmpty()) {
                syncedLines.add(LyricLine(lineStart, lineStart + 3000L, body))
            }
        }

        if (syncedLines.isEmpty()) {
            val plain = rawLines.filter { it.isNotBlank() }.map { LyricLine(0L, 0L, it.trim()) }
            val tier = if (plain.isEmpty()) SyncTier.NONE else SyncTier.PLAIN
            return ParsedLyrics(tier, plain)
        }

        syncedLines.sortBy { it.startMs }
        val normalized = syncedLines.mapIndexed { idx, line ->
            val nextStart = syncedLines.getOrNull(idx + 1)?.startMs ?: (line.startMs + 4000L)
            line.copy(endMs = maxOf(line.startMs, nextStart))
        }

        return ParsedLyrics(
            tier = if (hasWordTags) SyncTier.WORD else SyncTier.LINE,
            lines = normalized
        )
    }

    /**
     * O(log n) binary search for the active lyric line on startMs-sorted lines.
     * Returns -1 when empty or position is before the first line.
     */
    fun findActiveLyricIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        if (positionMs < lines[0].startMs) return -1
        var lo = 0
        var hi = lines.lastIndex
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].startMs <= positionMs) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }

    private fun toMs(minStr: String, secStr: String, fracStr: String): Long {
        val mins = minStr.toLongOrNull() ?: 0L
        val secs = secStr.toLongOrNull() ?: 0L
        val fracMs = when (fracStr.length) {
            0 -> 0L
            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
            else -> fracStr.take(3).toLongOrNull() ?: 0L
        }
        return mins * 60_000L + secs * 1000L + fracMs
    }
}
