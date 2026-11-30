package com.anztdree.anztdroid.voice.ondevice

import android.content.Context
import android.net.ConnectivityManager
import com.anztdree.anztdroid.AnztdroidApp
import com.anztdree.anztdroid.about.ApkIntegrity
import com.anztdree.anztdroid.about.MirrorSettings
import com.anztdree.anztdroid.about.UpdateMirrors
import com.anztdree.anztdroid.core.net.NetProxy
import com.anztdree.anztdroid.download.DownloadFile
import com.anztdree.anztdroid.download.DownloadProgress
import com.anztdree.anztdroid.download.DownloadUrls
import com.anztdree.anztdroid.download.VerifiedDownload
import com.anztdree.anztdroid.voice.model.VoiceCatalogStore
import com.anztdree.anztdroid.voice.model.VoiceModelEnvironment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

/**
 *
 */
class VoicePackInstaller(
    private val catalog: VoicePackCatalog,
    private val store: VoicePackStore,
    private val download: VerifiedDownload,
    private val mirrors: () -> MirrorSettings,
    private val metered: () -> Boolean,
    private val voiceCatalog: VoiceCatalogStore,
    private val engines: OnDeviceEngines,
    private val backends: OnDeviceBackends = OnDeviceBackends(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    sealed interface Preflight {
        data object Ready : Preflight
        data class ConfirmMetered(val bytes: Long) : Preflight
        data class NoSpace(val needed: Long, val free: Long) : Preflight
        data object UnsupportedDevice : Preflight
    }

    data class ImportInput(val name: String, val open: () -> InputStream)

    sealed interface ImportResult {
        data object Installed : ImportResult
        data class Missing(val files: List<String>) : ImportResult
        data class Mismatch(val file: String) : ImportResult
        data object Busy : ImportResult
        data class NoSpace(val needed: Long, val free: Long) : ImportResult
        data object UnsupportedDevice : ImportResult
        data class Failed(val error: Throwable) : ImportResult
    }

    private val locks = ConcurrentHashMap<String, Mutex>()

    private fun lock(entry: VoicePackEntry) = locks.getOrPut(entry.id) { Mutex() }

    fun busy(entry: VoicePackEntry): Boolean = lock(entry).isLocked

    /**
     */
    fun sources(entry: VoicePackEntry, file: VoicePackFile): List<String> {
        val settings = mirrors()
        val release = catalog.releaseUrl(entry, file)
        val upstream = catalog.upstreamUrl(entry, file)
        val candidates = UpdateMirrors.candidates(release, settings).map { it to release } + (upstream to upstream)
        return candidates.filter { (url, official) ->
            try {
                DownloadUrls.requireTrusted(url, official, settings.mirrors, null)
                true
            } catch (_: IllegalArgumentException) {
                false
            }
        }.map { it.first }.distinct()
    }

    fun downloadUrls(entry: VoicePackEntry): String = entry.files.joinToString("\n") { catalog.releaseUrl(entry, it) }

    fun preflight(entry: VoicePackEntry): Preflight {
        if (!supported(entry)) return Preflight.UnsupportedDevice
        space(entry)?.let { (needed, free) -> return Preflight.NoSpace(needed, free) }
        if (metered()) return Preflight.ConfirmMetered(entry.totalBytes)
        return Preflight.Ready
    }

    /**
     *
     */
    fun download(entry: VoicePackEntry): Boolean {
        val lock = lock(entry)
        if (!lock.tryLock()) return false
        var started = false
        try {
            val sources = entry.files.map { sources(entry, it) }
            if (sources.any { it.isEmpty() }) return false
            val staging = store.stagingPath(entry)
            val files = entry.files.mapIndexed { i, f ->
                DownloadFile(File(staging, f.name), sources[i], verify = { verify(it, f) }, size = f.size)
            }
            started = download.start(
                key(entry), files,
                prepare = {
                    check(store.stagingDir(entry) == staging) { "unexpected staging dir" }
                },
                onEnd = {
                    try {
                        store.abandon(entry)
                    } finally {
                        lock.unlock()
                    }
                },
            ) { install(entry, staging) }
        } finally {
            if (!started) lock.unlock()
        }
        return started
    }

    fun progress(entry: VoicePackEntry): StateFlow<DownloadProgress> = download.progress(key(entry))

    fun cancel(entry: VoicePackEntry) = download.cancel(key(entry))

    /**
     */
    suspend fun import(entry: VoicePackEntry, inputs: List<ImportInput>): ImportResult {
        val lock = lock(entry)
        if (!lock.tryLock()) return ImportResult.Busy
        try {
            if (!supported(entry)) return ImportResult.UnsupportedDevice
            return withContext(io) {
                space(entry)?.let { (needed, free) -> return@withContext ImportResult.NoSpace(needed, free) }
                try {
                    val staging = store.stagingDir(entry)
                    importInto(entry, staging, inputs)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ImportResult.Failed(e)
                } finally {
                    runCatching { store.abandon(entry) }
                }
            }
        } finally {
            lock.unlock()
        }
    }

    /**
     */
    suspend fun delete(entry: VoicePackEntry) {
        download.cancel(key(entry))
        val lock = lock(entry)
        lock.lock()
        try {
            download.join(key(entry))
            engines.release(entry.id)
            withContext(io) {
                try {
                    store.abandon(entry)
                    store.delete(entry.id)
                } finally {
                    voiceCatalog.removeVoicePack(entry.id)
                }
            }
        } finally {
            lock.unlock()
        }
    }

    private suspend fun importInto(entry: VoicePackEntry, staging: File, inputs: List<ImportInput>): ImportResult {
        val manifest = entry.files.associateBy { it.name }
        val written = HashSet<String>()
        val mismatched = HashSet<String>()

        fun accept(file: VoicePackFile, input: InputStream) {
            if (file.name in written) return
            val target = File(staging, file.name)
            if (copyVerified(input, target, file)) {
                written += file.name
                mismatched -= file.name
            } else {
                target.delete()
                mismatched += file.name
            }
        }

        for (input in inputs) {
            coroutineContext.ensureActive()
            val direct = packFileName(input.name, entry.id, allowDir = false)?.let(manifest::get)
            if (direct != null) {
                input.open().use { accept(direct, it) }
                continue
            }
            if (!isZip(input)) continue
            ZipInputStream(input.open().buffered()).use { zip ->
                while (true) {
                    coroutineContext.ensureActive()
                    val item = zip.nextEntry ?: break
                    if (item.isDirectory) continue
                    val file = packFileName(item.name, entry.id, allowDir = true)?.let(manifest::get) ?: continue
                    accept(file, zip)
                }
            }
        }
        entry.files.firstOrNull { it.name in mismatched }?.let { return ImportResult.Mismatch(it.name) }
        val missing = entry.files.map { it.name }.filter { it !in written }
        if (missing.isNotEmpty()) return ImportResult.Missing(missing)
        install(entry, staging)
        return ImportResult.Installed
    }

    /**
     */
    private fun install(entry: VoicePackEntry, staging: File) {
        try {
            store.commit(entry, staging)
        } catch (e: IOException) {
            if (staging.exists() || store.installed(entry) == null) throw e
        }
        voiceCatalog.installVoicePack(entry)
        engines.release(entry.id)
    }

    private fun copyVerified(input: InputStream, target: File, file: VoicePackFile): Boolean {
        val sha = MessageDigest.getInstance("SHA-256")
        var total = 0L
        target.outputStream().use { out ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val room = (file.size - total + 1).coerceAtMost(buf.size.toLong()).toInt()
                val n = input.read(buf, 0, room)
                if (n < 0) break
                total += n
                if (total > file.size) return false
                out.write(buf, 0, n)
                sha.update(buf, 0, n)
            }
        }
        return total == file.size && sha.digest().joinToString("") { "%02x".format(it) }.equals(file.sha256, ignoreCase = true)
    }

    private fun isZip(input: ImportInput): Boolean = input.open().use { s ->
        val head = ByteArray(4)
        var read = 0
        while (read < 4) {
            val n = s.read(head, read, 4 - read)
            if (n < 0) break
            read += n
        }
        read == 4 && head.contentEquals(ZIP_MAGIC)
    }

    private fun verify(file: File, manifest: VoicePackFile) = ApkIntegrity.verify(file, manifest.size, "sha256:" + manifest.sha256)

    private fun supported(entry: VoicePackEntry): Boolean =
        backends.find(entry.backend)?.let { it.supports(entry.family) && it.abiSupported() } == true

    private fun space(entry: VoicePackEntry): Pair<Long, Long>? {
        val needed = entry.totalBytes + VoicePackStore.SPACE_MARGIN
        val free = store.freeBytes()
        return if (free < needed) needed to free else null
    }

    companion object {
        private val ZIP_MAGIC = byteArrayOf(0x50, 0x4b, 0x03, 0x04)

        fun key(entry: VoicePackEntry) = "voice-pack:${entry.id}"

        /**
         */
        internal fun packFileName(name: String, id: String, allowDir: Boolean): String? {
            val parts = name.split('/')
            val base = when {
                parts.size == 1 -> parts[0]
                allowDir && parts.size == 2 && parts[0] == id -> parts[1]
                else -> return null
            }
            val plain = base.removePrefix("$id--")
            return plain.takeIf { VoicePackCatalog.isSafeName(it) }
        }

        /**
         */
        fun restoreInstalled(catalog: VoicePackCatalog, store: VoicePackStore, voiceCatalog: VoiceCatalogStore) {
            voiceCatalog.restoreVoicePacks(catalog.packs.filter { store.installedAny(it) != null })
        }

        @Volatile
        private var shared: VoicePackInstaller? = null

        fun get(context: Context): VoicePackInstaller = shared ?: synchronized(this) {
            shared ?: create(context.applicationContext).also { shared = it }
        }

        private fun create(context: Context): VoicePackInstaller {
            val env = VoiceModelEnvironment.get(context)
            val app = context as AnztdroidApp
            val connectivity = context.getSystemService(ConnectivityManager::class.java)
            return VoicePackInstaller(
                catalog = env.voicePackCatalog!!(),
                store = env.voicePacks!!,
                download = VerifiedDownload(NetProxy.shared.client(OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS))),
                mirrors = app.updateMirrors::snapshot,
                metered = { connectivity?.isActiveNetworkMetered ?: true },
                voiceCatalog = env.catalog,
                engines = OnDeviceEngines.shared,
            )
        }
    }
}
