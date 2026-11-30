package com.anztdree.anztdroid.settings

/**
 */
enum class ThemeAccent {
    Green, Cyan, Blue, Indigo, Purple, Pink, Teal, Graphite;

    companion object {
        fun parse(s: String?): ThemeAccent = entries.firstOrNull { it.name == s } ?: Green
    }
}
