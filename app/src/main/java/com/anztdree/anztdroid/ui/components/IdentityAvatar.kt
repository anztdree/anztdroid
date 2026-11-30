package com.anztdree.anztdroid.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anztdree.anztdroid.settings.ChatIdentity
import com.anztdree.anztdroid.settings.decodeAvatarBitmap
import com.anztdree.anztdroid.ui.theme.AnztdroidTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Satu pilihan avatar bawaan: emoji di atas lingkaran gradien dua warna. */
data class AvatarPreset(val key: String, val emoji: String, val from: Color, val to: Color)

/**
 * Pilihan avatar asisten (logo anztdroid + emoji) dan pemilik.
 * Kunci "custom" dipakai saat pemilik memakai foto sendiri.
 */
object AvatarPresets {
    val assistant: List<AvatarPreset> = listOf(
        AvatarPreset("bot", "🤖", Color(0xFF3FCB80), Color(0xFF1C8A55)),
        AvatarPreset("owl", "🦉", Color(0xFF6E94BC), Color(0xFF3D5F86)),
        AvatarPreset("fox", "🦊", Color(0xFFFFA14E), Color(0xFFE0701F)),
        AvatarPreset("cat", "🐱", Color(0xFFA98BEC), Color(0xFF6F51D2)),
        AvatarPreset("brain", "🧠", Color(0xFFFF8BA8), Color(0xFFDB5480)),
        AvatarPreset("leaf", "🌿", Color(0xFF49CFA9), Color(0xFF1F9C81)),
        AvatarPreset("star", "⭐", Color(0xFFFFC24B), Color(0xFFE8961E)),
        AvatarPreset("penguin", "🐧", Color(0xFF93A0B4), Color(0xFF5C6473)),
    )

    val owner: List<AvatarPreset> = listOf(
        AvatarPreset("smile", "🙂", Color(0xFFFFC24B), Color(0xFFE8961E)),
        AvatarPreset("cool", "😎", Color(0xFF6E94BC), Color(0xFF3D5F86)),
        AvatarPreset("blossom", "🌸", Color(0xFFFF8BA8), Color(0xFFDB5480)),
        AvatarPreset("rocket", "🚀", Color(0xFFFFA14E), Color(0xFFE0701F)),
        AvatarPreset("headset", "🎧", Color(0xFFA98BEC), Color(0xFF6F51D2)),
        AvatarPreset("clover", "🍀", Color(0xFF49CFA9), Color(0xFF1F9C81)),
        AvatarPreset("moon", "🌙", Color(0xFF93A0B4), Color(0xFF5C6473)),
        AvatarPreset("tiger", "🐯", Color(0xFFFFB14E), Color(0xFFD9761A)),
    )

    fun byId(key: String, forOwner: Boolean): AvatarPreset? =
        (if (forOwner) owner else assistant).firstOrNull { it.key == key }
}

/**
 * Avatar bawaan asisten yang BERWARNA: lingkaran gradien hijau->biru persis dua warna
 * logo, dengan huruf "a" di tengah. Sengaja bukan gambar launcher — gambarnya latar gelap,
 * di obrolan gelap jadi noda gelap yang tak terlihat.
 */
@Composable
fun BrandMonogramAvatar(size: Dp) {
    val isDark = AnztdroidTheme.colors.isDark
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(Brush.linearGradient(listOf(brandGreen(isDark), brandBlue(isDark)))),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            "a",
            Modifier.wrapContentSize(Alignment.Center),
            style = TextStyle(
                fontSize = (size.value * 0.58f).sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

/**
 * Avatar bulat untuk identitas obrolan.
 *  · preset "logo" / kosong (asisten) -> monogram dua warna logo (gradien hijau->biru, huruf a)
 *  · preset bawaan -> emoji pada lingkaran gradien
 *  · preset "custom" -> foto yang diunggah pemilik (files/avatars)
 *  · kosong (pemilik) -> huruf awal nama
 */
@Composable
fun IdentityAvatar(
    preset: String,
    customFile: String?,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
    owner: Boolean = false,
) {
    val c = AnztdroidTheme.colors
    val px = with(LocalDensity.current) { size.toPx() }.toInt().coerceAtLeast(1)
    val bitmap by produceState<ImageBitmap?>(null, customFile, px) {
        value = if (customFile.isNullOrEmpty()) null
        else withContext(Dispatchers.IO) { decodeAvatarBitmap(customFile, px) }
    }
    val ring = Modifier
        .size(size)
        .clip(CircleShape)
        .border(0.5.dp, c.hair, CircleShape)
    val resolved = preset.takeIf { it.isNotEmpty() }
        ?: (if (owner) "" else ChatIdentity.AVATAR_LOGO)
    Box(modifier.then(ring), contentAlignment = Alignment.Center) {
        when {
            resolved == ChatIdentity.AVATAR_CUSTOM && bitmap != null ->
                Image(bitmap!!, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            resolved == ChatIdentity.AVATAR_LOGO ->
                BrandMonogramAvatar(size)
            AvatarPresets.byId(resolved, owner) != null -> {
                val def = AvatarPresets.byId(resolved, owner)!!
                Box(
                    Modifier.fillMaxSize().background(Brush.linearGradient(listOf(def.from, def.to))),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        def.emoji,
                        Modifier.wrapContentSize(Alignment.Center),
                        style = TextStyle(fontSize = (size.value * 0.54f).sp, textAlign = TextAlign.Center),
                    )
                }
            }
            else -> {
                // Bawaan: pemilik = huruf awal nama; asisten (tanpa file custom) = logo.
                val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString()
                if (owner && !initial.isNullOrEmpty()) {
                    Box(Modifier.fillMaxSize().background(c.accentSoft), contentAlignment = Alignment.Center) {
                        BasicText(
                            initial,
                            Modifier.wrapContentSize(Alignment.Center),
                            style = TextStyle(
                                fontSize = (size.value * 0.42f).sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c.accent,
                                textAlign = TextAlign.Center,
                            ),
                        )
                    }
                } else {
                    BrandMonogramAvatar(size)
                }
            }
        }
    }
}
