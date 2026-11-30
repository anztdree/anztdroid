package com.anztdree.anztdroid.settings.ui

import android.content.Context
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.cap.phone.PhoneServices
import com.anztdree.anztdroid.cap.phone.a11y.ScreenAccessibility
import com.anztdree.anztdroid.core.device.shell.BuiltinShellStatus
import com.anztdree.anztdroid.settings.AnztdroidPause
import com.anztdree.anztdroid.task.AnztdroidPauseControl
import com.anztdree.anztdroid.task.PauseResult
import com.anztdree.anztdroid.task.ResumeStep
import com.anztdree.anztdroid.task.planResumeSteps
import kotlinx.coroutines.launch
import com.anztdree.anztdroid.ui.components.GroupCard
import com.anztdree.anztdroid.ui.components.GroupLabel
import com.anztdree.anztdroid.ui.components.ListRow
import com.anztdree.anztdroid.ui.components.PageScaffold
import com.anztdree.anztdroid.ui.components.RowValue
import com.anztdree.anztdroid.ui.components.StateCard
import com.anztdree.anztdroid.ui.components.TileTone
import com.anztdree.anztdroid.ui.components.ValueTone
import com.anztdree.anztdroid.ui.theme.AnztdroidIcons
import com.anztdree.anztdroid.ui.theme.AnztdroidTheme
import com.anztdree.anztdroid.ui.theme.AnztdroidType

/**
 *
 */
@Composable
fun PauseScreen(onBack: () -> Unit, onFix: (Fix) -> Unit) {
    val context = LocalContext.current
    val control = remember { AnztdroidPauseControl.create(context) }
    val phone = remember { PhoneServices.of(context) }
    val paused by AnztdroidPause.get(context).state.collectAsState()
    val shellStatus by phone.shellControl.status.collectAsState()
    val a11yInstance by ScreenAccessibility.instance.collectAsState()
    var state by remember { mutableStateOf(control.snapshot()) }
    var notice by remember { mutableStateOf<String?>(null) }
    var a11yRestoring by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(paused, shellStatus, a11yInstance) { state = control.snapshot() }

    val helperText = when (state.helper) {
        BuiltinShellStatus.Running -> stringResource(R.string.pause_helper_running)
        BuiltinShellStatus.Paused -> stringResource(R.string.pause_helper_paused)
        BuiltinShellStatus.Connecting -> stringResource(R.string.pause_helper_connecting)
        else -> stringResource(R.string.pause_helper_not_running)
    }
    val helperTone = when (state.helper) {
        BuiltinShellStatus.Running -> ValueTone.Ok
        BuiltinShellStatus.Paused -> ValueTone.Plain
        else -> ValueTone.Bad
    }
    val wirelessText = stringResource(if (state.wirelessDebugging) R.string.state_on else R.string.state_off)
    val (a11yText, a11yTone) = StatusCopy.accessibilityValue(state.accessibility)
    val resumeSteps = if (state.paused) emptyList() else planResumeSteps(state).let { steps ->
        if (a11yRestoring) steps - ResumeStep.OpenAccessibilitySettings else steps
    }

    PageScaffold(stringResource(R.string.pause_title), onBack) {
        StateCard(
            AnztdroidIcons.Power,
            stringResource(if (state.paused) R.string.pause_paused_title else R.string.pause_active_title),
            stringResource(if (state.paused) R.string.pause_paused_body else R.string.pause_active_body),
            if (state.paused) TileTone.Ok else TileTone.Warn,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.pause_explain),
            style = AnztdroidType.Caption, color = AnztdroidTheme.colors.ink2,
        )
        Spacer(Modifier.height(12.dp))

        GroupLabel(stringResource(R.string.pause_status_label))
        GroupCard {
            ListRow(
                AnztdroidIcons.Shield, stringResource(R.string.pause_a11y_label), null, first = true,
            ) { RowValue(a11yText, a11yTone) }
            ListRow(
                AnztdroidIcons.Wrench, stringResource(R.string.pause_wireless_label), null,
            ) { RowValue(wirelessText, if (state.paused && state.wirelessDebugging) ValueTone.Bad else ValueTone.Plain) }
            ListRow(
                AnztdroidIcons.Phone, stringResource(R.string.pause_helper_label), null,
            ) { RowValue(helperText, helperTone) }
        }
        Spacer(Modifier.height(12.dp))

        GroupCard {
            if (state.paused) {
                ListRow(
                    AnztdroidIcons.Power, stringResource(R.string.pause_resume),
                    stringResource(R.string.pause_resume_sub), first = true,
                    onClick = click@{
                        if (busy) return@click
                        busy = true
                        scope.launch {
                            try {
                                val result = control.resume()
                                state = control.snapshot()
                                if (result == null) {
                                    notice = context.getString(R.string.pause_save_failed)
                                    return@launch
                                }
                                notice = null
                                if (ResumeStep.OpenAccessibilitySettings in result.steps) {
                                    a11yRestoring = true
                                    try { control.awaitAccessibilityRepair() } finally { a11yRestoring = false }
                                    state = control.snapshot()
                                }
                                if (planResumeSteps(state).isEmpty()) notice = context.getString(R.string.pause_resumed)
                            } finally {
                                busy = false
                            }
                        }
                    },
                ) { }
            } else {
                ListRow(
                    AnztdroidIcons.Power, stringResource(R.string.pause_action),
                    stringResource(R.string.pause_action_sub), first = true,
                    onClick = click@{
                        if (busy) return@click
                        busy = true
                        scope.launch {
                            try {
                                val result = control.pause()
                                state = control.snapshot()
                                notice = result?.let { pauseNotice(context, it) }
                                    ?: context.getString(R.string.pause_save_failed)
                            } finally {
                                busy = false
                            }
                        }
                    },
                ) { }
            }
        }

        if (!state.paused && a11yRestoring) {
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.pause_a11y_restoring),
                style = AnztdroidType.Caption, color = AnztdroidTheme.colors.ink2,
            )
        }

        if (!state.paused && resumeSteps.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.pause_resume_note),
                style = AnztdroidType.Caption, color = AnztdroidTheme.colors.ink2,
            )
            Spacer(Modifier.height(12.dp))
            GroupCard {
                resumeSteps.forEachIndexed { index, step ->
                    val (icon, label, fix) = when (step) {
                        ResumeStep.OpenAccessibilitySettings ->
                            Triple(AnztdroidIcons.Shield, stringResource(R.string.pause_step_a11y), Fix.OpenAccessibility)
                        ResumeStep.OpenWirelessDebuggingPage ->
                            Triple(AnztdroidIcons.Wrench, stringResource(R.string.pause_step_wireless), Fix.OpenWirelessDebugging)
                        ResumeStep.RePairHelper ->
                            Triple(AnztdroidIcons.Phone, stringResource(R.string.pause_step_repair), Fix.OpenPhoneSetup)
                    }
                    ListRow(
                        icon, label, null, first = index == 0,
                        onClick = { onFix(fix) },
                    ) { }
                }
            }
        }

        if (!state.paused && state.helperPaired &&
            state.helper != BuiltinShellStatus.Running && state.helper != BuiltinShellStatus.Connecting
        ) {
            Spacer(Modifier.height(12.dp))
            GroupCard {
                ListRow(
                    AnztdroidIcons.Refresh, stringResource(R.string.pause_reconnect), null, first = true,
                    onClick = { onFix(Fix.RetryPhoneHelper) },
                ) { }
            }
        }

        notice?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, style = AnztdroidType.Caption, color = AnztdroidTheme.colors.ink2)
        }
    }
}

private fun pauseNotice(context: Context, result: PauseResult): String = buildList {
    if (result.tasksStopped) add(context.getString(R.string.pause_tasks_stopped))
    if (result.complete) add(context.getString(R.string.pause_done))
    if (result.accessibilityNeedsManual) add(context.getString(R.string.pause_a11y_manual))
    if (result.wirelessNeedsManual) add(context.getString(R.string.pause_wireless_manual))
}.joinToString(" ")
