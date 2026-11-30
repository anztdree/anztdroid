package com.anztdree.anztdroid.task

import android.content.Context
import com.anztdree.anztdroid.core.model.decision.DecisionModel
import com.anztdree.anztdroid.core.model.ChatModel
import com.anztdree.anztdroid.core.model.ModelRole
import com.anztdree.anztdroid.core.model.ModelSession
import com.anztdree.anztdroid.settings.DecisionSettings
import com.anztdree.anztdroid.settings.ModelChoice
import com.anztdree.anztdroid.settings.ProviderStore
import com.anztdree.anztdroid.settings.lightFallbackChain
import com.anztdree.anztdroid.settings.modelFor
import com.anztdree.anztdroid.settings.visionFallbackChain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

/**
 */
class TaskEnvironment {
    val agentDisplayId = MutableStateFlow(-1)
    val agentAppShown = MutableStateFlow(false)
    val webScreenOpen = MutableStateFlow(false)
    val previewOpen: Flow<Boolean> = combine(agentAppShown, webScreenOpen) { app, web -> app || web }


    @Volatile var modelFactory: (Context, ModelSession) -> ChatModel? = defaultModelFactory
    @Volatile var lightModelFactory: (Context, ModelSession) -> ChatModel? = defaultLightModelFactory
    @Volatile var visionModelFactory: (Context, ModelSession) -> ChatModel? = defaultVisionModelFactory
    @Volatile var visionFallbackFactory: (Context, ModelSession) -> List<ChatModel> = defaultVisionFallbackFactory
    @Volatile var lightFallbackFactory: (Context, ModelSession) -> List<ChatModel> = defaultLightFallbackFactory
    @Volatile var decisionModelFactory: (Context) -> DecisionModel? = defaultDecisionModelFactory

    fun decisionModel(context: Context): DecisionModel? =
        if (modelFactory !== defaultModelFactory && decisionModelFactory === defaultDecisionModelFactory) null
        else decisionModelFactory(context)

    /**
     */
    fun modelSnapshot(
        context: Context,
        session: ModelSession,
        mainOverride: ModelChoice? = null,
        mainEffort: String? = null,
    ): TaskModelSnapshot {
        if (modelFactory !== defaultModelFactory) {
            return TaskModelSnapshot(
                main = modelFactory(context, session),
                light = if (lightModelFactory !== defaultLightModelFactory) lightModelFactory(context, session) else null,
                vision = if (visionModelFactory !== defaultVisionModelFactory) visionModelFactory(context, session) else null,
                lightFallbacks = if (lightFallbackFactory !== defaultLightFallbackFactory) lightFallbackFactory(context, session).toList() else emptyList(),
                visionFallbacks = if (visionFallbackFactory !== defaultVisionFallbackFactory) visionFallbackFactory(context, session).toList() else emptyList(),
                routeLightSeparately = true,
                conversationChoice = mainOverride,
            )
        }
        val captured = TaskModelSnapshot.capture(ProviderStore.get(context), session, mainOverride, mainEffort)
        return captured.copy(
            light = if (lightModelFactory !== defaultLightModelFactory) lightModelFactory(context, session) else captured.light,
            vision = if (visionModelFactory !== defaultVisionModelFactory) visionModelFactory(context, session) else captured.vision,
            lightFallbacks = if (lightFallbackFactory !== defaultLightFallbackFactory) lightFallbackFactory(context, session).toList() else captured.lightFallbacks,
            visionFallbacks = if (visionFallbackFactory !== defaultVisionFallbackFactory) visionFallbackFactory(context, session).toList() else captured.visionFallbacks,
        )
    }

    val evalHooks = EvalHooks()

    interface Owner {
        val tasks: TaskEnvironment
    }

    companion object {
        val defaultModelFactory: (Context, ModelSession) -> ChatModel? = { c, s -> ProviderStore.get(c).modelFor(ModelRole.Main, s) }
        val defaultLightModelFactory: (Context, ModelSession) -> ChatModel? = { c, s -> ProviderStore.get(c).modelFor(ModelRole.Light, s) }
        val defaultVisionModelFactory: (Context, ModelSession) -> ChatModel? = { c, s -> ProviderStore.get(c).modelFor(ModelRole.Vision, s) }
        val defaultVisionFallbackFactory: (Context, ModelSession) -> List<ChatModel> = { c, s -> ProviderStore.get(c).visionFallbackChain(s) }
        val defaultLightFallbackFactory: (Context, ModelSession) -> List<ChatModel> = { c, s -> ProviderStore.get(c).lightFallbackChain(s) }
        val defaultDecisionModelFactory: (Context) -> DecisionModel? = { c -> DecisionSettings.get(c).createModel() }

        fun of(context: Context): TaskEnvironment = (context.applicationContext as Owner).tasks
    }
}
