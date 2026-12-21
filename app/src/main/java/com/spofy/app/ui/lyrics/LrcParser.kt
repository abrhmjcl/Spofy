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
    const val MAX_TAGS_PER_LINE = 16
    const val MAX_TOTAL_LYRIC_WORDS = 16_000
    const val MAX_OFFSET_MS = 3_600_000L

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
                globalOffsetMs = (offMatch.groupValues[1].toLongOrNull() ?: 0L)
                    .coerceIn(-MAX_OFFSET_MS, MAX_OFFSET_MS)
            }
        }

        val syncedLines = mutableListOf<LyricLine>()
        var hasWordTags = false
        var totalWordCount = 0

        for (rawLine in rawLines) {
            if (syncedLines.size >= MAX_EXPANDED_LYRIC_LINES) break
            val trimmed = rawLine.trim()
            if (OFFSET_TAG.matches(trimmed)) continue

            val (timestamps, bodyStart) = scanLeadingTimestampTags(trimmed, MAX_TAGS_PER_LINE)
            if (bodyStart < 0 || timestamps.isEmpty()) continue
            val body = trimmed.substring(bodyStart).trim()

            val remainingWordBudget = (MAX_TOTAL_LYRIC_WORDS - totalWordCount).coerceAtLeast(0)
            var firstWordRangeStart = -1
            var parsedWordPairs: MutableList<Pair<Long, String>>? = null
            var bodyHasWordSyntax = false

            if (body.indexOf('<') >= 0) {
                if (remainingWordBudget > 0) {
                    val collected = ArrayList<Pair<Long, String>>()
                    for (wm in WORD_TAG.findAll(body)) {
                        bodyHasWordSyntax = true
                        if (firstWordRangeStart < 0) firstWordRangeStart = wm.range.first
                        collected.add(
                            toMs(wm.groupValues[1], wm.groupValues[2], wm.groupValues[3]) to wm.groupValues[4]
                        )
                        if (collected.size >= remainingWordBudget) break
                    }
                    if (collected.isNotEmpty()) {
                        collected.sortBy { it.first }
                        parsedWordPairs = collected
                    }
                } else {
                    bodyHasWordSyntax = WORD_TAG.containsMatchIn(body)
                }
            }

            val leadingText = if (firstWordRangeStart > 0) body.substring(0, firstWordRangeStart) else ""

            for (rawStart in timestamps) {
                if (syncedLines.size >= MAX_EXPANDED_LYRIC_LINES) break
                val lineStart = (rawStart - globalOffsetMs).coerceAtLeast(0L)
                if (parsedWordPairs != null) {
                    val lineBudget = MAX_TOTAL_LYRIC_WORDS - totalWordCount
                    if (lineBudget <= 0) break
                    val words = ArrayList<LyricWord>(minOf(lineBudget, parsedWordPairs.size + 1))
                    if (leadingText.isNotEmpty() && words.size < lineBudget) {
                        val firstWStart = (parsedWordPairs.first().first - globalOffsetMs).coerceAtLeast(0L)
                        val leadingStart = minOf(lineStart, firstWStart)
                        val leadingEnd = maxOf(leadingStart, firstWStart)
                        words.add(LyricWord(leadingStart, leadingEnd, leadingText))
                    }
                    val maxTokenCount = minOf(parsedWordPairs.size, lineBudget - words.size)
                    for (idx in 0 until maxTokenCount) {
                        val (rawWordStart, wordText) = parsedWordPairs[idx]
                        val wStart = (rawWordStart - globalOffsetMs).coerceAtLeast(0L)
                        val wEnd = if (idx + 1 < parsedWordPairs.size) {
                            (parsedWordPairs[idx + 1].first - globalOffsetMs).coerceAtLeast(wStart)
                        } else {
                            wStart + 500L
                        }
                        words.add(LyricWord(wStart, wEnd, wordText))
                    }
                    val plainText = words.joinToString("") { it.text }.trim()
                    if (plainText.isNotEmpty() && words.any { it.text.isNotBlank() }) {
                        hasWordTags = true
                        totalWordCount += words.size
                        syncedLines.add(LyricLine(lineStart, words.last().endMs, plainText, words))
                    }
                } else if (!bodyHasWordSyntax && body.isNotEmpty()) {
                    syncedLines.add(LyricLine(lineStart, lineStart + 3000L, body))
                }
            }
        }

        if (syncedLines.isEmpty()) {
            val plain = rawLines.mapNotNull { rawLine ->
                val trimmed = rawLine.trim()
                if (trimmed.isEmpty() || OFFSET_TAG.matches(trimmed)) return@mapNotNull null
                if (parseLeadingTimestampTag(trimmed, 0) != null) return@mapNotNull null
                LyricLine(0L, 0L, trimmed)
            }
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

    private fun scanLeadingTimestampTags(line: String, maxTags: Int): Pair<List<Long>, Int> {
        var pos = 0
        var matchedAny = false
        val timestamps = ArrayList<Long>(minOf(maxTags, 4))
        while (pos < line.length) {
            val parsed = parseLeadingTimestampTag(line, pos) ?: break
            matchedAny = true
            if (timestamps.size < maxTags) {
                timestamps.add(parsed.first)
            }
            pos = parsed.second
        }
        return if (matchedAny) timestamps to pos else emptyList<Long>() to -1
    }

    private fun parseLeadingTimestampTag(line: String, startPos: Int): Pair<Long, Int>? {
        val len = line.length
        if (startPos >= len || line[startPos] != '[') return null
        var i = startPos + 1
        val minStart = i
        while (i < len && line[i] in '0'..'9' && (i - minStart) < 3) i++
        val minLen = i - minStart
        if (minLen == 0 || i >= len || line[i] != ':') return null
        i++
        if (i + 2 > len || line[i] !in '0'..'9' || line[i + 1] !in '0'..'9') return null
        val secStart = i
        i += 2
        var fracStart = i
        var fracEnd = i
        if (i < len && (line[i] == '.' || line[i] == ':')) {
            i++
            fracStart = i
            while (i < len && line[i] in '0'..'9' && (i - fracStart) < 3) i++
            fracEnd = i
            if (fracEnd == fracStart) return null
        }
        if (i >= len || line[i] != ']') return null
        val mins = line.substring(minStart, minStart + minLen).toLongOrNull() ?: return null
        val secs = line.substring(secStart, secStart + 2).toLongOrNull() ?: return null
        val fracStr = if (fracEnd > fracStart) line.substring(fracStart, fracEnd) else ""
        val fracMs = when (fracStr.length) {
            0 -> 0L
            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
            else -> fracStr.take(3).toLongOrNull() ?: 0L
        }
        return (mins * 60_000L + secs * 1000L + fracMs) to (i + 1)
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
