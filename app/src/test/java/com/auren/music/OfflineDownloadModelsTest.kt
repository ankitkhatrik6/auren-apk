package com.auren.music

import com.auren.music.domain.model.BatchDownloadSummary
import com.auren.music.domain.model.DownloadItem
import com.auren.music.domain.model.DownloadState
import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.Track
import com.auren.music.domain.model.TrackAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineDownloadModelsTest {

    @Test
    fun downloadItem_toTrack_preservesInnerTubeIdentityAndLocalFileUri() {
        val completed = DownloadItem(
            trackCompositeKey = "innertube:dQw4w9WgXcQ",
            title = "Midnight Drive",
            artist = "AUREN Artist",
            artworkUrl = "file:///data/user/0/com.auren.music/files/offline_audio/abc_cover.img",
            sourceUrl = "https://example.com/audio.m4a",
            localFilePath = "/data/user/0/com.auren.music/files/offline_audio/abc.m4a",
            bytesDownloaded = 4_000_000L,
            totalBytes = 4_000_000L,
            state = DownloadState.COMPLETED,
            providerId = ProviderId.INNERTUBE,
            externalId = "dQw4w9WgXcQ",
            album = "Nightfall",
            durationMs = 212_000L,
            hasLyrics = true,
            remoteArtworkUrl = "https://example.com/cover.jpg",
        )
        val track = completed.toTrack()
        assertEquals("dQw4w9WgXcQ", track.externalId)
        assertEquals(ProviderId.INNERTUBE, track.providerId)
        assertEquals("file:///data/user/0/com.auren.music/files/offline_audio/abc.m4a", track.localUri)
        assertEquals("file:///data/user/0/com.auren.music/files/offline_audio/abc_cover.img", track.artworkUrl)
        assertEquals(TrackAvailability.PLAYABLE, track.availability)

        val waiting = completed.copy(state = DownloadState.WAITING_WIFI, localFilePath = null, artworkUrl = null)
        val waitingTrack = waiting.toTrack()
        assertNull(waitingTrack.localUri)
        assertEquals("https://example.com/cover.jpg", waitingTrack.artworkUrl)
    }

    @Test
    fun batchDownloadSummary_computesStatesAndProgress() {
        val t1 = Track("1", ProviderId.INNERTUBE, "1", "One", "Art")
        val t2 = Track("2", ProviderId.INNERTUBE, "2", "Two", "Art")
        val t3 = Track("3", ProviderId.LOCAL, "3", "Three", "Art", availability = TrackAvailability.LOCAL)

        fun item(track: Track, state: DownloadState) = DownloadItem(
            trackCompositeKey = track.compositeKey,
            title = track.title,
            artist = track.artist,
            artworkUrl = null,
            sourceUrl = "",
            localFilePath = if (state == DownloadState.COMPLETED) "/tmp/${track.id}.m4a" else null,
            bytesDownloaded = 0L,
            totalBytes = 0L,
            state = state,
        )

        val inProgress = BatchDownloadSummary.from(
            listOf(t1, t2, t3),
            mapOf(
                t1.compositeKey to item(t1, DownloadState.COMPLETED),
                t2.compositeKey to item(t2, DownloadState.DOWNLOADING),
            ),
        )
        assertEquals(3, inProgress.totalTracks)
        assertEquals(1, inProgress.completedTracks)
        assertEquals(1, inProgress.activeTracks)
        assertTrue(inProgress.isInProgress)
        assertFalse(inProgress.isAllDownloaded)
        assertFalse(inProgress.isWaitingWifi)
        assertEquals(1f / 3f, inProgress.progressFraction, 0.001f)

        val waitingWifi = BatchDownloadSummary.from(
            listOf(t1, t2),
            mapOf(
                t1.compositeKey to item(t1, DownloadState.COMPLETED),
                t2.compositeKey to item(t2, DownloadState.WAITING_WIFI),
            ),
        )
        assertTrue(waitingWifi.isWaitingWifi)
        assertFalse(waitingWifi.isInProgress)
        assertFalse(waitingWifi.isAllDownloaded)

        val allDone = BatchDownloadSummary.from(
            listOf(t1, t2),
            mapOf(
                t1.compositeKey to item(t1, DownloadState.COMPLETED),
                t2.compositeKey to item(t2, DownloadState.COMPLETED),
            ),
        )
        assertTrue(allDone.isAllDownloaded)
        assertEquals(1f, allDone.progressFraction, 0.001f)
    }
}
