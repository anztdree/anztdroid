package com.anztdree.anztdroid.core.model

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 */
object ArkSeedance : VideoBackend {
    override val id = "ark-seedance"
    override val modelHint = "doubao-seedance-2-0-260128"

    private const val HOST = "ark.cn-beijing.volces.com"
    private const val PATH = "/api/v3"

    private val ASPECTS = setOf("16:9", "9:16", "1:1", "4:3", "3:4", "21:9")
    private val BASIC_RESOLUTIONS = setOf("480p", "720p")
    private val ALL_RESOLUTIONS = setOf("480p", "720p", "1080p", "4k")

    internal val COMMON = VideoCapabilities(
        durations = 4..15, aspects = ASPECTS, resolutions = BASIC_RESOLUTIONS,
        supportsFirstFrame = true, firstFrameKeepsAspect = true, supportsAudio = false,
    )

    override fun serves(baseUrl: String): Boolean {
        val url = baseUrl.trim().toHttpUrlOrNull() ?: return false
        return url.isHttps && url.host == HOST && url.port == 443 && url.encodedPath.trimEnd('/') == PATH
    }

    override fun capabilities(model: String): VideoCapabilities {
        val id = model.trim().lowercase()
        val light = listOf("flash", "fast", "mini").any { it in id }
        return when {
            "seedance-2-5" in id -> VideoCapabilities(
                durations = 4..30, aspects = ASPECTS, resolutions = if (light) BASIC_RESOLUTIONS else ALL_RESOLUTIONS,
                supportsFirstFrame = true, firstFrameKeepsAspect = true, supportsAudio = true,
            )
            "seedance-2-0" in id -> VideoCapabilities(
                durations = 4..15, aspects = ASPECTS, resolutions = if (light) BASIC_RESOLUTIONS else ALL_RESOLUTIONS,
                supportsFirstFrame = true, firstFrameKeepsAspect = false, supportsAudio = true,
            )
            else -> COMMON
        }
    }

    override fun create(endpoint: VideoEndpoint): VideoModel = ArkSeedanceModel(
        endpoint.baseUrl, endpoint.apiKey, endpoint.model, capabilities(endpoint.model), endpoint.http, endpoint.headers,
    )
}
