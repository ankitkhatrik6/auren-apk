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
}
