package com.anztdree.anztdroid.settings

/** 界面配色:anztdroid 默认深色(HUD 品牌观感)、可跟随系统、可一直浅色。 */
enum class ThemeMode {
    System, Light, Dark;

    companion object {
        fun parse(s: String?): ThemeMode = entries.firstOrNull { it.name == s } ?: Dark
    }
}
