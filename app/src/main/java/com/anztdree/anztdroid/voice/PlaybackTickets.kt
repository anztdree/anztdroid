package com.anztdree.anztdroid.voice

/**
 */
internal class PlaybackTickets {
    private var generation = 0L

    fun begin(): Long = ++generation

    fun invalidate() {
        generation++
    }

    fun owns(ticket: Long): Boolean = ticket == generation
}
