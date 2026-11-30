package com.anztdree.anztdroid.settings

enum class ThemeMode {
    System, Light, Dark;

    companion object {
        // Bawaan mengikuti sistem: tampilan tidak lagi murni gelap.
        fun parse(s: String?): ThemeMode = entries.firstOrNull { it.name == s } ?: System
    }
}
