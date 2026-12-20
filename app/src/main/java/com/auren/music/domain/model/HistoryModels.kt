package com.auren.music.domain.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class HistoryTimelineEntry(
    val historyId: Long,
    val track: Track,
    val playedAtEpochMs: Long,
    val listenDurationMs: Long = 0L,
)

enum class HistoryBucket(val title: String) {
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    EARLIER_THIS_WEEK("Earlier this week"),
    PREVIOUS_DATES("Previous dates"),
}

data class HistorySection(
    val key: String,
    val label: String,
    val bucket: HistoryBucket,
    val entries: List<HistoryTimelineEntry>,
)

object HistoryTimelineGrouper {

    fun group(
        entries: List<HistoryTimelineEntry>,
        nowEpochMs: Long = System.currentTimeMillis(),
        locale: Locale = Locale.getDefault(),
    ): List<HistorySection> {
        if (entries.isEmpty()) return emptyList()
        val sorted = entries
            .sortedByDescending { it.playedAtEpochMs }
            .distinctBy { it.track.compositeKey }

        val cal = Calendar.getInstance(locale).apply { timeInMillis = nowEpochMs }
        val todayStart = startOfDay(cal)
        val yesterdayStart = todayStart - MILLIS_PER_DAY
        val weekStart = todayStart - (6L * MILLIS_PER_DAY)

        val today = mutableListOf<HistoryTimelineEntry>()
        val yesterday = mutableListOf<HistoryTimelineEntry>()
        val earlierWeek = mutableListOf<HistoryTimelineEntry>()
        val olderByDate = linkedMapOf<String, MutableList<HistoryTimelineEntry>>()
        val dateHeaderFmt = SimpleDateFormat("MMMM d, yyyy", locale)

        for (entry in sorted) {
            val t = entry.playedAtEpochMs
            when {
                t >= todayStart -> today.add(entry)
                t >= yesterdayStart -> yesterday.add(entry)
                t >= weekStart -> earlierWeek.add(entry)
                else -> {
                    val key = dateHeaderFmt.format(Date(t))
                    olderByDate.getOrPut(key) { mutableListOf() }.add(entry)
                }
            }
        }

        return buildList {
            if (today.isNotEmpty()) {
                add(HistorySection("today", HistoryBucket.TODAY.title, HistoryBucket.TODAY, today))
            }
            if (yesterday.isNotEmpty()) {
                add(HistorySection("yesterday", HistoryBucket.YESTERDAY.title, HistoryBucket.YESTERDAY, yesterday))
            }
            if (earlierWeek.isNotEmpty()) {
                add(HistorySection("earlier_week", HistoryBucket.EARLIER_THIS_WEEK.title, HistoryBucket.EARLIER_THIS_WEEK, earlierWeek))
            }
            olderByDate.forEach { (label, list) ->
                add(HistorySection("date_$label", label, HistoryBucket.PREVIOUS_DATES, list))
            }
        }
    }

    fun formatPlaybackTime(
        playedAtEpochMs: Long,
        nowEpochMs: Long = System.currentTimeMillis(),
        locale: Locale = Locale.getDefault(),
    ): String {
        val diffMs = (nowEpochMs - playedAtEpochMs).coerceAtLeast(0L)
        val mins = diffMs / 60_000L
        return when {
            mins < 1L -> "Just now"
            mins < 60L -> "${mins}m ago"
            mins < 6L * 60L -> "${mins / 60L}h ago"
            else -> SimpleDateFormat("h:mm a", locale).format(Date(playedAtEpochMs))
        }
    }

    private fun startOfDay(source: Calendar): Long {
        val c = (source.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return c.timeInMillis
    }

    private const val MILLIS_PER_DAY = 86_400_000L
}
