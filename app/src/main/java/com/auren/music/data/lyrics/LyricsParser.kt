package com.auren.music.data.lyrics

import com.auren.music.domain.model.LyricLine
import com.auren.music.domain.model.LyricWord
import java.util.zip.InflaterInputStream
import java.io.ByteArrayInputStream

/**
 * Pure Kotlin / JVM parser for plain lyrics, LRC, TTML, and Kugou KRC payloads.
 */
object LyricsParser {

    private val lrcLineRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val krcLineRegex = Regex("""\[(\d+),(\d+)](.*)""")
    private val krcWordRegex = Regex("""<(\d+),(\d+),\d+>([^<]*)""")
    private val ttmlParagraphRegex = Regex("""<p[^>]*begin="([^"]+)"[^>]*>(.*?)</p>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val htmlTagRegex = Regex("""<[^>]+>""")

    private val krcXorKey = byteArrayOf(
        0x40, 0x47, 0x61, 0x77, 0x5E, 0x32, 0x74, 0x47,
        0x51, 0x36, 0x31, 0x2D, 0xCE.toByte(), 0xD2.toByte(), 0x6E, 0x69,
    )

    fun parseLrc(raw: String): List<LyricLine> {
        val result = mutableListOf<LyricLine>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            val matches = lrcLineRegex.findAll(trimmed).toList()
            if (matches.isEmpty()) return@forEach
            val text = trimmed.substringAfterLast("]").trim()
            for (match in matches) {
                val min = match.groupValues[1].toLongOrNull() ?: continue
                val sec = match.groupValues[2].toLongOrNull() ?: continue
                val fracStr = match.groupValues[3]
                val ms = when (fracStr.length) {
                    0 -> 0L
                    1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                    else -> fracStr.take(3).toLongOrNull() ?: 0L
                }
                val timestamp = (min * 60 + sec) * 1000L + ms
                result.add(LyricLine(timestampMs = timestamp, text = text.ifEmpty { "♪" }))
            }
        }
        return result.sortedBy { it.timestampMs }
    }

    fun parsePlain(raw: String): List<LyricLine> =
        raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapIndexed { idx, text -> LyricLine(timestampMs = idx.toLong(), text = text) }
            .toList()

    fun parseTtml(xml: String): List<LyricLine> {
        val result = mutableListOf<LyricLine>()
        ttmlParagraphRegex.findAll(xml).forEach { match ->
            val beginMs = parseClockToMs(match.groupValues[1]) ?: return@forEach
            val text = match.groupValues[2].replace(htmlTagRegex, "").trim()
            if (text.isNotEmpty()) {
                result.add(LyricLine(timestampMs = beginMs, text = text))
            }
        }
        return result.sortedBy { it.timestampMs }
    }

    fun decodeKrcBytes(rawBytes: ByteArray): String? {
        if (rawBytes.size <= 4) return null
        // Strip 4-byte "krc1" header and XOR-unmask body
        val payload = ByteArray(rawBytes.size - 4)
        for (i in payload.indices) {
            payload[i] = (rawBytes[i + 4].toInt() xor krcXorKey[i % krcXorKey.size].toInt()).toByte()
        }
        return runCatching {
            InflaterInputStream(ByteArrayInputStream(payload)).bufferedReader(Charsets.UTF_8).use {
                it.readText()
            }
        }.getOrNull()
    }

    fun parseKrc(krcText: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        krcText.lineSequence().forEach { line ->
            val match = krcLineRegex.matchEntire(line.trim()) ?: return@forEach
            val lineStart = match.groupValues[1].toLongOrNull() ?: return@forEach
            val body = match.groupValues[3]
            val words = mutableListOf<LyricWord>()
            val textBuilder = StringBuilder()
            krcWordRegex.findAll(body).forEach { wMatch ->
                val offset = wMatch.groupValues[1].toLongOrNull() ?: 0L
                val dur = wMatch.groupValues[2].toLongOrNull() ?: 0L
                val token = wMatch.groupValues[3]
                if (token.isNotEmpty()) {
                    words.add(
                        LyricWord(
                            text = token,
                            startMs = lineStart + offset,
                            endMs = lineStart + offset + dur,
                        )
                    )
                    textBuilder.append(token)
                }
            }
            val cleanText = if (textBuilder.isNotEmpty()) textBuilder.toString().trim()
            else body.replace(htmlTagRegex, "").trim()
            if (cleanText.isNotEmpty()) {
                lines.add(LyricLine(timestampMs = lineStart, text = cleanText, words = words))
            }
        }
        return lines.sortedBy { it.timestampMs }
    }

    fun linesToLrc(lines: List<LyricLine>): String = lines.joinToString("\n") { line ->
        val totalSec = line.timestampMs / 1000L
        val min = totalSec / 60L
        val sec = totalSec % 60L
        val cs = (line.timestampMs % 1000L) / 10L
        "[%02d:%02d.%02d] %s".format(min, sec, cs, line.text)
    }

    fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var ans = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timestampMs <= positionMs + 150L) {
                ans = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return ans
    }

    private fun parseClockToMs(clock: String): Long? {
        val parts = clock.trim().split(":")
        return when (parts.size) {
            3 -> {
                val h = parts[0].toLongOrNull() ?: return null
                val m = parts[1].toLongOrNull() ?: return null
                val s = parts[2].toDoubleOrNull() ?: return null
                ((h * 3600 + m * 60) * 1000 + (s * 1000)).toLong()
            }
            2 -> {
                val m = parts[0].toLongOrNull() ?: return null
                val s = parts[1].toDoubleOrNull() ?: return null
                ((m * 60) * 1000 + (s * 1000)).toLong()
            }
            else -> clock.removeSuffix("s").toDoubleOrNull()?.let { (it * 1000).toLong() }
        }
    }
}
