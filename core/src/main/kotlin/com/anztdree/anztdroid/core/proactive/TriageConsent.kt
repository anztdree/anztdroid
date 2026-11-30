package com.anztdree.anztdroid.core.proactive

import com.anztdree.anztdroid.core.model.ChatModel

data class TriageTarget(val providerId: String, val providerName: String, val model: String)

/**
 */
enum class ProactiveCall(val long: Boolean) {
    Triage(false), Learn(false), Notes(true), Day(true), Span(true),
}

class TargetedModel(val target: TriageTarget, val model: ChatModel)

data class TriageConsent(val providerId: String, val model: String) {
    fun covers(target: TriageTarget?): Boolean = target != null && target.providerId == providerId && target.model == model

    companion object {
        fun of(target: TriageTarget) = TriageConsent(target.providerId, target.model)

        /**
         */
        fun afterSwitch(on: Boolean, confirmed: TriageTarget?, current: TriageConsent?): TriageConsent? = when {
            !on -> null
            confirmed != null -> of(confirmed)
            else -> current
        }
    }
}

enum class TriageGate {
    Off,
    NoModel,
    NeedsConsent,
    Ready;

    companion object {
        fun of(on: Boolean, consent: TriageConsent?, target: TriageTarget?): TriageGate = when {
            !on -> Off
            target == null -> NoModel
            consent?.covers(target) != true -> NeedsConsent
            else -> Ready
        }
    }
}
