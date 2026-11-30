package com.anztdree.anztdroid.voicecall

object VoiceCallConversation {
    /**
     */
    fun pick(showing: String?, parentOf: (String) -> String?, claim: () -> String): String =
        showing?.let { parentOf(it) ?: it } ?: claim()
}
