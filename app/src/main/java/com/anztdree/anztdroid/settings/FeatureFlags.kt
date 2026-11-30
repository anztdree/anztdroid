package com.anztdree.anztdroid.settings

import android.content.Context
import android.content.SharedPreferences
import com.anztdree.anztdroid.capsule.CapsuleCardScale
import com.anztdree.anztdroid.capsule.CapsuleDock
import com.anztdree.anztdroid.capsule.CardDocking
import com.anztdree.anztdroid.capsule.CapsuleIdleOpacity
import com.anztdree.anztdroid.capsule.CapsuleMode
import com.anztdree.anztdroid.capsule.DockSide
import com.anztdree.anztdroid.core.agent.SpeedFlags
import com.anztdree.anztdroid.core.cap.phone.OperatingPace
import com.anztdree.anztdroid.core.learn.knowledge.GuideCatalog
import com.anztdree.anztdroid.chat.AutoArchive
import com.anztdree.anztdroid.core.model.usage.ProactiveBudget
import com.anztdree.anztdroid.core.model.usage.TokenBudgetLimits
import com.anztdree.anztdroid.task.ParallelCapability
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.LocalTime

class FeatureFlags(private val prefs: SharedPreferences) {
    fun scheduledQuietHours(): ScheduledQuietHours {
        val parts = prefs.getString(SCHEDULED_QUIET_HOURS, null)?.split(',')
        if (parts?.size != 3) return ScheduledQuietHours.DEFAULT
        return runCatching {
            ScheduledQuietHours(parts[0].toBooleanStrict(), LocalTime.parse(parts[1]), LocalTime.parse(parts[2]))
        }.getOrDefault(ScheduledQuietHours.DEFAULT)
    }

    fun setScheduledQuietHours(hours: ScheduledQuietHours) {
        prefs.edit().putString(SCHEDULED_QUIET_HOURS, "${hours.enabled},${hours.start},${hours.end}").apply()
    }

    fun personalStart(): Boolean = prefs.getBoolean(PERSONAL_START, false)

    fun splashSkip(): Boolean = prefs.getBoolean(SPLASH_SKIP, true)

    fun setSplashSkip(on: Boolean) {
        prefs.edit().putBoolean(SPLASH_SKIP, on).apply()
    }

    fun setPersonalStart(on: Boolean) {
        prefs.edit().putBoolean(PERSONAL_START, on).apply()
    }

    fun speedFlags(): SpeedFlags {
        val flags = prefs.getString(SPEED_FLAGS, null)?.let { runCatching { SpeedFlags.parse(it) }.getOrNull() } ?: SpeedFlags.OFF
        val pending = SPEED_UPGRADES.filter { (key, _) -> !prefs.getBoolean(key, false) }
        if (pending.isEmpty()) return flags
        val upgraded = pending.fold(flags) { f, (_, upgrade) -> upgrade(f) }
        setSpeed(upgraded)
        return upgraded
    }

    fun setSpeed(flags: SpeedFlags) {
        val edit = prefs.edit().putString(SPEED_FLAGS, flags.describe())
        SPEED_UPGRADES.forEach { (key, _) -> edit.putBoolean(key, true) }
        edit.commit()
    }

    fun parallelMax(): Int = prefs.getInt(PARALLEL_MAX, ParallelCapability.DEFAULT_MAX)

    fun setParallelMax(max: Int) {
        prefs.edit().putInt(PARALLEL_MAX, max).commit()
    }

    fun taskStepLimit(): Int? = prefs.getInt(TASK_STEP_LIMIT, 0).takeIf { it in 1..MAX_TASK_STEP_LIMIT }

    fun setTaskStepLimit(limit: Int?) {
        prefs.edit().putInt(TASK_STEP_LIMIT, (limit ?: 0).coerceIn(0, MAX_TASK_STEP_LIMIT)).commit()
    }

    /**
     */
    fun triggerRunMinutes(): Int? = prefs.getInt(TRIGGER_RUN_LIMIT, 0).takeIf { it in TRIGGER_RUN_MINUTES }

    fun setTriggerRunMinutes(minutes: Int?) {
        prefs.edit().putInt(TRIGGER_RUN_LIMIT, minutes?.takeIf { it in TRIGGER_RUN_MINUTES } ?: 0).commit()
    }

    /**
     */
    fun sandboxBudgetMinutes(): Int =
        prefs.getInt(SANDBOX_BUDGET_LIMIT, 0).takeIf { it in SANDBOX_BUDGET_MINUTES } ?: DEFAULT_SANDBOX_BUDGET_MINUTES

    fun setSandboxBudgetMinutes(minutes: Int) {
        prefs.edit().putInt(SANDBOX_BUDGET_LIMIT, minutes.takeIf { it in SANDBOX_BUDGET_MINUTES } ?: 0).commit()
    }

    /**
     */
    fun attachmentMaxMb(): Int =
        prefs.getInt(ATTACHMENT_FILE_LIMIT, 0).takeIf { it in ATTACHMENT_FILE_LIMIT_MB } ?: DEFAULT_ATTACHMENT_FILE_LIMIT_MB

    fun attachmentMaxBytes(): Long = attachmentMaxMb().toLong() shl 20

    fun setAttachmentMaxMb(mb: Int) {
        prefs.edit().putInt(ATTACHMENT_FILE_LIMIT, mb.takeIf { it in ATTACHMENT_FILE_LIMIT_MB } ?: 0).commit()
    }

    /**
     */
    fun workspaceMaxGb(): Int =
        prefs.getInt(WORKSPACE_LIMIT, 0).takeIf { it in WORKSPACE_LIMIT_GB } ?: DEFAULT_WORKSPACE_LIMIT_GB

    fun workspaceMaxBytes(): Long = workspaceMaxGb().toLong() shl 30

    fun attachmentLimits() = com.anztdree.anztdroid.cap.sandbox.AttachmentLimits(attachmentMaxBytes(), workspaceMaxBytes())

    fun setWorkspaceMaxGb(gb: Int) {
        prefs.edit().putInt(WORKSPACE_LIMIT, gb.takeIf { it in WORKSPACE_LIMIT_GB } ?: 0).commit()
    }

    fun taskTokenBudget(): Long? = prefs.getLong(TASK_TOKEN_BUDGET, 0L).takeIf(TokenBudgetLimits::valid)

    fun setTaskTokenBudget(limit: Long?) {
        prefs.edit().putLong(TASK_TOKEN_BUDGET, limit?.takeIf(TokenBudgetLimits::valid) ?: 0L).commit()
    }

    fun proactiveDailyTokenBudget(): Long =
        ProactiveBudget.limitOf(prefs.getLong(PROACTIVE_DAILY_TOKEN_BUDGET, 0L))

    fun setProactiveDailyTokenBudget(limit: Long?) {
        prefs.edit().putLong(PROACTIVE_DAILY_TOKEN_BUDGET, limit?.takeIf(TokenBudgetLimits::valid) ?: 0L).commit()
    }

    fun keepScreenOn(): Boolean = prefs.getBoolean(KEEP_SCREEN_ON, true)

    fun setKeepScreenOn(on: Boolean) {
        prefs.edit().putBoolean(KEEP_SCREEN_ON, on).commit()
    }

    /** Hide this activity in Recents; changing it is synchronized with the system by RecentsExclusion. */
    fun excludeFromRecents(): Boolean = prefs.getBoolean(EXCLUDE_FROM_RECENTS, false)

    fun setExcludeFromRecents(on: Boolean): Boolean = prefs.edit().putBoolean(EXCLUDE_FROM_RECENTS, on).commit()

    fun keepRunScreens(): Boolean = prefs.getBoolean(KEEP_RUN_SCREENS, true)

    fun setKeepRunScreens(on: Boolean) {
        prefs.edit().putBoolean(KEEP_RUN_SCREENS, on).apply()
    }

    fun showTaskCost(): Boolean = prefs.getBoolean(SHOW_TASK_COST, false)

    fun setShowTaskCost(on: Boolean) {
        prefs.edit().putBoolean(SHOW_TASK_COST, on).apply()
    }

    fun muteTarget(): Boolean = prefs.getBoolean(MUTE_TARGET, true)

    fun setMuteTarget(on: Boolean) {
        prefs.edit().putBoolean(MUTE_TARGET, on).commit()
    }

    fun animationsOffInTasks(): Boolean = prefs.getBoolean(ANIMATIONS_OFF, true)

    fun setAnimationsOffInTasks(on: Boolean) {
        prefs.edit().putBoolean(ANIMATIONS_OFF, on).commit()
    }

    fun operatingPace(): OperatingPace = OperatingPace.parse(prefs.getString(OPERATING_PACE, null)) ?: OperatingPace.DEFAULT

    fun setOperatingPace(pace: OperatingPace) {
        prefs.edit().putString(OPERATING_PACE, pace.name).commit()
    }

    /**
     */
    fun appPaceOverrides(): Map<String, OperatingPace> {
        val stored = prefs.getString(APP_PACE_OVERRIDES, null)
        if (stored != null) {
            val parsed = runCatching { parseAppPaceOverrides(stored) }.getOrNull()
            if (parsed != null) return parsed
        }
        val seeded = GuideCatalog.loadBundled().carefulApps().associateWith { OperatingPace.HUMAN }
        setAppPaceOverrides(seeded)
        return seeded
    }

    fun setAppPaceOverrides(overrides: Map<String, OperatingPace>) {
        val json = overrides.toSortedMap().entries.joinToString(prefix = "{", postfix = "}") { (pkg, pace) ->
            "\"${pkg.replace("\\", "\\\\").replace("\"", "\\\"")}\":\"${pace.name}\""
        }
        prefs.edit().putString(APP_PACE_OVERRIDES, json).commit()
    }

    private fun parseAppPaceOverrides(json: String): Map<String, OperatingPace> =
        kotlinx.serialization.json.Json.parseToJsonElement(json).let { o ->
            buildMap {
                for ((k, v) in (o as kotlinx.serialization.json.JsonObject)) {
                    OperatingPace.parse((v as kotlinx.serialization.json.JsonPrimitive).content)?.let { pace -> put(k, pace) }
                }
            }
        }

    fun themeMode(): ThemeMode = ThemeMode.parse(prefs.getString(THEME_MODE, null))

    fun themeModeChanges(): Flow<ThemeMode> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == THEME_MODE) trySend(themeMode())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        send(themeMode())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(THEME_MODE, mode.name).commit()
    }

    fun themeAccent(): ThemeAccent = ThemeAccent.parse(prefs.getString(THEME_ACCENT, null))

    fun themeAccentChanges(): Flow<ThemeAccent> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == THEME_ACCENT) trySend(themeAccent())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        send(themeAccent())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun setThemeAccent(accent: ThemeAccent) {
        prefs.edit().putString(THEME_ACCENT, accent.name).commit()
    }

    /** Identitas yang tampil di obrolan: nama & avatar asisten & pemilik. */
    fun chatIdentity(): ChatIdentity = ChatIdentity(
        assistantName = prefs.getString(CHAT_ASSISTANT_NAME, null).orEmpty(),
        assistantAvatar = prefs.getString(CHAT_ASSISTANT_AVATAR, null).orEmpty(),
        assistantAvatarFile = prefs.getString(CHAT_ASSISTANT_AVATAR_FILE, null),
        ownerName = prefs.getString(CHAT_OWNER_NAME, null).orEmpty(),
        ownerAvatar = prefs.getString(CHAT_OWNER_AVATAR, null).orEmpty(),
        ownerAvatarFile = prefs.getString(CHAT_OWNER_AVATAR_FILE, null),
    )

    fun chatIdentityChanges(): Flow<ChatIdentity> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key in CHAT_IDENTITY_KEYS) trySend(chatIdentity())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        send(chatIdentity())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun setChatAssistantName(name: String) {
        prefs.edit().putString(CHAT_ASSISTANT_NAME, name.trim()).commit()
    }

    fun setChatAssistantAvatar(key: String) {
        prefs.edit().putString(CHAT_ASSISTANT_AVATAR, key).commit()
    }

    fun setChatAssistantAvatarFile(path: String?) {
        prefs.edit().also { e -> if (path == null) e.remove(CHAT_ASSISTANT_AVATAR_FILE) else e.putString(CHAT_ASSISTANT_AVATAR_FILE, path) }.commit()
    }

    /** Satu commit atomik: pilih avatar custom DAN simpan path fotonya. */
    fun setChatAssistantAvatarCustom(path: String?) {
        prefs.edit().also { e ->
            if (path == null) {
                e.remove(CHAT_ASSISTANT_AVATAR_FILE)
                e.putString(CHAT_ASSISTANT_AVATAR, ChatIdentity.AVATAR_LOGO)
            } else {
                e.putString(CHAT_ASSISTANT_AVATAR_FILE, path)
                e.putString(CHAT_ASSISTANT_AVATAR, ChatIdentity.AVATAR_CUSTOM)
            }
        }.commit()
    }

    fun setChatOwnerName(name: String) {
        prefs.edit().putString(CHAT_OWNER_NAME, name.trim()).commit()
    }

    fun setChatOwnerAvatar(key: String) {
        prefs.edit().putString(CHAT_OWNER_AVATAR, key).commit()
    }

    fun setChatOwnerAvatarFile(path: String?) {
        prefs.edit().also { e -> if (path == null) e.remove(CHAT_OWNER_AVATAR_FILE) else e.putString(CHAT_OWNER_AVATAR_FILE, path) }.commit()
    }

    /** Satu commit atomik: pilih avatar custom DAN simpan path fotonya. */
    fun setChatOwnerAvatarCustom(path: String?) {
        prefs.edit().also { e ->
            if (path == null) {
                e.remove(CHAT_OWNER_AVATAR_FILE)
                e.putString(CHAT_OWNER_AVATAR, "")
            } else {
                e.putString(CHAT_OWNER_AVATAR_FILE, path)
                e.putString(CHAT_OWNER_AVATAR, ChatIdentity.AVATAR_CUSTOM)
            }
        }.commit()
    }

    fun skin(): SkinSpec = SkinSpec(
        version = prefs.getLong(SKIN_VERSION, 0L),
        scrim = prefs.getInt(SKIN_SCRIM, SkinSpec.DEFAULT_SCRIM).coerceIn(SkinSpec.MIN_SCRIM, SkinSpec.MAX_SCRIM),
        blur = SkinBlur.parse(prefs.getString(SKIN_BLUR, null)),
        focus = prefs.getFloat(SKIN_FOCUS, 0f).coerceIn(-1f, 1f),
        accentFromImage = prefs.getBoolean(SKIN_ACCENT_FOLLOW, true),
        hue = if (prefs.contains(SKIN_HUE)) prefs.getFloat(SKIN_HUE, 0f) else null,
    )

    fun skinChanges(): Flow<SkinSpec> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key in SKIN_KEYS) trySend(skin())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        send(skin())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun setSkin(spec: SkinSpec) {
        prefs.edit()
            .putLong(SKIN_VERSION, spec.version)
            .putInt(SKIN_SCRIM, spec.scrim.coerceIn(SkinSpec.MIN_SCRIM, SkinSpec.MAX_SCRIM))
            .putString(SKIN_BLUR, spec.blur.name)
            .putFloat(SKIN_FOCUS, spec.focus.coerceIn(-1f, 1f))
            .putBoolean(SKIN_ACCENT_FOLLOW, spec.accentFromImage)
            .also { e -> if (spec.hue == null) e.remove(SKIN_HUE) else e.putFloat(SKIN_HUE, spec.hue) }
            .commit()
    }

    /**
     */
    fun selfConfig(): Boolean = prefs.getBoolean(SELF_CONFIG, false)

    fun setSelfConfig(on: Boolean) {
        prefs.edit().putBoolean(SELF_CONFIG, on).commit()
    }

    /**
     */
    fun selfOperate(): Boolean = prefs.getBoolean(SELF_OPERATE, false)

    fun setSelfOperate(on: Boolean) {
        prefs.edit().putBoolean(SELF_OPERATE, on).commit()
    }

    /**
     */
    fun pipOperate(): Boolean = prefs.getBoolean(PIP_OPERATE, false)

    fun setPipOperate(on: Boolean) {
        prefs.edit().putBoolean(PIP_OPERATE, on).commit()
    }

    /**
     */
    fun externalSchedule(): Boolean = prefs.getBoolean(EXTERNAL_SCHEDULE, false)

    fun setExternalSchedule(on: Boolean) {
        prefs.edit().putBoolean(EXTERNAL_SCHEDULE, on).commit()
    }

    fun deviceFiles(): Boolean = prefs.getBoolean(DEVICE_FILES, false)

    fun setDeviceFiles(on: Boolean) {
        prefs.edit().putBoolean(DEVICE_FILES, on).commit()
    }

    fun autoArchiveDays(): Int = prefs.getInt(AUTO_ARCHIVE_DAYS, 0).takeIf { it in AutoArchive.DAYS } ?: 0

    fun setAutoArchiveDays(days: Int) {
        prefs.edit().putInt(AUTO_ARCHIVE_DAYS, days.takeIf { it in AutoArchive.DAYS } ?: 0).commit()
    }

    fun proactive(): Boolean = prefs.getBoolean(PROACTIVE, false)

    fun setProactive(on: Boolean) {
        prefs.edit().putBoolean(PROACTIVE, on).commit()
    }

    fun proactiveChanges(): Flow<Boolean> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == PROACTIVE) trySend(proactive())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        send(proactive())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun persona(): Boolean = prefs.getBoolean(PERSONA, true)

    fun setPersona(on: Boolean) {
        prefs.edit().putBoolean(PERSONA, on).commit()
    }
    fun capsuleMode(): CapsuleMode = CapsuleMode.parse(prefs.getString(CAPSULE_MODE, null))

    fun setCapsuleMode(mode: CapsuleMode) {
        val previous = capsuleMode()
        val edit = prefs.edit().putString(CAPSULE_MODE, mode.name)
        val resume = if (mode != CapsuleMode.Off) mode else previous
        if (resume != CapsuleMode.Off) edit.putString(CAPSULE_RESUME_MODE, resume.name)
        edit.commit()
    }

    /** Quick Settings restores the user's previous non-off mode. */
    fun toggleCapsule() {
        val saved = CapsuleMode.parse(prefs.getString(CAPSULE_RESUME_MODE, null))
        setCapsuleMode(if (capsuleMode() == CapsuleMode.Off) saved.takeIf { it != CapsuleMode.Off } ?: CapsuleMode.Always else CapsuleMode.Off)
    }

    fun capsuleHideAtEdge(): Boolean = prefs.getBoolean(CAPSULE_HIDE_AT_EDGE, false)
    fun setCapsuleHideAtEdge(on: Boolean) { prefs.edit().putBoolean(CAPSULE_HIDE_AT_EDGE, on).commit() }
    fun capsuleHideAtEdgeChanges(): Flow<Boolean> = booleanChanges(CAPSULE_HIDE_AT_EDGE, ::capsuleHideAtEdge)

    fun capsuleHideFullscreen(): Boolean = prefs.getBoolean(CAPSULE_HIDE_FULLSCREEN, false)
    fun setCapsuleHideFullscreen(on: Boolean) { prefs.edit().putBoolean(CAPSULE_HIDE_FULLSCREEN, on).commit() }
    fun capsuleHideFullscreenChanges(): Flow<Boolean> = booleanChanges(CAPSULE_HIDE_FULLSCREEN, ::capsuleHideFullscreen)

    private fun booleanChanges(prefKey: String, value: () -> Boolean): Flow<Boolean> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
            if (changedKey == null || changedKey == prefKey) trySend(value())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        send(value())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun capsuleModeChanges(): Flow<CapsuleMode> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == CAPSULE_MODE) trySend(capsuleMode())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        send(capsuleMode())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun capsuleIdleOpacity(): CapsuleIdleOpacity = CapsuleIdleOpacity.parse(prefs.getInt(CAPSULE_IDLE_OPACITY, CapsuleIdleOpacity.DEFAULT.percent))

    fun setCapsuleIdleOpacity(opacity: CapsuleIdleOpacity) {
        prefs.edit().putInt(CAPSULE_IDLE_OPACITY, opacity.percent).commit()
    }

    fun capsuleIdleOpacityChanges(): Flow<CapsuleIdleOpacity> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == CAPSULE_IDLE_OPACITY) trySend(capsuleIdleOpacity())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        send(capsuleIdleOpacity())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun capsuleCardScale(): CapsuleCardScale = CapsuleCardScale.parse(prefs.getInt(CAPSULE_CARD_SCALE, CapsuleCardScale.DEFAULT.percent))

    fun setCapsuleCardScale(scale: CapsuleCardScale) {
        prefs.edit().putInt(CAPSULE_CARD_SCALE, scale.percent).commit()
    }

    fun capsuleCardScaleChanges(): Flow<CapsuleCardScale> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == CAPSULE_CARD_SCALE) trySend(capsuleCardScale())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        send(capsuleCardScale())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    /**
     */
    fun quitRequested(): Boolean = prefs.getBoolean(QUIT_REQUESTED, false)

    fun setQuitRequested(on: Boolean) {
        prefs.edit().putBoolean(QUIT_REQUESTED, on).commit()
    }

    fun quitChanges(): Flow<Boolean> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == QUIT_REQUESTED) trySend(quitRequested())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        send(quitRequested())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun capsuleDock(): CapsuleDock = CapsuleDock(
        if (prefs.getString(CAPSULE_SIDE, null) == DockSide.Left.name) DockSide.Left else DockSide.Right,
        prefs.getFloat(CAPSULE_HEIGHT, 0f).coerceIn(0f, 1f),
    )

    fun setCapsuleDock(dock: CapsuleDock) {
        prefs.edit().putString(CAPSULE_SIDE, dock.side.name).putFloat(CAPSULE_HEIGHT, dock.fraction).apply()
    }

    /**
     */
    fun capsuleCardFraction(): Float = prefs.getFloat(CAPSULE_CARD_HEIGHT, CardDocking.DEFAULT_FRACTION).coerceIn(0f, 1f)

    fun setCapsuleCardFraction(fraction: Float) {
        prefs.edit().putFloat(CAPSULE_CARD_HEIGHT, fraction.coerceIn(0f, 1f)).apply()
    }

    companion object {
        const val PREFS = "feature_flags"
        private const val SCHEDULED_QUIET_HOURS = "scheduled_quiet_hours"
        const val MAX_TASK_STEP_LIMIT = 500
        val TRIGGER_RUN_MINUTES = listOf(15, 30, 60, 120)
        val SANDBOX_BUDGET_MINUTES = listOf(30, 60, 120, 240)
        val DEFAULT_SANDBOX_BUDGET_MINUTES = (com.anztdree.anztdroid.core.cap.sandbox.SANDBOX_BUDGET_MS / 60_000L).toInt()
        val ATTACHMENT_FILE_LIMIT_MB = listOf(200, 512, 1024, 2048)
        val DEFAULT_ATTACHMENT_FILE_LIMIT_MB = (com.anztdree.anztdroid.cap.sandbox.Attachments.MAX_BYTES shr 20).toInt()
        val WORKSPACE_LIMIT_GB = listOf(4, 8, 16, 32)
        val DEFAULT_WORKSPACE_LIMIT_GB = (com.anztdree.anztdroid.cap.sandbox.Attachments.WORKSPACE_MAX shr 30).toInt()
        private const val SPEED_FLAGS = "speed_flags"
        /**
         */
        private val SPEED_UPGRADES: List<Pair<String, (SpeedFlags) -> SpeedFlags>> = listOf(
            "speed_defaults_applied_v2" to { f -> f.copy(inlineScreen = true, batchSteps = true, adaptiveVision = true) },
            "speed_defaults_applied_v3" to { f -> f.copy(replay = true) },
            "speed_defaults_applied_v4" to { f -> f.copy(lightSteps = true) },
            "speed_defaults_applied_v5" to { f -> f.copy(tablesAtBirth = true) },
        )
        private const val PARALLEL_MAX = "parallel_max"
        private const val TASK_STEP_LIMIT = "task_step_limit"
        private const val TRIGGER_RUN_LIMIT = "trigger_run_limit_minutes"
        private const val SANDBOX_BUDGET_LIMIT = "sandbox_budget_limit_minutes"
        private const val ATTACHMENT_FILE_LIMIT = "attachment_file_limit_mb"
        private const val WORKSPACE_LIMIT = "workspace_limit_gb"
        private const val TASK_TOKEN_BUDGET = "task_token_budget"
        private const val PROACTIVE_DAILY_TOKEN_BUDGET = "proactive_daily_token_budget"
        private const val KEEP_SCREEN_ON = "keep_screen_on"
        private const val EXCLUDE_FROM_RECENTS = "exclude_from_recents"
        private const val KEEP_RUN_SCREENS = "keep_run_screens"
        private const val SHOW_TASK_COST = "show_task_cost"
        private const val MUTE_TARGET = "mute_target"
        private const val ANIMATIONS_OFF = "animations_off_in_tasks"
        private const val OPERATING_PACE = "operating_pace"
        private const val APP_PACE_OVERRIDES = "app_pace_overrides"
        private const val AUTO_ARCHIVE_DAYS = "auto_archive_days"
        private const val SELF_CONFIG = "self_config"
        private const val SELF_OPERATE = "self_operate"
        private const val DEVICE_FILES = "device_files"
        private const val PIP_OPERATE = "pip_operate"
        private const val EXTERNAL_SCHEDULE = "external_schedule"
        private const val PROACTIVE = "proactive"
        private const val PERSONA = "persona"
        private const val THEME_MODE = "theme_mode"
        private const val PERSONAL_START = "personal_start"
        private const val SPLASH_SKIP = "splash_skip"
        private const val THEME_ACCENT = "theme_accent"
        private const val SKIN_VERSION = "skin_version"
        private const val SKIN_SCRIM = "skin_scrim"
        private const val SKIN_BLUR = "skin_blur"
        private const val SKIN_FOCUS = "skin_focus"
        private const val SKIN_ACCENT_FOLLOW = "skin_accent_follow"
        private const val SKIN_HUE = "skin_hue"
        private val SKIN_KEYS = setOf(SKIN_VERSION, SKIN_SCRIM, SKIN_BLUR, SKIN_FOCUS, SKIN_ACCENT_FOLLOW, SKIN_HUE)
        private const val CHAT_ASSISTANT_NAME = "chat_assistant_name"
        private const val CHAT_ASSISTANT_AVATAR = "chat_assistant_avatar"
        private const val CHAT_ASSISTANT_AVATAR_FILE = "chat_assistant_avatar_file"
        private const val CHAT_OWNER_NAME = "chat_owner_name"
        private const val CHAT_OWNER_AVATAR = "chat_owner_avatar"
        private const val CHAT_OWNER_AVATAR_FILE = "chat_owner_avatar_file"
        private val CHAT_IDENTITY_KEYS = setOf(
            CHAT_ASSISTANT_NAME, CHAT_ASSISTANT_AVATAR, CHAT_ASSISTANT_AVATAR_FILE,
            CHAT_OWNER_NAME, CHAT_OWNER_AVATAR, CHAT_OWNER_AVATAR_FILE,
        )
        private const val CAPSULE_MODE = "capsule_mode"
        private const val CAPSULE_RESUME_MODE = "capsule_resume_mode"
        private const val CAPSULE_HIDE_AT_EDGE = "capsule_hide_at_edge"
        private const val CAPSULE_HIDE_FULLSCREEN = "capsule_hide_fullscreen"
        private const val CAPSULE_IDLE_OPACITY = "capsule_idle_opacity"
        private const val CAPSULE_CARD_SCALE = "capsule_card_scale"
        private const val QUIT_REQUESTED = "quit_requested"
        private const val CAPSULE_SIDE = "capsule_side"
        private const val CAPSULE_HEIGHT = "capsule_height"
        private const val CAPSULE_CARD_HEIGHT = "capsule_card_height"

        fun get(context: Context) = FeatureFlags(context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE))
    }
}
