package com.anztdree.anztdroid.chat.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anztdree.anztdroid.ui.theme.AnztdroidShapes
import com.anztdree.anztdroid.ui.theme.AnztdroidType

internal const val JUMP_HIGHLIGHT_MS = 1_800L

internal val StepRail = 8.dp

internal val ComposerInset = 12.dp

internal val FileTileShape = AnztdroidShapes.Tile
internal val EmptyLead = AnztdroidType.Value
internal val EmptyGreeting = AnztdroidType.LargeTitle.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, letterSpacing = (-0.3).sp)
internal val BubbleText = AnztdroidType.Body.copy(fontSize = 15.sp)
internal val AnswerText = AnztdroidType.Body.copy(fontSize = 15.sp, lineHeight = 23.5.sp, letterSpacing = 0.2.sp, textAlign = TextAlign.Start)
internal val NowText = AnztdroidType.Value
internal val ClockText = AnztdroidType.Hint.copy(fontFeatureSettings = "tnum")
internal val StepText = AnztdroidType.Caption
internal val StepCurrentText = AnztdroidType.Caption.copy(fontWeight = FontWeight.Medium)
internal val SupplementText = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)
internal val SteerPillShape = RoundedCornerShape(14.dp, 14.dp, 5.dp, 14.dp)
internal val NoteText = AnztdroidType.Hint
internal val DoneText = AnztdroidType.Caption
internal val NeedTitle = AnztdroidType.Value.copy(fontWeight = FontWeight.SemiBold)
internal val CardBody = AnztdroidType.Body
private val PillText = AnztdroidType.Caption
private val ChipText = AnztdroidType.Hint.copy(fontWeight = FontWeight.Medium)
internal val FileName = AnztdroidType.Body.copy(fontWeight = FontWeight.Medium)
internal val FileMeta = AnztdroidType.Hint

/**
 */
internal fun chatMarkdownLook(c: com.anztdree.anztdroid.ui.theme.AnztdroidColors): com.anztdree.anztdroid.ui.MarkdownLook {
    val deeper = if (c.isDark) androidx.compose.ui.graphics.Color(0x14FFFFFF) else androidx.compose.ui.graphics.Color(0xFFE9EBEF)
    return com.anztdree.anztdroid.ui.MarkdownLook(
        gap = 14,
        flatHeadings = true,
        bodyInk = if (c.isDark) androidx.compose.ui.graphics.Color(0xFFE2E2E6) else androidx.compose.ui.graphics.Color(0xFF2B2E34),
        strongInk = c.ink,
        markerInk = c.ink3,
        quoteFill = deeper,
        codeFill = deeper,
    )
}
