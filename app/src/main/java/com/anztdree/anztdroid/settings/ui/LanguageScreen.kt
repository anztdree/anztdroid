package com.anztdree.anztdroid.settings.ui

import com.anztdree.anztdroid.R
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import com.anztdree.anztdroid.settings.FeatureFlags
import com.anztdree.anztdroid.settings.ThemeAccent
import com.anztdree.anztdroid.settings.ThemeMode
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import com.anztdree.anztdroid.ui.theme.accentTone
import com.anztdree.anztdroid.ui.theme.SkinImage
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import com.anztdree.anztdroid.i18n.AppLanguage
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material3.Icon
import com.anztdree.anztdroid.ui.theme.AnztdroidShapes
import com.anztdree.anztdroid.ui.components.GroupCard
import com.anztdree.anztdroid.ui.components.GroupLabel
import com.anztdree.anztdroid.ui.components.ListRow
import com.anztdree.anztdroid.ui.components.PageScaffold
import com.anztdree.anztdroid.ui.components.RadioRow
import com.anztdree.anztdroid.ui.components.focusHighlightTarget
import com.anztdree.anztdroid.ui.theme.AnztdroidIcons
import com.anztdree.anztdroid.ui.theme.AnztdroidTheme
import com.anztdree.anztdroid.ui.theme.AnztdroidType

/** Pengaturan › Tampilan: mode terang/gelap, warna aksen, dan gambar latar. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LanguageScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val flags = remember { FeatureFlags.get(context) }
    val themeMode by remember(flags) { flags.themeModeChanges() }.collectAsState(flags.themeMode())
    val themeAccent by remember(flags) { flags.themeAccentChanges() }.collectAsState(flags.themeAccent())
    val skin by remember(flags) { flags.skinChanges() }.collectAsState(flags.skin())
    val scope = rememberCoroutineScope()
    val pickSkin = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            if (!SkinImage.import(context, uri)) Toast.makeText(context, R.string.skin_failed, Toast.LENGTH_SHORT).show()
        }
    }
    PageScaffold(stringResource(R.string.appearance_title), onBack, modifier = Modifier.imePadding()) {
        GroupLabel(stringResource(R.string.appearance_group))
        GroupCard {
            Column(Modifier.fillMaxWidth().focusHighlightTarget(SettingsFocusKey.APPEARANCE)) {
                ThemeMode.entries.forEachIndexed { idx, m ->
                    RadioRow(
                        appearanceLabel(m), selected = m == themeMode, first = idx == 0,
                        note = if (m == ThemeMode.System) stringResource(R.string.appearance_system_detail) else null,
                        onClick = {
                            if (m != themeMode) flags.setThemeMode(m)
                        },
                    )
                }
            }
        }
        GroupLabel(stringResource(R.string.accent_group))
        GroupCard {
            Column(Modifier.fillMaxWidth().focusHighlightTarget(SettingsFocusKey.ACCENT_COLOR)) {
                val dark = AnztdroidTheme.colors.isDark
                val followingImage = skin.accentHue != null
                ThemeAccent.entries.forEachIndexed { idx, a ->
                    RadioRow(
                        accentLabel(a), selected = a == themeAccent, first = idx == 0, enabled = !followingImage,
                        subtitle = if (a == ThemeAccent.Green) stringResource(R.string.accent_default) else null,
                        onClick = { if (a != themeAccent) flags.setThemeAccent(a) },
                    ) {
                        Box(Modifier.size(18.dp).background(accentTone(a, dark).first, CircleShape))
                    }
                }
            }
        }
        GroupLabel(stringResource(R.string.skin_group))
        GroupCard {
            Column(Modifier.fillMaxWidth().focusHighlightTarget(SettingsFocusKey.BACKGROUND_SKIN)) {
                ListRow(
                    null, stringResource(if (skin.active) R.string.skin_change else R.string.skin_pick), first = true,
                    onClick = { pickSkin.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                )
                if (skin.active) SkinControls(skin, flags::setSkin, onClear = { SkinImage.clear(context) })
            }
        }
    }
}
