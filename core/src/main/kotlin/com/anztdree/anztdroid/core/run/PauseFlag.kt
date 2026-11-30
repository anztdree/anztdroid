package com.anztdree.anztdroid.core.run

/**
 */
fun interface PauseFlag {
    fun paused(): Boolean

    companion object {
        val Never = PauseFlag { false }

        const val REASON = "mika_paused"
        const val REMOTE_MESSAGE = "anztdroid is paused on the phone, so it did not start or queue this request. Resume anztdroid on the phone, then send it again."
    }
}
