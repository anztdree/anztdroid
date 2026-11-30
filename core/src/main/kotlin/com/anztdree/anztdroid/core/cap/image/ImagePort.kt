package com.anztdree.anztdroid.core.cap.image

import com.anztdree.anztdroid.core.model.GeneratedImage
import com.anztdree.anztdroid.core.model.ImageCapabilities
import com.anztdree.anztdroid.core.model.ImageReference
import com.anztdree.anztdroid.core.model.ImageRequest
import com.anztdree.anztdroid.core.model.ImageResponse

/**
 */
interface ImagePort {
    val modelName: String

    val capabilities: ImageCapabilities

    suspend fun generate(request: ImageRequest): ImageResponse

    suspend fun readReference(path: String): ImageReference

    suspend fun store(image: GeneratedImage, nameHint: String?, prompt: String): StoredImage

    suspend fun saveToGallery(path: String, name: String?): SavedImage
}

class StoredImage(val path: String, val bytes: Int, val width: Int, val height: Int)

class SavedImage(val savedAs: String, val uri: String, val bytes: Long)
