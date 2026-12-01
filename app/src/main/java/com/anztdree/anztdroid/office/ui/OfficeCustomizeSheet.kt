package com.anztdree.anztdroid.office.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.office.OfficePoster
import com.anztdree.anztdroid.office.OfficeStyle
import com.anztdree.anztdroid.ui.components.AnztdroidButton
import com.anztdree.anztdroid.ui.components.ButtonKind
import com.anztdree.anztdroid.ui.components.ButtonSize
import com.anztdree.anztdroid.ui.theme.AnztdroidColors
import com.anztdree.anztdroid.ui.theme.AnztdroidShapes
import com.anztdree.anztdroid.ui.theme.AnztdroidTheme
import com.anztdree.anztdroid.ui.theme.AnztdroidType

/** Palet warna yang boleh dipilih pemilik. */
private val WallColors = listOf(0xFF0B1B3F, 0xFF0E2A3D, 0xFF17203A, 0xFF0D2420, 0xFF1C1633, 0xFF07211F).map { it.toInt() }
private val FloorColors = listOf(0xFF12274A, 0xFF1F2430, 0xFF2A1F33, 0xFF301F1F, 0xFF1A2F22, 0xFF0E3A3A).map { it.toInt() }
private val DeskColors = listOf(0xFF7A4B2A, 0xFFB0814F, 0xFF4A3324, 0xFFC9CFDA, 0xFF3A4152, 0xFF2E6E6A).map { it.toInt() }
private val GlowColors = listOf(0xFF41C6E8, 0xFF49D06E, 0xFFFFB340, 0xFFFF6FA5, 0xFFA98BEC, 0xFFE8EEFF).map { it.toInt() }
private val SkinColors = listOf(0xFFF6D3B0, 0xFFE0A97D, 0xFFC68B5B, 0xFF8D5A3B, 0xFF6B4226).map { it.toInt() }
private val HairColors = listOf(0xFF1E1B18, 0xFF5C3A24, 0xFFD9A441, 0xFF9AA3B2, 0xFFB4552D, 0xFF3E6FD9).map { it.toInt() }
private val ShirtColors = listOf(0xFF3FCB80, 0xFF4D9FFF, 0xFFE5483D, 0xFFFFC24B, 0xFFA98BEC, 0xFF2B3350).map { it.toInt() }
private val PantsColors = listOf(0xFF1F2A44, 0xFF23252B, 0xFF55617A, 0xFFA98E63, 0xFF1F6E6A).map { it.toInt() }

/**
 * Lembar kustomisasi: pemilik menata warna ruangan (dinding, lantai, meja, cahaya),
 * penampilan karakter (kulit, rambut, baju, celana), waktu, tanaman, dan poster.
 * Setiap pilihan langsung terlihat di adegan (pratinjau hidup); tombol Selesai menyimpan.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfficeCustomizeSheet(
    style: OfficeStyle,
    onChange: (OfficeStyle) -> Unit,
    onDone: (OfficeStyle) -> Unit,
) {
    val c = AnztdroidTheme.colors
    ModalBottomSheet(
        onDismissRequest = { onDone(style) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surface,
        shape = AnztdroidShapes.SheetTop,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SheetTitle(R.string.office_customize_room)
            SwatchRow(R.string.office_customize_wall, WallColors, style.wall) { onChange(style.copy(wall = it)) }
            SwatchRow(R.string.office_customize_floor, FloorColors, style.floor) { onChange(style.copy(floor = it)) }
            SwatchRow(R.string.office_customize_desk, DeskColors, style.desk) { onChange(style.copy(desk = it)) }
            SwatchRow(R.string.office_customize_glow, GlowColors, style.glow) { onChange(style.copy(glow = it)) }

            SheetTitle(R.string.office_customize_character)
            SwatchRow(R.string.office_customize_skin, SkinColors, style.skin) { onChange(style.copy(skin = it)) }
            SwatchRow(R.string.office_customize_hair, HairColors, style.hair) { onChange(style.copy(hair = it)) }
            SwatchRow(R.string.office_customize_shirt, ShirtColors, style.shirt) { onChange(style.copy(shirt = it)) }
            SwatchRow(R.string.office_customize_pants, PantsColors, style.pants) { onChange(style.copy(pants = it)) }

            SheetTitle(R.string.office_customize_time)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToggleChip(R.string.office_customize_day, !style.night, Modifier.weight(1f)) { onChange(style.copy(night = false)) }
                ToggleChip(R.string.office_customize_night, style.night, Modifier.weight(1f)) { onChange(style.copy(night = true)) }
            }
            ToggleChip(R.string.office_customize_plant, style.plant, Modifier.fillMaxWidth()) { onChange(style.copy(plant = !style.plant)) }

            SheetTitle(R.string.office_customize_poster)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OfficePoster.entries.forEach { poster ->
                    ToggleChip(poster.label, style.poster == poster.ordinal, Modifier.weight(1f), small = true) {
                        onChange(style.copy(poster = poster.ordinal))
                    }
                }
            }

            AnztdroidButton(
                stringResource(R.string.office_customize_done),
                { onDone(style) },
                Modifier.fillMaxWidth().padding(bottom = 18.dp, top = 6.dp),
                kind = ButtonKind.Primary, size = ButtonSize.Large,
            )
        }
    }
}

@Composable
private fun SheetTitle(label: Int) {
    Text(stringResource(label), Modifier.testTag("office-sheet-${label}"), style = AnztdroidType.Title, color = AnztdroidTheme.colors.ink)
}

@Composable
private fun SwatchRow(label: Int, palette: List<Int>, selected: Int, onPick: (Int) -> Unit) {
    val c = AnztdroidTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(label),
            Modifier.width(92.dp),
            style = AnztdroidType.Label, color = c.ink2,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            palette.forEach { argb ->
                val picked = argb == selected
                Box(
                    Modifier.size(30.dp).clip(CircleShape)
                        .background(Color(argb))
                        .border(if (picked) 2.5.dp else 1.dp, if (picked) c.accent else c.hair, CircleShape)
                        .clickable(role = Role.Button) { onPick(argb) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (picked) Box(Modifier.size(11.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.92f)))
                }
            }
        }
    }
}

@Composable
private fun ToggleChip(label: String, picked: Boolean, modifier: Modifier = Modifier, small: Boolean = false, onClick: () -> Unit) {
    val c = AnztdroidTheme.colors
    Box(
        modifier
            .clip(AnztdroidShapes.Chip)
            .background(if (picked) c.accentSoft else c.fill)
            .border(1.dp, if (picked) c.accent else c.edge, AnztdroidShapes.Chip)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = if (small) 8.dp else 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = if (small) AnztdroidType.Caption else AnztdroidType.Label,
            color = if (picked) c.accent else c.ink2,
            maxLines = 1,
        )
    }
}

@Composable
private fun ToggleChip(label: Int, picked: Boolean, modifier: Modifier = Modifier, small: Boolean = false, onClick: () -> Unit) {
    ToggleChip(stringResource(label), picked, modifier, small, onClick)
}
