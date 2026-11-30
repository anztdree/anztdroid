package com.anztdree.anztdroid.mcp.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.core.mcp.McpUsb
import com.anztdree.anztdroid.core.remote.RelayState
import com.anztdree.anztdroid.core.remote.RemoteActivity
import com.anztdree.anztdroid.device.ui.DeviceAccessSection
import com.anztdree.anztdroid.mcp.McpRuntime
import com.anztdree.anztdroid.mcp.McpServerState
import com.anztdree.anztdroid.memory.ui.Link
import com.anztdree.anztdroid.settings.McpSettings
import com.anztdree.anztdroid.settings.ui.RelaySection
import com.anztdree.anztdroid.settings.ui.SettingsFocusKey
import com.anztdree.anztdroid.task.TaskService
import com.anztdree.anztdroid.ui.components.ButtonKind
import com.anztdree.anztdroid.ui.components.ButtonSize
import com.anztdree.anztdroid.ui.components.FooterNote
import com.anztdree.anztdroid.ui.components.GroupCard
import com.anztdree.anztdroid.ui.components.GroupLabel
import com.anztdree.anztdroid.ui.components.ListRow
import com.anztdree.anztdroid.ui.components.LocalFocusTarget
import com.anztdree.anztdroid.ui.components.AnztdroidButton
import com.anztdree.anztdroid.ui.components.AnztdroidDialog
import com.anztdree.anztdroid.ui.components.AnztdroidSwitch
import com.anztdree.anztdroid.ui.components.AnztdroidTextField
import com.anztdree.anztdroid.ui.components.PageScaffold
import com.anztdree.anztdroid.ui.components.RadioRow
import com.anztdree.anztdroid.ui.components.RowActions
import com.anztdree.anztdroid.ui.components.SegmentedControl
import com.anztdree.anztdroid.ui.components.TileTone
import com.anztdree.anztdroid.ui.components.focusHighlightTarget
import com.anztdree.anztdroid.ui.theme.AnztdroidIcons
import com.anztdree.anztdroid.ui.theme.AnztdroidTheme
import com.anztdree.anztdroid.ui.theme.AnztdroidType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** 展示现有连接状态,不把启用开关或监听端口当作电脑已连接。刷新仍只在本页,沿用两秒间隔。 */
@Composable
fun McpScreen(runtime: McpRuntime, onBack: () -> Unit, onOpenRun: ((String) -> Unit)? = null) {
    val context = LocalContext.current
    var showLog by rememberSaveable { mutableStateOf(false) }
    if (showLog) {
        McpTaskLogScreen(runtime.taskLog, runtime::runIdFor, onOpenRun, onBack = { showLog = false })
        return
    }
    val enabled by runtime.settings.enabled.collectAsState()
    val usbOn by runtime.usb.enabled.collectAsState()
    val relayConfig by runtime.relaySettings.config.collectAsState()
    val relayState by runtime.relayState.collectAsState()
    val usbCommand = remember { runtime.usbCommand() }
    val state by runtime.state.collectAsState()
    var addresses by remember { mutableStateOf<List<String>>(emptyList()) }
    var activity by remember { mutableStateOf(RemoteActivity()) }
    var token by remember { mutableStateOf<String?>(null) }
    var confirmRegenerate by remember { mutableStateOf(false) }
    LaunchedEffect(enabled, usbOn, relayConfig.enabled, relayConfig.paired) {
        token = if (enabled || relayConfig.paired) withContext(Dispatchers.IO) { runCatching { runtime.settings.token() }.getOrNull() } else null
        if (!enabled) addresses = emptyList()
        if (!enabled && !usbOn && !relayConfig.enabled) { activity = RemoteActivity(); return@LaunchedEffect }
        while (true) {
            if (enabled) addresses = withContext(Dispatchers.IO) { McpRuntime.addresses() }
            activity = runtime.activity
            delay(2_000)
        }
    }
    ComputerAccessPage(
        ComputerAccessUi(state, enabled, usbOn, (state as? McpServerState.Listening)?.port ?: runtime.settings.port,
            activity, addresses, token, usbCommand, relayConfig.enabled, relayState),
        onBack, runtime::setUsbEnabled, runtime::setEnabled,
        onPortChange = runtime::setPort,
        onCopy = { copy(context, it) }, onRegenerate = { confirmRegenerate = true },
        deviceSettings = {
            val historyEnabled by runtime.settings.historyEnabled.collectAsState()
            GroupCard {
                ListRow(
                    AnztdroidIcons.Desktop, stringResource(R.string.mcp_history_title), note = stringResource(R.string.mcp_history_detail),
                    first = true, onClick = { runtime.settings.setHistoryEnabled(!historyEnabled) },
                    modifier = Modifier.focusHighlightTarget(SettingsFocusKey.MCP_HISTORY),
                ) {
                    AnztdroidSwitch(historyEnabled, runtime.settings::setHistoryEnabled, Modifier.testTag("computer-history"))
                }
                // 常驻通知的显示交给系统的频道开关:关掉只是不显示,电脑连接照常可用(#957)
                ListRow(
                    AnztdroidIcons.Bell, stringResource(R.string.mcp_notif_setting_title), note = stringResource(R.string.mcp_notif_setting_detail),
                    onClick = {
                        TaskService.ensureChannels(context)
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                .putExtra(Settings.EXTRA_CHANNEL_ID, TaskService.CHANNEL_COMPUTER)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                )
            }
            DeviceAccessSection(runtime.device.settings)
        },
        relayGuide = { mcp -> RelaySection(runtime, mcp) { copy(context, it) } },
        onOpenLog = { showLog = true },
    )
    if (confirmRegenerate) AnztdroidDialog(
        onDismissRequest = { confirmRegenerate = false },
        title = { Text(stringResource(R.string.mcp_regenerate_title)) },
        text = { Text(stringResource(R.string.mcp_regenerate_body)) },
        confirmButton = { TextButton({ confirmRegenerate = false; token = runtime.regenerateToken() }) { Text(stringResource(R.string.mcp_regenerate_confirm)) } },
        dismissButton = { TextButton({ confirmRegenerate = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** 一份只读页面快照。引导选择和折叠状态不写入连接设置。 */
internal data class ComputerAccessUi(
    val server: McpServerState,
    val networkEnabled: Boolean,
    val usbEnabled: Boolean,
    val port: Int,
    val activity: RemoteActivity,
    val addresses: List<String>,
    val token: String?,
    val usbCommand: String,
    val relayEnabled: Boolean = false,
    val relayState: RelayState = RelayState.Off,
)

@Composable
internal fun ComputerAccessPage(
    ui: ComputerAccessUi,
    onBack: () -> Unit,
    onUsbEnabled: (Boolean) -> Unit,
    onNetworkEnabled: (Boolean) -> Unit,
    onPortChange: (Int) -> Unit,
    onCopy: (String) -> Unit,
    onRegenerate: () -> Unit,
    deviceSettings: @Composable () -> Unit,
    relayGuide: (@Composable (Boolean) -> Unit)? = null,
    onOpenLog: (() -> Unit)? = null,
) {
    var client by remember { mutableStateOf(0) }
    var advanced by remember { mutableStateOf(false) }
    val focusTarget = LocalFocusTarget.current?.current
    LaunchedEffect(focusTarget) {
        if (focusTarget?.id == SettingsFocusKey.MCP_HISTORY || focusTarget?.id == SettingsFocusKey.REMOTE_DEVICE_ACCESS) {
            advanced = true
        }
    }
    var editingPort by remember { mutableStateOf(false) }
    var transport by remember { mutableStateOf(0) }
    PageScaffold(stringResource(R.string.mcp_title), onBack) {
        ConnectionStatus(ui)
        if (onOpenLog != null) GroupCard {
            ListRow(AnztdroidIcons.Clock, stringResource(R.string.mcp_task_log_title), stringResource(R.string.mcp_task_log_sub),
                first = true, onClick = onOpenLog, modifier = Modifier.testTag("remote-task-log-open"))
        }
        GroupLabel(stringResource(R.string.mcp_choose_client))
        SegmentedControl(listOf("CLI / Skill", "MCP"), client, { client = it },
            Modifier.padding(bottom = 12.dp), tags = listOf("computer-cli", "computer-mcp"))
        GroupLabel(stringResource(R.string.mcp_choose_transport))
        val remoteChoice = relayGuide != null
        SegmentedControl(listOf(stringResource(R.string.mcp_transport_usb), stringResource(R.string.mcp_transport_network)) +
            if (remoteChoice) listOf(stringResource(R.string.relay_transport)) else emptyList(),
            transport, { transport = it }, Modifier.padding(bottom = 12.dp),
            tags = listOf("computer-usb", "computer-network") + if (remoteChoice) listOf("computer-remote") else emptyList())
        if (client == 0) CliInstallGuide(onCopy)
        when {
            transport == 2 -> relayGuide?.invoke(client == 1)
            transport == 1 -> NetworkGuide(ui, mcp = client == 1, onNetworkEnabled, onCopy)
            client == 0 -> GuideStep(stringResource(R.string.mcp_cli_connect), stringResource(R.string.mcp_cli_connect_sub),
                stringResource(R.string.mcp_copy_command), { onCopy("mika connect") }, command = "mika connect")
            else -> McpUsbGuide(ui, onCopy)
        }

        GroupCard {
            ListRow(AnztdroidIcons.Gear, stringResource(if (advanced) R.string.mcp_advanced_hide else R.string.mcp_advanced), first = true, onClick = { advanced = !advanced })
        }
        if (advanced) {
            GroupCard {
                ListRow(AnztdroidIcons.Link, stringResource(R.string.mcp_usb_title),
                    stringResource(if (ui.usbEnabled) R.string.mcp_usb_on else R.string.mcp_usb_off_sub), first = true,
                    onClick = { onUsbEnabled(!ui.usbEnabled) }) {
                    AnztdroidSwitch(ui.usbEnabled, onUsbEnabled, Modifier.testTag("mcp-usb"))
                }
                ListRow(AnztdroidIcons.Desktop, stringResource(R.string.mcp_network_title), stringResource(R.string.mcp_network_scope),
                    onClick = { onNetworkEnabled(!ui.networkEnabled) }) {
                    AnztdroidSwitch(ui.networkEnabled, onNetworkEnabled, Modifier.testTag("mcp-enabled"))
                }
                ListRow(
                    AnztdroidIcons.Link, stringResource(R.string.mcp_port_title), ui.port.toString(),
                    // 端口被占时换一个;改动即重绑并按新端口重写电脑上的连接脚本
                    onClick = { editingPort = true },
                )
            }
            FooterNote(stringResource(R.string.mcp_port_detail, ui.port))
            if (editingPort) PortDialog(current = ui.port, onPick = { onPortChange(it); editingPort = false }, onDismiss = { editingPort = false })
            if (ui.networkEnabled || ui.relayEnabled) {
                GroupLabel(stringResource(R.string.mcp_token))
                GroupCard {
                    ListRow(AnztdroidIcons.Key, ui.token?.let { it.take(6) + "…" + it.takeLast(4) } ?: "…", first = true)
                    RowActions {
                        AnztdroidButton(stringResource(R.string.mcp_copy), { ui.token?.let(onCopy) }, size = ButtonSize.Small, enabled = ui.token != null)
                        AnztdroidButton(stringResource(R.string.mcp_regenerate), onRegenerate, kind = ButtonKind.Tonal, size = ButtonSize.Small)
                    }
                }
            }
            deviceSettings()
        }
    }
}

/** 监听端口的编辑:默认 8765 一个快捷项,别的口在输入框里填(1024–65535)。 */
@Composable
private fun PortDialog(current: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    var custom by remember { mutableStateOf(if (current != McpSettings.DEFAULT_PORT) current.toString() else "") }
    val value = custom.toIntOrNull()?.takeIf { it in McpSettings.PORT_RANGE }
    AnztdroidDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mcp_port_title)) },
        text = {
            Column {
                Text(stringResource(R.string.mcp_port_dialog_sub), Modifier.padding(bottom = 8.dp))
                RadioRow(stringResource(R.string.mcp_port_default, McpSettings.DEFAULT_PORT), selected = current == McpSettings.DEFAULT_PORT,
                    onClick = { onPick(McpSettings.DEFAULT_PORT) }, first = true)
                AnztdroidTextField(
                    value = custom,
                    onValueChange = { custom = it.filter(Char::isDigit).take(5) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.mcp_port_custom)) },
                    isError = custom.isNotEmpty() && value == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                if (custom.isNotEmpty() && value == null) {
                    Text(stringResource(R.string.mcp_port_invalid), Modifier.padding(top = 4.dp))
                }
            }
        },
        confirmButton = {
            TextButton({ value?.let(onPick) }, enabled = value != null) { Text(stringResource(R.string.mcp_port_apply)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ConnectionStatus(ui: ComputerAccessUi) {
    val enabled = ui.networkEnabled || ui.usbEnabled || ui.relayEnabled
    val reachable = ui.server is McpServerState.Listening || ui.relayState == RelayState.Online
    val received = enabled && reachable && ui.activity.lastRequestAtMs != null
    val onlyRelay = ui.relayEnabled && !ui.networkEnabled && !ui.usbEnabled
    val failure = (ui.server as? McpServerState.Failed)?.takeIf { !onlyRelay || ui.relayState == RelayState.Off }
    val title = when {
        !enabled -> stringResource(R.string.mcp_access_off)
        failure != null -> stringResource(R.string.mcp_failed, failure.message)
        onlyRelay && ui.relayState == RelayState.Incompatible -> stringResource(R.string.relay_incompatible)
        onlyRelay && ui.relayState == RelayState.Unauthorized -> stringResource(R.string.relay_unauthorized)
        onlyRelay && ui.relayState == RelayState.Offline -> stringResource(R.string.relay_offline)
        onlyRelay && ui.relayState != RelayState.Online -> stringResource(R.string.relay_connecting)
        ui.server is McpServerState.Off && !onlyRelay -> stringResource(R.string.mcp_starting)
        received -> stringResource(R.string.mcp_request_received)
        else -> stringResource(R.string.mcp_waiting)
    }
    val detail = if (received) stringResource(R.string.mcp_last_request, clock(ui.activity.lastRequestAtMs!!))
        else stringResource(R.string.mcp_follow_steps)
    val tone = when { failure != null && enabled -> TileTone.Bad; received -> TileTone.Ok; else -> TileTone.Neutral }
    GroupCard(Modifier.testTag("computer-status")) {
        ListRow(if (received) AnztdroidIcons.Check else AnztdroidIcons.Desktop, title, detail, first = true, tone = tone)
    }
}

@Composable
private fun CliInstallGuide(onCopy: (String) -> Unit) {
    val install = stringResource(R.string.mcp_cli_install_prompt)
    GuideStep(stringResource(R.string.mcp_cli_install), stringResource(R.string.mcp_cli_install_sub),
        stringResource(R.string.mcp_copy_install), { onCopy(install) })
}

@Composable
private fun McpUsbGuide(ui: ComputerAccessUi, onCopy: (String) -> Unit) {
    GuideStep(stringResource(R.string.mcp_usb_start), stringResource(R.string.mcp_usb_start_sub),
        stringResource(R.string.mcp_copy_command), { onCopy(ui.usbCommand) }, command = ui.usbCommand)
    val forward = McpUsb.forward(ui.port)
    GuideStep(stringResource(R.string.mcp_usb_forward), stringResource(R.string.mcp_usb_forward_sub),
        stringResource(R.string.mcp_copy_command), { onCopy(forward) }, command = forward)
    val instructions = stringResource(R.string.mcp_usb_client_instructions, ui.port)
    GuideStep(stringResource(R.string.mcp_usb_client), stringResource(R.string.mcp_usb_client_sub),
        stringResource(R.string.mcp_copy_instructions), { onCopy(instructions) })
}

@Composable
private fun NetworkGuide(ui: ComputerAccessUi, mcp: Boolean, onNetworkEnabled: (Boolean) -> Unit, onCopy: (String) -> Unit) {
    var selectedAddress by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf(false) }
    if (!ui.networkEnabled) {
        GuideStep(stringResource(R.string.mcp_network_enable), stringResource(R.string.mcp_network_scope),
            stringResource(R.string.mcp_network_enable_action), { onNetworkEnabled(true) })
        return
    }
    val address = selectedAddress?.takeIf { it in ui.addresses } ?: ui.addresses.firstOrNull()
    GroupLabel(stringResource(if (mcp) R.string.mcp_network_address_step else R.string.mcp_address))
    GroupCard {
        if (ui.addresses.isEmpty()) ListRow(AnztdroidIcons.Link, stringResource(R.string.mcp_no_address), first = true)
        ui.addresses.forEachIndexed { i, a ->
            RadioRow(if (mcp) McpRuntime.url(a, ui.port) else "http://$a:${ui.port}",
                a == address, { selectedAddress = a }, first = i == 0)
        }
    }
    FooterNote(stringResource(R.string.mcp_address_foot))
    if (!mcp) {
        val command = address?.let { "mika connect --url http://$it:${ui.port} --token-file /path/to/token" }
        GroupCard {
            ListRow(AnztdroidIcons.Code, stringResource(R.string.mcp_cli_connect), note = stringResource(R.string.mcp_cli_network_sub), first = true)
            command?.let { CommandText(it) }
            RowActions {
                AnztdroidButton(stringResource(R.string.mcp_copy_command), { command?.let(onCopy) }, size = ButtonSize.Small,
                    enabled = command != null && ui.token != null && ui.server is McpServerState.Listening,
                    modifier = Modifier.testTag("computer-copy-cli-network"))
                AnztdroidButton(stringResource(R.string.mcp_copy_token), { ui.token?.let(onCopy) }, kind = ButtonKind.Tonal,
                    size = ButtonSize.Small, enabled = ui.token != null)
            }
        }
        FooterNote(stringResource(R.string.mcp_cli_connection_check))
        return
    }
    GroupCard {
        ListRow(AnztdroidIcons.Code, stringResource(R.string.mcp_network_config_step), note = stringResource(R.string.mcp_network_config_sub), first = true)
        val canCopy = address != null && ui.token != null && ui.server is McpServerState.Listening
        RowActions {
            AnztdroidButton(stringResource(R.string.mcp_copy_config), {
                if (canCopy) onCopy(McpRuntime.clientConfig(McpRuntime.url(address!!, ui.port), ui.token!!))
            }, size = ButtonSize.Small, enabled = canCopy, modifier = Modifier.testTag("computer-copy-config"))
            AnztdroidButton(stringResource(if (preview) R.string.mcp_hide_preview else R.string.mcp_show_preview), { preview = !preview },
                kind = ButtonKind.Text, size = ButtonSize.Small)
        }
        if (preview) {
            // 预览只用占位符;真实令牌只在用户点击复制时进入剪贴板。
            val config = McpRuntime.clientConfig(address?.let { McpRuntime.url(it, ui.port) } ?: "<address>", "<token>")
            CommandText(config, Modifier.testTag("computer-config-preview"))
        }
    }
    FooterNote(stringResource(R.string.mcp_network_verify))
}

@Composable
private fun GuideStep(title: String, body: String, button: String, onClick: () -> Unit, command: String? = null) {
    GroupCard {
        ListRow(null, title, body, first = true)
        if (command != null) CommandText(command)
        RowActions { AnztdroidButton(button, onClick, size = ButtonSize.Small) }
    }
}

@Composable
internal fun CommandText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        fontFamily = FontFamily.Monospace, style = AnztdroidType.Body, color = AnztdroidTheme.colors.ink)
}

private fun clock(ms: Long): String =
    DateTimeFormatter.ofPattern("HH:mm:ss").format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

private fun copy(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("anztdroid", text))
    Toast.makeText(context, context.getString(R.string.mcp_copied), Toast.LENGTH_SHORT).show()
}
