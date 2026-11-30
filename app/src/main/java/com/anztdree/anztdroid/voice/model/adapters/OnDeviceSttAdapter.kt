package com.anztdree.anztdroid.voice.model.adapters

import android.content.Context
import com.anztdree.anztdroid.voice.FailedSession
import com.anztdree.anztdroid.voice.PcmRecorder
import com.anztdree.anztdroid.voice.ProviderSpeech
import com.anztdree.anztdroid.voice.SpeechEngineSpec
import com.anztdree.anztdroid.voice.SpeechFailure
import com.anztdree.anztdroid.voice.SpeechSession
import com.anztdree.anztdroid.voice.Wav
import com.anztdree.anztdroid.voice.model.ResolvedVoiceModel
import com.anztdree.anztdroid.voice.model.SttProtocol
import com.anztdree.anztdroid.voice.model.VoiceCapability
import com.anztdree.anztdroid.voice.model.VoiceModelError
import com.anztdree.anztdroid.voice.ondevice.InstalledVoicePack
import com.anztdree.anztdroid.voice.ondevice.OnDeviceBackends
import com.anztdree.anztdroid.voice.ondevice.OnDeviceEngines
import com.anztdree.anztdroid.voice.ondevice.OnDeviceLanguage
import com.anztdree.anztdroid.voice.ondevice.OnDeviceSttException
import com.anztdree.anztdroid.voice.ondevice.OnDeviceTimeout
import com.anztdree.anztdroid.voice.ondevice.VoicePackCatalog
import com.anztdree.anztdroid.voice.ondevice.VoicePackEntry
import com.anztdree.anztdroid.voice.ondevice.VoicePackStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/**
 *
 */
class OnDeviceSttAdapter(
    private val catalog: () -> VoicePackCatalog,
    private val store: VoicePackStore,
    private val engines: OnDeviceEngines,
    private val backends: OnDeviceBackends,
    private val budgetMs: (samples: Int) -> Long = { OnDeviceTimeout.budgetMs(it) },
) : SttAdapter {
    override val protocol = SttProtocol.OnDevice

    override fun spec(model: ResolvedVoiceModel): SpeechEngineSpec {
        val packId = packId(model)
        val entry = entry(packId)
        if (backends.find(entry.backend)?.abiSupported() != true) {
            throw VoiceModelError.Unsupported(VoiceCapability.STT, protocol.name)
        }
        installed(entry)
        return SpeechEngineSpec.OnDevice(packId)
    }

    override fun start(context: Context, model: ResolvedVoiceModel, language: String?, hooks: SttHooks): SpeechSession {
        spec(model)
        if (hooks.recorder != null) return FailedSession(SpeechFailure.Unavailable(SpeechEngineSpec.Why.OnDeviceUnsupported))
        prewarm(model)
        val transcribe = utterance(context, model, languageTag(context, language))
        return categorizedSession { ProviderSpeech(PcmRecorder(), transcribe, timeoutMs = Long.MAX_VALUE) }
    }

    override fun prewarm(model: ResolvedVoiceModel) {
        val pack = runCatching { installed(entry(packId(model))) }.getOrNull() ?: return
        engines.prewarm(pack)
    }

    override fun utterance(context: Context, model: ResolvedVoiceModel, language: String?): UtteranceTranscribe {
        val packId = packId(model)
        return { wav ->
            val entry = entry(packId)
            val pack = installed(entry)
            try {
                val pcm = Wav.decode(wav)
                val code = OnDeviceLanguage.pick(language, entry.languages)
                val engine = engines.engine(pack)
                val budget = budgetMs(pcm.size)
                withTimeoutOrNull(budget) { engine.transcribe(pcm, code) }
                    ?: throw VoiceModelError.OnDeviceFailed("On-device recognition took longer than $budget ms")
            } catch (e: OnDeviceSttException) {
                throw mapped(e, entry)
            } catch (e: VoiceModelError) {
                throw e
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
                throw VoiceModelError.OnDeviceFailed("On-device recognition was cancelled", e)
            } catch (e: Exception) {
                throw VoiceModelError.OnDeviceFailed("On-device recognition failed: ${e.message}", e)
            }
        }
    }

    /**
     */
    private fun mapped(error: OnDeviceSttException, entry: VoicePackEntry): VoiceModelError =
        if (error.kind == OnDeviceSttException.Kind.Missing && store.installedAny(entry) != null) {
            VoiceModelError.OnDeviceFailed(error.message ?: "On-device model was released", error)
        } else {
            VoiceModelError.from(error, entry.id)
        }

    private fun packId(model: ResolvedVoiceModel): String =
        model.sttBinding(protocol).endpoint.ifBlank { model.model.id }

    private fun entry(packId: String): VoicePackEntry {
        val packs = try {
            catalog()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw VoiceModelError.OnDeviceFailed("Voice pack catalog is unavailable", e)
        }
        return packs.entry(packId) ?: throw VoiceModelError.PackMissing(packId)
    }

    private fun installed(entry: VoicePackEntry): InstalledVoicePack =
        store.installedAny(entry) ?: throw VoiceModelError.PackMissing(entry.id)
}
