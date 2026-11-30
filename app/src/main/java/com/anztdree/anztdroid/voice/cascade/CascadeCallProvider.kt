package com.anztdree.anztdroid.voice.cascade

import com.anztdree.anztdroid.calls.CallRealtimeProvider
import com.anztdree.anztdroid.calls.CallRealtimeSession
import com.anztdree.anztdroid.calls.CallVoiceProfile
import com.anztdree.anztdroid.calls.VolcRealtimeCredentials
import com.anztdree.anztdroid.calls.VolcRealtimeProtocol
import com.anztdree.anztdroid.core.frontdesk.DeskBackground
import com.anztdree.anztdroid.core.frontdesk.LlmBrain
import com.anztdree.anztdroid.core.model.usage.ConversationMeter
import com.anztdree.anztdroid.voice.model.VoiceModelError
import kotlinx.serialization.json.JsonObject

/**
 * A standard call behind the realtime provider seam. The phone call's prompt becomes the thinking model's
 * instructions, and its keypad and ask-the-owner tools are offered as functions; credentials come from the voice models themselves.
 */
class CascadeCallProvider(
    private val engine: CascadeEngine,
    private val use: CallUse,
    private val language: String? = null,
    /** 电话前台的尾随附注(这通电话所属任务的状态),每次调模型前取一次;没有所属任务时为 null。 */
    private val background: DeskBackground? = null,
    private val meter: ConversationMeter? = null,
) : CallRealtimeProvider {
    override fun validate(profile: CallVoiceProfile, systemPrompt: String, enablePhoneDtmf: Boolean) {
        engine.blocker(use)?.let { throw VoiceModelError.IncompleteConfig("Standard call is not ready: $it") }
    }

    override suspend fun connect(
        profile: CallVoiceProfile,
        credentials: VolcRealtimeCredentials,
        systemPrompt: String,
        enablePhoneDtmf: Boolean,
        languageTag: String?,
    ): CallRealtimeSession {
        // 运营商电话:拨号键 + 电话前台(只有请示主人)
        val tools = if (enablePhoneDtmf) VolcRealtimeProtocol.phoneCallTools(languageTag).map { LlmBrain.toolSpec(it as JsonObject) } else emptyList()
        return engine.open(use, systemPrompt, tools, language, background = background, meter = meter)
    }
}
