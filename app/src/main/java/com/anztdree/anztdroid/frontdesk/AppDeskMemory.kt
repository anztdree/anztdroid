package com.anztdree.anztdroid.frontdesk

import com.anztdree.anztdroid.core.learn.memory.MemoryIndex
import com.anztdree.anztdroid.core.learn.memory.MemoryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull

const val DESK_MEMORY_MAX_CHARS = 1_500

private const val DESK_MEMORY_ITEMS = 5

const val DESK_MEMORY_TIMEOUT_MS = 3_000L

/**
 */
class AppDeskMemory(
    private val enabled: () -> Boolean,
    private val items: () -> List<MemoryItem>,
    private val timeoutMs: Long = DESK_MEMORY_TIMEOUT_MS,
) {
    suspend fun recall(text: String): String? {
        if (!enabled()) return null
        return withTimeoutOrNull(timeoutMs) {
            runInterruptible(Dispatchers.IO) { render(MemoryIndex(items()).search(text, DESK_MEMORY_ITEMS).map { it.first }) }
        }
    }

    private fun render(found: List<MemoryItem>): String? {
        val out = StringBuilder()
        for (item in found) {
            val line = "- " + item.content
            val next = if (out.isEmpty()) line else "\n$line"
            if (out.length + next.length > DESK_MEMORY_MAX_CHARS) {
                if (out.isEmpty()) out.append(line.takeWhole(DESK_MEMORY_MAX_CHARS))
                break
            }
            out.append(next)
        }
        return out.toString().ifBlank { null }
    }
}
