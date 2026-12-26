package com.auren.music.data.repository

import com.auren.music.domain.model.AlbumRef
import com.auren.music.domain.model.ArtistRef
import com.auren.music.domain.model.HomeCardItem
import com.auren.music.domain.model.HomeSection
import com.auren.music.domain.model.Track

data class SeedArtistCandidate(
    val name: String,
    val artistId: String? = null,
    val sampleTrack: Track? = null,
)

/**
 * Pure recommendation helper for "Similar to / More like [Artist]" Home shelves.
 * Ensures the seed artist is strictly excluded (primary, album, card, and featured credits)
 * and interleaves songs, albums, and similar artists into a balanced carousel.
 */
object SimilarArtistRecommendationBuilder {

    private val IGNORED_ARTIST_NAMES = setOf(
        "unknown",
        "unknown artist",
        "single",
        "various artists",
        "va",
        "music",
    )

    private val FEATURED_REGEX = Regex(
        """(?:\bfeat\.?|\bft\.?|\bfeaturing|\bwith)\s+([^)\]\-]+)""",
        RegexOption.IGNORE_CASE,
    )

    private val SIMILAR_TITLE_REGEX = Regex(
        """^\s*(?:more\s+like|similar\s+to|because\s+you\s+listened\s+to|fans\s+of)\s+(.+?)\s*$""",
        RegexOption.IGNORE_CASE,
    )

    private val NON_TOKEN_CHARS = Regex("""[^\p{L}\p{N}$']+""")
    private val MULTI_SPACE = Regex("""\s+""")

    fun normalizeArtistName(raw: String): String =
        raw.lowercase()
            .replace(NON_TOKEN_CHARS, " ")
            .replace(MULTI_SPACE, " ")
            .trim()

    fun primaryArtistName(rawCredit: String): String =
        rawCredit
            .split(Regex(""",|&|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b""", RegexOption.IGNORE_CASE))
            .firstOrNull()
            ?.trim()
            .orEmpty()

    fun extractSeedArtists(tracks: List<Track>): List<SeedArtistCandidate> {
        val byNormalized = LinkedHashMap<String, SeedArtistCandidate>()
        for (track in tracks) {
            val raw = track.artist.trim()
            if (raw.isBlank()) continue
            val candidateName = primaryArtistName(raw).ifBlank { raw }
            val key = normalizeArtistName(candidateName)
            if (key.isBlank() || key in IGNORED_ARTIST_NAMES) continue

            val validId = track.artistId?.takeIf { it.isNotBlank() && it != "unknown" }
            val existing = byNormalized[key]
            if (existing == null) {
                byNormalized[key] = SeedArtistCandidate(
                    name = candidateName,
                    artistId = validId,
                    sampleTrack = track,
                )
            } else if (existing.artistId == null && validId != null) {
                byNormalized[key] = existing.copy(artistId = validId, sampleTrack = existing.sampleTrack ?: track)
            }
        }
        return byNormalized.values.toList()
    }

    /** Whole-token normalized match preventing partial unrelated false positives. */
    fun matchesArtistCredit(creditText: String?, seedArtistName: String): Boolean {
        if (creditText.isNullOrBlank()) return false
        val needle = normalizeArtistName(seedArtistName)
        if (needle.isBlank()) return false
        val haystack = normalizeArtistName(creditText)
        if (haystack.isBlank()) return false
        return Regex("""(?:^|\s)${Regex.escape(needle)}(?:\s|$)""").containsMatchIn(haystack)
    }

    /** Detects featured seed-artist credits inside track titles (e.g. "Song (feat. Playboi Carti)"). */
    fun titleFeaturesSeedArtist(title: String, seedArtistName: String): Boolean {
        if (title.isBlank() || seedArtistName.isBlank()) return false
        return FEATURED_REGEX.findAll(title).any { match ->
            matchesArtistCredit(match.groupValues[1], seedArtistName)
        }
    }

    fun isSeedTrack(track: Track, seedArtistName: String, seedArtistId: String?): Boolean {
        if (!seedArtistId.isNullOrBlank() && track.artistId == seedArtistId) return true
        if (matchesArtistCredit(track.artist, seedArtistName)) return true
        return titleFeaturesSeedArtist(track.title, seedArtistName)
    }

    fun isSeedAlbum(album: AlbumRef, seedArtistName: String, seedArtistId: String?): Boolean {
        if (matchesArtistCredit(album.artistName, seedArtistName)) return true
        return titleFeaturesSeedArtist(album.title, seedArtistName)
    }

    fun isSeedArtist(artist: ArtistRef, seedArtistName: String, seedArtistId: String?): Boolean {
        if (!seedArtistId.isNullOrBlank() && artist.id == seedArtistId) return true
        return matchesArtistCredit(artist.name, seedArtistName)
    }

    fun extractSimilarSeedFromTitle(title: String): String? {
        val m = SIMILAR_TITLE_REGEX.find(title) ?: return null
        return m.groupValues[1].trim().trimEnd('.', '!', '?').takeIf { it.isNotBlank() }
    }

    fun isUpstreamArtistOnlySimilarShelf(section: HomeSection): Boolean {
        val titleTrimmed = section.title.trim()
        val isSimilarLike = extractSimilarSeedFromTitle(titleTrimmed) != null ||
            titleTrimmed.equals("fans might also like", ignoreCase = true)
        return isSimilarLike &&
            section.items.isNotEmpty() &&
            section.items.all { it is HomeCardItem.ArtistItem }
    }

    /**
     * Filters or supersedes upstream "More like / Similar to" shelves so stale
     * self-referential or artist-only rows never leak into Home.
     */
    fun sanitizeUpstreamSection(
        section: HomeSection,
        supersededSeedsNormalized: Set<String>,
    ): HomeSection? {
        val seed = extractSimilarSeedFromTitle(section.title)
        if (seed != null && normalizeArtistName(seed) in supersededSeedsNormalized) {
            return null
        }
        if (isUpstreamArtistOnlySimilarShelf(section)) {
            return null
        }
        if (seed == null) return section

        val cleanedItems = section.items.filterNot { item ->
            when (item) {
                is HomeCardItem.TrackItem -> isSeedTrack(item.track, seed, null)
                is HomeCardItem.AlbumItem -> isSeedAlbum(item.album, seed, null)
                is HomeCardItem.ArtistItem -> isSeedArtist(item.artist, seed, null)
                is HomeCardItem.PlaylistItem -> false
            }
        }
        if (cleanedItems.isEmpty() || cleanedItems.all { it is HomeCardItem.ArtistItem }) {
            return null
        }
        return section.copy(items = cleanedItems, isListStyle = false)
    }

    /**
     * Strictly removes every item matching the seed artist, deduplicates by stable key,
     * and interleaves round-robin (`Track -> Album -> Artist -> ...`) so songs, albums,
     * and similar artists are immediately visible together.
     */
    fun buildBalancedMix(
        seedArtistName: String,
        seedArtistId: String?,
        tracks: List<Track>,
        albums: List<AlbumRef>,
        artists: List<ArtistRef>,
        maxTracks: Int = 8,
        maxAlbums: Int = 4,
        maxArtists: Int = 4,
    ): List<HomeCardItem> {
        val cleanTracks = tracks
            .filterNot { isSeedTrack(it, seedArtistName, seedArtistId) }
            .distinctBy { it.compositeKey }
            .take(maxTracks)
        val cleanAlbums = albums
            .filterNot { isSeedAlbum(it, seedArtistName, seedArtistId) }
            .distinctBy { "${it.providerId}:${it.id}" }
            .take(maxAlbums)
        val cleanArtists = artists
            .filterNot { isSeedArtist(it, seedArtistName, seedArtistId) }
            .distinctBy { "${it.providerId}:${it.id}" }
            .take(maxArtists)

        val interleaved = ArrayList<HomeCardItem>(cleanTracks.size + cleanAlbums.size + cleanArtists.size)
        val maxLen = maxOf(cleanTracks.size, cleanAlbums.size, cleanArtists.size)
        for (i in 0 until maxLen) {
            cleanTracks.getOrNull(i)?.let { interleaved.add(HomeCardItem.TrackItem(it)) }
            cleanAlbums.getOrNull(i)?.let { interleaved.add(HomeCardItem.AlbumItem(it)) }
            cleanArtists.getOrNull(i)?.let { interleaved.add(HomeCardItem.ArtistItem(it)) }
        }
        return interleaved
    }
}
