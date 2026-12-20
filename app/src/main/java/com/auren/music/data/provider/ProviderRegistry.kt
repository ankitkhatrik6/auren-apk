package com.auren.music.data.provider

import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.repository.MusicProvider

/**
 * Isolated registry keeping provider IDs explicit without silently mixing catalogs.
 * Default configuration enables InnerTube (experimental) and Local Audio only.
 */
class ProviderRegistry(
    providers: List<MusicProvider>,
) {
    private val byId: Map<ProviderId, MusicProvider> = providers.associateBy { it.id }

    fun get(id: ProviderId): MusicProvider? = byId[id]

    fun require(id: ProviderId): MusicProvider =
        byId[id] ?: error("Provider ${id.displayName} is not registered")

    fun all(): List<MusicProvider> = byId.values.toList()
}
