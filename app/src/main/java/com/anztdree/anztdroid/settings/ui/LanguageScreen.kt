package com.anztdree.anztdroid.settings.ui

import com.anztdree.anztdroid.R
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.anztdree.anztdroid.ui.components.GroupCard
import com.anztdree.anztdroid.ui.components.GroupLabel
import com.anztdree.anztdroid.ui.components.ListRow
import com.anztdree.anztdroid.ui.components.PageScaffold
import com.anztdree.anztdroid.ui.components.focusHighlightTarget
import com.anztdree.anztdroid.ui.theme.AnztdroidIcons
import com.anztdree.anztdroid.ui.theme.AnztdroidTheme

/** Pengaturan › Bahasa dan tampilan: anztdroid memakai SATU tema — biru gelap dengan latar beranimasi. */
@Composable
fun LanguageScreen(onBack: () -> Unit) {
    val c = AnztdroidTheme.colors
    PageScaffold(stringResource(R.string.appearance_title), onBack) {
        GroupLabel(stringResource(R.string.appearance_group))
        GroupCard {
            ListRow(
                null,
                stringResource(R.string.theme_fixed_label),
                note = stringResource(R.string.theme_fixed_note),
                first = true,
            ) {
                Box(
                    Modifier.size(18.dp).background(Color(0xFF0A1128), CircleShape)
                        .border(0.5.dp, c.hair, CircleShape)
                        .focusHighlightTarget(SettingsFocusKey.APPEARANCE),
                )
            }
            ListRow(
                null,
                stringResource(R.string.theme_anim_label),
                note = stringResource(R.string.theme_anim_note),
            ) {
                Icon(AnztdroidIcons.Spark, contentDescription = null, tint = c.accent)
            }
        }
    }
}
