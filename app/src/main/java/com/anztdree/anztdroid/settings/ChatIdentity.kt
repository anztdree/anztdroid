package com.anztdree.anztdroid.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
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
import java.io.IOException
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

/**
 * Impor & penyimpanan foto avatar asisten/pemilik di files/avatars.
 * Pola sama dengan SkinImage: dekode -> kecilkan -> webp -> path disimpan di FeatureFlags.
 */
object IdentityAvatarFiles {
    private const val DIR = "avatars"
    private const val ASSISTANT = "assistant.webp"
    private const val OWNER = "owner.webp"
    private const val MAX_SIDE = 256

    private fun file(context: Context, owner: Boolean) = File(File(context.filesDir, DIR), if (owner) OWNER else ASSISTANT)

    suspend fun import(context: Context, uri: Uri, owner: Boolean): Boolean = withContext(Dispatchers.IO) {
        val bitmap = try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                val scale = minOf(1f, MAX_SIDE.toFloat() / max(w, h))
                decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } catch (e: IOException) {
            return@withContext false
        } catch (e: RuntimeException) {
            return@withContext false
        }
        val square = centerSquare(bitmap)
        val target = file(context, owner)
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        val written = try {
            tmp.outputStream().use { square.compress(lossyWebp(), 88, it) }
        } catch (e: IOException) {
            false
        } finally {
            if (square !== bitmap) square.recycle()
            bitmap.recycle()
        }
        if (!written || !tmp.renameTo(target)) {
            tmp.delete()
            return@withContext false
        }
        val flags = FeatureFlags.get(context)
        if (owner) flags.setChatOwnerAvatarFile(target.path) else flags.setChatAssistantAvatarFile(target.path)
        true
    }

    fun clear(context: Context, owner: Boolean) {
        val flags = FeatureFlags.get(context)
        if (owner) flags.setChatOwnerAvatarFile(null) else flags.setChatAssistantAvatarFile(null)
        file(context, owner).delete()
    }

    private fun centerSquare(src: Bitmap): Bitmap {
        val side = minOf(src.width, src.height)
        val left = (src.width - side) / 2
        val top = (src.height - side) / 2
        return if (side == src.width && side == src.height) src else Bitmap.createBitmap(src, left, top, side, side)
    }

    private fun lossyWebp(): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY
        else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
}

/** Loader bitmap avatar custom berukuran kecil (dipakai IdentityAvatar). */
fun decodeAvatarBitmap(path: String?, px: Int): ImageBitmap? {
    if (path.isNullOrEmpty() || px <= 0) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds) ?: return null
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
