package com.anztdree.anztdroid.core.frontdesk

/**
 */
interface DeskWords {
    fun said(fragment: String): String?

    fun saidNow(fragment: String): String?

    companion object {
        val None: DeskWords = object : DeskWords {
            override fun said(fragment: String): String? = null
            override fun saidNow(fragment: String): String? = null
        }
    }
}
