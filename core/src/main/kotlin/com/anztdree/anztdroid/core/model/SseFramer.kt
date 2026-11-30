package com.anztdree.anztdroid.core.model

/**
 */
internal class SseFramer {
    private val data = mutableListOf<String>()

    fun feed(line: String): String? = when {
        line.isEmpty() -> flush()
        isData(line) -> { data += line.removePrefix("data:").removePrefix(" "); null }
        else -> null
    }

    fun flush(): String? {
        if (data.isEmpty()) return null
        val event = data.joinToString("\n")
        data.clear()
        return event
    }

    companion object {
        fun isData(line: String): Boolean = line.startsWith("data:")
    }
}
