package com.anztdree.anztdroid.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.i18n.tr
import com.anztdree.anztdroid.ui.theme.AnztdroidColors
import com.anztdree.anztdroid.ui.theme.AnztdroidIcons
import com.anztdree.anztdroid.ui.theme.AnztdroidShapes
import com.anztdree.anztdroid.ui.theme.AnztdroidSize
import com.anztdree.anztdroid.ui.theme.AnztdroidTheme
import com.anztdree.anztdroid.ui.theme.AnztdroidType
import kotlin.math.roundToInt

@Composable
fun GroupLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(top = 8.dp, bottom = 8.dp), style = AnztdroidType.Label, color = AnztdroidTheme.colors.ink3)
}

@Composable
fun FooterNote(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val c = AnztdroidTheme.colors
    Text(
        // Kata "anztdroid" di catatan kaki ikut tampil sebagai wordmark dua warna.
        brandAnnotated(text, c.isDark), modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        style = AnztdroidType.Hint, color = color.takeOrElse { c.ink3 },
    )
}

@Composable
fun DetailNote(summary: String, detail: String, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(modifier) {
        Text(summary, style = AnztdroidType.Hint, color = AnztdroidTheme.colors.ink3)
        if (detail.isNotBlank()) {
            Row(
                Modifier.clickable { open = !open }.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DirectionalIcon(
                    AnztdroidIcons.Chevron, null,
                    Modifier.size(AnztdroidSize.SmallIcon).rotate(if (open) 90f else 0f),
                    tint = AnztdroidTheme.colors.accent,
                )
                Text(
                    tr(R.string.details), Modifier.padding(start = 2.dp),
                    style = AnztdroidType.Hint.copy(fontWeight = FontWeight.SemiBold), color = AnztdroidTheme.colors.accent,
                )
            }
            if (open) {
                Text(detail, Modifier.padding(top = 6.dp), style = AnztdroidType.Hint, color = AnztdroidTheme.colors.ink2)
            }
        }
    }
}

enum class TileTone {
    Neutral, Accent, Ok, Warn, Bad;

    fun colors(c: AnztdroidColors): Pair<Color, Color> = when (this) {
        Neutral -> c.neutralSoft to c.ink
        Accent -> c.accentSoft to c.accent
        Ok -> c.okSoft to c.ok
        Warn -> c.warnSoft to c.warn
        Bad -> c.badSoft to c.bad
    }
}

/**
 */
@Composable
fun IconTile(icon: ImageVector, tone: TileTone = TileTone.Neutral, brandTile: Color? = null) {
    val (bg, fg) = if (brandTile != null) (brandTile to Color.Unspecified) else tone.colors(AnztdroidTheme.colors)
    if (brandTile == null && LocalPlainList.current) {
        Box(Modifier.size(AnztdroidSize.Tile), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(22.dp), tint = if (tone == TileTone.Neutral || tone == TileTone.Ok) AnztdroidTheme.colors.ink else fg)
        }
        return
    }
    Box(Modifier.size(AnztdroidSize.Tile).background(bg, AnztdroidShapes.Tile), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(AnztdroidSize.TileIcon), tint = fg)
    }
}

private fun Modifier.topHairline(first: Boolean, start: Dp, color: Color): Modifier =
    if (first) this
    else drawBehind {
        val y = 0.25.dp.toPx()
        drawLine(color, Offset(start.toPx(), y), Offset(size.width, y), strokeWidth = 0.5.dp.toPx())
    }

private val TextStartWithIcon = 60.dp
private val TextStartPlain = 16.dp

/**
 */
@Composable
fun ListRow(
    icon: ImageVector?,
    title: String,
    subtitle: String? = null,
    first: Boolean = false,
    titleColor: Color = Color.Unspecified,
    tone: TileTone = TileTone.Neutral,
    brandTile: Color? = null,
    detail: String? = null,
    detailColor: Color = Color.Unspecified,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    titleMaxLines: Int = Int.MAX_VALUE,
    note: String? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val c = AnztdroidTheme.colors
    val noteInCard = rememberCardNote(title, note)
    val icon = if (brandTile != null) icon else rememberCardIcon(icon)
    val sub = listOfNotNull(subtitle?.takeIf { it.isNotEmpty() }, note?.takeIf { !noteInCard && it.isNotEmpty() }).joinToString("\n").ifEmpty { null }
    Row(
        modifier.fillMaxWidth()
            .topHairline(first, if (icon != null) TextStartWithIcon else TextStartPlain, c.hair)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = AnztdroidSize.RowMin)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            IconTile(icon, tone, brandTile)
            Spacer(Modifier.width(RowGap))
        }
        Column(Modifier.weight(1f).padding(vertical = 11.dp)) {
            // Judul, subjudul, dan detail baris ikut mewarnai kata "anztdroid" seperti logo.
            Text(brandAnnotated(title, c.isDark), style = AnztdroidType.Body, color = titleColor.takeOrElse { c.ink },
                maxLines = titleMaxLines, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (!sub.isNullOrEmpty()) Text(brandAnnotated(sub, c.isDark), Modifier.padding(top = 2.dp), style = AnztdroidType.Caption, color = c.ink3)
            if (!detail.isNullOrEmpty()) Text(brandAnnotated(detail, c.isDark), Modifier.padding(top = 2.dp), style = AnztdroidType.Hint, color = detailColor.takeOrElse { c.ink3 })
        }
        Row(
            Modifier.trailingSlot(TrailingMaxFraction, RowGap),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(RowGap),
            content = trailing,
        )
    }
}

private val RowGap = 14.dp

private const val TrailingMaxFraction = 0.52f

/**
 */
private fun Modifier.trailingSlot(fraction: Float, gap: Dp) = layout { measurable, constraints ->
    val gapPx = gap.roundToPx()
    val c = if (constraints.hasBoundedWidth) {
        val max = ((constraints.maxWidth * fraction).roundToInt() - gapPx).coerceAtLeast(0)
        constraints.copy(minWidth = 0, maxWidth = max)
    } else constraints.copy(minWidth = 0)
    val p = measurable.measure(c)
    if (p.width == 0) layout(0, p.height) {}
    else layout(p.width + gapPx, p.height) { p.placeRelative(gapPx, 0) }
}

enum class ValueTone { Plain, Ok, Warn, Bad, Link }

@Composable
fun RowScope.RowValue(text: String, tone: ValueTone = ValueTone.Plain, modifier: Modifier = Modifier) {
    val c = AnztdroidTheme.colors
    Text(
        // Nilai baris yang menyebut "anztdroid" ikut tampil sebagai wordmark dua warna.
        brandAnnotated(text, c.isDark), modifier.weight(1f, fill = false), style = AnztdroidType.Value,
        fontWeight = if (tone == ValueTone.Link) FontWeight.Medium else FontWeight.Normal,
        color = when (tone) {
            ValueTone.Plain -> c.ink3
            ValueTone.Ok -> if (LocalPlainList.current) c.ink3 else c.ok
            ValueTone.Warn -> c.warn
            ValueTone.Bad -> c.bad
            ValueTone.Link -> c.accent
        },
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
    )
}

@Composable
fun RowChevron() {
    DirectionalIcon(AnztdroidIcons.Chevron, null, Modifier.size(AnztdroidSize.SmallIcon), tint = AnztdroidTheme.colors.ink3)
}

@Composable
fun RadioRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    subtitle: String? = null,
    first: Boolean = false,
    enabled: Boolean = true,
    titleStyle: TextStyle = AnztdroidType.Body,
    below: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    note: String? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val c = AnztdroidTheme.colors
    val noteInCard = rememberCardNote(title, note, selected)
    val sub = listOfNotNull(subtitle?.takeIf { it.isNotEmpty() }, note?.takeIf { !noteInCard && it.isNotEmpty() }).joinToString("\n").ifEmpty { null }
    Row(
        modifier.fillMaxWidth()
            .topHairline(first, 50.dp, c.hair)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioMark(selected, enabled)
        Column(Modifier.weight(1f).padding(vertical = 9.dp)) {
            Text(title, style = titleStyle, color = if (enabled) c.ink else c.ink3)
            if (!sub.isNullOrEmpty()) Text(sub, Modifier.padding(top = 2.dp), style = AnztdroidType.Caption, color = c.ink3)
            if (below != null) Box(Modifier.padding(top = 4.dp)) { below() }
        }
        trailing()
    }
}

@Composable
private fun RadioMark(selected: Boolean, enabled: Boolean = true) {
    val c = AnztdroidTheme.colors
    if (selected && enabled) {
        val fill = if (LocalPlainList.current) c.ink else c.accent
        Box(Modifier.size(22.dp).background(fill, CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.size(10.dp).background(if (LocalPlainList.current) c.surface else c.onAccent, CircleShape))
        }
    } else {
        Box(Modifier.size(22.dp).border(1.6.dp, c.hair, CircleShape))
    }
}

/**
 */
@Composable
fun InputRow(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    first: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text,
    secret: Boolean = false,
    labelWidth: Dp = 84.dp,
    modifier: Modifier = Modifier,
    onClear: (() -> Unit)? = null,
    clearDescription: String = "",
    clearModifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = AnztdroidTheme.colors
    Row(
        Modifier.fillMaxWidth().topHairline(first, TextStartPlain, c.hair).keepsKeyboard()
            .heightIn(min = AnztdroidSize.RowMin).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.width(labelWidth), style = AnztdroidType.Body, color = c.ink)
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = AnztdroidType.Body, color = c.ink3, maxLines = 1)
            BasicTextField(
                value, onChange, modifier.fillMaxWidth(), singleLine = true,
                textStyle = AnztdroidType.Body.copy(color = c.ink, textDirection = androidx.compose.ui.text.style.TextDirection.Content),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(keyboardType = keyboard, autoCorrectEnabled = false),
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            )
        }
        if (onClear != null && value.isNotEmpty()) {
            FieldClearButton(clearDescription, onClear, clearModifier.padding(start = 4.dp))
        }
        if (trailing != null) Box(Modifier.padding(start = 8.dp)) { trailing() }
    }
}

/**
 */
@Composable
fun PickRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    first: Boolean = false,
    labelWidth: Dp = 84.dp,
    modifier: Modifier = Modifier,
) {
    val c = AnztdroidTheme.colors
    Row(
        modifier.fillMaxWidth().topHairline(first, TextStartPlain, c.hair)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = AnztdroidSize.RowMin).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.width(labelWidth), style = AnztdroidType.Body, color = c.ink)
        Text(
            value, Modifier.weight(1f), style = AnztdroidType.Body, color = c.ink,
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
        RowChevron()
    }
}

@Composable
fun FieldClearButton(description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.size(30.dp).clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = description) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(AnztdroidIcons.Close, description, Modifier.size(14.dp), tint = AnztdroidTheme.colors.ink3)
    }
}

@Composable
fun Hairline(start: Dp = TextStartWithIcon) {
    Box(Modifier.fillMaxWidth().padding(start = start).height(0.5.dp).background(AnztdroidTheme.colors.hair))
}
