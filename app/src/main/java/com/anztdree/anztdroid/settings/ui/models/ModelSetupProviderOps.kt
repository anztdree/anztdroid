package com.anztdree.anztdroid.settings.ui.models

import com.anztdree.anztdroid.core.model.ListFailure
import com.anztdree.anztdroid.core.model.ListedModel
import com.anztdree.anztdroid.core.model.ModelListResult
import com.anztdree.anztdroid.settings.Provider
import com.anztdree.anztdroid.settings.ProviderConfig
import com.anztdree.anztdroid.settings.accountSession
import com.anztdree.anztdroid.settings.addProviderKey
import com.anztdree.anztdroid.settings.chatGptSession
import com.anztdree.anztdroid.settings.hasKey
import com.anztdree.anztdroid.settings.listModels
import com.anztdree.anztdroid.settings.rememberModels
import com.anztdree.anztdroid.settings.removeProvider
import com.anztdree.anztdroid.settings.removeProviderKey
import com.anztdree.anztdroid.settings.setProviderNickname
import com.anztdree.anztdroid.settings.signOutAccount
import com.anztdree.anztdroid.settings.signOutChatGpt
import com.anztdree.anztdroid.settings.updateProviderKey
import com.anztdree.anztdroid.voice.model.VoiceModelRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.anztdree.anztdroid.chat.ui.isActive

fun ModelSetupViewModel.renameProvider(providerId: String, nickname: String?) {
    store.setProviderNickname(providerId, nickname)
    sync()
}

fun ModelSetupViewModel.refresh(providerId: String) {
    val p = store.provider(providerId) ?: return
    if (refreshJobs[providerId]?.isActive == true) return
    _state.update { it.copy(listing = it.listing + (providerId to ListState.Running)) }
    refreshJobs[providerId] = scope.launch {
        val r = listSafely { store.listModels(p) }
        val models: List<ListedModel>? = when (r) {
            is ModelListResult.Ok -> r.models
            is ModelListResult.Failed -> if (r.reason == ListFailure.NotSupported) emptyList() else null
        }
        if (models != null) withContext(io) { store.rememberModels(p.id, models) }
        val after = if (r is ModelListResult.Failed && models == null) ListState.Failed(listMessage(r)) else ListState.Idle
        _state.update { snapshot(it.copy(listing = it.listing + (providerId to after))) }
    }
}

fun ModelSetupViewModel.ensureListed() {
    _state.value.providers.filter { it.models == null && _state.value.listing[it.id] == null && listable(it) }.forEach { refresh(it.id) }
}

internal fun ModelSetupViewModel.listable(p: Provider) = if (p.signIn != null) store.hasKey(p.id) else when (p.kind) {
    ProviderConfig.Kind.ChatGpt -> store.chatGptSession(p.id)?.signedIn == true
    ProviderConfig.Kind.Xai -> store.accountSession(p.id)?.signedIn == true
    else -> true
}

/**
 */
fun ModelSetupViewModel.changeKey(providerId: String, apiKey: String) {
    val k = headerKey(apiKey) ?: return
    if (k.isEmpty()) return
    scope.launch {
        try {
            withContext(io) { store.updateProviderKey(providerId, k) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(listing = it.listing + (providerId to ListState.Failed(listFailureText(e)))) }
            return@launch
        }
        refreshJobs.remove(providerId)?.cancel()
        refresh(providerId)
        sync()
    }
}

fun ModelSetupViewModel.addProviderKey(providerId: String, apiKey: String) {
    val k = headerKey(apiKey) ?: return
    if (k.isEmpty()) return
    scope.launch {
        try {
            withContext(io) { store.addProviderKey(providerId, k) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(listing = it.listing + (providerId to ListState.Failed(listFailureText(e)))) }
            return@launch
        }
        refreshJobs.remove(providerId)?.cancel()
        refresh(providerId)
        sync()
    }
}

fun ModelSetupViewModel.removeProviderKey(providerId: String, keyToRemove: String) {
    scope.launch {
        try {
            withContext(io) { store.removeProviderKey(providerId, keyToRemove) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(listing = it.listing + (providerId to ListState.Failed(listFailureText(e)))) }
            return@launch
        }
        refreshJobs.remove(providerId)?.cancel()
        refresh(providerId)
        sync()
    }
}

fun ModelSetupViewModel.providerVoiceUsage(providerId: String): List<com.anztdree.anztdroid.voice.model.VoiceModelRef> =
    voiceAccounts?.providerVoiceUsage(providerId) ?: emptyList()

fun ModelSetupViewModel.removeProvider(providerId: String) {
    scope.launch {
        withContext(io) {
            when (store.provider(providerId)?.kind) {
                ProviderConfig.Kind.ChatGpt -> store.signOutChatGpt(providerId)
                ProviderConfig.Kind.Xai -> store.signOutAccount(providerId)
                else -> Unit
            }
            store.removeProvider(providerId)
            voiceAccounts?.deleteProviderWithVoiceUsage(providerId)
        }
        _state.update { snapshot(it.copy(listing = it.listing - providerId)) }
    }
}
