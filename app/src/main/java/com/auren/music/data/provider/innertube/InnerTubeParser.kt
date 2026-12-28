package com.auren.music.data.provider.innertube

import com.auren.music.domain.model.AlbumDetail
import com.auren.music.domain.model.AlbumRef
import com.auren.music.domain.model.ArtistDetail
import com.auren.music.domain.model.ArtistRef
import com.auren.music.domain.model.HomeCardItem
import com.auren.music.domain.model.HomeSection
import com.auren.music.domain.model.PlaylistDetail
import com.auren.music.domain.model.PlaylistSummary
import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.SearchResultPage
import com.auren.music.domain.model.Track
import com.auren.music.domain.model.TrackAvailability
import org.json.JSONArray
import org.json.JSONObject

/**
 * Null-safe parser for YouTube Music InnerTube (WEB_REMIX) responses.
 * Never fabricates metadata for missing fields.
 */
object InnerTubeParser {

    fun parseSearchSuggestions(root: JSONObject): List<String> {
        val out = LinkedHashSet<String>()
        val contents = root.optJSONArray("contents") ?: return emptyList()
        for (i in 0 until contents.length()) {
            val section = contents.optJSONObject(i)
                ?.optJSONObject("searchSuggestionsSectionRenderer") ?: continue
            val items = section.optJSONArray("contents") ?: continue
            for (j in 0 until items.length()) {
                val renderer = items.optJSONObject(j)
                    ?.optJSONObject("searchSuggestionRenderer") ?: continue
                val text = extractRunsText(renderer.optJSONObject("suggestion"))
                    ?: renderer.optJSONObject("navigationEndpoint")
                        ?.optJSONObject("searchEndpoint")
                        ?.optString("query")
                        ?.takeIf { it.isNotBlank() }
                if (!text.isNullOrBlank()) out.add(text)
            }
        }
        return out.toList()
    }

    fun parseSearchResponse(root: JSONObject): SearchResultPage {
        val tracks = mutableListOf<Track>()
        val artists = mutableListOf<ArtistRef>()
        val albums = mutableListOf<AlbumRef>()
        val playlists = mutableListOf<PlaylistSummary>()
        var continuation: String? = null

        val sectionContents = findSectionListContents(root)
            ?: root.optJSONObject("continuationContents")
                ?.optJSONObject("musicShelfContinuation")
                ?.let { shelf ->
                    continuation = extractContinuation(shelf)
                    JSONArray().put(JSONObject().put("musicShelfRenderer", shelf))
                }

        if (sectionContents != null) {
            for (i in 0 until sectionContents.length()) {
                val obj = sectionContents.optJSONObject(i) ?: continue
                obj.optJSONObject("musicCardShelfRenderer")?.let { card ->
                    parseCardShelfItem(card, tracks, artists, albums, playlists)
                }
                obj.optJSONObject("musicShelfRenderer")?.let { shelf ->
                    if (continuation == null) continuation = extractContinuation(shelf)
                    val items = shelf.optJSONArray("contents") ?: return@let
                    for (j in 0 until items.length()) {
                        val listItem = items.optJSONObject(j)
                            ?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                        parseResponsiveItem(listItem, tracks, artists, albums, playlists)
                    }
                }
            }
        }

        return SearchResultPage(
            tracks = tracks.distinctBy { it.compositeKey },
            artists = artists.distinctBy { it.id },
            albums = albums.distinctBy { it.id },
            playlists = playlists.distinctBy { it.id },
            continuation = continuation,
        )
    }

    fun parseHomeContinuationToken(root: JSONObject): String? {
        val sectionList = root.optJSONObject("contents")
            ?.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?: root.optJSONObject("continuationContents")
                ?.optJSONObject("sectionListContinuation")
            ?: return null

        return sectionList.optJSONArray("continuations")
            ?.optJSONObject(0)
            ?.optJSONObject("nextContinuationData")
            ?.optString("continuation")
            ?.takeIf { it.isNotBlank() }
    }

    fun parseHomeSections(root: JSONObject): List<HomeSection> {
        val sections = mutableListOf<HomeSection>()
        val sectionContents = findSectionListContents(root)
            ?: root.optJSONObject("continuationContents")
                ?.optJSONObject("sectionListContinuation")
                ?.optJSONArray("contents")
            ?: return emptyList()

        for (i in 0 until sectionContents.length()) {
            val container = sectionContents.optJSONObject(i) ?: continue
            val carousel = container.optJSONObject("musicCarouselShelfRenderer")
            if (carousel != null) {
                val header = carousel.optJSONObject("header")
                    ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                val title = extractRunsText(header?.optJSONObject("title")) ?: continue
                val strapline = extractRunsText(header?.optJSONObject("strapline"))
                val contents = carousel.optJSONArray("contents") ?: continue
                val cardItems = mutableListOf<HomeCardItem>()
                for (j in 0 until contents.length()) {
                    val item = contents.optJSONObject(j) ?: continue
                    item.optJSONObject("musicTwoRowItemRenderer")?.let { twoRow ->
                        parseTwoRowItem(twoRow)?.let { cardItems.add(it) }
                    }
                    item.optJSONObject("musicResponsiveListItemRenderer")?.let { row ->
                        parseResponsiveTrack(row)?.let { cardItems.add(HomeCardItem.TrackItem(it)) }
                    }
                }
                if (cardItems.isNotEmpty()) {
                    sections.add(
                        HomeSection(
                            id = "home_${title.lowercase().replace(Regex("[^a-z0-9]+"), "_")}_$i",
                            title = title,
                            subtitle = strapline,
                            items = cardItems,
                            isListStyle = title.contains("Quick", ignoreCase = true) ||
                                title.contains("Trending", ignoreCase = true),
                        )
                    )
                }
            }
            val shelf = container.optJSONObject("musicShelfRenderer")
            if (shelf != null) {
                val title = extractRunsText(shelf.optJSONObject("title")) ?: continue
                val contents = shelf.optJSONArray("contents") ?: continue
                val tracks = mutableListOf<HomeCardItem>()
                for (j in 0 until contents.length()) {
                    val row = contents.optJSONObject(j)
                        ?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                    parseResponsiveTrack(row)?.let { tracks.add(HomeCardItem.TrackItem(it)) }
                }
                if (tracks.isNotEmpty()) {
                    sections.add(
                        HomeSection(
                            id = "shelf_${title.lowercase().replace(Regex("[^a-z0-9]+"), "_")}_$i",
                            title = title,
                            items = tracks,
                            isListStyle = true,
                        )
                    )
                }
            }
        }
        return sections
    }

    fun parseArtistDetail(artistId: String, root: JSONObject): ArtistDetail {
        val header = root.optJSONObject("header")
            ?.optJSONObject("musicImmersiveHeaderRenderer")
            ?: root.optJSONObject("header")?.optJSONObject("musicVisualHeaderRenderer")
        val name = extractRunsText(header?.optJSONObject("title")) ?: "Artist"
        val description = extractRunsText(header?.optJSONObject("description"))
        val subscribers = extractRunsText(
            header?.optJSONObject("subscriptionButton")
                ?.optJSONObject("subscribeButtonRenderer")
                ?.optJSONObject("subscriberCountText")
        )
        val artworkUrl = extractBestThumbnail(header?.optJSONObject("thumbnail"))

        val topTracks = mutableListOf<Track>()
        val albums = mutableListOf<AlbumRef>()
        val singles = mutableListOf<AlbumRef>()
        val related = mutableListOf<ArtistRef>()

        val sectionContents = findSectionListContents(root)
        if (sectionContents != null) {
            for (i in 0 until sectionContents.length()) {
                val obj = sectionContents.optJSONObject(i) ?: continue
                obj.optJSONObject("musicShelfRenderer")?.let { shelf ->
                    val contents = shelf.optJSONArray("contents") ?: return@let
                    for (j in 0 until contents.length()) {
                        val row = contents.optJSONObject(j)
                            ?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                        parseResponsiveTrack(row, fallbackArtist = name, fallbackArtistId = artistId)
                            ?.let { topTracks.add(it) }
                    }
                }
                obj.optJSONObject("musicCarouselShelfRenderer")?.let { carousel ->
                    val headerTitle = extractRunsText(
                        carousel.optJSONObject("header")
                            ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                            ?.optJSONObject("title")
                    ).orEmpty()
                    val contents = carousel.optJSONArray("contents") ?: return@let
                    for (j in 0 until contents.length()) {
                        val twoRow = contents.optJSONObject(j)
                            ?.optJSONObject("musicTwoRowItemRenderer") ?: continue
                        val parsed = parseTwoRowItem(twoRow, fallbackArtist = name) ?: continue
                        when (parsed) {
                            is HomeCardItem.AlbumItem -> {
                                if (headerTitle.contains("Single", ignoreCase = true)) {
                                    singles.add(parsed.album)
                                } else {
                                    albums.add(parsed.album)
                                }
                            }
                            is HomeCardItem.ArtistItem -> related.add(parsed.artist)
                            is HomeCardItem.TrackItem -> topTracks.add(parsed.track)
                            is HomeCardItem.PlaylistItem -> Unit
                        }
                    }
                }
            }
        }

        return ArtistDetail(
            id = artistId,
            providerId = ProviderId.INNERTUBE,
            name = name,
            description = description,
            subscriberCount = subscribers,
            artworkUrl = artworkUrl,
            topTracks = topTracks.distinctBy { it.compositeKey },
            albums = albums.distinctBy { it.id },
            singles = singles.distinctBy { it.id },
            relatedArtists = related.distinctBy { it.id },
        )
    }

    fun parseAlbumDetail(albumId: String, root: JSONObject): AlbumDetail {
        val header = extractDetailHeader(root)
        val title = header.title ?: "Album"
        val headerArtist = header.artistName?.takeUnless { isNonArtistToken(it) }
        val year = header.releaseYear
            ?: header.subtitleParts.firstOrNull { it.matches(Regex("(19|20)\\d{2}")) }

        val tracks = mutableListOf<Track>()
        val sectionContents = findSectionListContents(root)
            ?: findSecondaryColumnSections(root)
        if (sectionContents != null) {
            for (i in 0 until sectionContents.length()) {
                val shelf = sectionContents.optJSONObject(i)
                    ?.optJSONObject("musicShelfRenderer")
                    ?: sectionContents.optJSONObject(i)?.optJSONObject("musicPlaylistShelfRenderer")
                    ?: continue
                val contents = shelf.optJSONArray("contents") ?: continue
                for (j in 0 until contents.length()) {
                    val row = contents.optJSONObject(j)
                        ?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                    parseResponsiveTrack(
                        renderer = row,
                        fallbackArtist = headerArtist,
                        fallbackArtistId = header.artistId,
                        fallbackAlbum = title,
                        fallbackAlbumId = albumId,
                        fallbackArtwork = header.artworkUrl,
                    )?.let { tracks.add(it) }
                }
            }
        }

        val resolvedArtist = headerArtist
            ?: tracks.firstOrNull { it.artist != "Unknown Artist" && !isNonArtistToken(it.artist) }?.artist
            ?: "Unknown Artist"
        val resolvedArtistId = header.artistId
            ?: tracks.firstOrNull { !it.artistId.isNullOrBlank() }?.artistId
        val normalizedTracks = tracks.map { t ->
            if (t.artist == "Unknown Artist" || isNonArtistToken(t.artist)) {
                t.copy(artist = resolvedArtist, artistId = t.artistId ?: resolvedArtistId)
            } else {
                t
            }
        }

        return AlbumDetail(
            id = albumId,
            providerId = ProviderId.INNERTUBE,
            title = title,
            artistName = resolvedArtist,
            artistId = resolvedArtistId,
            artworkUrl = header.artworkUrl,
            releaseYear = year,
            description = header.description,
            totalDurationMs = normalizedTracks.sumOf { it.durationMs },
            tracks = normalizedTracks,
        )
    }

    fun parsePlaylistDetail(playlistId: String, root: JSONObject): PlaylistDetail {
        val header = extractDetailHeader(root)
        val tracks = mutableListOf<Track>()
        val sectionContents = findSectionListContents(root)
            ?: findSecondaryColumnSections(root)
        if (sectionContents != null) {
            for (i in 0 until sectionContents.length()) {
                val shelf = sectionContents.optJSONObject(i)
                    ?.optJSONObject("musicPlaylistShelfRenderer")
                    ?: sectionContents.optJSONObject(i)?.optJSONObject("musicShelfRenderer")
                    ?: continue
                val contents = shelf.optJSONArray("contents") ?: continue
                for (j in 0 until contents.length()) {
                    val row = contents.optJSONObject(j)
                        ?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                    parseResponsiveTrack(row, fallbackArtwork = header.artworkUrl)
                        ?.let { tracks.add(it) }
                }
            }
        }

        val summary = PlaylistSummary(
            id = playlistId,
            providerId = ProviderId.INNERTUBE,
            name = header.title ?: "Playlist",
            description = header.description,
            creator = header.artistName?.takeUnless { isNonArtistToken(it) }
                ?: header.subtitleParts.firstOrNull { !isNonArtistToken(it) },
            artworkUrl = header.artworkUrl,
            trackCount = tracks.size,
            isLocalUserPlaylist = false,
        )
        return PlaylistDetail(summary = summary, tracks = tracks)
    }

    fun parseRelatedTracks(root: JSONObject): List<Track> {
        val tracks = mutableListOf<Track>()
        val watchNext = root.optJSONObject("contents")
            ?.optJSONObject("singleColumnMusicWatchNextResultsRenderer")
            ?.optJSONObject("tabbedRenderer")
            ?.optJSONObject("watchNextTabbedResultsRenderer")
        val contents = watchNext
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicQueueRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("playlistPanelRenderer")
            ?.optJSONArray("contents") ?: return emptyList()

        fun parsePanelVideo(item: JSONObject?) {
            if (item == null) return
            val videoId = item.optString("videoId").takeIf { it.isNotBlank() } ?: return
            val title = extractRunsText(item.optJSONObject("title")) ?: return
            val shortBylineRuns = item.optJSONObject("shortBylineText")?.optJSONArray("runs")
            val artist = extractArtistFromRuns(shortBylineRuns) ?: "Unknown Artist"
            val artistId = extractArtistIdFromRuns(shortBylineRuns)
            val durationMs = parseDurationMs(extractRunsText(item.optJSONObject("lengthText")))
            val artwork = extractBestThumbnail(item.optJSONObject("thumbnail"))
            tracks.add(
                Track(
                    id = videoId,
                    providerId = ProviderId.INNERTUBE,
                    externalId = videoId,
                    title = title,
                    artist = artist,
                    artistId = artistId,
                    durationMs = durationMs,
                    artworkUrl = artwork,
                    availability = TrackAvailability.PLAYABLE,
                )
            )
        }

        for (i in 0 until contents.length()) {
            val entry = contents.optJSONObject(i) ?: continue
            entry.optJSONObject("playlistPanelVideoRenderer")?.let {
                parsePanelVideo(it)
                continue
            }
            val wrapper = entry.optJSONObject("playlistPanelVideoWrapperRenderer")
            if (wrapper != null) {
                parsePanelVideo(
                    wrapper.optJSONObject("primaryRenderer")?.optJSONObject("playlistPanelVideoRenderer")
                )
                continue
            }
            val automix = entry.optJSONObject("automixPreviewVideoRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("automixPlaylistVideoRenderer")
            if (automix != null) {
                parsePanelVideo(automix)
            }
        }
        return tracks.distinctBy { it.compositeKey }
    }

    private fun parseCardShelfItem(
        card: JSONObject,
        tracks: MutableList<Track>,
        artists: MutableList<ArtistRef>,
        albums: MutableList<AlbumRef>,
        playlists: MutableList<PlaylistSummary>,
    ) {
        val title = extractRunsText(card.optJSONObject("title")) ?: return
        val subtitleRuns = card.optJSONObject("subtitle")?.optJSONArray("runs")
        val subtitle = extractRunsText(card.optJSONObject("subtitle")).orEmpty()
        val artwork = extractBestThumbnail(card.optJSONObject("thumbnail"))
        val titleEndpoint = card.optJSONObject("title")
            ?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optJSONObject("navigationEndpoint")
        val videoId = titleEndpoint?.optJSONObject("watchEndpoint")?.optString("videoId")
            ?.takeIf { it.isNotBlank() }
        val browseId = titleEndpoint?.optJSONObject("browseEndpoint")?.optString("browseId")
            ?.takeIf { it.isNotBlank() }

        when {
            videoId != null -> tracks.add(
                Track(
                    id = videoId,
                    providerId = ProviderId.INNERTUBE,
                    externalId = videoId,
                    title = title,
                    artist = extractArtistFromRuns(subtitleRuns)
                        ?: cleanFallbackSubtitle(subtitle)
                        ?: "Unknown Artist",
                    artistId = extractArtistIdFromRuns(subtitleRuns),
                    artworkUrl = artwork,
                )
            )
            browseId != null && browseId.startsWith("UC") -> artists.add(
                ArtistRef(id = browseId, name = title, providerId = ProviderId.INNERTUBE, artworkUrl = artwork)
            )
            browseId != null && (browseId.startsWith("MPREb_") || browseId.startsWith("OLAK5uy_")) -> albums.add(
                AlbumRef(
                    id = browseId,
                    title = title,
                    artistName = extractArtistFromRuns(subtitleRuns)
                        ?: cleanFallbackSubtitle(subtitle)
                        ?: "Unknown Artist",
                    providerId = ProviderId.INNERTUBE,
                    artworkUrl = artwork,
                    year = extractYearFromRuns(subtitleRuns),
                )
            )
            browseId != null && (browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("RDCLAK")) -> playlists.add(
                PlaylistSummary(
                    id = browseId,
                    providerId = ProviderId.INNERTUBE,
                    name = title,
                    creator = extractArtistFromRuns(subtitleRuns) ?: cleanFallbackSubtitle(subtitle),
                    artworkUrl = artwork,
                )
            )
        }
    }

    private fun parseResponsiveItem(
        renderer: JSONObject,
        tracks: MutableList<Track>,
        artists: MutableList<ArtistRef>,
        albums: MutableList<AlbumRef>,
        playlists: MutableList<PlaylistSummary>,
    ) {
        val nav = renderer.optJSONObject("navigationEndpoint")
        val browseId = nav?.optJSONObject("browseEndpoint")?.optString("browseId")
            ?.takeIf { it.isNotBlank() }
        val pageType = nav?.optJSONObject("browseEndpoint")
            ?.optJSONObject("browseEndpointContextSupportedConfigs")
            ?.optJSONObject("browseEndpointContextMusicConfig")
            ?.optString("pageType")

        when {
            pageType == "MUSIC_PAGE_TYPE_ARTIST" || (browseId != null && browseId.startsWith("UC")) -> {
                val title = extractFlexColumnText(renderer, 0) ?: return
                val id = browseId ?: return
                artists.add(
                    ArtistRef(
                        id = id,
                        name = title,
                        providerId = ProviderId.INNERTUBE,
                        artworkUrl = extractBestThumbnail(renderer.optJSONObject("thumbnail")),
                    )
                )
            }
            pageType == "MUSIC_PAGE_TYPE_ALBUM" || (browseId != null && browseId.startsWith("MPREb_")) -> {
                val title = extractFlexColumnText(renderer, 0) ?: return
                val id = browseId ?: return
                val sub = extractFlexColumnRuns(renderer, 1)
                albums.add(
                    AlbumRef(
                        id = id,
                        title = title,
                        artistName = extractArtistFromRuns(sub) ?: "Unknown Artist",
                        providerId = ProviderId.INNERTUBE,
                        artworkUrl = extractBestThumbnail(renderer.optJSONObject("thumbnail")),
                        year = extractYearFromRuns(sub),
                    )
                )
            }
            pageType == "MUSIC_PAGE_TYPE_PLAYLIST" || (browseId != null && (browseId.startsWith("VL") || browseId.startsWith("PL"))) -> {
                val title = extractFlexColumnText(renderer, 0) ?: return
                val id = browseId ?: return
                val sub = extractFlexColumnRuns(renderer, 1)
                playlists.add(
                    PlaylistSummary(
                        id = id,
                        providerId = ProviderId.INNERTUBE,
                        name = title,
                        creator = extractArtistFromRuns(sub),
                        artworkUrl = extractBestThumbnail(renderer.optJSONObject("thumbnail")),
                    )
                )
            }
            else -> parseResponsiveTrack(renderer)?.let { tracks.add(it) }
        }
    }

    private fun parseResponsiveTrack(
        renderer: JSONObject,
        fallbackArtist: String? = null,
        fallbackArtistId: String? = null,
        fallbackAlbum: String? = null,
        fallbackAlbumId: String? = null,
        fallbackArtwork: String? = null,
    ): Track? {
        val videoId = renderer.optJSONObject("playlistItemData")?.optString("videoId")
            ?.takeIf { it.isNotBlank() }
            ?: renderer.optJSONObject("overlay")
                ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("musicPlayButtonRenderer")
                ?.optJSONObject("playNavigationEndpoint")
                ?.optJSONObject("watchEndpoint")
                ?.optString("videoId")
                ?.takeIf { it.isNotBlank() }
            ?: renderer.optJSONObject("flexColumns")
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optString("videoId")
                ?.takeIf { it.isNotBlank() }
            ?: return null

        val title = extractFlexColumnText(renderer, 0) ?: return null
        val subRuns = extractFlexColumnRuns(renderer, 1)
        val cleanFallbackArtist = fallbackArtist?.takeUnless { isNonArtistToken(it) }
        val artist = extractArtistFromRuns(subRuns) ?: cleanFallbackArtist ?: "Unknown Artist"
        val artistId = extractArtistIdFromRuns(subRuns) ?: fallbackArtistId
        val album = extractTextByPageType(subRuns, "MUSIC_PAGE_TYPE_ALBUM") ?: fallbackAlbum
        val albumId = extractBrowseIdFromRuns(subRuns, "MUSIC_PAGE_TYPE_ALBUM") ?: fallbackAlbumId
        val durationStr = extractDurationText(renderer, subRuns)
        val durationMs = parseDurationMs(durationStr)
        val artwork = extractBestThumbnail(renderer.optJSONObject("thumbnail")) ?: fallbackArtwork
        val isExplicit = renderer.optJSONArray("badges")?.let { badges ->
            (0 until badges.length()).any { idx ->
                badges.optJSONObject(idx)
                    ?.optJSONObject("musicInlineBadgeRenderer")
                    ?.optJSONObject("icon")
                    ?.optString("iconType") == "MUSIC_EXPLICIT_BADGE"
            }
        } ?: false

        return Track(
            id = videoId,
            providerId = ProviderId.INNERTUBE,
            externalId = videoId,
            title = title,
            artist = artist,
            artistId = artistId,
            album = album,
            albumId = albumId,
            durationMs = durationMs,
            artworkUrl = artwork,
            isExplicit = isExplicit,
            availability = TrackAvailability.PLAYABLE,
        )
    }

    private fun parseTwoRowItem(
        renderer: JSONObject,
        fallbackArtist: String? = null,
    ): HomeCardItem? {
        val title = extractRunsText(renderer.optJSONObject("title")) ?: return null
        val subRuns = renderer.optJSONObject("subtitle")?.optJSONArray("runs")
        val subText = extractRunsText(renderer.optJSONObject("subtitle")).orEmpty()
        val artwork = extractBestThumbnail(renderer.optJSONObject("thumbnailRenderer"))
        val nav = renderer.optJSONObject("navigationEndpoint")
        val watchVideoId = nav?.optJSONObject("watchEndpoint")?.optString("videoId")
            ?.takeIf { it.isNotBlank() }
        val browseId = nav?.optJSONObject("browseEndpoint")?.optString("browseId")
            ?.takeIf { it.isNotBlank() }
        val pageType = nav?.optJSONObject("browseEndpoint")
            ?.optJSONObject("browseEndpointContextSupportedConfigs")
            ?.optJSONObject("browseEndpointContextMusicConfig")
            ?.optString("pageType")

        val cleanFallbackArtist = fallbackArtist?.takeUnless { isNonArtistToken(it) }
        return when {
            watchVideoId != null -> HomeCardItem.TrackItem(
                Track(
                    id = watchVideoId,
                    providerId = ProviderId.INNERTUBE,
                    externalId = watchVideoId,
                    title = title,
                    artist = extractArtistFromRuns(subRuns)
                        ?: cleanFallbackArtist
                        ?: cleanFallbackSubtitle(subText)
                        ?: "Unknown Artist",
                    artistId = extractArtistIdFromRuns(subRuns),
                    album = extractTextByPageType(subRuns, "MUSIC_PAGE_TYPE_ALBUM"),
                    albumId = extractBrowseIdFromRuns(subRuns, "MUSIC_PAGE_TYPE_ALBUM"),
                    artworkUrl = artwork,
                )
            )
            pageType == "MUSIC_PAGE_TYPE_ARTIST" || (browseId != null && browseId.startsWith("UC")) ->
                browseId?.let {
                    HomeCardItem.ArtistItem(
                        ArtistRef(id = it, name = title, providerId = ProviderId.INNERTUBE, artworkUrl = artwork)
                    )
                }
            pageType == "MUSIC_PAGE_TYPE_ALBUM" || (browseId != null && browseId.startsWith("MPREb_")) ->
                browseId?.let {
                    HomeCardItem.AlbumItem(
                        AlbumRef(
                            id = it,
                            title = title,
                            artistName = extractArtistFromRuns(subRuns)
                                ?: cleanFallbackArtist
                                ?: cleanFallbackSubtitle(subText)
                                ?: "Unknown Artist",
                            providerId = ProviderId.INNERTUBE,
                            artworkUrl = artwork,
                            year = extractYearFromRuns(subRuns),
                        )
                    )
                }
            browseId != null -> HomeCardItem.PlaylistItem(
                PlaylistSummary(
                    id = browseId,
                    providerId = ProviderId.INNERTUBE,
                    name = title,
                    description = subText.takeIf { it.isNotBlank() },
                    creator = extractArtistFromRuns(subRuns) ?: cleanFallbackSubtitle(subText),
                    artworkUrl = artwork,
                    isLocalUserPlaylist = false,
                )
            )
            else -> null
        }
    }

    private data class DetailHeader(
        val title: String? = null,
        val artistName: String? = null,
        val releaseYear: String? = null,
        val subtitleParts: List<String> = emptyList(),
        val description: String? = null,
        val artworkUrl: String? = null,
        val artistId: String? = null,
    )

    private fun extractDetailHeader(root: JSONObject): DetailHeader {
        val responsiveHeader = root.optJSONObject("contents")
            ?.optJSONObject("twoColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
            ?.optJSONObject(0)
            ?.optJSONObject("musicResponsiveHeaderRenderer")

        val header = responsiveHeader
            ?: root.optJSONObject("header")?.optJSONObject("musicDetailHeaderRenderer")
            ?: return DetailHeader()

        val title = extractRunsText(header.optJSONObject("title"))
        val straplineRuns = header.optJSONObject("straplineTextOne")?.optJSONArray("runs")
        val subRuns = header.optJSONObject("subtitle")?.optJSONArray("runs")
        val subParts = mutableListOf<String>()
        if (subRuns != null) {
            for (i in 0 until subRuns.length()) {
                val txt = subRuns.optJSONObject(i)?.optString("text")?.trim().orEmpty()
                if (txt.isNotEmpty() && txt != "•" && txt != "·") subParts.add(txt)
            }
        }
        val artistName = extractArtistFromRuns(straplineRuns)
            ?: extractArtistFromRuns(subRuns)
            ?: subParts.firstOrNull { !isNonArtistToken(it) }
        val artistId = extractArtistIdFromRuns(straplineRuns)
            ?: extractArtistIdFromRuns(subRuns)
        val releaseYear = extractYearFromRuns(subRuns)
            ?: extractYearFromRuns(straplineRuns)
        val desc = extractRunsText(
            header.optJSONObject("description")
                ?.optJSONObject("musicDescriptionShelfRenderer")
                ?.optJSONObject("description")
                ?: header.optJSONObject("description")
        )
        val artwork = extractBestThumbnail(header.optJSONObject("thumbnail"))
        return DetailHeader(
            title = title,
            artistName = artistName,
            releaseYear = releaseYear,
            subtitleParts = subParts,
            description = desc,
            artworkUrl = artwork,
            artistId = artistId,
        )
    }

    private fun findSectionListContents(root: JSONObject): JSONArray? {
        val contents = root.optJSONObject("contents") ?: return null
        contents.optJSONObject("tabbedSearchResultsRenderer")
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
            ?.let { return it }

        contents.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
            ?.let { return it }

        contents.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
            ?.let { return it }

        return null
    }

    private fun findSecondaryColumnSections(root: JSONObject): JSONArray? {
        return root.optJSONObject("contents")
            ?.optJSONObject("twoColumnBrowseResultsRenderer")
            ?.optJSONObject("secondaryContents")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
    }

    private fun extractContinuation(shelf: JSONObject): String? {
        return shelf.optJSONArray("continuations")
            ?.optJSONObject(0)
            ?.optJSONObject("nextContinuationData")
            ?.optString("continuation")
            ?.takeIf { it.isNotBlank() }
    }

    private fun extractRunsText(obj: JSONObject?): String? {
        if (obj == null) return null
        obj.optString("simpleText").takeIf { it.isNotBlank() }?.let { return it }
        val runs = obj.optJSONArray("runs") ?: return null
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString().trim().takeIf { it.isNotEmpty() }
    }

    private fun extractFlexColumnRuns(renderer: JSONObject, index: Int): JSONArray? {
        return renderer.optJSONArray("flexColumns")
            ?.optJSONObject(index)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")
    }

    private fun extractFlexColumnText(renderer: JSONObject, index: Int): String? {
        val obj = renderer.optJSONArray("flexColumns")
            ?.optJSONObject(index)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
        return extractRunsText(obj)
    }

    private val NON_ARTIST_LABELS = setOf(
        "song", "video", "album", "single", "ep", "artist", "playlist",
        "podcast", "episode", "audiobook", "official music video", "music video",
        "official audio", "audio", "lyric video", "lyrics", "live", "remix",
        "explicit", "clean", "radio edit", "new release",
        "•", "·", "-", "–", "—", "|", "/", ",", "&", "feat.", "ft.", "and", "by", "x",
    )

    private val STATS_REGEX = Regex(
        "\\d[\\d.,]*\\s*[KMB]?\\s+(views?|plays?|likes?|songs?|tracks?|episodes?|subscribers?|monthly\\s+listeners?|listeners?|minutes?|hours?)",
        RegexOption.IGNORE_CASE,
    )

    private val YEAR_REGEX = Regex("(19|20)\\d{2}")
    private val DURATION_REGEX = Regex("\\d+:\\d{2}(:\\d{2})?")

    internal fun isNonArtistToken(raw: String?): Boolean {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return true
        val lower = text.lowercase()
        if (lower in NON_ARTIST_LABELS) return true
        if (YEAR_REGEX.matches(text)) return true
        if (DURATION_REGEX.matches(text)) return true
        if (STATS_REGEX.containsMatchIn(text)) return true
        if (lower.startsWith("updated ")) return true
        // Handle concatenated non-artist strings like "Single • 2026" or "EP • 2025 • 4 songs"
        if (text.contains("•") || text.contains("·")) {
            val parts = text.split("•", "·").map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.isNotEmpty() && parts.all { isNonArtistToken(it) }) return true
        }
        return false
    }

    internal fun cleanFallbackSubtitle(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split("•", "·", "|").map { it.trim() }.filter { it.isNotEmpty() }
        return parts.firstOrNull { !isNonArtistToken(it) }
    }

    private fun extractArtistFromRuns(runs: JSONArray?): String? {
        if (runs == null) return null

        // Priority 1: explicit linked artist runs (MUSIC_PAGE_TYPE_ARTIST or UC... browseId)
        val linkedArtists = mutableListOf<String>()
        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val text = run.optString("text").trim()
            if (text.isEmpty() || isNonArtistToken(text)) continue
            val ep = run.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint") ?: continue
            val pageType = ep.optJSONObject("browseEndpointContextSupportedConfigs")
                ?.optJSONObject("browseEndpointContextMusicConfig")
                ?.optString("pageType")
            val browseId = ep.optString("browseId")
            if (pageType == "MUSIC_PAGE_TYPE_ARTIST" || browseId.startsWith("UC")) {
                linkedArtists.add(text)
            }
        }
        if (linkedArtists.isNotEmpty()) {
            return linkedArtists.distinct().joinToString(", ")
        }

        // Priority 2: first contiguous non-metadata artist segment (supports "A & B", "A, B", "A feat. B")
        val collected = StringBuilder()
        var started = false
        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val raw = run.optString("text")
            val text = raw.trim()
            if (text.isEmpty()) {
                if (started && raw.isNotEmpty()) collected.append(" ")
                continue
            }
            if (text == "•" || text == "·" || text == "|") {
                if (started) break else continue
            }
            val isConnector = text in setOf(",", "&", "feat.", "ft.", "and", "x")
            if (isConnector) {
                if (started) {
                    if (text == ",") collected.append(", ") else collected.append(" ").append(text).append(" ")
                }
                continue
            }
            if (isNonArtistToken(text)) {
                if (started) break else continue
            }
            // Also skip linked album/playlist runs
            val epPageType = run.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optJSONObject("browseEndpointContextSupportedConfigs")
                ?.optJSONObject("browseEndpointContextMusicConfig")
                ?.optString("pageType")
            if (epPageType == "MUSIC_PAGE_TYPE_ALBUM" || epPageType == "MUSIC_PAGE_TYPE_PLAYLIST") {
                if (started) break else continue
            }
            started = true
            collected.append(text)
        }
        return collected.toString()
            .replace(Regex("\\s+"), " ")
            .replace(Regex("\\s+,"), ",")
            .trim(' ', ',', '&', '-', '–', '—')
            .takeIf { it.isNotEmpty() && !isNonArtistToken(it) }
    }

    private fun extractArtistIdFromRuns(runs: JSONArray?): String? {
        extractBrowseIdFromRuns(runs, "MUSIC_PAGE_TYPE_ARTIST")?.let { return it }
        if (runs == null) return null
        for (i in 0 until runs.length()) {
            val bId = runs.optJSONObject(i)
                ?.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optString("browseId")
                ?.takeIf { it.isNotBlank() }
            if (bId != null && bId.startsWith("UC")) return bId
        }
        return null
    }

    private fun extractBrowseIdFromRuns(runs: JSONArray?, targetPageType: String): String? {
        if (runs == null) return null
        for (i in 0 until runs.length()) {
            val ep = runs.optJSONObject(i)
                ?.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint") ?: continue
            val pt = ep.optJSONObject("browseEndpointContextSupportedConfigs")
                ?.optJSONObject("browseEndpointContextMusicConfig")
                ?.optString("pageType")
            if (pt == targetPageType) {
                return ep.optString("browseId").takeIf { it.isNotBlank() }
            }
        }
        return null
    }

    private fun extractTextByPageType(runs: JSONArray?, targetPageType: String): String? {
        if (runs == null) return null
        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val pt = run.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optJSONObject("browseEndpointContextSupportedConfigs")
                ?.optJSONObject("browseEndpointContextMusicConfig")
                ?.optString("pageType")
            if (pt == targetPageType) {
                return run.optString("text").trim().takeIf { it.isNotEmpty() }
            }
        }
        return null
    }

    private fun extractYearFromRuns(runs: JSONArray?): String? {
        if (runs == null) return null
        for (i in 0 until runs.length()) {
            val txt = runs.optJSONObject(i)?.optString("text")?.trim().orEmpty()
            if (txt.matches(Regex("\\d{4}"))) return txt
        }
        return null
    }

    private fun extractDurationText(renderer: JSONObject, subRuns: JSONArray?): String? {
        val fixed = renderer.optJSONArray("fixedColumns")
            ?.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
            ?.optJSONObject("text")
        extractRunsText(fixed)?.takeIf { it.contains(":") }?.let { return it }
        if (subRuns != null) {
            for (i in subRuns.length() - 1 downTo 0) {
                val txt = subRuns.optJSONObject(i)?.optString("text")?.trim().orEmpty()
                if (txt.matches(Regex("\\d+:\\d{2}(:\\d{2})?"))) return txt
            }
        }
        return null
    }

    fun parseDurationMs(durationText: String?): Long {
        if (durationText.isNullOrBlank()) return 0L
        val parts = durationText.trim().split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60 + parts[1]) * 1000L
            3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000L
            else -> 0L
        }
    }

    private fun extractBestThumbnail(obj: JSONObject?, targetSizePx: Int = 544): String? {
        if (obj == null) return null
        val thumbs = obj.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
            ?: obj.optJSONObject("croppedSquareThumbnailRenderer")
                ?.optJSONObject("thumbnail")
                ?.optJSONArray("thumbnails")
            ?: obj.optJSONObject("thumbnailRenderer")
                ?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
                ?.optJSONArray("thumbnails")
            ?: obj.optJSONObject("foregroundThumbnail")
                ?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
                ?.optJSONArray("thumbnails")
            ?: obj.optJSONObject("thumbnail")
                ?.optJSONArray("thumbnails")
            ?: obj.optJSONArray("thumbnails")
            ?: return null
        var bestUrl: String? = null
        var bestWidth = -1
        for (i in 0 until thumbs.length()) {
            val t = thumbs.optJSONObject(i) ?: continue
            val url = t.optString("url").takeIf { it.isNotBlank() } ?: continue
            val width = t.optInt("width", 0)
            if (width >= bestWidth) {
                bestWidth = width
                bestUrl = url
            }
        }
        return com.auren.music.domain.model.ArtworkUrlNormalizer.normalize(bestUrl, sizePx = targetSizePx)
    }
}
