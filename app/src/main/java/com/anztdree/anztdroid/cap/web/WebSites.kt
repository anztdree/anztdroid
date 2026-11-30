package com.anztdree.anztdroid.cap.web

import android.content.Context
import android.webkit.WebViewDatabase

object WebSites {
    fun registry(context: Context): SiteRegistry = WebOwner.of(context).webSites

    fun login(context: Context): WebLogin = WebLogin(WebTab.cookieManager(), WebTab.webStorage(), registry(context))

    /**
     */
    fun logoutAll(context: Context) {
        val tmp = WebTab(context.applicationContext, "clear", "settings")
        try {
            login(context).logoutAll(listOf(tmp.view), WebViewDatabase.getInstance(context))
        } finally {
            tmp.destroy()
        }
    }
}
