package com.auren.music

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `parse home continuation token`() {
    val sampleJson = org.json.JSONObject(
      """
      {
        "continuationContents": {
          "sectionListContinuation": {
            "continuations": [
              { "nextContinuationData": { "continuation": "TEST_TOKEN_123" } }
            ]
          }
        }
      }
      """.trimIndent()
    )
    org.junit.Assert.assertEquals(
      "TEST_TOKEN_123",
      com.auren.music.data.provider.innertube.InnerTubeParser.parseHomeContinuationToken(sampleJson)
    )
  }

  @Test
  fun `home feed disk cache round trips sections`() {
    val track = com.auren.music.domain.model.Track(
      id = "vid1",
      providerId = com.auren.music.domain.model.ProviderId.INNERTUBE,
      externalId = "vid1",
      title = "Night Drive",
      artist = "AUREN Artist",
      artworkUrl = "https://lh3.googleusercontent.com/sample=w544-h544-l90-rj",
      durationMs = 210_000L,
    )
    val album = com.auren.music.domain.model.AlbumRef(
      id = "alb1",
      title = "Glass Echoes",
      artistName = "AUREN Artist",
      providerId = com.auren.music.domain.model.ProviderId.INNERTUBE,
      year = "2026",
    )
    val sections = listOf(
      com.auren.music.domain.model.HomeSection(
        id = "spotlight_featured",
        title = "Featured pick",
        subtitle = "Editorial",
        items = listOf(
          com.auren.music.domain.model.HomeCardItem.TrackItem(track),
          com.auren.music.domain.model.HomeCardItem.AlbumItem(album),
        ),
        isSpotlight = true,
      )
    )
    val encoded = com.auren.music.data.local.HomeFeedDiskCache.encode(sections)
    val decoded = com.auren.music.data.local.HomeFeedDiskCache.decode(encoded)
    org.junit.Assert.assertEquals(1, decoded.size)
    org.junit.Assert.assertEquals("spotlight_featured", decoded[0].id)
    assertTrue(decoded[0].isSpotlight)
    org.junit.Assert.assertEquals(2, decoded[0].items.size)
    val decodedTrack = (decoded[0].items[0] as com.auren.music.domain.model.HomeCardItem.TrackItem).track
    org.junit.Assert.assertEquals("Night Drive", decodedTrack.title)
    org.junit.Assert.assertEquals(210_000L, decodedTrack.durationMs)
  }

  @Test
  fun `default cover bitmap renders valid 512 png bytes`() {
    val bmp = com.auren.music.playback.AurenDefaultCoverBitmap.getBitmap()
    org.junit.Assert.assertEquals(512, bmp.width)
    org.junit.Assert.assertEquals(512, bmp.height)
    val bytes = com.auren.music.playback.AurenDefaultCoverBitmap.getPngBytes()
    assertTrue("Expected non-empty PNG bytes", bytes.isNotEmpty())
  }

  @Test
  fun `parseAlbumDetail reads real artist from straplineTextOne for Single releases`() {
    val json = org.json.JSONObject(
      """
      {
        "contents": {
          "twoColumnBrowseResultsRenderer": {
            "tabs": [
              {
                "tabRenderer": {
                  "content": {
                    "sectionListRenderer": {
                      "contents": [
                        {
                          "musicResponsiveHeaderRenderer": {
                            "title": { "runs": [ { "text": "Blinding Lights" } ] },
                            "straplineTextOne": {
                              "runs": [
                                {
                                  "text": "The Weeknd",
                                  "navigationEndpoint": {
                                    "browseEndpoint": {
                                      "browseId": "UC_WEEKND",
                                      "browseEndpointContextSupportedConfigs": {
                                        "browseEndpointContextMusicConfig": {
                                          "pageType": "MUSIC_PAGE_TYPE_ARTIST"
                                        }
                                      }
                                    }
                                  }
                                }
                              ]
                            },
                            "subtitle": {
                              "runs": [
                                { "text": "Single" },
                                { "text": " • " },
                                { "text": "2026" }
                              ]
                            }
                          }
                        }
                      ]
                    }
                  }
                }
              }
            ],
            "secondaryContents": {
              "sectionListRenderer": {
                "contents": [
                  {
                    "musicShelfRenderer": {
                      "contents": [
                        {
                          "musicResponsiveListItemRenderer": {
                            "playlistItemData": { "videoId": "vid_bl" },
                            "flexColumns": [
                              {
                                "musicResponsiveListItemFlexColumnRenderer": {
                                  "text": { "runs": [ { "text": "Blinding Lights" } ] }
                                }
                              },
                              {
                                "musicResponsiveListItemFlexColumnRenderer": {
                                  "text": { "runs": [ { "text": "12M plays" } ] }
                                }
                              }
                            ]
                          }
                        }
                      ]
                    }
                  }
                ]
              }
            }
          }
        }
      }
      """.trimIndent()
    )
    val detail = com.auren.music.data.provider.innertube.InnerTubeParser.parseAlbumDetail("MPREb_single", json)
    org.junit.Assert.assertEquals("Blinding Lights", detail.title)
    org.junit.Assert.assertEquals("The Weeknd", detail.artistName)
    org.junit.Assert.assertEquals("UC_WEEKND", detail.artistId)
    org.junit.Assert.assertEquals("2026", detail.releaseYear)
    org.junit.Assert.assertEquals(1, detail.tracks.size)
    org.junit.Assert.assertEquals("The Weeknd", detail.tracks.first().artist)
    org.junit.Assert.assertEquals("UC_WEEKND", detail.tracks.first().artistId)
  }

  @Test
  fun `parseAlbumDetail skips Single and EP labels and backfills artist from tracks`() {
    val epJson = org.json.JSONObject(
      """
      {
        "header": {
          "musicDetailHeaderRenderer": {
            "title": { "runs": [ { "text": "Midnight EP" } ] },
            "subtitle": {
              "runs": [
                { "text": "EP" },
                { "text": " • " },
                { "text": "Drake" },
                { "text": " • " },
                { "text": "2026" }
              ]
            }
          }
        }
      }
      """.trimIndent()
    )
    val epDetail = com.auren.music.data.provider.innertube.InnerTubeParser.parseAlbumDetail("MPREb_ep", epJson)
    org.junit.Assert.assertEquals("Drake", epDetail.artistName)
    org.junit.Assert.assertEquals("2026", epDetail.releaseYear)

    val noHeaderArtistJson = org.json.JSONObject(
      """
      {
        "header": {
          "musicDetailHeaderRenderer": {
            "title": { "runs": [ { "text": "Espresso" } ] },
            "subtitle": {
              "runs": [
                { "text": "Single" },
                { "text": " • " },
                { "text": "2025" }
              ]
            }
          }
        },
        "contents": {
          "singleColumnBrowseResultsRenderer": {
            "tabs": [
              {
                "tabRenderer": {
                  "content": {
                    "sectionListRenderer": {
                      "contents": [
                        {
                          "musicShelfRenderer": {
                            "contents": [
                              {
                                "musicResponsiveListItemRenderer": {
                                  "playlistItemData": { "videoId": "vid_esp" },
                                  "flexColumns": [
                                    {
                                      "musicResponsiveListItemFlexColumnRenderer": {
                                        "text": { "runs": [ { "text": "Espresso" } ] }
                                      }
                                    },
                                    {
                                      "musicResponsiveListItemFlexColumnRenderer": {
                                        "text": { "runs": [ { "text": "Sabrina Carpenter" }, { "text": " • " }, { "text": "2:55" } ] }
                                      }
                                    }
                                  ]
                                }
                              }
                            ]
                          }
                        }
                      ]
                    }
                  }
                }
              }
            ]
          }
        }
      }
      """.trimIndent()
    )
    val backfilled = com.auren.music.data.provider.innertube.InnerTubeParser.parseAlbumDetail("MPREb_esp", noHeaderArtistJson)
    org.junit.Assert.assertEquals("Sabrina Carpenter", backfilled.artistName)
    org.junit.Assert.assertEquals("Sabrina Carpenter", backfilled.tracks.first().artist)
    org.junit.Assert.assertTrue(com.auren.music.data.provider.innertube.InnerTubeParser.isNonArtistToken("Single"))
    org.junit.Assert.assertTrue(com.auren.music.data.provider.innertube.InnerTubeParser.isNonArtistToken("Single • 2026"))
    org.junit.Assert.assertNull(com.auren.music.data.provider.innertube.InnerTubeParser.cleanFallbackSubtitle("Single • 2026"))
  }
}
