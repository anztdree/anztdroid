package com.anztdree.anztdroid.settings

import com.anztdree.anztdroid.core.model.VideoBackend
import com.anztdree.anztdroid.core.model.VideoBackends
import com.anztdree.anztdroid.core.model.VideoCapabilities

data class VideoProvider(val provider: Provider, val backend: VideoBackend)

/**
 */
sealed interface VideoSelection {
    data object None : VideoSelection

    data class NoModel(val target: VideoProvider) : VideoSelection

    data class Ready(val target: VideoProvider, val model: String, val capabilities: VideoCapabilities) : VideoSelection

    data class Stale(val reason: Reason) : VideoSelection

    enum class Reason {
        ProviderRemoved,

        NoLongerCompatible,
    }
}

object VideoProviders {
    fun compatible(providers: List<Provider>): List<VideoProvider> =
        providers.mapNotNull { p -> VideoBackends.forBaseUrl(p.baseUrl)?.let { VideoProvider(p, it) } }

    fun presetLabels(): List<String> =
        ProviderPresets.all.filter { VideoBackends.forBaseUrl(it.baseUrl) != null }.map { it.label }.distinct()

    fun resolve(choice: VideoChoice?, providers: List<Provider>): VideoSelection {
        choice ?: return VideoSelection.None
        val provider = providers.firstOrNull { it.id == choice.providerId }
            ?: return VideoSelection.Stale(VideoSelection.Reason.ProviderRemoved)
        val backend = VideoBackends.of(choice.backendId)?.takeIf { it.serves(provider.baseUrl) }
            ?: return VideoSelection.Stale(VideoSelection.Reason.NoLongerCompatible)
        val target = VideoProvider(provider, backend)
        val model = choice.model.trim()
        if (model.isEmpty()) return VideoSelection.NoModel(target)
        return VideoSelection.Ready(target, model, backend.capabilities(model))
    }
}
