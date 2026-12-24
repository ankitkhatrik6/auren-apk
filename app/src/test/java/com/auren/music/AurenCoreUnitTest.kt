package com.auren.music

import com.auren.music.data.local.deduplicateTracks
import com.auren.music.data.lyrics.LyricsParser
import com.auren.music.data.provider.innertube.InnerTubeParser
import com.auren.music.domain.model.LibraryFilters
import com.auren.music.domain.model.LibrarySortOrder
import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.RepeatMode
import com.auren.music.domain.model.SmartPlaylistKind
import com.auren.music.domain.model.Track
import com.auren.music.playback.NotificationMetadataFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AurenCoreUnitTest {

    @Test
    fun parseLrc_parsesTimestampsAndMultiTags() {
        val raw = """
            [00:10.50] First line
            [00:25.00][01:02.25] Repeated chorus
        """.trimIndent()

        val lines = LyricsParser.parseLrc(raw)
        assertEquals(3, lines.size)
        assertEquals(10_500L, lines[0].timestampMs)
        assertEquals("First line", lines[0].text)
        assertEquals(25_000L, lines[1].timestampMs)
        assertEquals("Repeated chorus", lines[1].text)
        assertEquals(62_250L, lines[2].timestampMs)
    }

    @Test
    fun findActiveLineIndex_tracksPlaybackPosition() {
        val lines = LyricsParser.parseLrc(
            """
            [00:05.00] Line one
            [00:15.00] Line two
            [00:30.00] Line three
            """.trimIndent()
        )
        assertEquals(-1, LyricsParser.findActiveLineIndex(lines, 1_000L))
        assertEquals(0, LyricsParser.findActiveLineIndex(lines, 5_100L))
        assertEquals(1, LyricsParser.findActiveLineIndex(lines, 20_000L))
        assertEquals(2, LyricsParser.findActiveLineIndex(lines, 45_000L))
    }

    @Test
    fun parseKrc_extractsWordTimingsAndText() {
        val krc = "[1000,2000]<0,500,0>Hello <500,700,0>world"
        val lines = LyricsParser.parseKrc(krc)
        assertEquals(1, lines.size)
        assertEquals("Hello world", lines[0].text)
        assertEquals(2, lines[0].words.size)
        assertEquals(1000L, lines[0].words[0].startMs)
        assertEquals(2200L, lines[0].words[1].endMs)
    }

    @Test
    fun parseTtml_extractsParagraphBeginTimes() {
        val ttml = """<tt><body><div><p begin="00:01:02.500">Crimson sky</p></div></body></tt>"""
        val lines = LyricsParser.parseTtml(ttml)
        assertEquals(1, lines.size)
        assertEquals(62_500L, lines[0].timestampMs)
        assertEquals("Crimson sky", lines[0].text)
    }

    @Test
    fun innerTubeParser_parsesDurationCorrectly() {
        assertEquals(215_000L, InnerTubeParser.parseDurationMs("3:35"))
        assertEquals(3_723_000L, InnerTubeParser.parseDurationMs("1:02:03"))
        assertEquals(0L, InnerTubeParser.parseDurationMs(null))
    }

    @Test
    fun deduplicateTracks_preservesDistinctProviders() {
        val t1 = Track("abc", ProviderId.INNERTUBE, "abc", "Song", "Artist")
        val t2 = Track("abc", ProviderId.INNERTUBE, "abc", "Song Dup", "Artist")
        val t3 = Track("abc", ProviderId.LOCAL, "abc", "Song", "Artist", localUri = "content://1")
        val deduped = listOf(t1, t2, t3).deduplicateTracks()
        assertEquals(2, deduped.size)
        assertTrue(deduped.any { it.providerId == ProviderId.INNERTUBE })
        assertTrue(deduped.any { it.providerId == ProviderId.LOCAL })
    }

    @Test
    fun notificationMetadataFormatter_prefersActiveLyricAndFallsBackToArtist() {
        assertEquals(
            "Falling through the crimson night",
            NotificationMetadataFormatter.computeArtistLine("The Weeknd", "  Falling through the crimson night  "),
        )
        assertEquals(
            "The Weeknd",
            NotificationMetadataFormatter.computeArtistLine("The Weeknd", "   "),
        )
        assertEquals(
            "Unknown artist",
            NotificationMetadataFormatter.computeArtistLine(null, null),
        )
    }

    @Test
    fun notificationMetadataFormatter_computesPrevNextAvailability() {
        assertEquals(false to false, NotificationMetadataFormatter.computeNavigationAvailability(0, -1, RepeatMode.OFF))
        assertEquals(true to true, NotificationMetadataFormatter.computeNavigationAvailability(5, 0, RepeatMode.OFF))
        assertEquals(true to false, NotificationMetadataFormatter.computeNavigationAvailability(5, 4, RepeatMode.OFF))
        assertEquals(true to true, NotificationMetadataFormatter.computeNavigationAvailability(5, 4, RepeatMode.ALL))
        assertEquals(true to true, NotificationMetadataFormatter.computeNavigationAvailability(1, 0, RepeatMode.ALL))
    }

    @Test
    fun libraryFilters_filtersAndSortsTracksCorrectly() {
        val a = Track("1", ProviderId.LOCAL, "1", "Zeta", "Bravo", durationMs = 120_000L)
        val b = Track("2", ProviderId.LOCAL, "2", "Alpha", "Charlie", durationMs = 300_000L)
        val c = Track("3", ProviderId.LOCAL, "3", "Beta", "Alpha", durationMs = 180_000L)
        val list = listOf(a, b, c)

        assertEquals(listOf("Alpha", "Beta", "Zeta"), LibraryFilters.filterAndSortTracks(list, "", LibrarySortOrder.TITLE_ASC).map { it.title })
        assertEquals(listOf("Beta", "Zeta", "Alpha"), LibraryFilters.filterAndSortTracks(list, "", LibrarySortOrder.ARTIST_ASC).map { it.title })
        assertEquals(listOf("Alpha", "Beta", "Zeta"), LibraryFilters.filterAndSortTracks(list, "", LibrarySortOrder.DURATION_DESC).map { it.title })
        assertEquals(listOf("Zeta"), LibraryFilters.filterAndSortTracks(list, "bravo", LibrarySortOrder.DEFAULT).map { it.title })
    }

    @Test
    fun libraryFilters_buildsSmartPlaylistsRankedByPlayCount() {
        val t1 = Track("1", ProviderId.LOCAL, "1", "Track One", "A")
        val t2 = Track("2", ProviderId.LOCAL, "2", "Track Two", "B")
        val history = listOf(t1, t2, t2, t2)
        val smart = LibraryFilters.buildSmartPlaylists(history, listOf(t1), listOf(t1, t2))
        val mostPlayed = smart.first { it.kind == SmartPlaylistKind.MOST_PLAYED }
        assertEquals("Track Two", mostPlayed.tracks.first().title)
        assertTrue(smart.any { it.kind == SmartPlaylistKind.FAVORITES_MIX })
        assertTrue(smart.any { it.kind == SmartPlaylistKind.OFFLINE_LOCAL })
    }

    @Test
    fun historyTimelineGrouper_groupsChronologicalBucketsAccurately() {
        val now = 1_766_200_000_000L // fixed anchor timestamp
        val day = 86_400_000L
        val t1 = Track("1", ProviderId.LOCAL, "1", "Echoes", "AUREN Artist")
        val t2 = Track("2", ProviderId.LOCAL, "2", "Mirage", "AUREN Artist")
        val t3 = Track("3", ProviderId.LOCAL, "3", "Nocturne", "AUREN Artist")
        val t4 = Track("4", ProviderId.LOCAL, "4", "Velvet", "AUREN Artist")
        val entries = listOf(
            com.auren.music.domain.model.HistoryTimelineEntry(1L, t1, now - 5 * 60_000L),
            com.auren.music.domain.model.HistoryTimelineEntry(2L, t2, now - day),
            com.auren.music.domain.model.HistoryTimelineEntry(3L, t3, now - 3 * day),
            com.auren.music.domain.model.HistoryTimelineEntry(4L, t4, now - 14 * day),
        )
        val sections = com.auren.music.domain.model.HistoryTimelineGrouper.group(entries, nowEpochMs = now)
        val buckets = sections.map { it.bucket }
        assertTrue(com.auren.music.domain.model.HistoryBucket.TODAY in buckets)
        assertTrue(com.auren.music.domain.model.HistoryBucket.YESTERDAY in buckets)
        assertTrue(com.auren.music.domain.model.HistoryBucket.EARLIER_THIS_WEEK in buckets)
        assertTrue(com.auren.music.domain.model.HistoryBucket.PREVIOUS_DATES in buckets)
        assertEquals("5m ago", com.auren.music.domain.model.HistoryTimelineGrouper.formatPlaybackTime(now - 5 * 60_000L, now))
        assertEquals("Just now", com.auren.music.domain.model.HistoryTimelineGrouper.formatPlaybackTime(now - 10_000L, now))
    }

    @Test
    fun historyTimelineGrouper_deduplicatesRepeatedTracksKeepingLatest() {
        val now = 1_766_200_000_000L
        val day = 86_400_000L
        val repeated = Track("1", ProviderId.LOCAL, "1", "Echoes", "AUREN Artist")
        val other = Track("2", ProviderId.LOCAL, "2", "Pulse", "AUREN Artist")
        val entries = listOf(
            com.auren.music.domain.model.HistoryTimelineEntry(1L, repeated, now - 2 * day),
            com.auren.music.domain.model.HistoryTimelineEntry(2L, other, now - day),
            com.auren.music.domain.model.HistoryTimelineEntry(3L, repeated, now - 2 * 60_000L),
        )
        val sections = com.auren.music.domain.model.HistoryTimelineGrouper.group(entries, nowEpochMs = now)
        val flat = sections.flatMap { it.entries }
        assertEquals(2, flat.size)
        assertEquals(3L, flat.first().historyId)
        assertEquals(com.auren.music.domain.model.HistoryBucket.TODAY, sections.first().bucket)
    }

    @Test
    fun playerArtworkStyle_parsesAllFiveStyles() {
        val styles = com.auren.music.domain.model.PlayerArtworkStyle.entries
        assertEquals(5, styles.size)
        styles.forEach { style ->
            assertEquals(style, com.auren.music.domain.model.PlayerArtworkStyle.fromKey(style.name))
        }
        assertEquals(
            com.auren.music.domain.model.PlayerArtworkStyle.FULL,
            com.auren.music.domain.model.PlayerArtworkStyle.fromKey("UNKNOWN_STYLE"),
        )
    }

    @Test
    fun artworkUrlNormalizer_upgradesSizesAndHttpsCleanly() {
        val rawGoogle = "http://lh3.googleusercontent.com/abc123=w60-h60-l90-rj"
        assertEquals(
            "https://lh3.googleusercontent.com/abc123=w640-h640-l90-rj",
            com.auren.music.domain.model.ArtworkUrlNormalizer.normalize(rawGoogle, 544),
        )
        val thumb220 = com.auren.music.domain.model.ArtworkUrlNormalizer.normalize(rawGoogle, 220)
        val thumb240 = com.auren.music.domain.model.ArtworkUrlNormalizer.normalize(rawGoogle, 240)
        val thumb360 = com.auren.music.domain.model.ArtworkUrlNormalizer.normalize(rawGoogle, 360)
        assertEquals("https://lh3.googleusercontent.com/abc123=w320-h320-l90-rj", thumb220)
        assertEquals(thumb220, thumb240)
        assertEquals(thumb220, thumb360)
        val rawYt = "//i.ytimg.com/vi/xyz/default.jpg"
        assertEquals(
            "https://i.ytimg.com/vi/xyz/hqdefault.jpg",
            com.auren.music.domain.model.ArtworkUrlNormalizer.normalize(rawYt),
        )
        assertEquals(
            "content://media/external/audio/albumart/42",
            com.auren.music.domain.model.ArtworkUrlNormalizer.normalize("content://media/external/audio/albumart/42"),
        )
    }

    @Test
    fun equalizerBridge_clampsBandsAndFormatsDbReadout() {
        val clamped = com.auren.music.playback.EqualizerBridge.clampBands(listOf(-2f, 0.5f, 3f))
        assertEquals(listOf(-1f, 0.5f, 1f, 0f, 0f), clamped)
        assertEquals("0 dB", com.auren.music.playback.EqualizerBridge.formatDb(0f))
        assertEquals("+15 dB", com.auren.music.playback.EqualizerBridge.formatDb(1f))
        assertEquals("-15 dB", com.auren.music.playback.EqualizerBridge.formatDb(-1f))
        assertEquals(5, com.auren.music.playback.EqualizerBridge.presetBands("Bass Boost").size)
    }

    @Test
    fun equalizerBridge_updatesBandsIndependentlyAndSnapsCenterDetent() {
        val start = listOf(0f, 0f, 0f, 0f, 0f)
        val afterBand0 = com.auren.music.playback.EqualizerBridge.updateBand(start, 0, 0.6f)
        val afterBand3 = com.auren.music.playback.EqualizerBridge.updateBand(afterBand0, 3, -0.45f)
        assertEquals(listOf(0.6f, 0f, 0f, -0.45f, 0f), afterBand3)

        val resetBand0 = com.auren.music.playback.EqualizerBridge.updateBand(afterBand3, 0, 0f)
        assertEquals(listOf(0f, 0f, 0f, -0.45f, 0f), resetBand0)

        assertEquals(0f, com.auren.music.playback.EqualizerBridge.snapCenterDetent(0.02f), 0.0001f)
        assertEquals(0f, com.auren.music.playback.EqualizerBridge.snapCenterDetent(-0.03f), 0.0001f)
        assertEquals(0.4f, com.auren.music.playback.EqualizerBridge.snapCenterDetent(0.4f), 0.0001f)
        assertEquals(1f, com.auren.music.playback.EqualizerBridge.snapCenterDetent(0.99f), 0.0001f)
        assertEquals(-1f, com.auren.music.playback.EqualizerBridge.snapCenterDetent(-0.99f), 0.0001f)
    }

    @Test
    fun notificationMetadataFormatter_clampsResumePositionSafely() {
        assertEquals(0L, NotificationMetadataFormatter.clampResumePositionMs(-500L, 180_000L))
        assertEquals(74_200L, NotificationMetadataFormatter.clampResumePositionMs(74_200L, 180_000L))
        assertEquals(179_800L, NotificationMetadataFormatter.clampResumePositionMs(185_000L, 180_000L))
        assertEquals(45_000L, NotificationMetadataFormatter.clampResumePositionMs(45_000L, 0L))
    }

    @Test
    fun equalizerBridge_resolvesActiveBandsAndInterpolatesHardwareBands() {
        val custom = listOf(0.5f, -0.25f, 0f, 0.75f, 1.0f)
        assertEquals(
            custom,
            com.auren.music.playback.EqualizerBridge.resolveActiveBands("Custom", custom),
        )
        assertEquals(
            com.auren.music.playback.EqualizerBridge.presetBands("Rock"),
            com.auren.music.playback.EqualizerBridge.resolveActiveBands("Rock", custom),
        )

        // Exact 5-band mapping
        assertEquals(1500, com.auren.music.playback.EqualizerBridge.mapBandLevelMillibels(custom, 4, 5, -1500, 1500))
        assertEquals(750, com.auren.music.playback.EqualizerBridge.mapBandLevelMillibels(custom, 0, 5, -1500, 1500))
        assertEquals(0, com.auren.music.playback.EqualizerBridge.mapBandLevelMillibels(custom, 2, 5, -1500, 1500))

        // Midpoint interpolation on a 9-band hardware EQ between band 0 (0.5) and band 1 (-0.25) -> 0.125 * 1500 = 187 mB
        assertEquals(187, com.auren.music.playback.EqualizerBridge.mapBandLevelMillibels(custom, 1, 9, -1500, 1500))
        assertEquals(1500, com.auren.music.playback.EqualizerBridge.mapBandLevelMillibels(custom, 8, 9, -1500, 1500))
    }

    @Test
    fun equalizerBridge_syncSnapshotUpdatesStateAtomicallyBeforeReapply() {
        var observedEnabled: Boolean? = null
        var observedPreset: String? = null
        var observedBands: List<Float>? = null
        com.auren.music.playback.EqualizerBridge.clear()
        com.auren.music.playback.EqualizerBridge.bind(
            onToggle = { },
            onPreset = { },
            onCustomBands = { },
            onReapply = {
                observedEnabled = com.auren.music.playback.EqualizerBridge.lastEnabled
                observedPreset = com.auren.music.playback.EqualizerBridge.lastPreset
                observedBands = com.auren.music.playback.EqualizerBridge.resolveActiveBands()
            },
        )
        com.auren.music.playback.EqualizerBridge.syncSnapshot(
            enabled = true,
            preset = "Bass Boost",
            customBands = listOf(0f, 0f, 0f, 0f, 0f),
        )
        assertEquals(true, observedEnabled)
        assertEquals("Bass Boost", observedPreset)
        assertEquals(com.auren.music.playback.EqualizerBridge.presetBands("Bass Boost"), observedBands)
        com.auren.music.playback.EqualizerBridge.clear()
    }

    @Test
    fun playbackTransitionGuard_blocksStaleEchoesAndRapidLoops() {
        val guard = com.auren.music.playback.PlaybackTransitionGuard(
            suppressWindowMs = 800L,
            failureCooldownMs = 2_000L,
            rapidWindowMs = 1_500L,
            maxRapidAutoTransitions = 2,
        )

        // IPC suppression ignores stale track echoes and playlist-changed notifications inside window
        guard.beginExpectedSync("track_b", nowMs = 1_000L)
        assertEquals(
            true,
            guard.shouldIgnoreTransition("track_a", androidx.media3.common.Player.MEDIA_ITEM_TRANSITION_REASON_SEEK, 1_100L),
        )
        assertEquals(
            true,
            guard.shouldIgnoreTransition("track_b", androidx.media3.common.Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED, 1_200L),
        )
        // Expected real transition passes and clears window
        assertEquals(
            false,
            guard.shouldIgnoreTransition("track_b", androidx.media3.common.Player.MEDIA_ITEM_TRANSITION_REASON_SEEK, 1_300L),
        )

        // Failure cooldown blocks immediate auto-retry loops
        guard.recordFailure("track_bad", nowMs = 2_000L)
        assertEquals(false, guard.allowAutoResolve(1, "track_bad", nowMs = 2_500L))
        assertEquals(true, guard.allowAutoResolve(1, "track_bad", nowMs = 4_100L))

        // Rapid auto-transition circuit breaker stops runaway queue spin
        assertEquals(true, guard.allowAutoResolve(2, "track_c", nowMs = 4_200L))
        assertEquals(false, guard.allowAutoResolve(3, "track_d", nowMs = 4_300L))
        guard.resetAutoBreaker()
        assertEquals(true, guard.allowAutoResolve(3, "track_d", nowMs = 4_400L))

        // In-flight deduplication prevents cancelling/restarting same resolve
        guard.markResolving(3, "track_d")
        assertEquals(true, guard.isAlreadyResolving(3, "track_d"))
        assertEquals(false, guard.allowAutoResolve(3, "track_d", nowMs = 6_000L))
        guard.clearResolving(3, "track_d")
        assertEquals(false, guard.isAlreadyResolving(3, "track_d"))
    }

    @Test
    fun liquidGlassMath_computesSpecsOffsetsAndSafeClamps() {
        val clear = com.auren.music.ui.components.LiquidGlassMath.specFor(
            com.auren.music.ui.components.LiquidGlassStyle.CLEAR,
            elevated = true,
        )
        val regular = com.auren.music.ui.components.LiquidGlassMath.specFor(
            com.auren.music.ui.components.LiquidGlassStyle.REGULAR,
            elevated = true,
        )
        // Clear crystal optical lens keeps ultra-light center soften, minimal veil,
        // and stronger curved meniscus warp & prism dispersion than Regular frost.
        assertTrue(regular.veilAlpha > clear.veilAlpha)
        assertTrue(regular.blurDp > clear.blurDp)
        assertTrue(clear.blurDp <= 2.5f)
        assertTrue(clear.veilAlpha < 0.10f)
        assertTrue(clear.saturation > regular.saturation)
        assertTrue(clear.refractionPx >= 36f)
        assertTrue(clear.refractionPx > regular.refractionPx)
        assertTrue(clear.chromaticPx > regular.chromaticPx)
        assertTrue(clear.innerTroughAlpha > 0f)

        val rel = com.auren.music.ui.components.LiquidGlassMath.computeBackdropOffset(
            surfaceRootPos = androidx.compose.ui.geometry.Offset(20f, 640f),
            backdropRootPos = androidx.compose.ui.geometry.Offset(0f, 40f),
        )
        assertEquals(-20f, rel.x, 0.001f)
        assertEquals(-600f, rel.y, 0.001f)

        // Smooth metaball liquid merge produces strictly lower SDF value when shapes touch
        val smin = com.auren.music.ui.components.LiquidGlassMath.smoothMin(2f, 2f, 12f)
        assertTrue(smin < 2f)

        // Bevel lens profile peaks at outer rim (0px) and drops to 0 at flat interior
        val edgeLens = com.auren.music.ui.components.LiquidGlassMath.computeBevelLensFactor(0f, 24f)
        val innerLens = com.auren.music.ui.components.LiquidGlassMath.computeBevelLensFactor(24f, 24f)
        assertEquals(1f, edgeLens, 0.001f)
        assertEquals(0f, innerLens, 0.001f)

        assertEquals(72f, com.auren.music.ui.components.LiquidGlassMath.clampBlurRadiusPx(40f, 3f), 0.001f)
        assertEquals(0.6f, com.auren.music.ui.components.LiquidGlassMath.clampBlurRadiusPx(0f, 2f), 0.001f)
        assertEquals(30f, com.auren.music.ui.components.LiquidGlassMath.clampCornerRadiusPx(80f, 120f, 60f), 0.001f)
    }
}
