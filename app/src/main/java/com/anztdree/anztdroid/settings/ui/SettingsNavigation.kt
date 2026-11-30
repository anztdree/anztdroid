package com.anztdree.anztdroid.settings.ui

internal enum class SettingsPage { Home, Advanced, AppAccess, SmsLogin, PhoneOps, Calls, Wechat, DuringWork, AppPace, Capsule, Language, Identity, Notifications, Recommendations, Checklists, Workflows, Sandbox, Plugins, EnvVars, Recovery, SelfCheck, ComputerAccess, McpServers, Root, Developer, DeviceDirectories, RunStats, Proactive, Backup, Pause }

/**
 */
internal fun SettingsPage.parent(): SettingsPage = when (this) {
    SettingsPage.Home -> SettingsPage.Home
    SettingsPage.Advanced, SettingsPage.AppAccess, SettingsPage.SmsLogin, SettingsPage.PhoneOps,
    SettingsPage.Calls, SettingsPage.Wechat, SettingsPage.DuringWork, SettingsPage.Capsule,
    SettingsPage.Language, SettingsPage.Identity, SettingsPage.Notifications, SettingsPage.Recommendations,
    SettingsPage.Proactive, SettingsPage.Backup, SettingsPage.Pause -> SettingsPage.Home
    SettingsPage.AppPace -> SettingsPage.DuringWork
    SettingsPage.Checklists, SettingsPage.Workflows -> SettingsPage.Recommendations
    SettingsPage.Sandbox, SettingsPage.Plugins, SettingsPage.EnvVars, SettingsPage.Recovery,
    SettingsPage.ComputerAccess, SettingsPage.McpServers, SettingsPage.Root, SettingsPage.Developer -> SettingsPage.Advanced
    SettingsPage.SelfCheck -> SettingsPage.Recovery
    SettingsPage.DeviceDirectories, SettingsPage.RunStats -> SettingsPage.Developer
}
