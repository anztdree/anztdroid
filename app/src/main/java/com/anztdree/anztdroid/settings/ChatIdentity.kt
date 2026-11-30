package com.anztdree.anztdroid.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import java.io.File
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Identitas yang tampil di layar obrolan: nama & avatar asisten, nama & avatar pemilik.
 * Default avatar asisten = logo anztdroid; default avatar pemilik = huruf awal nama.
 */
data class ChatIdentity(
    val assistantName: String = "",
    val assistantAvatar: String = "",
    val assistantAvatarFile: String? = null,
    val ownerName: String = "",
    val ownerAvatar: String = "",
    val ownerAvatarFile: String? = null,
) {
    /** Nama asisten yang tampil di UI (kosong = bawaan "anztdroid"). */
    val assistantDisplayName: String get() = assistantName.trim().takeIf { it.isNotEmpty() } ?: DEFAULT_ASSISTANT

    /** Nama pemilik yang tampil di UI (kosong = bawaan "Anda"). */
    val ownerDisplayName: String get() = ownerName.trim().takeIf { it.isNotEmpty() } ?: DEFAULT_OWNER

    companion object {
        const val DEFAULT_ASSISTANT = "anztdroid"
        const val DEFAULT_OWNER = "Anda"
        const val AVATAR_LOGO = "logo"
        const val AVATAR_CUSTOM = "custom"
    }
}

private const val AVATAR_MAX_SIDE = 256

/**
 * Impor & penyimpanan foto avatar asisten/pemilik di files/avatars.
 *
 * Didesain anti-gagal supaya foto yang dipilih PASTI tersimpan:
 *  - dekode pakai openInputStream + BitmapFactory (diterima semua penyedia, termasuk photo picker);
 *  - nama berkas memuat penanda waktu — path selalu berubah sehingga pratinjau dan
 *    avatar di obrolan ikut dimuat ulang, tidak pernah "menempel" di foto lama;
 *  - path berkas dan pilihan avatar "custom" ditulis ATOMIK dalam satu commit prefs,
 *    jadi tidak ada keadaan setengah jalan;
 *  - semua galat (Termasuk OutOfMemoryError) ditangkap dan dilaporkan sebagai kegagalan
 *    yang jelas, bukan diam-diam.
 */
object IdentityAvatarFiles {
    private const val DIR = "avatars"
    private const val ASSISTANT_PREFIX = "assistant-"
    private const val OWNER_PREFIX = "owner-"
    private fun dir(context: Context) = File(context.filesDir, DIR)
    private fun prefix(owner: Boolean) = if (owner) OWNER_PREFIX else ASSISTANT_PREFIX

    /** Simpan foto hasil pilihan ke files/avatars. true = suara tersimpan. */
    suspend fun import(context: Context, uri: Uri, owner: Boolean): Boolean = withContext(Dispatchers.IO) {
        try {
            val bitmap = decodeUriBitmap(context, uri) ?: return@withContext false
            val square = try { centerSquare(bitmap) } catch (t: Throwable) { bitmap }
            val target = File(dir(context), prefix(owner) + System.currentTimeMillis() + ".webp")
            val written = try {
                target.parentFile?.mkdirs()
                target.outputStream().use { square.compress(lossyWebp(), 90, it) }
            } catch (t: Throwable) {
                false
            } finally {
                if (square !== bitmap) square.recycle()
                bitmap.recycle()
            }
            if (!written) {
                target.delete()
                return@withContext false
            }
            // Satu commit atomik: pilihan avatar = custom + path foto baru.
            val flags = FeatureFlags.get(context)
            if (owner) flags.setChatOwnerAvatarCustom(target.path) else flags.setChatAssistantAvatarCustom(target.path)
            deleteOld(context, owner, keep = target)
            true
        } catch (t: Throwable) {
            false
        }
    }

    /** Hapus foto tersimpan dan kembali ke avatar bawaan (logo / huruf awal). */
    fun clear(context: Context, owner: Boolean) {
        val flags = FeatureFlags.get(context)
        if (owner) flags.setChatOwnerAvatarCustom(null) else flags.setChatAssistantAvatarCustom(null)
        val d = dir(context)
        d.listFiles()?.forEach { f -> if (f.name.startsWith(prefix(owner))) f.delete() }
    }

    private fun deleteOld(context: Context, owner: Boolean, keep: File) {
        dir(context).listFiles()?.forEach { f ->
            if (f != keep && f.name.startsWith(prefix(owner))) f.delete()
        }
    }

    private fun centerSquare(src: Bitmap): Bitmap {
        val side = minOf(src.width, src.height)
        if (side <= 0) throw IllegalStateException("bitmap kosong")
        val left = (src.width - side) / 2
        val top = (src.height - side) / 2
        return if (side == src.width && side == src.height) src else Bitmap.createBitmap(src, left, top, side, side)
    }

    private fun lossyWebp(): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY
        else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
}

/** Dekode bitmap dari Uri apa pun (photo picker / dokumen) dengan pengecilan aman ke ~MAX_SIDE. */
internal fun decodeUriBitmap(context: Context, uri: Uri, maxSide: Int = AVATAR_MAX_SIDE): Bitmap? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        null
    } else {
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }
} catch (t: Throwable) {
    null
}

/** Loader bitmap avatar custom berukuran kecil (dipakai IdentityAvatar). */
fun decodeAvatarBitmap(path: String?, px: Int): ImageBitmap? {
    if (path.isNullOrEmpty() || px <= 0) return null
    if (path.endsWith(".tmp")) return null
    // Pemindaian batas: decodeFile memang SELALU mengembalikan null saat inJustDecodeBounds,
    // jadi jangan periksa nilai kembalinya — cukup periksa hasil batas (outWidth/outHeight).
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeFile(path, opts)?.asImageBitmap()
}

/** Identitas obrolan yang reaktif (ikut berubah saat diatur di Pengaturan › Profil obrolan). */
@Composable
fun rememberChatIdentity(): ChatIdentity {
    val context = LocalContext.current
    val flags = remember(context) { FeatureFlags.get(context) }
    val identity by remember(flags) { flags.chatIdentityChanges() }.collectAsState(flags.chatIdentity())
    return identity
}
