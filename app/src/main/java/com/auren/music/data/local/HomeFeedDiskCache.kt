package com.auren.music.data.local

import android.content.Context
import com.auren.music.domain.model.AlbumRef
import com.auren.music.domain.model.ArtistRef
import com.auren.music.domain.model.HomeCardItem
import com.auren.music.domain.model.HomeSection
import com.auren.music.domain.model.PlaylistSummary
import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.Track
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Lightweight JSON disk snapshot of the Home discovery feed so cold launches
 * render real music sections instantaneously while fresh network data loads.
 */
class HomeFeedDiskCache(context: Context) {
    private val cacheFile = File(context.cacheDir, "home_feed_cache_v3.json")
    private val legacyV2File = File(context.cacheDir, "home_feed_cache_v2.json")

    init {
        deleteLegacyCache()
    }

    private fun deleteLegacyCache() {
        runCatching {
            if (legacyV2File.exists()) legacyV2File.delete()
            val legacyTmp = File(legacyV2File.parentFile, "${legacyV2File.name}.tmp")
            if (legacyTmp.exists()) legacyTmp.delete()
        }
    }

    fun read(): List<HomeSection> = runCatching {
        if (!cacheFile.exists()) return emptyList()
        val raw = cacheFile.readText()
        if (raw.isBlank()) return emptyList()
        decode(raw)
    }.getOrDefault(emptyList())

    fun write(sections: List<HomeSection>) {
        if (sections.isEmpty()) return
        runCatching {
            val encoded = encode(sections)
            val tmp = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
            tmp.writeText(encoded)
            tmp.renameTo(cacheFile)
        }
    }

    fun sizeBytes(): Long = runCatching {
        if (cacheFile.exists()) cacheFile.length() else 0L
    }.getOrDefault(0L)

    fun clear() {
        deleteLegacyCache()
        runCatching {
            if (cacheFile.exists()) cacheFile.delete()
            val tmp = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
            if (tmp.exists()) tmp.delete()
        }
    }

    companion object {
        fun encode(sections: List<HomeSection>): String {
            val arr = JSONArray()
            sections.forEach { sec ->
                val obj = JSONObject()
                obj.put("id", sec.id)
                obj.put("title", sec.title)
                sec.subtitle?.let { obj.put("subtitle", it) }
                obj.put("isSpotlight", sec.isSpotlight)
                obj.put("isListStyle", sec.isListStyle)
                val itemsArr = JSONArray()
                sec.items.forEach { item ->
                    val io = JSONObject()
                    when (item) {
                        is HomeCardItem.TrackItem -> {
                            val t = item.track
                            io.put("type", "track")
                            io.put("id", t.id)
                            io.put("providerId", t.providerId.key)
                            io.put("externalId", t.externalId)
                            io.put("title", t.title)
                            io.put("artist", t.artist)
                            t.artistId?.let { io.put("artistId", it) }
                            t.album?.let { io.put("album", it) }
                            t.albumId?.let { io.put("albumId", it) }
                            io.put("durationMs", t.durationMs)
                            t.artworkUrl?.let { io.put("artworkUrl", it) }
                            t.localUri?.let { io.put("localUri", it) }
                        }
                        is HomeCardItem.AlbumItem -> {
                            val a = item.album
                            io.put("type", "album")
                            io.put("id", a.id)
                            io.put("title", a.title)
                            io.put("artistName", a.artistName)
                            io.put("providerId", a.providerId.key)
                            a.artworkUrl?.let { io.put("artworkUrl", it) }
                            a.year?.let { io.put("year", it) }
                        }
                        is HomeCardItem.ArtistItem -> {
                            val ar = item.artist
                            io.put("type", "artist")
                            io.put("id", ar.id)
                            io.put("name", ar.name)
                            io.put("providerId", ar.providerId.key)
                            ar.artworkUrl?.let { io.put("artworkUrl", it) }
                        }
                        is HomeCardItem.PlaylistItem -> {
                            val p = item.playlist
                            io.put("type", "playlist")
                            io.put("id", p.id)
                            io.put("providerId", p.providerId.key)
                            io.put("name", p.name)
                            p.description?.let { io.put("description", it) }
                            p.creator?.let { io.put("creator", it) }
                            p.artworkUrl?.let { io.put("artworkUrl", it) }
                            io.put("trackCount", p.trackCount)
                            io.put("isLocalUserPlaylist", p.isLocalUserPlaylist)
                        }
                    }
                    itemsArr.put(io)
                }
                obj.put("items", itemsArr)
                arr.put(obj)
            }
            return arr.toString()
        }

        fun decode(raw: String): List<HomeSection> {
            val arr = JSONArray(raw)
            val result = ArrayList<HomeSection>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val itemsArr = obj.optJSONArray("items") ?: continue
                val items = ArrayList<HomeCardItem>(itemsArr.length())
                for (j in 0 until itemsArr.length()) {
                    val io = itemsArr.optJSONObject(j) ?: continue
                    val prov = ProviderId.fromKey(io.optString("providerId"))
                    when (io.optString("type")) {
                        "track" -> {
                            val extId = io.optString("externalId").takeIf { it.isNotBlank() } ?: continue
                            items.add(
                                HomeCardItem.TrackItem(
                                    Track(
                                        id = io.optString("id", extId),
                                        providerId = prov,
                                        externalId = extId,
                                        title = io.optString("title"),
                                        artist = io.optString("artist", "Unknown Artist"),
                                        artistId = io.optString("artistId").takeIf { it.isNotBlank() },
                                        album = io.optString("album").takeIf { it.isNotBlank() },
                                        albumId = io.optString("albumId").takeIf { it.isNotBlank() },
                                        durationMs = io.optLong("durationMs", 0L),
                                        artworkUrl = io.optString("artworkUrl").takeIf { it.isNotBlank() },
                                        localUri = io.optString("localUri").takeIf { it.isNotBlank() },
                                    )
                                )
                            )
                        }
                        "album" -> {
                            val id = io.optString("id").takeIf { it.isNotBlank() } ?: continue
                            items.add(
                                HomeCardItem.AlbumItem(
                                    AlbumRef(
                                        id = id,
                                        title = io.optString("title"),
                                        artistName = io.optString("artistName"),
                                        providerId = prov,
                                        artworkUrl = io.optString("artworkUrl").takeIf { it.isNotBlank() },
                                        year = io.optString("year").takeIf { it.isNotBlank() },
                                    )
                                )
                            )
                        }
                        "artist" -> {
                            val id = io.optString("id").takeIf { it.isNotBlank() } ?: continue
                            items.add(
                                HomeCardItem.ArtistItem(
                                    ArtistRef(
                                        id = id,
                                        name = io.optString("name"),
                                        providerId = prov,
                                        artworkUrl = io.optString("artworkUrl").takeIf { it.isNotBlank() },
                                    )
                                )
                            )
                        }
                        "playlist" -> {
                            val id = io.optString("id").takeIf { it.isNotBlank() } ?: continue
                            items.add(
                                HomeCardItem.PlaylistItem(
                                    PlaylistSummary(
                                        id = id,
                                        providerId = prov,
                                        name = io.optString("name"),
                                        description = io.optString("description").takeIf { it.isNotBlank() },
                                        creator = io.optString("creator").takeIf { it.isNotBlank() },
                                        artworkUrl = io.optString("artworkUrl").takeIf { it.isNotBlank() },
                                        trackCount = io.optInt("trackCount", 0),
                                        isLocalUserPlaylist = io.optBoolean("isLocalUserPlaylist", false),
                                    )
                                )
                            )
                        }
                    }
                }
                if (items.isNotEmpty()) {
                    result.add(
                        HomeSection(
                            id = obj.optString("id"),
                            title = obj.optString("title"),
                            subtitle = obj.optString("subtitle").takeIf { it.isNotBlank() },
                            items = items,
                            isSpotlight = obj.optBoolean("isSpotlight", false),
                            isListStyle = obj.optBoolean("isListStyle", false),
                        )
                    )
                }
            }
            return result
        }
    }
}
