package com.anztdree.anztdroid.office

import com.anztdree.anztdroid.core.learn.memory.MemoryKind
import com.anztdree.anztdroid.core.learn.memory.MemorySource
import com.anztdree.anztdroid.core.learn.memory.MemoryStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Buku kebiasaan pemilik: setiap catatan direkam ke memori asisten (MemoryStore)
 * sehingga otomatis ikut diingat saat asisten bicara atau mengerjakan tugas.
 * Sumber bertipe "kebiasaan" supaya bisa difilter dan dihapus dari layar Kantor.
 */
object HabitBook {
    const val SOURCE = "kebiasaan"

    fun items(store: MemoryStore): Flow<List<com.anztdree.anztdroid.core.learn.memory.MemoryItem>> =
        store.items.map { list ->
            list.filter { it.source.type == SOURCE }.sortedByDescending { it.createdAt }
        }

    /** Hafalkan kebiasaan baru. */
    suspend fun add(store: MemoryStore, text: String): Result<com.anztdree.anztdroid.core.learn.memory.MemoryItem> =
        withContext(Dispatchers.IO) {
            store.add(
                MemoryKind.preference, text.trim(), keywords(text),
                MemorySource(type = SOURCE, atMs = System.currentTimeMillis()),
            ).map { it.item }
        }

    /** Lupakan kebiasaan. */
    suspend fun forget(store: MemoryStore, id: String): Boolean = withContext(Dispatchers.IO) {
        store.forget(id).isSuccess
    }

    private fun keywords(text: String): List<String> =
        text.lowercase().split(Regex("[^a-z0-9áéíóúàèìòùåøæäöüñ]+")).filter { it.length >= 3 }.distinct().take(6)
}
