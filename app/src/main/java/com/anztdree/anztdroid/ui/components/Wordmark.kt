package com.anztdree.anztdroid.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.anztdree.anztdroid.settings.ChatIdentity
import com.anztdree.anztdroid.ui.theme.AnztdroidHead
import com.anztdree.anztdroid.ui.theme.AnztdroidTheme
import com.anztdree.anztdroid.ui.theme.AnztdroidType
import com.anztdree.anztdroid.ui.theme.WordmarkWeight

/**
 * Identitas merek: setiap teks "anztdroid" di seluruh aplikasi wajib tampil sebagai
 * wordmark dua warna persis seperti logo di repo — "anzt" hijau + "droid" biru baja.
 */
private val BrandPattern = Regex("anztdroid", RegexOption.IGNORE_CASE)

/** Hijau logo untuk "anzt" (diambil persis dari huruf logo repo); gelap lebih terang agar terbaca. */
fun brandGreen(isDark: Boolean): Color = if (isDark) Color(0xFF7BE883) else Color(0xFF14A24B)

/** Biru baja logo untuk "droid" (diambil persis dari huruf logo repo); versi gelap dinaikkan terangnya. */
fun brandBlue(isDark: Boolean): Color = if (isDark) Color(0xFF6CB7C7) else Color(0xFF227E92)

/**
 * Mengubah teks bebas menjadi AnnotatedString: setiap kemunculan "anztdroid"
 * dirender sebagai wordmark dua warna seperti logo; teks lain tak tersentuh.
 */
fun brandAnnotated(raw: String, isDark: Boolean, headFont: Boolean = false): AnnotatedString =
    buildAnnotatedString {
        var i = 0
        while (true) {
            val hit = BrandPattern.find(raw, i) ?: break
            append(raw, i, hit.range.first)
            withStyle(
                SpanStyle(color = brandGreen(isDark), fontFamily = if (headFont) AnztdroidHead else null, fontWeight = WordmarkWeight),
            ) { append("anzt") }
            withStyle(
                SpanStyle(color = brandBlue(isDark), fontFamily = if (headFont) AnztdroidHead else null, fontWeight = WordmarkWeight),
            ) { append("droid") }
            i = hit.range.last + 1
        }
        append(raw, i, raw.length)
    }

/** Pola umum: Text biasa, tapi kata "anztdroid" di dalamnya otomatis jadi wordmark. */
@Composable
fun AnztdroidBrandedText(
    raw: String,
    modifier: Modifier = Modifier,
    style: TextStyle = AnztdroidType.Body,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    textAlign: TextAlign? = null,
) {
    val isDark = AnztdroidTheme.colors.isDark
    Text(
        brandAnnotated(raw, isDark),
        modifier,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign,
    )
}

/**
 * Teks wordmark "anztdroid" dua warna, persis seperti logo di repo.
 * Dipakai di bar atas, drawer, Tentang, panel personal, dan panel asisten.
 */
@Composable
fun AnztdroidWordmark(
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 17.sp,
    fontWeight: FontWeight = WordmarkWeight,
    maxLines: Int = 1,
) {
    val isDark = AnztdroidTheme.colors.isDark
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = brandGreen(isDark))) { append("anzt") }
            withStyle(SpanStyle(color = brandBlue(isDark))) { append("droid") }
        },
        modifier.semantics { contentDescription = "anztdroid" },
        fontSize = fontSize,
        fontWeight = fontWeight,
        fontFamily = AnztdroidHead,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * Nama asisten di bar atas obrolan: bila nama masih "anztdroid" tampil sebagai
 * wordmark dua warna; bila diganti pemilik, tampil sebagai teks polos.
 */
@Composable
fun AssistantNameText(
    name: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 17.sp,
) {
    if (name.equals(ChatIdentity.DEFAULT_ASSISTANT, ignoreCase = true)) {
        AnztdroidWordmark(modifier, fontSize = fontSize)
    } else {
        Text(
            name, modifier,
            style = AnztdroidType.Title.copy(fontSize = fontSize, fontWeight = WordmarkWeight),
            color = AnztdroidTheme.colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Nama asisten ukuran kecil di atas gelembung jawaban & pratinjau profil:
 * nama bawaan "anztdroid" tetap tampil sebagai wordmark dua warna.
 */
@Composable
fun AssistantNameLabel(
    name: String,
    modifier: Modifier = Modifier,
) {
    val c = AnztdroidTheme.colors
    if (name.equals(ChatIdentity.DEFAULT_ASSISTANT, ignoreCase = true)) {
        Text(
            brandAnnotated(name, c.isDark), modifier,
            style = AnztdroidType.Hint, color = c.ink3, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    } else {
        Text(
            name, modifier,
            style = AnztdroidType.Hint, color = c.ink3, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
