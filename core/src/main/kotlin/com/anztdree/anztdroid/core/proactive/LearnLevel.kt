package com.anztdree.anztdroid.core.proactive

/**
 */
enum class SourceTier(val wire: String) {
    Low("low"), Mid("mid"), High("high");

    companion object {
        fun ofWire(s: String?): SourceTier? = entries.firstOrNull { it.wire == s }
    }
}

/**
 *
 */
enum class LearnLevel(val wire: String, val topicDays: Int, val surfaceCap: Int, val intoTasks: Set<SourceTier>) {
    Conservative("conservative", topicDays = 2, surfaceCap = 10, intoTasks = emptySet()),
    Balanced("balanced", topicDays = 2, surfaceCap = 20, intoTasks = setOf(SourceTier.High)),
    Aggressive("aggressive", topicDays = 1, surfaceCap = Int.MAX_VALUE, intoTasks = setOf(SourceTier.Mid, SourceTier.High));

    fun established(t: ObservedTopic): Boolean = t.days >= topicDays

    companion object {
        fun ofWire(s: String?): LearnLevel = entries.firstOrNull { it.wire == s } ?: Conservative
    }
}
