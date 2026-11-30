package com.anztdree.anztdroid.capsule

import com.anztdree.anztdroid.chat.CurrentChat

/**
 *
 */
object CapsuleIdle {
    fun chat(current: CurrentChat?, recent: CardView.Chat?, title: (String) -> String? = { null }): CardView.Chat = when (current) {
        null -> recent ?: CardView.Chat(null)
        CurrentChat.Fresh -> CardView.Chat(null, fresh = true)
        is CurrentChat.Open -> CardView.Chat(current.id, title = title(current.id), current = true)
    }
}
