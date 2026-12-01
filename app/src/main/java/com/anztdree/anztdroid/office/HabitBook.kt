package com.anztdree.anztdroid.office

import com.anztdree.anztdroid.core.learn.memory.MemoryItem
import com.anztdree.anztdroid.core.learn.memory.MemoryKind
import com.anztdree.anztdroid.core.learn.memory.MemorySource
import com.anztdree.anztdroid.core.learn.memory.MemoryStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Buku kebiasaan pemilik: setiap catatan direkam ke memori asisten (MemoryStore —
 * sistem hafalan bawaan) sehingga otomatis ikut diingat saat asisten bicara atau
 * mengerjakan tugas. Sumber bertipe "kebiasaan" supaya bisa difilter dan dihapus
 * dari layar Kantor; hafalan otomatis dari obrolan yang berupa kebiasaan juga
 * bermasuk di sini lewat tipe yang sama.
 */
object HabitBook {
    const val SOURCE = "kebiasaan"

    fun items(store: MemoryStore): Flow<List<MemoryItem>> =
        store.items.map { list ->
            list.filter { it.source.type == SOURCE }.sortedByDescending { it.createdAt }
        }

    /** Hafalkan kebiasaan baru. Kebiasaan yang sama yang direkam ulang tidak diduplikasi, hanya diperbarui waktunya. */
    suspend fun add(store: MemoryStore, text: String): Result<MemoryItem> = withContext(Dispatchers.IO) {
        val content = text.trim()
        val existing = store.items.value.firstOrNull { it.source.type == SOURCE && normalize(it.content) == normalize(content) }
        if (existing != null) {
            store.update(existing.id, existing.content, keywords(content), MemorySource(type = SOURCE, atMs = System.currentTimeMillis()))
                .map { it.item }
        } else {
            store.add(MemoryKind.preference, content, keywords(content), MemorySource(type = SOURCE, atMs = System.currentTimeMillis()))
                .map { it.item }
        }
    }

    /** Lupakan kebiasaan. */
    suspend fun forget(store: MemoryStore, id: String): Boolean = withContext(Dispatchers.IO) {
        store.forget(id).isSuccess
    }

    private fun normalize(text: String) = text.lowercase().replace(Regex("\\s+"), " ").trim()

    private fun keywords(text: String): List<String> =
        normalize(text).split(Regex("[^a-z0-9áéíóúàèìòùåøæäöüñ]+")).filter { it.length >= 3 }.distinct().take(6)
}
