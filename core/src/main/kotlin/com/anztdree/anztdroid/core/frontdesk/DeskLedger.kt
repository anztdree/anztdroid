package com.anztdree.anztdroid.core.frontdesk

data class DeskTaskEntry(val taskId: String, val title: String, val words: String, val at: Long)

class DeskLedger {
    private val entries = mutableListOf<Pair<DeskTaskEntry, String>>()

    @Synchronized
    fun add(entry: DeskTaskEntry, asked: String = entry.words) {
        entries += entry to asked.trim()
    }

    @Synchronized
    fun all(): List<DeskTaskEntry> = entries.map { it.first }

    @Synchronized
    fun get(taskId: String): DeskTaskEntry? = entries.firstOrNull { it.first.taskId == taskId }?.first

    @Synchronized
    fun find(asked: String, since: Long): DeskTaskEntry? {
        val key = asked.trim()
        return entries.lastOrNull { (entry, k) -> entry.at >= since && k == key }?.first
    }
}
