package com.anztdree.anztdroid.frontdesk

import com.anztdree.anztdroid.core.frontdesk.DeskWords

object AnyWords : DeskWords {
    override fun said(fragment: String): String = fragment
    override fun saidNow(fragment: String): String = fragment
}
