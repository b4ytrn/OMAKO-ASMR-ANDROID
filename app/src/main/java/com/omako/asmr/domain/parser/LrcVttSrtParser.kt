package com.omako.asmr.domain.parser

import kotlinx.serialization.Serializable

@Serializable
data class LrcLine(
    val timeMs: Long,
    val text: String,
    val translatedText: String? = null
)

@Serializable
data class LrcDocument(
    val lines: List<LrcLine>,
    val offsetMs: Int = 0
) {
    fun findActiveIndex(positionMs: Long, userOffsetMs: Int = 0): Int {
        if (lines.isEmpty()) return -1
        val adjustedPos = positionMs - offsetMs - userOffsetMs
        if (adjustedPos < lines[0].timeMs) return -1

        var low = 0
        var high = lines.lastIndex
        var ans = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= adjustedPos) {
                ans = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return ans
    }

    fun withTranslations(translatedLines: List<String>): LrcDocument {
        val updated = lines.mapIndexed { idx, line ->
            line.copy(translatedText = translatedLines.getOrNull(idx))
        }
        return copy(lines = updated)
    }

    fun toLrcString(useTranslated: Boolean = false): String {
        val sb = StringBuilder()
        if (offsetMs != 0) {
            sb.append("[offset:").append(offsetMs).append("]\n")
        }
        for (line in lines) {
            val content = if (useTranslated) line.translatedText ?: line.text else line.text
            sb.append("[%s]%s\n".format(LrcVttSrtParser.formatLrcTimestamp(line.timeMs), content))
        }
        return sb.toString()
    }

    fun toVttString(useTranslated: Boolean = false): String {
        val sb = StringBuilder("WEBVTT\n\n")
        lines.forEachIndexed { idx, line ->
            val startMs = (line.timeMs + offsetMs).coerceAtLeast(0L)
            val nextStart = lines.getOrNull(idx + 1)?.let { (it.timeMs + offsetMs).coerceAtLeast(0L) }
            val endMs = if (nextStart != null && nextStart > startMs) nextStart else startMs + 4000L
            val content = if (useTranslated) line.translatedText ?: line.text else line.text
            sb.append(LrcVttSrtParser.formatVttTimestamp(startMs))
                .append(" --> ")
                .append(LrcVttSrtParser.formatVttTimestamp(endMs))
                .append('\n')
                .append(content)
                .append("\n\n")
        }
        return sb.toString()
    }

    fun toSrtString(useTranslated: Boolean = false): String {
        val sb = StringBuilder()
        lines.forEachIndexed { idx, line ->
            val startMs = (line.timeMs + offsetMs).coerceAtLeast(0L)
            val nextStart = lines.getOrNull(idx + 1)?.let { (it.timeMs + offsetMs).coerceAtLeast(0L) }
            val endMs = if (nextStart != null && nextStart > startMs) nextStart else startMs + 4000L
            val content = if (useTranslated) line.translatedText ?: line.text else line.text
            sb.append(idx + 1).append('\n')
                .append(LrcVttSrtParser.formatSrtTimestamp(startMs))
                .append(" --> ")
                .append(LrcVttSrtParser.formatSrtTimestamp(endMs))
                .append('\n')
                .append(content)
                .append("\n\n")
        }
        return sb.toString()
    }

    fun toFormattedString(extension: String, useTranslated: Boolean = false): String =
        when (extension.lowercase().trimStart('.')) {
            "vtt" -> toVttString(useTranslated)
            "srt" -> toSrtString(useTranslated)
            else -> toLrcString(useTranslated)
        }
}

object LrcVttSrtParser {
    private val lrcTagRegex = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]")
    private val lrcOffsetRegex = Regex("\\[offset\\s*:\\s*([+-]?\\d+)\\]", RegexOption.IGNORE_CASE)
    private val vttSrtTimeRegex = Regex(
        "(?:(\\d{1,2}):)?(\\d{2}):(\\d{2})[.,](\\d{3})\\s*-->\\s*(?:(\\d{1,2}):)?(\\d{2}):(\\d{2})[.,](\\d{3})"
    )
    private val htmlTagRegex = Regex("<[^>]+>")

    fun parse(content: String, extensionHint: String = "lrc"): LrcDocument {
        val clean = content.removePrefix("\uFEFF").replace("\r\n", "\n").replace("\r", "\n")
        val ext = extensionHint.lowercase().trimStart('.')
        return when {
            ext == "vtt" || clean.trimStart().startsWith("WEBVTT", ignoreCase = true) -> parseVttOrSrt(clean)
            ext == "srt" || vttSrtTimeRegex.containsMatchIn(clean) && !lrcTagRegex.containsMatchIn(clean) -> parseVttOrSrt(clean)
            else -> parseLrc(clean)
        }
    }

    private fun parseLrc(content: String): LrcDocument {
        var offsetMs = 0
        val entries = mutableListOf<LrcLine>()

        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            val offsetMatch = lrcOffsetRegex.find(line)
            if (offsetMatch != null) {
                offsetMs = offsetMatch.groupValues[1].toIntOrNull() ?: 0
                continue
            }

            val matches = lrcTagRegex.findAll(line).toList()
            if (matches.isEmpty()) continue

            val textStart = matches.last().range.last + 1
            val lyricText = line.substring(textStart).trim()
            if (lyricText.isEmpty()) continue

            for (m in matches) {
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues[3]
                val millis = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val timeMs = (min * 60_000L) + (sec * 1000L) + millis
                entries.add(LrcLine(timeMs = timeMs, text = lyricText))
            }
        }

        val merged = mergeSameTimestampLines(entries)
        return LrcDocument(lines = merged, offsetMs = offsetMs)
    }

    private fun parseVttOrSrt(content: String): LrcDocument {
        val entries = mutableListOf<LrcLine>()
        val rawLines = content.split('\n')
        var i = 0
        while (i < rawLines.size) {
            val line = rawLines[i].trim()
            val match = vttSrtTimeRegex.find(line)
            if (match != null) {
                val hours = match.groupValues[1].toLongOrNull() ?: 0L
                val mins = match.groupValues[2].toLongOrNull() ?: 0L
                val secs = match.groupValues[3].toLongOrNull() ?: 0L
                val ms = match.groupValues[4].toLongOrNull() ?: 0L
                val startMs = (hours * 3600_000L) + (mins * 60_000L) + (secs * 1000L) + ms

                val textParts = mutableListOf<String>()
                i++
                while (i < rawLines.size && rawLines[i].isNotBlank()) {
                    val cleaned = rawLines[i].replace(htmlTagRegex, "").trim()
                    if (cleaned.isNotEmpty()) textParts.add(cleaned)
                    i++
                }
                val fullText = textParts.joinToString(" ")
                if (fullText.isNotEmpty()) {
                    entries.add(LrcLine(timeMs = startMs, text = fullText))
                }
            }
            i++
        }

        val merged = mergeSameTimestampLines(entries)
        return LrcDocument(lines = merged, offsetMs = 0)
    }

    /** Formats milliseconds as LRC timestamp `mm:ss.xx` (centiseconds). */
    fun formatLrcTimestamp(timeMs: Long): String {
        val totalMs = timeMs.coerceAtLeast(0L)
        val minutes = totalMs / 60_000L
        val seconds = (totalMs % 60_000L) / 1000L
        val centis = (totalMs % 1000L) / 10L
        return String.format(java.util.Locale.US, "%02d:%02d.%02d", minutes, seconds, centis)
    }

    /** Formats milliseconds as WebVTT timestamp `hh:mm:ss.mmm`. */
    fun formatVttTimestamp(timeMs: Long): String {
        val totalMs = timeMs.coerceAtLeast(0L)
        val hours = totalMs / 3_600_000L
        val mins = (totalMs % 3_600_000L) / 60_000L
        val secs = (totalMs % 60_000L) / 1000L
        val ms = totalMs % 1000L
        return String.format(java.util.Locale.US, "%02d:%02d:%02d.%03d", hours, mins, secs, ms)
    }

    /** Formats milliseconds as SRT timestamp `hh:mm:ss,mmm`. */
    fun formatSrtTimestamp(timeMs: Long): String {
        val totalMs = timeMs.coerceAtLeast(0L)
        val hours = totalMs / 3_600_000L
        val mins = (totalMs % 3_600_000L) / 60_000L
        val secs = (totalMs % 60_000L) / 1000L
        val ms = totalMs % 1000L
        return String.format(java.util.Locale.US, "%02d:%02d:%02d,%03d", hours, mins, secs, ms)
    }

    /**
     * Parses user-edited timestamps in formats like `mm:ss.xx`, `mm:ss.xxx`, `mm:ss`,
     * or `hh:mm:ss.xxx` / `hh:mm:ss,xxx`. Returns null if invalid.
     */
    fun parseFlexibleTimestampMs(raw: String): Long? {
        val cleaned = raw.trim().trimStart('[').trimEnd(']')
        if (cleaned.isEmpty()) return null
        val match = Regex("^(\\d{1,3}):(\\d{1,2})(?::(\\d{1,2}))?(?:[.,:](\\d{1,3}))?$").find(cleaned)
            ?: return null
        val g1 = match.groupValues[1].toLongOrNull() ?: return null
        val g2 = match.groupValues[2].toLongOrNull() ?: return null
        val g3 = match.groupValues[3]
        val fracRaw = match.groupValues[4]
        val ms = when (fracRaw.length) {
            0 -> 0L
            1 -> fracRaw.toLong() * 100L
            2 -> fracRaw.toLong() * 10L
            else -> fracRaw.take(3).toLong()
        }
        return if (g3.isNotEmpty()) {
            val sec = g3.toLongOrNull() ?: return null
            if (g2 >= 60L || sec >= 60L) return null
            (g1 * 3_600_000L) + (g2 * 60_000L) + (sec * 1000L) + ms
        } else {
            if (g2 >= 60L) return null
            (g1 * 60_000L) + (g2 * 1000L) + ms
        }
    }

    private fun mergeSameTimestampLines(entries: List<LrcLine>): List<LrcLine> {
        if (entries.isEmpty()) return emptyList()
        val sorted = entries.sortedBy { it.timeMs }
        val result = mutableListOf<LrcLine>()
        for (item in sorted) {
            val last = result.lastOrNull()
            if (last != null && last.timeMs == item.timeMs) {
                if (item.text != last.text) {
                    result[result.lastIndex] = last.copy(text = "${last.text}\n${item.text}")
                }
            } else {
                result.add(item)
            }
        }
        return result
    }
}
