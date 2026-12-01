package com.navifonium.shared.domain.lyrics

import com.navifonium.shared.domain.model.LyricsData
import com.navifonium.shared.domain.model.LyricsLine

object LyricsParser {
    private val timestampRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun parse(trackId: String, rawText: String?, source: String = "LRC"): LyricsData {
        if (rawText.isNullOrBlank()) {
            return LyricsData(trackId = trackId, source = source)
        }
        val synced = mutableListOf<LyricsLine>()
        val plainLines = mutableListOf<String>()

        rawText.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            val matches = timestampRegex.findAll(trimmed).toList()
            if (matches.isNotEmpty()) {
                val lyricText = trimmed.replace(timestampRegex, "").trim()
                for (m in matches) {
                    val mins = m.groupValues[1].toLongOrNull() ?: 0L
                    val secs = m.groupValues[2].toLongOrNull() ?: 0L
                    val fracStr = m.groupValues[3]
                    val millis = when (fracStr.length) {
                        0 -> 0L
                        1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                        else -> fracStr.take(3).toLongOrNull() ?: 0L
                    }
                    val totalMs = mins * 60_000L + secs * 1000L + millis
                    synced.add(LyricsLine(totalMs, lyricText))
                }
            } else if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) {
                plainLines.add(trimmed)
            }
        }

        return if (synced.isNotEmpty()) {
            val ordered = synced.sortedBy { it.timeMs }
            LyricsData(
                trackId = trackId,
                syncedLines = ordered,
                plainText = ordered.joinToString("\n") { it.text },
                source = source
            )
        } else {
            LyricsData(
                trackId = trackId,
                plainText = plainLines.joinToString("\n"),
                source = source
            )
        }
    }

    fun activeLineIndex(lines: List<LyricsLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var idx = -1
        for (i in lines.indices) {
            if (lines[i].timeMs <= positionMs) idx = i else break
        }
        return idx
    }
}
