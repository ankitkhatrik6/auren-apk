package com.auren.music.data.provider.innertube

/** Parses the expiry timestamp that InnerTube includes on most temporary media URLs. */
internal object InnerTubeStreamUrl {
    fun expiryEpochMs(url: String): Long? = runCatching {
        val query = url.substringAfter('?', "").substringBefore('#')
        val seconds = query.split('&').firstNotNullOfOrNull { part ->
            val key = part.substringBefore('=').lowercase()
            part.substringAfter('=', "").toLongOrNull().takeIf { key == "expire" }
        }
        seconds?.times(1000L)
    }.getOrNull()
}
