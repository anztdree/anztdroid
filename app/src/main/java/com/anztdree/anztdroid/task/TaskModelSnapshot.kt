package com.anztdree.anztdroid.task

import com.anztdree.anztdroid.core.model.ChatModel
import com.anztdree.anztdroid.core.model.ModelRole
import com.anztdree.anztdroid.core.model.ModelSession
import com.anztdree.anztdroid.settings.ModelChoice
import com.anztdree.anztdroid.settings.Provider
import com.anztdree.anztdroid.settings.ProviderStore
import com.anztdree.anztdroid.settings.effectiveRoles
import com.anztdree.anztdroid.settings.lightFallbackChain
import com.anztdree.anztdroid.settings.mainFallbackChain
import com.anztdree.anztdroid.settings.mainProviderId
import com.anztdree.anztdroid.settings.modelFor
import com.anztdree.anztdroid.settings.untestedMainProvider
import com.anztdree.anztdroid.settings.usableMainChoice
import com.anztdree.anztdroid.settings.visionFallbackChain

/** 一次任务不可变的模型路由；任务开始后设置或对话覆盖再变也不会改这份实例。 */
data class TaskModelSnapshot(
    val main: ChatModel?,
    val light: ChatModel?,
    val vision: ChatModel?,
    val mainFallbacks: List<ChatModel> = emptyList(),
    val mainProviderIds: List<String?> = emptyList(),
    val lightFallbacks: List<ChatModel> = emptyList(),
    val visionFallbacks: List<ChatModel> = emptyList(),
    val retestProvider: Provider? = null,
    val routeLightSeparately: Boolean = true,
    val conversationChoice: ModelChoice? = null,
) {
    companion object {
        /** 在同一个 ProviderStore 锁内解析一次完整路由，避免设置写入拼出半新半旧的快照。 */
        fun capture(
            store: ProviderStore,
            session: ModelSession,
            mainOverride: ModelChoice? = null,
            mainEffort: String? = null,
        ): TaskModelSnapshot =
            synchronized(store) {
                val choices = store.effectiveRoles(mainOverride, mainEffort)
                val (mainFallbacks, fallbackProviders) = store.mainFallbackChain(session, mainOverride, mainEffort)
                TaskModelSnapshot(
                    main = store.modelFor(ModelRole.Main, session, mainOverride, mainEffort),
                    light = store.modelFor(ModelRole.Light, session, mainOverride, mainEffort),
                    vision = store.modelFor(ModelRole.Vision, session, mainOverride, mainEffort),
                    mainFallbacks = mainFallbacks.toList(),
                    mainProviderIds = (listOf(store.mainProviderId(mainOverride)) + fallbackProviders).toList(),
                    lightFallbacks = store.lightFallbackChain(session, mainOverride, mainEffort).toList(),
                    visionFallbacks = store.visionFallbackChain(session, mainOverride, mainEffort).toList(),
                    retestProvider = store.untestedMainProvider(mainOverride),
                    routeLightSeparately = !choices.sameModel(ModelRole.Main, ModelRole.Light),
                    conversationChoice = store.usableMainChoice(mainOverride),
                )
            }
    }
}
