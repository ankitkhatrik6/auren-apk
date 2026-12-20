package com.auren.music.domain.model

enum class LyricsFormat {
    PLAIN,
    LRC,
    KRC,
    TTML,
}

enum class LyricsSourceId(val key: String, val displayName: String) {
    LRCLIB("lrclib", "LRCLIB"),
    KUGOU("kugou", "Kugou"),
    ;

    companion object {
        fun fromKey(key: String?): LyricsSourceId = entries.firstOrNull { it.key == key } ?: LRCLIB
    }
}

data class LyricWord(
    val text: String,
    val startMs: Long,
    val endMs: Long,
)

data class LyricLine(
    val timestampMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    val translation: String? = null,
)

data class LyricsDocument(
    val trackCompositeKey: String,
    val source: LyricsSourceId,
    val format: LyricsFormat,
    val isSynced: Boolean,
    val isInstrumental: Boolean = false,
    val lines: List<LyricLine> = emptyList(),
    val plainText: String? = null,
    val fetchedAtEpochMs: Long = System.currentTimeMillis(),
)
