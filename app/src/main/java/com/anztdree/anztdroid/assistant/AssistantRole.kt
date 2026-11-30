package com.anztdree.anztdroid.assistant

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.anztdree.anztdroid.cap.phone.PhoneServices
import com.anztdree.anztdroid.core.device.shell.BuiltinShellStatus

/**
 */
object AssistantRole {
    fun held(context: Context): Boolean = runCatching {
        context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_ASSISTANT)
    }.getOrDefault(false)

    /**
     */
    fun settingsIntent(context: Context): Intent = listOf(Settings.ACTION_VOICE_INPUT_SETTINGS, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, Settings.ACTION_SETTINGS)
        .map { Intent(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        .first { it.resolveActivity(context.packageManager) != null || it.action == Settings.ACTION_SETTINGS }

    fun shellReady(context: Context): Boolean = PhoneServices.of(context).shellControl.status.value == BuiltinShellStatus.Running

    fun command(packageName: String) = "cmd role add-role-holder ${RoleManager.ROLE_ASSISTANT} $packageName"

    suspend fun setByShell(context: Context): Boolean {
        runCatching { PhoneServices.of(context).shellManager.commandRunner.exec(command(context.packageName)) }
        return held(context)
    }
}
