package com.anztdree.anztdroid.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anztdree.anztdroid.R

/**
 * Tipografi identitas anztdroid (bundel di APK, offline penuh):
 *  · AnztdroidDisplay — Orbitron (variabel): judul sinematik / angka besar
 *  · AnztdroidHud     — Share Tech Mono: label mikro ala HUD
 *  · AnztdroidHead    — Rajdhani: judul halaman/seksi
 *  · AnztdroidBody    — Exo 2 (variabel): isi pesan & teks panjang
 *  · AnztdroidCode    — JetBrains Mono (variabel): data teknis
 */
val AnztdroidDisplay = FontFamily(
    Font(R.font.orbitron_variable, FontWeight.Normal),
    Font(R.font.orbitron_variable, FontWeight.Bold),
)

val AnztdroidHud = FontFamily(Font(R.font.share_tech_mono))

val AnztdroidHead = FontFamily(
    Font(R.font.rajdhani_medium, FontWeight.Normal),
    Font(R.font.rajdhani_bold, FontWeight.Bold),
)

val AnztdroidBody = FontFamily(
    Font(R.font.exo2_variable, FontWeight.Normal),
    Font(R.font.exo2_variable, FontWeight.Medium),
)

val AnztdroidCode = FontFamily(Font(R.font.jetbrains_mono_variable, FontWeight.Normal))

val WordmarkWeight = FontWeight.Medium

object AnztdroidType {
    val LargeTitle = TextStyle(fontSize = 28.sp, lineHeight = 35.sp, fontWeight = FontWeight.Bold, fontFamily = AnztdroidDisplay)
    val Title = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = AnztdroidHead)
    val Body = TextStyle(fontSize = 15.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal, fontFamily = AnztdroidBody)
    val BodyStrong = TextStyle(fontSize = 15.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = AnztdroidBody)
    val Caption = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, fontFamily = AnztdroidBody)
    val Label = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, fontFamily = AnztdroidHead)
    val Hint = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal, fontFamily = AnztdroidBody)
    val Value = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal, fontFamily = AnztdroidBody)
    val Micro = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Normal, fontFamily = AnztdroidHud)
    val Display = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, fontFamily = AnztdroidDisplay)
}

object AnztdroidSpace {
    val S4 = 4.dp
    val S8 = 8.dp
    val S12 = 12.dp
    val S16 = 16.dp
    val S20 = 20.dp
    val S24 = 24.dp
    val Page = 16.dp
}

object AnztdroidSize {
    val TopBar = 56.dp
    val IconButton = 40.dp
    val RowMin = 52.dp
    val Button = 52.dp
    val Composer = 52.dp
    val Icon = 22.dp
    val Tile = 30.dp
    val TileIcon = 18.dp
    val SmallIcon = 16.dp
    const val IconStroke = 1.7f
}

object AnztdroidRadius {
    val Micro = 4.dp
    val BubbleTail = 6.dp
    val Tile = 9.dp
    val Chip = 12.dp
    val Button = 14.dp
    val Card = 16.dp
    val Bubble = 20.dp
    val ChatBubble = 16.dp
    val Sheet = 24.dp
}

object AnztdroidShapes {
    val Micro = RoundedCornerShape(AnztdroidRadius.Micro)
    val Card = RoundedCornerShape(AnztdroidRadius.Card)
    val Chip = RoundedCornerShape(AnztdroidRadius.Chip)
    val Sheet = RoundedCornerShape(AnztdroidRadius.Sheet)
    val SheetTop = RoundedCornerShape(topStart = AnztdroidRadius.Bubble, topEnd = AnztdroidRadius.Bubble)
    val UserBubble = RoundedCornerShape(AnztdroidRadius.ChatBubble, AnztdroidRadius.ChatBubble, AnztdroidRadius.BubbleTail, AnztdroidRadius.ChatBubble)
    val AnswerBubble = RoundedCornerShape(AnztdroidRadius.ChatBubble, AnztdroidRadius.ChatBubble, AnztdroidRadius.ChatBubble, AnztdroidRadius.BubbleTail)
    val AnswerBubbleJoined = RoundedCornerShape(AnztdroidRadius.BubbleTail, AnztdroidRadius.ChatBubble, AnztdroidRadius.ChatBubble, AnztdroidRadius.BubbleTail)
    val Button = RoundedCornerShape(AnztdroidRadius.Button)
    val Tile = RoundedCornerShape(AnztdroidRadius.Tile)
    val Composer = RoundedCornerShape(AnztdroidRadius.Sheet)
    val Pill = CircleShape
}
