package com.auren.music

import com.auren.music.data.provider.innertube.InnerTubeStreamUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InnerTubeStreamUrlTest {
    @Test
    fun readsExpiryInSecondsAsEpochMilliseconds() {
        assertEquals(1_800_000_000_000L, InnerTubeStreamUrl.expiryEpochMs("https://rr.googlevideo.com/audio?x=1&expire=1800000000&sig=redacted"))
    }

    @Test
    fun returnsNullWhenExpiryIsMissingOrInvalid() {
        assertNull(InnerTubeStreamUrl.expiryEpochMs("https://rr.googlevideo.com/audio?sig=redacted"))
        assertNull(InnerTubeStreamUrl.expiryEpochMs("https://rr.googlevideo.com/audio?expire=never"))
    }
}
