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
    const val MAX_EXPANDED_LYRIC_LINES = MAX_LYRIC_LINES * 4

    private val LINE_TAG_PREFIX = Regex("""^((?:\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?])+)(.*)$""")
    private val SINGLE_TAG = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET_TAG = Regex("""^\[offset:\s*([+-]?\d+)\s*]$""", RegexOption.IGNORE_CASE)
    private val WORD_TAG = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>([^<]*)""")

    fun parse(rawContent: String): ParsedLyrics {
        val bytes = rawContent.toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_LYRIC_BYTES) { "413_LYRIC_TOO_LARGE" }

        val cleaned = rawContent.removePrefix("\uFEFF")
        val rawLines = cleaned.lineSequence().take(MAX_LYRIC_LINES).toList()

        var globalOffsetMs = 0L
        for (rawLine in rawLines) {
            val offMatch = OFFSET_TAG.matchEntire(rawLine.trim())
            if (offMatch != null) {
                globalOffsetMs = offMatch.groupValues[1].toLongOrNull() ?: 0L
            }
        }

        val syncedLines = mutableListOf<LyricLine>()
        var hasWordTags = false

        for (rawLine in rawLines) {
            if (syncedLines.size >= MAX_EXPANDED_LYRIC_LINES) break
            val trimmed = rawLine.trim()
            if (OFFSET_TAG.matches(trimmed)) continue
            val match = LINE_TAG_PREFIX.matchEntire(trimmed) ?: continue
            val tagBlock = match.groupValues[1]
            val body = match.groupValues[2].trim()
            val timestamps = SINGLE_TAG.findAll(tagBlock).map {
                toMs(it.groupValues[1], it.groupValues[2], it.groupValues[3])
            }.toList()
            if (timestamps.isEmpty()) continue

            val wordMatches = WORD_TAG.findAll(body).toList()
            for (rawStart in timestamps) {
                if (syncedLines.size >= MAX_EXPANDED_LYRIC_LINES) break
                val lineStart = (rawStart - globalOffsetMs).coerceAtLeast(0L)
                if (wordMatches.isNotEmpty()) {
                    hasWordTags = true
                    val leadingText = body.substring(0, wordMatches.first().range.first)
                    val sortedMatches = wordMatches.sortedBy {
                        toMs(it.groupValues[1], it.groupValues[2], it.groupValues[3])
                    }
                    val words = mutableListOf<LyricWord>()
                    if (leadingText.isNotEmpty()) {
                        val firstWStart = (toMs(
                            sortedMatches.first().groupValues[1],
                            sortedMatches.first().groupValues[2],
                            sortedMatches.first().groupValues[3]
                        ) - globalOffsetMs).coerceAtLeast(0L)
                        words.add(LyricWord(lineStart, maxOf(lineStart, firstWStart), leadingText))
                    }
                    sortedMatches.forEachIndexed { idx, wm ->
                        val wStart = (toMs(wm.groupValues[1], wm.groupValues[2], wm.groupValues[3]) - globalOffsetMs)
                            .coerceAtLeast(0L)
                        val wEnd = sortedMatches.getOrNull(idx + 1)?.let {
                            (toMs(it.groupValues[1], it.groupValues[2], it.groupValues[3]) - globalOffsetMs)
                                .coerceAtLeast(wStart)
                        } ?: (wStart + 500L)
                        words.add(LyricWord(wStart, wEnd, wm.groupValues[4]))
                    }
                    val plainText = words.joinToString("") { it.text }.trim()
                    if (plainText.isNotEmpty()) {
                        syncedLines.add(LyricLine(lineStart, words.last().endMs, plainText, words))
                    }
                } else if (body.isNotEmpty()) {
                    syncedLines.add(LyricLine(lineStart, lineStart + 3000L, body))
                }
            }
        }

        if (syncedLines.isEmpty()) {
            val plain = rawLines.filter { it.isNotBlank() && !OFFSET_TAG.matches(it.trim()) }
                .map { LyricLine(0L, 0L, it.trim()) }
            val tier = if (plain.isEmpty()) SyncTier.NONE else SyncTier.PLAIN
            return ParsedLyrics(tier, plain)
        }

        syncedLines.sortBy { it.startMs }
        val n = syncedLines.size
        val computedEndMs = LongArray(n)
        var nextDistinctStart = -1L
        for (i in n - 1 downTo 0) {
            val lineStart = syncedLines[i].startMs
            if (i + 1 < n && syncedLines[i + 1].startMs > lineStart) {
                nextDistinctStart = syncedLines[i + 1].startMs
            }
            val candidateEnd = if (nextDistinctStart >= 0L) nextDistinctStart else (lineStart + 4000L)
            computedEndMs[i] = maxOf(lineStart + 250L, candidateEnd)
        }
        val normalized = ArrayList<LyricLine>(n)
        for (i in 0 until n) {
            normalized.add(syncedLines[i].copy(endMs = computedEndMs[i]))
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
