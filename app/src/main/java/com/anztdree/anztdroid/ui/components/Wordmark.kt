package com.anztdree.anztdroid.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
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
 * Teks wordmark "anztdroid" dua warna, persis seperti logo di repo:
 * "anzt" hijau + "droid" biru baja. Dipakai di drawer, Tentang, dan panel personal.
 */
@Composable
fun AnztdroidWordmark(
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 17.sp,
    fontWeight: FontWeight = WordmarkWeight,
    maxLines: Int = 1,
) {
    val c = AnztdroidTheme.colors
    // Warna dari logo repo: hijau neon untuk "ANZT", biru baja untuk "DROID".
    val green = if (c.isDark) Color(0xFF6FE07A) else Color(0xFF0F9D46)
    val blue = if (c.isDark) Color(0xFF93B8D8) else Color(0xFF517D9E)
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = green)) { append("anzt") }
            withStyle(SpanStyle(color = blue)) { append("droid") }
        },
        modifier,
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
