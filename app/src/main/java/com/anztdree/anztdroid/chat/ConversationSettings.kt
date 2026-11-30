package com.anztdree.anztdroid.chat

import com.anztdree.anztdroid.settings.ModelChoice

/**
 */
data class ConversationSettings(
    val main: ModelChoice? = null,
    val effort: String? = null,
)
