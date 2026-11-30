package com.anztdree.anztdroid.settings.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.settings.ChatIdentity
import com.anztdree.anztdroid.settings.FeatureFlags
import com.anztdree.anztdroid.settings.IdentityAvatarFiles
import com.anztdree.anztdroid.settings.decodeUriBitmap
import com.anztdree.anztdroid.ui.components.AvatarPresets
import com.anztdree.anztdroid.ui.components.AssistantNameLabel
import com.anztdree.anztdroid.ui.components.GroupCard
import com.anztdree.anztdroid.ui.components.GroupLabel
import com.anztdree.anztdroid.ui.components.FooterNote
import com.anztdree.anztdroid.ui.components.IdentityAvatar
import com.anztdree.anztdroid.ui.components.InputRow
import com.anztdree.anztdroid.ui.components.PageScaffold
import com.anztdree.anztdroid.ui.theme.AnztdroidShapes
import com.anztdree.anztdroid.ui.theme.AnztdroidTheme
import com.anztdree.anztdroid.ui.theme.AnztdroidType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Pengaturan › Profil obrolan: nama & avatar asisten (bawaan/logo/preset/foto sendiri)
 * dan nama & avatar pemilik — keduanya tampil di layar obrolan seperti aplikasi pesan.
 *
 * Alur foto pribadi yang TEGAS (tidak ada yang berjalan diam-diam):
 *   pilih foto → pratinjau langsung muncul → ketuk tombol "Simpan foto profil"
 *   → tersimpan + pesan konfirmasi. Kalau gagal, pesan kegagalannya muncul.
 */
@Composable
fun ChatIdentityScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val flags = remember { FeatureFlags.get(context) }
    val identity by remember(flags) { flags.chatIdentityChanges() }.collectAsState(flags.chatIdentity())
    val scope = rememberCoroutineScope()
    // null = tidak sedang menyimpan; true = pemilik; false = asisten
    var savingFor by rememberSaveable { mutableStateOf<Boolean?>(null) }
    // Foto yang baru dipilih tapi BELUM disimpan (diperlakukan nol sampai tombol Simpan ditekan).
    var pendingAssistant by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingOwner by rememberSaveable { mutableStateOf<String?>(null) }
    var pickingOwner by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val owner = pickingOwner
        pickingOwner = false
        if (uri != null) {
            if (owner) pendingOwner = uri.toString() else pendingAssistant = uri.toString()
        }
    }

    fun save(owner: Boolean, pending: String?) {
        val uri = pending ?: return
        if (savingFor != null) return
        savingFor = owner
        scope.launch {
            val ok = IdentityAvatarFiles.import(context, Uri.parse(uri), owner)
            savingFor = null
            if (owner) pendingOwner = null else pendingAssistant = null
            if (ok) {
                Toast.makeText(context, R.string.identity_avatar_saved, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, R.string.identity_avatar_import_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    PageScaffold(stringResource(R.string.identity_title), onBack, modifier = Modifier.imePadding()) {
        GroupLabel(stringResource(R.string.identity_preview))
        PreviewCard(identity)

        GroupLabel(stringResource(R.string.identity_group_assistant))
        GroupCard {
            InputRow(
                stringResource(R.string.identity_assistant_name), identity.assistantName,
                { flags.setChatAssistantName(it) },
                placeholder = stringResource(R.string.identity_assistant_name_hint), first = true,
                onClear = { flags.setChatAssistantName("") },
                clearDescription = stringResource(R.string.identity_avatar_reset),
            )
            AvatarPickerSection(
                current = identity.assistantAvatar, file = identity.assistantAvatarFile,
                owner = false, name = identity.assistantDisplayName,
                pending = pendingAssistant,
                onSelect = {
                    pendingAssistant = null
                    flags.setChatAssistantAvatar(it)
                },
                onPickPhoto = {
                    pickingOwner = false
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )
            SavePhotoBar(
                pending = pendingAssistant,
                saving = savingFor == false,
                hasSaved = identity.assistantAvatar == ChatIdentity.AVATAR_CUSTOM && !identity.assistantAvatarFile.isNullOrEmpty(),
                savingLabel = stringResource(R.string.identity_avatar_saving),
                saveLabel = stringResource(R.string.identity_avatar_save),
                clearLabel = stringResource(R.string.identity_avatar_reset),
                onClear = {
                    pendingAssistant = null
                    IdentityAvatarFiles.clear(context, owner = false)
                    Toast.makeText(context, R.string.identity_avatar_custom_removed, Toast.LENGTH_SHORT).show()
                },
                onSave = { save(owner = false, pendingAssistant) },
            )
        }
        FooterNote(stringResource(R.string.identity_assistant_name_sub))

        GroupLabel(stringResource(R.string.identity_group_owner))
        GroupCard {
            InputRow(
                stringResource(R.string.identity_owner_name), identity.ownerName,
                { flags.setChatOwnerName(it) },
                placeholder = stringResource(R.string.identity_owner_name_hint), first = true,
                onClear = { flags.setChatOwnerName("") },
                clearDescription = stringResource(R.string.identity_avatar_reset),
            )
            AvatarPickerSection(
                current = identity.ownerAvatar, file = identity.ownerAvatarFile,
                owner = true, name = identity.ownerDisplayName,
                pending = pendingOwner,
                onSelect = {
                    pendingOwner = null
                    flags.setChatOwnerAvatar(it)
                },
                onPickPhoto = {
                    pickingOwner = true
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )
            SavePhotoBar(
                pending = pendingOwner,
                saving = savingFor == true,
                hasSaved = identity.ownerAvatar == ChatIdentity.AVATAR_CUSTOM && !identity.ownerAvatarFile.isNullOrEmpty(),
                savingLabel = stringResource(R.string.identity_avatar_saving),
                saveLabel = stringResource(R.string.identity_avatar_save),
                clearLabel = stringResource(R.string.identity_avatar_reset),
                onClear = {
                    pendingOwner = null
                    IdentityAvatarFiles.clear(context, owner = true)
                    Toast.makeText(context, R.string.identity_avatar_custom_removed, Toast.LENGTH_SHORT).show()
                },
                onSave = { save(owner = true, pendingOwner) },
            )
        }
        FooterNote(stringResource(R.string.identity_owner_name_sub))
    }
}

/** Tombol "Simpan foto profil" — muncul hanya setelah ada foto yang dipilih. */
@Composable
private fun SavePhotoBar(
    pending: String?,
    saving: Boolean,
    hasSaved: Boolean,
    savingLabel: String,
    saveLabel: String,
    clearLabel: String,
    onSave: () -> Unit,
    onClear: () -> Unit,
) {
    if (pending.isNullOrEmpty()) return
    val c = AnztdroidTheme.colors
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(
            onClick = onSave,
            enabled = !saving,
            colors = ButtonDefaults.buttonColors(
                containerColor = c.accent,
                contentColor = c.onAccent,
            ),
            modifier = Modifier.fillMaxWidth().height(44.dp),
        ) {
            if (saving) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = c.onAccent)
                Text(savingLabel, Modifier.padding(start = 8.dp), style = AnztdroidType.Label)
            } else {
                Text(saveLabel, style = AnztdroidType.Label)
            }
        }
        if (hasSaved) {
            TextButton(onClick = onClear, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(clearLabel, style = AnztdroidType.Hint, color = c.ink3)
            }
        }
    }
}

/** Potongan kecil percakapan supaya hasil aturan langsung terlihat. */
@Composable
private fun PreviewCard(identity: ChatIdentity) {
    val c = AnztdroidTheme.colors
    Box(Modifier.fillMaxWidth().background(c.answer, AnztdroidShapes.Card).padding(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IdentityAvatar(identity.assistantAvatar, identity.assistantAvatarFile, identity.assistantDisplayName, 30.dp)
                Column {
                    AssistantNameLabel(identity.assistantDisplayName)
                    Box(Modifier.padding(top = 2.dp).background(c.fill, AnztdroidShapes.AnswerBubble).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(stringResource(R.string.identity_preview_assistant), style = AnztdroidType.Body, color = c.ink)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(identity.ownerDisplayName, style = AnztdroidType.Hint, color = c.ink3, maxLines = 1)
                    Box(Modifier.padding(top = 2.dp).background(c.userBubble, AnztdroidShapes.UserBubble).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(stringResource(R.string.identity_preview_owner), style = AnztdroidType.Body, color = c.ink)
                    }
                }
                IdentityAvatar(identity.ownerAvatar, identity.ownerAvatarFile, identity.ownerDisplayName, 30.dp, owner = true)
            }
        }
    }
}

/** Baris pilihan avatar: logo (asisten) / preset emoji / foto sendiri. */
@Composable
private fun AvatarPickerSection(
    current: String,
    file: String?,
    owner: Boolean,
    name: String,
    pending: String?,
    onSelect: (String) -> Unit,
    onPickPhoto: () -> Unit,
) {
    val c = AnztdroidTheme.colors
    val presets = if (owner) AvatarPresets.owner else AvatarPresets.assistant
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(
            stringResource(R.string.identity_avatar_group),
            Modifier.padding(horizontal = 16.dp), style = AnztdroidType.Label, color = c.ink2,
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!owner) {
                AvatarCell(
                    selected = current.isEmpty() || current == ChatIdentity.AVATAR_LOGO,
                    caption = "Logo",
                    onClick = { onSelect(ChatIdentity.AVATAR_LOGO) },
                ) {
                    IdentityAvatar(ChatIdentity.AVATAR_LOGO, null, name, 44.dp)
                }
            }
            presets.forEach { p ->
                AvatarCell(selected = current == p.key, caption = null, onClick = { onSelect(p.key) }) {
                    IdentityAvatar(p.key, null, name, 44.dp, owner = owner)
                }
            }
            AvatarCell(
                selected = !pending.isNullOrEmpty() || (current == ChatIdentity.AVATAR_CUSTOM && !file.isNullOrEmpty()),
                caption = stringResource(R.string.identity_avatar_custom),
                onClick = onPickPhoto,
            ) {
                when {
                    !pending.isNullOrEmpty() -> PendingAvatar(pending, 44.dp)
                    !file.isNullOrEmpty() -> IdentityAvatar(ChatIdentity.AVATAR_CUSTOM, file, name, 44.dp, owner = owner)
                    else -> Box(
                        Modifier.size(44.dp).clip(CircleShape).background(c.fill, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Text("+", style = AnztdroidType.Label, color = c.ink2) }
                }
            }
        }
    }
}

/** Pratinjau foto yang baru dipilih dan belum disimpan (langsung dari uri pilihan). */
@Composable
private fun PendingAvatar(uriString: String, size: Dp) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.toPx() }.toInt().coerceAtLeast(1)
    val bitmap by produceState<ImageBitmap?>(null, uriString, px) {
        value = withContext(Dispatchers.IO) {
            try {
                decodeUriBitmap(context, Uri.parse(uriString), px.coerceAtLeast(64))?.asImageBitmap()
            } catch (t: Throwable) {
                null
            }
        }
    }
    val c = AnztdroidTheme.colors
    Box(Modifier.size(size).clip(CircleShape).background(c.fill, CircleShape), contentAlignment = Alignment.Center) {
        val bmp = bitmap
        if (bmp != null) {
            Image(bmp, null, Modifier.size(size).clip(CircleShape), contentScale = ContentScale.Crop)
        } else {
            Text("+", style = AnztdroidType.Label, color = c.ink2)
        }
    }
}

/** Sel bulat avatar dengan cincin pilihan dan label kecil di bawahnya. */
@Composable
private fun AvatarCell(selected: Boolean, caption: String?, onClick: () -> Unit, content: @Composable () -> Unit) {
    val c = AnztdroidTheme.colors
    Column(
        Modifier.widthIn(min = 50.dp).clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(50.dp).clip(CircleShape)
                .border(if (selected) 2.dp else 0.5.dp, if (selected) c.accent else c.hair, CircleShape)
                .padding(3.dp),
        ) { content() }
        if (caption != null) {
            Text(caption, Modifier.padding(top = 3.dp), style = AnztdroidType.Micro, color = c.ink3, maxLines = 1)
        } else {
            Box(Modifier.padding(top = 3.dp).height(14.dp))
        }
    }
}
