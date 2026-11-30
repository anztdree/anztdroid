package com.anztdree.anztdroid.core.screen.uistate

enum class PlacePace {
    NORMAL,
    CAREFUL;

    companion object {
        fun of(value: String?): PlacePace = if (value == "careful") CAREFUL else NORMAL
    }
}
