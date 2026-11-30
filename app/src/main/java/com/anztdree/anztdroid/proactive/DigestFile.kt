package com.anztdree.anztdroid.proactive

import com.anztdree.anztdroid.core.proactive.DigestData
import com.anztdree.anztdroid.core.workspace.AtomicFiles
import com.anztdree.anztdroid.settings.KeyCipher
import java.io.File
import java.io.IOException

/**
 */
class DigestFile(dir: File, private val cipher: KeyCipher) : DigestStore {
    private val poolDir = File(dir, "proactive")
    private val file = File(poolDir, FILE)
    private val tmp = File(poolDir, "$FILE.tmp")

    @Synchronized
    override fun load(): DigestData {
        if (!file.exists()) return DigestData()
        val bytes = file.readBytes() // Gagal membaca adalah kerusakan IO, lempar seperti biasa
        return StoreCodec.read(bytes, cipher, DigestData.serializer(), VERSION) ?: run {
            wipe()
            DigestData()
        }
    }

    @Synchronized
    override fun save(data: DigestData) {
        poolDir.mkdirs()
        val bytes = cipher.encrypt(StoreCodec.write(DigestData.serializer(), data, VERSION))
        AtomicFiles.write(file, bytes, durable = true, temp = tmp)
    }

    @Synchronized
    override fun wipe() {
        for (f in listOf(file, tmp)) if (f.exists() && !f.delete()) throw IOException("could not delete ${f.name}")
    }

    companion object {
        const val VERSION = 1
        const val FILE = "digest.bin"
        const val KEY_ALIAS = "mika-proactive-digest"
    }
}
