package com.anztdree.anztdroid.settings

/**
 * 强调色(主按钮、选中、开关、用户消息、链接):anztdroid 默认 Green(品牌色,来自徽标的霓虹绿),
 * Cyan 为副选;其余沿用。不提供橙、红:它们已经表示成功、需要你、出错。各色的取值见 `ui/theme/Colors.kt` 的 `palette`。
 */
enum class ThemeAccent {
    Green, Cyan, Blue, Indigo, Purple, Pink, Teal, Graphite;

    companion object {
        fun parse(s: String?): ThemeAccent = entries.firstOrNull { it.name == s } ?: Green
    }
}
