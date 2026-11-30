package com.anztdree.anztdroid.settings.ui.models

import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.core.model.ApiKeyText
import com.anztdree.anztdroid.core.model.Capabilities
import com.anztdree.anztdroid.core.model.KeyPoolManager
import com.anztdree.anztdroid.core.model.ListFailure
import com.anztdree.anztdroid.core.model.ModelEndpoint
import com.anztdree.anztdroid.core.model.ModelError
import com.anztdree.anztdroid.core.model.ModelListResult
import com.anztdree.anztdroid.core.model.ModelRole
import com.anztdree.anztdroid.i18n.tr
import com.anztdree.anztdroid.settings.ModelOptions
import com.anztdree.anztdroid.settings.ProbeResult
import com.anztdree.anztdroid.settings.Provider
import com.anztdree.anztdroid.settings.ProviderConfig
import com.anztdree.anztdroid.settings.ProviderPresets
import com.anztdree.anztdroid.settings.connect
import com.anztdree.anztdroid.settings.isMainModel
import com.anztdree.anztdroid.settings.listModels
import com.anztdree.anztdroid.settings.markTyped
import com.anztdree.anztdroid.settings.markVerified
import com.anztdree.anztdroid.settings.probe
import com.anztdree.anztdroid.settings.providerKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import com.anztdree.anztdroid.settings.ui.models.ModelSetupViewModel.ProbeOutcome
import com.anztdree.anztdroid.settings.ui.models.ModelSetupViewModel.Companion.PROBE_TIMEOUT_MS
import com.anztdree.anztdroid.settings.ui.models.ModelSetupViewModel.Companion.MAX_NAME

fun ModelSetupViewModel.openForm() = _state.update { it.copy(formOpen = true) }

fun ModelSetupViewModel.closeForm() {
    testJob?.cancel()
    _state.update { it.copy(formOpen = false, form = AddForm.of(ProviderPresets.all.first())) }
}

fun ModelSetupViewModel.selectPreset(label: String) {
    val p = AddForm.presetFor(label)
    if (p.label == _state.value.form.preset) return
    val form = _state.value.form
    edit { AddForm.of(p).copy(apiKey = form.apiKey, keyNotice = form.keyNotice) }
}

fun ModelSetupViewModel.setKind(kind: ProviderConfig.Kind) = edit { it.copy(kind = kind, noList = false) }

fun ModelSetupViewModel.setBaseUrl(url: String) = edit { it.copy(baseUrl = url, noList = false) }

fun ModelSetupViewModel.setAccountId(input: String) {
    val trimmed = input.trim()
    val accountId = when {
        trimmed.contains("/accounts/") -> trimmed.substringAfter("/accounts/").substringBefore("/").trim()
        trimmed.contains("dash.cloudflare.com/") -> trimmed.substringAfter("dash.cloudflare.com/").substringBefore("/").trim()
        else -> trimmed
    }
    val newUrl = if (accountId.isBlank()) {
        "https://api.cloudflare.com/client/v4/accounts/{account_id}/ai/v1"
    } else {
        "https://api.cloudflare.com/client/v4/accounts/$accountId/ai/v1"
    }
    setBaseUrl(newUrl)
}

fun ModelSetupViewModel.setApiKey(key: String) {
    val accepted = ApiKeyText.accept(key)
    edit { it.copy(apiKey = accepted.text, keyNotice = accepted.notice) }
}

fun ModelSetupViewModel.setModel(model: String) = edit { it.copy(model = model) }

fun ModelSetupViewModel.setManual(on: Boolean) = edit { it.copy(manual = on, model = if (on || it.noList) it.model else "") }

fun ModelSetupViewModel.setName(name: String) = edit {
    val n = name.codePointCount(0, name.length)
    it.copy(name = if (n <= MAX_NAME) name else name.substring(0, name.offsetByCodePoints(0, MAX_NAME)))
}

fun ModelSetupViewModel.setNickname(nickname: String) = edit { it.copy(nickname = nicknameInput(nickname)) }

internal fun nicknameInput(text: String): String {
    val n = text.codePointCount(0, text.length)
    return if (n <= Provider.MAX_NICKNAME) text else text.substring(0, text.offsetByCodePoints(0, Provider.MAX_NICKNAME))
}

internal fun ModelSetupViewModel.edit(change: (AddForm) -> AddForm) {
    testJob?.cancel()
    _state.update { it.copy(form = change(it.form).copy(test = ListState.Idle)) }
}

/**
 */
fun ModelSetupViewModel.testAndSave() {
    val f = _state.value.form
    if (!f.canTest) return
    val key = headerKey(f.apiKey) ?: return rejectKey()
    testJob?.cancel()
    _state.update { it.copy(form = it.form.copy(test = ListState.Running), probeNote = null, pickToProbe = null) }
    testJob = scope.launch {
        val baseUrl = f.baseUrl.trim()
        val typed = f.typedModel
        val models = when (val r = listSafely { store.listModels(f.kind, baseUrl, key.ifEmpty { null }, f.sessionHeader) }) {
            is ModelListResult.Ok -> r.models
            is ModelListResult.Failed -> {
                if (r.reason != ListFailure.NotSupported) {
                    _state.update { it.copy(form = it.form.copy(test = ListState.Failed(listMessage(r)), manual = true)) }
                    return@launch
                }
                emptyList()
            }
        }
        if (models.isEmpty()) {
            _state.update { it.copy(form = it.form.copy(test = ListState.Idle, noList = true)) }
            return@launch
        }
        val saved = try {
            withContext(io) {
                store.connect(
                    f.providerName, f.kind, baseUrl, key, models, f.sessionHeader,
                    typed = setOfNotNull(typed.takeIf { it.isNotEmpty() && models.none { model -> model.id == it } }),
                    nickname = f.nickname,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(form = it.form.copy(test = ListState.Failed(listFailureText(e)))) }
            return@launch
        }
        var note: String? = null
        if (!store.roles.value.hasMain) {
            val options = ModelOptions.ofProvider(saved, store.list())
            val candidate = typed.takeIf { t -> t.isNotBlank() && (models.none { it.id == t } || options.any { it.id == t }) }
                ?: ModelOptions.defaultMain(options, f.familyTokens) ?: options.firstOrNull()?.id
            if (candidate != null) {
                val problem = verifyMain(saved, candidate)
                if (problem == null) {
                    withContext(io) { store.provider(saved.id)?.let { use(ModelRole.Main, it, candidate, options) } }
                } else {
                    note = tr(R.string.model_saved_no_main, problem)
                }
            }
        }
        _state.update {
            snapshot(it.copy(
                form = AddForm.of(ProviderPresets.all.first()), formOpen = false,
                probeNote = note, pickToProbe = saved.id.takeIf { note != null },
            ))
        }
    }
}

/**
 *
 *
 */
fun ModelSetupViewModel.saveWithoutTest() {
    val f = _state.value.form
    if (!f.canSaveUntested) return
    val key = headerKey(f.apiKey) ?: return rejectKey()
    testJob?.cancel()
    _state.update { it.copy(form = it.form.copy(test = ListState.Running), probeNote = null, pickToProbe = null) }
    testJob = scope.launch {
        val baseUrl = f.baseUrl.trim()
        val typed = f.typedModel
        try {
            withContext(io) {
                store.connect(
                    f.providerName, f.kind, baseUrl, key.ifEmpty { null }, emptyList(), f.sessionHeader, untested = true,
                    nickname = f.nickname,
                ).also { p -> if (typed.isNotEmpty()) store.markTyped(p.id, typed) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(form = it.form.copy(test = ListState.Failed(listFailureText(e)))) }
            return@launch
        }
        _state.update {
            snapshot(it.copy(
                form = AddForm.of(ProviderPresets.all.first()), formOpen = false,
                probeNote = tr(R.string.model_saved_untested, f.providerName),
            ))
        }
    }
}

/**
 */
internal fun ModelSetupViewModel.headerKey(raw: String): String? {
    val accepted = ApiKeyText.accept(raw)
    if (accepted.notice == ApiKeyText.Notice.IllegalCharacters) return null
    val key = accepted.text.trim()
    if (key.isEmpty()) return ""
    val parsed = KeyPoolManager.shared.parseKeys(key)
    return if (parsed.isNotEmpty() && parsed.all { ApiKeyText.isHeaderLegal(it) }) key else null
}

internal fun ModelSetupViewModel.rejectKey() {
    _state.update { it.copy(form = it.form.copy(keyNotice = ApiKeyText.Notice.IllegalCharacters, test = ListState.Idle)) }
}

internal suspend fun ModelSetupViewModel.listSafely(block: suspend () -> ModelListResult): ModelListResult = try {
    withContext(io) { block() }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    listFailure(e)
}

internal fun ModelSetupViewModel.listFailure(e: Exception): ModelListResult.Failed = when (e) {
    is ModelError.IllegalHeader, is IllegalArgumentException -> ModelListResult.Failed(ListFailure.IllegalKey)
    else -> ModelListResult.Failed(ListFailure.of(e), e.message.orEmpty())
}

internal fun ModelSetupViewModel.listMessage(r: ModelListResult.Failed): String = ModelsCopy.listFailure(r)

internal fun ModelSetupViewModel.listFailureText(e: Exception): String = when (e) {
    is ModelError.IllegalHeader, is IllegalArgumentException -> tr(R.string.model_key_illegal_chars)
    else -> e.message.orEmpty()
}

/**
 */
internal suspend fun ModelSetupViewModel.probeModel(
    kind: ProviderConfig.Kind, baseUrl: String, key: String?, sessionHeader: String?,
    model: String, endpoint: ModelEndpoint?, caps: Capabilities, exampleKind: ProviderConfig.Kind,
    providerId: String = "",
): ProbeOutcome {
    val result = try {
        withContext(io) {
            withTimeout(PROBE_TIMEOUT_MS) {
                store.probe(kind, baseUrl, key, sessionHeader, model, endpoint, caps, providerId)
            }
        }
    } catch (e: TimeoutCancellationException) {
        return ProbeOutcome.Failed(tr(R.string.model_probe_timeout, model, (PROBE_TIMEOUT_MS / 1000).toInt()))
    }
    return when (result) {
        ProbeResult.ToolCalled -> ProbeOutcome.Passed
        ProbeResult.NoToolCall -> ProbeOutcome.NoToolCall(model)
        is ProbeResult.Failed -> when (val e = result.error) {
            is ModelError.ModelNotAvailable -> {
                val detail = e.detail.ifEmpty { e.message.orEmpty() }
                ProbeOutcome.Failed(tr(R.string.model_probe_not_available, model, detail))
            }
            is ModelError.ToolsUnsupported -> ProbeOutcome.Failed(tr(R.string.model_probe_no_tools_pick, model))
            is ModelError.ModelNotFound -> ProbeOutcome.Failed(
                tr(R.string.model_probe_not_found, model, ModelSetupCopy.modelExample(exampleKind)),
            )
            is ModelError.Proxy -> ProbeOutcome.Failed(tr(R.string.model_probe_failed, model, proxyReason(e)))
            is ModelError.IllegalHeader -> ProbeOutcome.Failed(tr(R.string.model_key_illegal_chars))
            else -> ProbeOutcome.Failed(tr(R.string.model_probe_failed, model, e.message.orEmpty()))
        }
    }
}

/**
 */
internal suspend fun ModelSetupViewModel.probeSaved(p: Provider, model: String): ProbeOutcome {
    val stored = store.provider(p.id)
        ?: return ProbeOutcome.Failed(tr(R.string.model_probe_not_found, model, ModelSetupCopy.modelExample(p.kind)))
    val options = ModelOptions.ofProvider(stored, store.list())
    val caps = options.firstOrNull { it.id == model }?.capabilities ?: ModelOptions.baseOf(stored)
    val listed = stored.models?.firstOrNull { it.id == model }
    val example = ProviderPresets.forHost(stored.baseUrl)?.kind ?: stored.kind
    return probeModel(
        stored.kind, stored.baseUrl, store.providerKey(p.id), stored.sessionHeader, model, listed?.endpoint, caps, example,
        providerId = stored.id,
    )
}

/**
 */
internal suspend fun ModelSetupViewModel.verifyMain(p: Provider, model: String): String? {
    if (store.isMainModel(p.id, model)) return null
    return when (val outcome = probeSaved(p, model)) {
        ProbeOutcome.Passed -> {
            withContext(io) { store.markVerified(p.id, model) }
            null
        }
        is ProbeOutcome.NoToolCall -> tr(R.string.model_probe_no_tools_pick, model)
        is ProbeOutcome.Failed -> outcome.message
    }
}

/**
 */
internal suspend fun ModelSetupViewModel.verifyTyped(p: Provider, model: String, role: ModelRole): String? =
    when (val outcome = probeSaved(p, model)) {
        ProbeOutcome.Passed -> {
            withContext(io) { store.markVerified(p.id, model) }
            null
        }
        is ProbeOutcome.NoToolCall -> if (role == ModelRole.Vision) {
            withContext(io) { store.markVerified(p.id, model) }
            null
        } else tr(R.string.model_probe_no_tools_pick, model)
        is ProbeOutcome.Failed -> outcome.message
    }
