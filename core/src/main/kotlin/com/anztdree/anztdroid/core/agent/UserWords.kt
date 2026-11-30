package com.anztdree.anztdroid.core.agent

import com.anztdree.anztdroid.core.screen.user.UserScreenMessage
import com.anztdree.anztdroid.core.tool.ToolDispatcher

/**
 */
object UserWords {
    /**
     */
    fun typed(text: String, tools: ToolDispatcher): String = typed(tools.userWords(text))

    fun said(text: String, tools: ToolDispatcher): String = said(tools.userWords(text))

    /**
     */
    fun saidToDesk(text: String): String = said(AttachedPage.words(UserScreenMessage.parse(text).words))

    private fun typed(text: String): String = AttachmentLines.words(QuoteMessage.words(text))

    private fun said(text: String): String {
        val own = QuoteMessage.parse(text).quote?.takeIf { it.from == QuoteMessage.From.You }?.text
        return listOfNotNull(own, typed(text)).filter { it.isNotBlank() }.joinToString("\n")
    }
}
