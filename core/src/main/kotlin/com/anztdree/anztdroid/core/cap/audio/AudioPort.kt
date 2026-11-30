package com.anztdree.anztdroid.core.cap.audio

import com.anztdree.anztdroid.core.model.SavedAudio
import com.anztdree.anztdroid.core.model.StoredAudio
import com.anztdree.anztdroid.core.model.TtsCapabilities
import com.anztdree.anztdroid.core.model.TtsRequest
import com.anztdree.anztdroid.core.model.TtsResponse

/**
 */
interface AudioPort {
    val modelName: String
    val capabilities: TtsCapabilities

    suspend fun synthesize(request: TtsRequest): TtsResponse

    suspend fun store(response: TtsResponse, nameHint: String?, text: String): StoredAudio

    suspend fun saveToMusic(path: String, name: String?): SavedAudio

    suspend fun speak(request: TtsRequest)
}
