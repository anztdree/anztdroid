package com.anztdree.anztdroid.cap.phone.display

/**
 */
interface PipInput {
    suspend fun tap(fx: Float, fy: Float)

    suspend fun swipe(points: List<Pair<Float, Float>>, durationMs: Long)

    suspend fun back()
}
