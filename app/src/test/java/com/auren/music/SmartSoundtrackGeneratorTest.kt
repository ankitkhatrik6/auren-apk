package com.auren.music

import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.Track
import com.auren.music.journey.SmartSoundtrackGenerator
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartSoundtrackGeneratorTest {
    private fun track(id: String, durationMs: Long = 200_000L): Track = Track(
        providerId = ProviderId.INNERTUBE,
        id = id,
        externalId = id,
        title = "Song $id",
        artist = "Artist $id",
        album = "Album",
        durationMs = durationMs,
        artworkUrl = null,
    )

    @Test
    fun nineMinuteTripGeneratesFifteenToTwentyMinuteBufferedQueue() {
        val targetMs = SmartSoundtrackGenerator.computeTargetDurationMs(9.0 * 60.0)
        assertTrue(
            "Expected buffered target between 15 and 20 min, got ${targetMs / 60_000.0} min",
            targetMs in (15 * 60_000L)..(20 * 60_000L),
        )

        val preview = SmartSoundtrackGenerator.buildPreview(
            routeDurationSeconds = 9.0 * 60.0,
            favorites = listOf(track("fav1"), track("fav2")),
            recentHistory = listOf(track("hist1")),
            currentQueue = emptyList(),
            playlistTracks = emptyList(),
            similarTracks = (1..8).map { track("sim$it") },
        )

        assertTrue(
            "Expected queue duration >= 15 min for a 9 min trip, got ${preview.totalMusicDurationMs / 60_000.0} min",
            preview.totalMusicDurationMs >= 15 * 60_000L,
        )
        assertTrue(preview.sourceSummary.contains("traffic buffer"))
    }

    @Test
    fun similarTracksMakeUpMajorityWithAFewFavorites() {
        val preview = SmartSoundtrackGenerator.buildPreview(
            routeDurationSeconds = 9.0 * 60.0,
            favorites = listOf(track("fav1"), track("fav2")),
            recentHistory = listOf(track("hist1"), track("hist2")),
            currentQueue = emptyList(),
            playlistTracks = emptyList(),
            similarTracks = (1..8).map { track("sim$it") },
        )

        val similarCount = preview.candidates.count { it.sourceLabel == "Similar" }
        val nonSimilarCount = preview.candidates.size - similarCount
        assertTrue(
            "Expected similar tracks ($similarCount) to outnumber history/favorites ($nonSimilarCount)",
            similarCount > nonSimilarCount,
        )
    }
}
