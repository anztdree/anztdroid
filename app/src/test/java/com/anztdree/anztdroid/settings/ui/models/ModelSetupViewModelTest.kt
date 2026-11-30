package com.anztdree.anztdroid.settings.ui.models

import com.anztdree.anztdroid.core.model.ApiKeyText
import com.anztdree.anztdroid.core.model.Capabilities
import com.anztdree.anztdroid.core.model.ChatModel
import com.anztdree.anztdroid.core.model.ListFailure
import com.anztdree.anztdroid.core.model.ListedModel
import com.anztdree.anztdroid.core.model.Message
import com.anztdree.anztdroid.core.model.ModelError
import com.anztdree.anztdroid.core.model.ModelListResult
import com.anztdree.anztdroid.core.model.ModelReply
import com.anztdree.anztdroid.core.model.ModelRole
import com.anztdree.anztdroid.core.model.Part
import com.anztdree.anztdroid.core.model.StopReason
import com.anztdree.anztdroid.core.model.ToolSpec
import com.anztdree.anztdroid.i18n.ChineseTexts
import com.anztdree.anztdroid.i18n.tr
import com.anztdree.anztdroid.settings.AesGcmKeyCipher
import com.anztdree.anztdroid.settings.ClientSetup
import com.anztdree.anztdroid.settings.FeatureFlagsCapsuleTest.MemoryPrefs
import com.anztdree.anztdroid.settings.KeyCipher
import com.anztdree.anztdroid.settings.ProviderConfig
import com.anztdree.anztdroid.settings.ProviderPresets
import com.anztdree.anztdroid.settings.ProviderStore
import com.anztdree.anztdroid.settings.RoleChoice
import com.anztdree.anztdroid.settings.apiKey
import com.anztdree.anztdroid.settings.choose
import com.anztdree.anztdroid.settings.configFor
import com.anztdree.anztdroid.settings.connect
import com.anztdree.anztdroid.settings.markTyped
import com.anztdree.anztdroid.settings.markVerified
import com.anztdree.anztdroid.settings.providerKey
import com.anztdree.anztdroid.settings.rememberModels
import com.anztdree.anztdroid.settings.save
import com.anztdree.anztdroid.voice.SpeechChoice
import com.anztdree.anztdroid.voice.SpeechSettings
import com.anztdree.anztdroid.voice.model.MemoryVoiceCatalogBackend
import com.anztdree.anztdroid.voice.model.SttBinding
import com.anztdree.anztdroid.voice.model.SttProtocol
import com.anztdree.anztdroid.voice.model.SttSelection
import com.anztdree.anztdroid.voice.model.SttSelectionController
import com.anztdree.anztdroid.voice.model.VoiceAccount
import com.anztdree.anztdroid.voice.model.VoiceAccountManager
import com.anztdree.anztdroid.voice.model.VoiceCapability
import com.anztdree.anztdroid.voice.model.VoiceCatalogStore
import com.anztdree.anztdroid.voice.model.VoiceCredentialBackend
import com.anztdree.anztdroid.voice.model.VoiceCredentialStore
import com.anztdree.anztdroid.voice.model.VoiceModel
import com.anztdree.anztdroid.voice.model.VoiceModelRef
import com.anztdree.anztdroid.voice.model.VoiceService
import com.anztdree.anztdroid.voice.model.voiceTestEnvironment
import javax.crypto.KeyGenerator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class ModelSetupViewModelTest {
    @get:Rule val texts = ChineseTexts()

    @get:Rule val tmp = TemporaryFolder()

    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val listing = mutableMapOf<String, ModelListResult>()
    private val listCalls = mutableListOf<Triple<ProviderConfig.Kind, String, String?>>()
    private val listHeaders = mutableListOf<Map<String, String>>()
    private var listBoom: Throwable? = null
    private var ids = 0

    private fun store() = ProviderStore(
        tmp.root, AesGcmKeyCipher { key },
        newId = { "id${++ids}" },
        userAgent = "anztdroid/1.2.3",
        modelFactory = { cfg, _, _, setup -> built += cfg.model to setup; Fake(cfg.capabilities) { reply() } },
        modelLister = { kind, url, apiKey, headers ->
            listBoom?.let { throw it }
            listCalls += Triple(kind, url, apiKey)
            listHeaders += headers
            listing[url] ?: ModelListResult.Ok(emptyList())
        },
    )

    private val built = mutableListOf<Pair<String, ClientSetup>>()
    private var reply: suspend () -> ModelReply = { ModelReply(listOf(Part.ToolCall("c1", "get_time", "{}")), StopReason.ToolUse, null) }
    private val probes = mutableListOf<Triple<String, List<Message>, List<ToolSpec>>>()

    private inner class Fake(override val capabilities: Capabilities, private val answer: suspend () -> ModelReply) : ChatModel {
        override suspend fun complete(system: String, messages: List<Message>, tools: List<ToolSpec>): ModelReply {
            probes += Triple(system, messages, tools)
            return answer()
        }
    }

    private fun TestScope.vm(s: ProviderStore = store()) =
        ModelSetupViewModel(s, backgroundScope, io = StandardTestDispatcher(testScheduler))

    private val deepseekUrl = "https://api.deepseek.com"
    private val qwenUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1"
    private val deepseek = ModelListResult.Ok(
        listOf(ListedModel("deepseek-chat"), ListedModel("deepseek-reasoner"), ListedModel("deepseek-coder", toolCalls = false)),
    )

    @Test fun migratedSpeechSelectionWritesCatalogWithoutLegacyDetection() = runTest {
        val catalog = VoiceCatalogStore(MemoryVoiceCatalogBackend(), migrated = true)
        catalog.upsertService(VoiceService("provider:p1", "Provider", VoiceAccount.ExistingProvider("p1")))
        catalog.upsertModel(VoiceModel("provider:p1", "whisper-1", "Whisper", stt = SttBinding(SttProtocol.AudioTranscriptions)))
        val ref = VoiceModelRef("provider:p1", "whisper-1", VoiceCapability.STT)
        val controller = voiceTestEnvironment(catalog).stt
        val legacy = SpeechSettings(MemoryPrefs())
        val vm = ModelSetupViewModel(
            store(), backgroundScope, io = StandardTestDispatcher(testScheduler), speech = legacy, stt = controller,
        )
        var picked = 0

        vm.pickSpeechModel("p1", "whisper-1") { picked++ }
        runCurrent()

        assertEquals(SttSelection.Model(ref), controller.current())
        assertEquals(SpeechChoice.Auto, legacy.choice.value)
        assertEquals(1, picked)
        vm.pickSttModel(ref) { picked++ }
        runCurrent()
        assertEquals(2, picked)
        legacy.noteSystemSilent()
        legacy.noteSystemSilent()
        assertTrue(legacy.systemSilent.value)
        vm.pickSpeech(SpeechChoice.System)
        runCurrent()
        assertEquals(SttSelection.Model(SttSelectionController.SYSTEM_STT_REF), controller.current())
        assertEquals(SpeechChoice.Auto, legacy.choice.value)
        assertFalse(legacy.systemSilent.value)
    }

    @Test fun modelNamesDoNotRestrictExplicitRoleChangesAndOnlyMainIsProbed() = runTest {
        val store = store()
        val id = "fishaudio/drama-3-int4"
        val provider = store.connect("Speech", ProviderConfig.Kind.OpenAiCompat, "https://tts.test/v1", null, listOf(ListedModel(id)))
        val vm = vm(store)
        for (role in listOf(ModelRole.Vision, ModelRole.Light, ModelRole.Main)) {
            vm.pick(role, provider.id, id)
            runCurrent()
            assertEquals(id, store.configFor(role)?.model)
        }
        assertEquals("只有主模型试调用", listOf(id), built.map { it.first })
        assertEquals(setOf(id), store.provider(provider.id)?.verifiedModels)
    }

    @Test fun failedMainProbeKeepsThePreviousMain() = runTest {
        val store = store()
        val p = store.connect("Relay", ProviderConfig.Kind.OpenAiCompat, "https://relay.test/v1", "k", listOf(ListedModel("a"), ListedModel("b")))
        assertTrue(store.use(ModelRole.Main, p.id, "a", ProviderPresets.custom.capabilities))
        val vm = vm(store)
        reply = { ModelReply(listOf(Part.Text("hi")), StopReason.EndTurn, null) }
        var picked = 0
        vm.pick(ModelRole.Main, p.id, "b") { picked++ }
        assertEquals(ListState.Running, vm.state.value.manualPick[p.id])
        runCurrent()
        assertEquals(0, picked)
        assertEquals("a", store.configFor(ModelRole.Main)?.model)
        assertEquals(ListState.Failed(tr(com.anztdree.anztdroid.R.string.model_probe_no_tools_pick, "b")), vm.state.value.manualPick[p.id])
        reply = { throw ModelError.ModelNotFound("b") }
        vm.pick(ModelRole.Main, p.id, "b"); runCurrent()
        assertEquals("a", store.configFor(ModelRole.Main)?.model)
        assertTrue((vm.state.value.manualPick[p.id] as ListState.Failed).message.contains("「b」"))
        assertTrue(store.provider(p.id)!!.verifiedModels.isEmpty())
        assertEquals(listOf("b", "b"), built.map { it.first })
        vm.pick(ModelRole.Light, p.id, "b"); runCurrent()
        assertEquals("b", store.configFor(ModelRole.Light)?.model)
        assertEquals("轻量不试调用", 2, built.size)
    }

    @Test fun typedLightModelWithFailingProbeKeepsThePreviousLight() = runTest {
        val store = store()
        val p = store.connect("Relay", ProviderConfig.Kind.OpenAiCompat, "https://relay.test/v1", "k", listOf(ListedModel("a"), ListedModel("b")))
        assertTrue(store.use(ModelRole.Light, p.id, "a", ProviderPresets.custom.capabilities))
        val vm = vm(store)
        reply = { throw ModelError.ModelNotFound("typo") }
        var picked = 0
        vm.pickManual(ModelRole.Light, p.id, " typo ") { picked++ }
        assertEquals(ListState.Running, vm.state.value.manualPick[p.id])
        runCurrent()
        assertEquals(0, picked)
        assertEquals("a", store.configFor(ModelRole.Light)?.model)
        assertTrue((vm.state.value.manualPick[p.id] as ListState.Failed).message.contains("「typo」"))
        reply = { ModelReply(listOf(Part.Text("hi")), StopReason.EndTurn, null) }
        vm.pickManual(ModelRole.Light, p.id, "typo2"); runCurrent()
        assertEquals(ListState.Failed(tr(com.anztdree.anztdroid.R.string.model_probe_no_tools_pick, "typo2")), vm.state.value.manualPick[p.id])
        assertEquals("a", store.configFor(ModelRole.Light)?.model)
        assertTrue(store.provider(p.id)!!.typedModels.isEmpty())
        vm.pick(ModelRole.Light, p.id, "b"); runCurrent()
        assertEquals("b", store.configFor(ModelRole.Light)?.model)
        assertEquals("列表里选的轻量不试调用", listOf("typo", "typo2"), built.map { it.first })
    }

    @Test fun typedVisionModelThatOnlyRepliesIsAccepted() = runTest {
        val store = store()
        val p = store.connect("Relay", ProviderConfig.Kind.OpenAiCompat, "https://relay.test/v1", "k", listOf(ListedModel("a")))
        val vm = vm(store)
        reply = { ModelReply(listOf(Part.Text("hi")), StopReason.EndTurn, null) }
        var picked = 0
        vm.pickManual(ModelRole.Vision, p.id, "vl-typed") { picked++ }
        runCurrent()
        assertEquals(1, picked)
        assertNull(vm.state.value.manualPick[p.id])
        assertEquals("vl-typed", store.configFor(ModelRole.Vision)?.model)
        assertEquals(setOf("vl-typed"), store.provider(p.id)?.typedModels)
        assertEquals(setOf("vl-typed"), store.provider(p.id)?.verifiedModels)
        assertEquals(listOf("vl-typed"), built.map { it.first })
    }

    @Test fun typedFallbackProbesOnce() = runTest {
        val store = store()
        val p = store.connect("Relay", ProviderConfig.Kind.OpenAiCompat, "https://relay.test/v1", "k", listOf(ListedModel("a"), ListedModel("b")))
        assertTrue(store.use(ModelRole.Main, p.id, "a", ProviderPresets.custom.capabilities))
        val vm = vm(store)
        var picked = 0
        vm.pickFallbackManual(ModelRole.Main, 0, p.id, "backup-typed") { picked++ }
        runCurrent()
        assertEquals(1, picked)
        assertEquals(listOf("backup-typed"), store.list().filter { it.id in store.roles.value.mainFallbacks }.map { it.model })
        assertEquals(setOf("backup-typed"), store.provider(p.id)?.typedModels)
        assertEquals(listOf("backup-typed"), built.map { it.first })
        reply = { throw ModelError.ModelNotFound("nope") }
        vm.pickFallbackManual(ModelRole.Light, 0, p.id, "nope"); runCurrent()
        assertTrue(vm.state.value.manualPick[p.id] is ListState.Failed)
        assertTrue(store.roles.value.lightFallbacks.isEmpty())
        vm.pickFallback(ModelRole.Light, 0, p.id, "b"); runCurrent()
        assertEquals(1, store.roles.value.lightFallbacks.size)
        assertEquals("列表里选的备援不试调用", listOf("backup-typed", "nope"), built.map { it.first })
    }

    @Test fun typedLightViaUseAsIsProbedButListedLightIsNot() = runTest {
        val store = store()
        val p = store.connect("Relay", ProviderConfig.Kind.OpenAiCompat, "https://relay.test/v1", "k", listOf(ListedModel("a"), ListedModel("b")))
        assertTrue(store.use(ModelRole.Light, p.id, "a", ProviderPresets.custom.capabilities))
        val vm = vm(store)
        reply = { throw ModelError.ModelNotFound("typo") }
        var done = 0
        vm.useFromProvider(ModelRole.Light, p.id, "typo") { done++ }
        runCurrent()
        assertEquals(0, done)
        assertTrue(vm.state.value.manualPick[p.id] is ListState.Failed)
        assertEquals("a", store.configFor(ModelRole.Light)?.model)
        assertEquals(listOf("typo"), built.map { it.first })
        vm.useFromProvider(ModelRole.Light, p.id, "b") { done++ }
        runCurrent()
        assertEquals(1, done)
        assertEquals("b", store.configFor(ModelRole.Light)?.model)
        assertEquals("列表里的不试调用", 1, built.size)
    }

    @Test fun mainFallbackFromAnUntestedProviderIsProbed() = runTest {
        val store = store()
        val listed = store.connect("Relay", ProviderConfig.Kind.OpenAiCompat, "https://relay.test/v1", "k", listOf(ListedModel("a"), ListedModel("b")))
        assertTrue(store.use(ModelRole.Main, listed.id, "a", ProviderPresets.custom.capabilities))
        val untested = store.connect("Local", ProviderConfig.Kind.OpenAiCompat, "http://127.0.0.1:8000/v1", null, emptyList(), untested = true)
        store.markTyped(untested.id, "local-m")
        assertTrue(store.provider(untested.id)!!.savedUntested)
        val vm = vm(store)
        vm.pickFallback(ModelRole.Main, 0, listed.id, "b"); runCurrent()
        assertTrue("列表里、测过的那家不试", built.isEmpty())
        vm.clearFallback(ModelRole.Main, 0); runCurrent()
        reply = { throw ModelError.ModelNotFound("local-m") }
        vm.pickFallback(ModelRole.Main, 0, untested.id, "local-m"); runCurrent()
        assertTrue(vm.state.value.manualPick[untested.id] is ListState.Failed)
        assertTrue(store.roles.value.mainFallbacks.isEmpty())
        assertEquals(listOf("local-m"), built.map { it.first })
        reply = { ModelReply(listOf(Part.ToolCall("c1", "get_time", "{}")), StopReason.ToolUse, null) }
        vm.pickFallback(ModelRole.Main, 0, untested.id, "local-m"); runCurrent()
        assertEquals(listOf("local-m"), store.list().filter { it.id in store.roles.value.mainFallbacks }.map { it.model })
        vm.pickFallback(ModelRole.Vision, 0, untested.id, "local-m"); runCurrent()
        assertEquals("看图备援不试", 2, built.size)
    }

    @Test fun useFromProviderProbesMainFirst() = runTest {
        val store = store()
        val p = store.connect("Relay", ProviderConfig.Kind.OpenAiCompat, "https://relay.test/v1", "k", listOf(ListedModel("xxx-tts-proxy")))
        assertTrue(store.use(ModelRole.Main, p.id, "old-main", ProviderPresets.custom.capabilities))
        val vm = vm(store)
        runCurrent()
        reply = { throw ModelError.ModelNotFound("xxx-tts-proxy") }
        var done = 0
        vm.useFromProvider(ModelRole.Main, p.id, "xxx-tts-proxy") { done++ }
        runCurrent()
        assertEquals(0, done)
        assertTrue(vm.state.value.manualPick[p.id] is ListState.Failed)
        assertEquals("old-main", store.configFor(ModelRole.Main)?.model)
        reply = { ModelReply(listOf(Part.ToolCall("c1", "get_time", "{}")), StopReason.ToolUse, null) }
        vm.useFromProvider(ModelRole.Main, p.id, "xxx-tts-proxy") { done++ }
        runCurrent()
        assertEquals(1, done)
        assertEquals("xxx-tts-proxy", store.configFor(ModelRole.Main)?.model)
        assertEquals(setOf("xxx-tts-proxy"), store.provider(p.id)?.verifiedModels)
        assertEquals(2, built.size)
    }

    private val localSpeechUrl = "http://192.168.2.231:8091/v1"

    @Test fun firstProviderProbesOnlyTheTypedModelBeforeMakingItMain() = runTest {
        val models = listOf(ListedModel("fishaudio/drama-3-int4"), ListedModel("vendor/model-123"))
        listing[localSpeechUrl] = ModelListResult.Ok(models)
        val store = store()
        val vm = vm(store)
        vm.selectPreset(ProviderPresets.custom.label)
        vm.setBaseUrl(localSpeechUrl)
        vm.setManual(true)
        vm.setModel("private-tts")
        vm.testAndSave()
        runCurrent()

        val p = store.providers.value.single()
        assertEquals(models, p.models)
        assertEquals(setOf("private-tts"), p.typedModels)
        assertEquals(setOf("private-tts"), p.verifiedModels)
        assertEquals(listOf("private-tts"), built.map { it.first })
        assertEquals("private-tts", store.configFor(ModelRole.Main)?.model)
        assertFalse(vm.state.value.showForm)
        assertNull(vm.state.value.probeNote)
    }

    @Test fun savingAnotherProviderOnlyListsModels() = runTest {
        val store = store()
        val first = store.connect("Relay", ProviderConfig.Kind.OpenAiCompat, "https://relay.test/v1", "k", listOf(ListedModel("a")))
        assertTrue(store.use(ModelRole.Main, first.id, "a", ProviderPresets.custom.capabilities))
        listing[deepseekUrl] = deepseek
        val vm = vm(store)
        vm.setApiKey("sk"); vm.testAndSave(); runCurrent()
        assertEquals(2, store.providers.value.size)
        assertEquals("a", store.configFor(ModelRole.Main)?.model)
        assertEquals(1, listCalls.size)
        assertTrue(built.isEmpty())
    }

    @Test fun settingsCatalogErrorsAreShownEvenWithAManualModel() = runTest {
        val store = store()
        val vm = vm(store)
        vm.selectPreset(ProviderPresets.custom.label)
        vm.setBaseUrl(localSpeechUrl)
        vm.setManual(true)
        vm.setModel("fishaudio/drama-3-int4")
        for (failure in listOf(ListFailure.Auth, ListFailure.Network)) {
            listing[localSpeechUrl] = ModelListResult.Failed(failure)
            vm.testAndSave()
            runCurrent()

            assertEquals(ListState.Failed(failure.text), vm.state.value.form.test)
            assertTrue(store.providers.value.isEmpty())
            assertTrue(built.isEmpty())
        }
    }

    @Test fun settingsWithNoCatalogCanSaveAManualModelWithoutTesting() = runTest {
        listing[localSpeechUrl] = ModelListResult.Failed(ListFailure.NotSupported)
        val store = store()
        val vm = vm(store)
        vm.selectPreset(ProviderPresets.custom.label)
        vm.setBaseUrl(localSpeechUrl)
        vm.testAndSave()
        runCurrent()
        assertTrue(vm.state.value.form.noList)
        vm.setModel("fishaudio/drama-3-int4")
        vm.testAndSave()
        runCurrent()
        assertTrue(store.providers.value.isEmpty())
        assertTrue(built.isEmpty())

        vm.saveWithoutTest()
        runCurrent()

        val p = store.providers.value.single()
        assertTrue(p.savedUntested)
        assertEquals(setOf("fishaudio/drama-3-int4"), p.typedModels)
        assertNull(store.roles.value.main)
        assertTrue(built.isEmpty())
    }

    @Test fun reconnectingSavesMixedCatalogWithoutProbing() = runTest {
        val models = listOf(
            ListedModel("fishaudio/drama-3-int4"),
            ListedModel("vendor/opaque-speech", unsupportedApis = listOf("/v1/audio/speech")),
            ListedModel("vendor/opaque-marked"),
            ListedModel("vendor/chat"),
        )
        listing[localSpeechUrl] = ModelListResult.Ok(models)
        val store = store()
        val p = store.connect("192.168.2.231", ProviderConfig.Kind.OpenAiCompat, localSpeechUrl, null, emptyList())
        val other = store.connect("Relay", ProviderConfig.Kind.OpenAiCompat, "https://relay.test/v1", "k", listOf(ListedModel("a")))
        assertTrue(store.use(ModelRole.Main, other.id, "a", ProviderPresets.custom.capabilities))
        val vm = vm(store)
        vm.selectPreset(ProviderPresets.custom.label)
        vm.setBaseUrl(localSpeechUrl)
        vm.testAndSave()
        runCurrent()

        assertTrue(built.isEmpty())
        assertEquals("a", store.configFor(ModelRole.Main)?.model)
        val saved = store.provider(p.id)!!
        assertEquals(models, saved.models)
    }

    @Test fun listedModelAnztdroidCannotCallIsProbedBeforeBecomingVisionOrLight() = runTest {
        val store = store()
        val p = store.connect(
            "Relay", ProviderConfig.Kind.OpenAiCompat, "https://relay.test/v1", "k",
            listOf(ListedModel("vendor/chat"), ListedModel("vendor/opaque-image", unsupportedApis = listOf("/v1/images/generations"))),
        )
        val vm = vm(store)
        reply = { throw ModelError.ModelNotFound("no chat endpoint") }
        var done = 0
        vm.useFromProvider(ModelRole.Vision, p.id, "vendor/opaque-image") { done++ }
        runCurrent()
        assertEquals("没通过不落", 0, done)
        assertTrue(vm.state.value.manualPick[p.id] is ListState.Failed)
        assertNull(store.configFor(ModelRole.Vision))
        assertEquals(listOf("vendor/opaque-image"), built.map { it.first })
    }

    @Test fun onboardingKeepsTheProviderWithoutAMainWhenTheCandidateFails() = runTest {
        val model = ListedModel("fishaudio/drama-3-int4")
        listing[localSpeechUrl] = ModelListResult.Ok(listOf(model, ListedModel("vendor/chat")))
        reply = { ModelReply(listOf(Part.Text("hi")), StopReason.EndTurn, null) }
        val store = store()
        val vm = vm(store)
        vm.selectPreset(ProviderPresets.custom.label)
        vm.setBaseUrl(localSpeechUrl)
        vm.testAndSave()
        runCurrent()

        val p = store.providers.value.single()
        assertEquals(2, p.models?.size)
        assertEquals("只试一个", 1, built.size)
        assertNull(store.roles.value.main)
        assertFalse(vm.state.value.canNext)
        assertFalse(vm.state.value.showForm)
        val tried = built.single().first
        assertEquals(
            tr(com.anztdree.anztdroid.R.string.model_saved_no_main, tr(com.anztdree.anztdroid.R.string.model_probe_no_tools_pick, tried)),
            vm.state.value.probeNote,
        )
        assertEquals(p.id, vm.state.value.pickToProbe)
        reply = { ModelReply(listOf(Part.ToolCall("c1", "get_time", "{}")), StopReason.ToolUse, null) }
        vm.pick(ModelRole.Main, p.id, "vendor/chat"); runCurrent()
        assertEquals("vendor/chat", store.configFor(ModelRole.Main)?.model)
        assertNull(vm.state.value.probeNote)
        assertNull(vm.state.value.pickToProbe)
        assertTrue(vm.state.value.canNext)
    }

    @Test fun onboardingSkipsATypedModelAnztdroidCannotCallAndProbesAChatModel() = runTest {
        val model = ListedModel("vendor/opaque-speech", unsupportedApis = listOf("/v1/audio/speech"))
        listing[localSpeechUrl] = ModelListResult.Ok(listOf(model, ListedModel("vendor/chat")))
        val store = store()
        val vm = vm(store)
        vm.selectPreset(ProviderPresets.custom.label)
        vm.setBaseUrl(localSpeechUrl)
        vm.setManual(true)
        vm.setModel(model.id)
        vm.testAndSave()
        runCurrent()

        assertEquals(listOf("vendor/chat"), built.map { it.first })
        assertEquals("vendor/chat", store.configFor(ModelRole.Main)?.model)
        assertEquals(setOf("vendor/chat"), store.providers.value.single().verifiedModels)
    }

    @Test fun testAndSaveProbesTheRecommendedModelForTheFirstMain() = runTest {
        listing[deepseekUrl] = deepseek
        val store = store()
        val vm = vm(store)
        runCurrent()
        assertTrue("还没有服务商时表单展开", vm.state.value.showForm)
        assertFalse(vm.state.value.form.canTest)
        assertFalse(vm.state.value.canNext)
        vm.setApiKey("sk-1")
        assertTrue(vm.state.value.form.canTest)
        vm.testAndSave()
        assertEquals(ListState.Running, vm.state.value.form.test)
        runCurrent()
        assertEquals(Triple(ProviderConfig.Kind.OpenAiCompat, deepseekUrl, "sk-1"), listCalls.single())
        val p = store.providers.value.single()
        assertEquals("DeepSeek", p.name)
        assertEquals(3, p.models?.size)
        assertEquals("sk-1", store.providerKey(p.id))
        assertEquals(listOf("deepseek-chat"), built.map { it.first })
        assertEquals("deepseek-chat", store.configFor(ModelRole.Main)?.model)
        assertEquals(1, store.list().size)
        val s = vm.state.value
        assertEquals(setOf("deepseek-chat"), s.providers.single().verifiedModels)
        assertFalse("保存后表单收起", s.showForm)
        assertEquals("", s.form.apiKey)
        assertEquals(ListState.Idle, s.form.test)
        assertNull(s.probeNote)
        assertTrue(s.canNext)
    }

    @Test fun failedTestShowsReasonAndSavesNothing() = runTest {
        listing[deepseekUrl] = ModelListResult.Failed(ListFailure.Auth)
        val store = store()
        val vm = vm(store)
        vm.setApiKey("bad"); vm.testAndSave(); runCurrent()
        assertEquals(ListState.Failed(ListFailure.Auth.text), vm.state.value.form.test)
        assertTrue(store.providers.value.isEmpty())
        assertTrue(store.list().isEmpty())
        assertFalse(vm.state.value.canNext)
        assertTrue(vm.state.value.showForm)
        vm.setApiKey("good")
        assertEquals(ListState.Idle, vm.state.value.form.test)
        assertEquals("good", vm.state.value.form.apiKey)
    }

    @Test fun providerSessionHeaderIsRememberedWhenListingWithoutAChatProbe() = runTest {
        val go = ProviderPresets.all.first { it.sessionHeader != null }
        listing[go.baseUrl] = ModelListResult.Ok(listOf(ListedModel("glm-x", toolCalls = true)))
        val store = store()
        val vm = vm(store)
        vm.selectPreset(go.label)
        vm.setApiKey("k")
        vm.testAndSave()
        runCurrent()

        assertEquals(go.sessionHeader, store.providers.value.single().sessionHeader)
        assertTrue(listHeaders.single()[go.sessionHeader].orEmpty().isNotEmpty())
        assertEquals(listOf("glm-x"), built.map { it.first })
    }

    @Test fun cloudflarePresetFullFlowFromAccountIdToSavedProvider() = runTest {
        val cf = ProviderPresets.all.first { it.label == "Cloudflare Workers AI" }
        val store = store()
        val vm = vm(store)

        vm.selectPreset(cf.label)
        var form = vm.state.value.form
        assertTrue(form.isCloudflare)
        assertFalse("Cloudflare 单独展示 Account ID 输入项", form.urlEditable)
        assertFalse(form.canTest)
        assertEquals(tr(com.anztdree.anztdroid.R.string.model_url_account_id), form.urlProblem)

        val actualUrl = "https://api.cloudflare.com/client/v4/accounts/my_acc_123/ai/v1"
        vm.setAccountId("my_acc_123")
        vm.setApiKey("cf_token_xyz")
        form = vm.state.value.form
        assertEquals("my_acc_123", form.accountId)
        assertEquals(actualUrl, form.baseUrl)
        assertNull(form.urlProblem)
        assertTrue(form.canTest)

        listing[actualUrl] = ModelListResult.Failed(ListFailure.NotSupported)
        vm.testAndSave(); runCurrent()

        form = vm.state.value.form
        assertTrue(form.noList)
        assertFalse("Requires model name to probe", form.canTest)

        vm.setModel("@cf/openai/gpt-oss-20b")
        assertTrue(vm.state.value.form.canTest)

        vm.saveWithoutTest(); runCurrent()
        assertFalse("保存后关闭表单", vm.state.value.showForm)
        val saved = store.providers.value.single()
        assertEquals("Cloudflare Workers AI (my_a…_123)", saved.name)
        assertEquals(actualUrl, saved.baseUrl)
        assertEquals(setOf("@cf/openai/gpt-oss-20b"), saved.typedModels)
        assertTrue(saved.verifiedModels.isEmpty())
        assertNull(store.roles.value.main)
        assertTrue(built.isEmpty())
    }

    @Test fun officialHostSuggestsThePreset() = runTest {
        val vm = vm()
        vm.selectPreset(ProviderPresets.custom.label)
        vm.setBaseUrl("https://models.example.com/v1")
        assertNull(vm.state.value.form.suggestedPreset)
        vm.setBaseUrl("https://generativelanguage.googleapis.com")
        vm.setApiKey("gk")
        val f = vm.state.value.form
        assertEquals("Gemini", f.suggestedPreset?.label)
        assertTrue(f.presetKindMismatch)
        assertEquals(
            "这是「Gemini」的官方地址，用它的预设更省事：地址和接口类型都已填好。接口类型也对不上：「Gemini」用的是 Gemini 接口，这里选的是 OpenAI 兼容。",
            ModelSetupCopy.presetSuggestion(f),
        )
        assertEquals(ProviderConfig.Kind.Gemini, f.exampleKind)
        vm.setBaseUrl("https://generativelanguage.googleapis.com/v1beta/openai")
        assertEquals("Gemini", vm.state.value.form.suggestedPreset?.label)
        assertFalse(vm.state.value.form.presetKindMismatch)
        vm.setKind(ProviderConfig.Kind.Gemini)
        vm.setBaseUrl("https://api.anthropic.com")
        assertEquals("Anthropic", vm.state.value.form.suggestedPreset?.label)
        assertTrue(vm.state.value.form.presetKindMismatch)
        vm.selectPreset("Anthropic")
        val after = vm.state.value.form
        assertEquals(ProviderConfig.Kind.Anthropic, after.kind)
        assertEquals("gk", after.apiKey)
        assertNull("选了预设就不再建议", after.suggestedPreset)
    }

    @Test fun manualMainIsProbedOnceAndUnlistedMainFallbackIsProbedToo() = runTest {
        val store = store()
        val provider = store.connect("Local", ProviderConfig.Kind.OpenAiCompat, "https://chat.test/v1", "", emptyList())
        val vm = vm(store)
        var picked = 0
        vm.pick(ModelRole.Main, provider.id, " qwen3 ") { picked++ }
        vm.pickFallback(ModelRole.Main, 0, provider.id, "ignored-while-running") { picked++ }
        runCurrent()
        vm.pickFallback(ModelRole.Main, 0, provider.id, "qwen-backup") { picked++ }
        runCurrent()

        assertEquals(2, picked)
        assertEquals("qwen3", store.configFor(ModelRole.Main)?.model)
        assertEquals(listOf("qwen-backup"), store.list().filter { it.id in store.roles.value.mainFallbacks }.map { it.model })
        assertEquals(setOf("qwen3", "qwen-backup"), store.provider(provider.id)?.typedModels)
        assertEquals(setOf("qwen3", "qwen-backup"), store.provider(provider.id)?.verifiedModels)
        assertEquals(listOf("qwen3", "qwen-backup"), built.map { it.first })
        assertEquals(2, probes.size)
    }

    @Test fun unverifiedManualModelsWarnUntilRetested() = runTest {
        val store = store()
        val p = store.connect("generativelanguage.googleapis.com", ProviderConfig.Kind.OpenAiCompat, "https://generativelanguage.googleapis.com", "k", emptyList())
        store.use(ModelRole.Main, p.id, "gemini", ProviderPresets.custom.capabilities)
        val vm = vm(store)
        runCurrent()
        assertEquals(listOf("gemini"), vm.state.value.unverified(vm.state.value.providers.single()))
        store.use(ModelRole.Light, p.id, "backup", ProviderPresets.custom.capabilities)
        runCurrent()
        reply = { throw ModelError.ModelNotFound("gemini") }
        vm.retestModel(p.id, "gemini"); runCurrent()
        assertEquals(
            ListState.Failed("模型「gemini」不存在。要填服务商文档里完整的模型 ID（例如 gemini-flash-latest）。"),
            vm.state.value.retest[p.id to "gemini"],
        )
        assertEquals(setOf("gemini", "backup"), vm.state.value.unverified(vm.state.value.providers.single()).toSet())
        reply = { ModelReply(listOf(Part.ToolCall("c1", "get_time", "{}")), StopReason.ToolUse, null) }
        vm.retestModel(p.id, "gemini"); runCurrent()
        assertNull(vm.state.value.retest[p.id to "gemini"])
        assertEquals(listOf("backup"), vm.state.value.unverified(vm.state.value.providers.single()))
        assertEquals(listOf("gemini", "gemini"), built.map { it.first })
        listing[deepseekUrl] = deepseek
        vm.openForm(); vm.selectPreset("DeepSeek"); vm.setApiKey("sk"); vm.testAndSave(); runCurrent()
        val ds = vm.state.value.providers.first { it.name == "DeepSeek" }
        vm.pick(ModelRole.Light, ds.id, "deepseek-coder"); runCurrent()
        assertEquals(emptyList<String>(), vm.state.value.unverified(vm.state.value.providers.first { it.name == "DeepSeek" }))
    }

    @Test fun plainHttpToARemoteHostWarnsButDoesNotBlock() = runTest {
        val vm = vm()
        vm.selectPreset(ProviderPresets.custom.label)
        vm.setBaseUrl("http://192.168.1.10:11434/v1")
        assertNull(vm.state.value.form.unencryptedWarning)
        vm.setBaseUrl("https://models.example.com/v1")
        assertNull(vm.state.value.form.unencryptedWarning)
        vm.setBaseUrl("http://models.example.com/v1")
        assertEquals("这个地址不加密，API Key 和对话内容可能被同一网络里的人看到。", vm.state.value.form.unencryptedWarning)
        vm.setApiKey("k")
        assertTrue(vm.state.value.form.canTest)
    }

    @Test fun addingTwoProvidersInARowKeepsTheFirstMain() = runTest {
        listing[deepseekUrl] = deepseek
        listing[qwenUrl] = ModelListResult.Ok(listOf(ListedModel("qwen-vl", vision = true), ListedModel("qwen-max")))
        val store = store()
        val vm = vm(store)
        vm.setApiKey("sk"); vm.testAndSave(); runCurrent()
        vm.pick(ModelRole.Main, store.providers.value.single().id, "deepseek-chat"); runCurrent()
        val main = store.roles.value.main
        vm.openForm()
        assertTrue(vm.state.value.showForm)
        vm.selectPreset("通义千问")
        vm.setApiKey("qk"); vm.testAndSave(); runCurrent()
        assertEquals(listOf("DeepSeek", "通义千问"), vm.state.value.providers.map { it.name })
        assertEquals(listOf("sk", "qk"), store.providers.value.map { store.providerKey(it.id) })
        assertEquals("第二家不改主模型", main, store.roles.value.main)
        assertEquals(1, store.list().size)
        assertFalse(vm.state.value.showForm)
    }

    @Test fun visionCanComeFromAnotherProvider() = runTest {
        listing[deepseekUrl] = deepseek
        listing[qwenUrl] = ModelListResult.Ok(listOf(ListedModel("qwen-max"), ListedModel("qwen-plain", toolCalls = false)))
        val store = store()
        val vm = vm(store)
        vm.setApiKey("sk"); vm.testAndSave(); runCurrent()
        vm.pick(ModelRole.Main, store.providers.value.single().id, "deepseek-chat"); runCurrent()
        vm.openForm(); vm.selectPreset("通义千问"); vm.setApiKey("qk"); vm.testAndSave(); runCurrent()
        val qwen = vm.state.value.providers.first { it.name == "通义千问" }
        assertEquals(listOf(3, 2), vm.state.value.providers.map { vm.state.value.options(it).size })
        vm.pick(ModelRole.Vision, qwen.id, "qwen-plain"); runCurrent()
        val vision = store.configFor(ModelRole.Vision)!!
        assertEquals("qwen-plain", vision.model)
        assertEquals(qwen.id, vision.providerId)
        assertTrue("选了看图就记看图", vision.capabilities.vision)
        assertEquals("qk", store.apiKey(vision.id))
        assertEquals("deepseek-chat", store.configFor(ModelRole.Main)?.model)
        assertTrue(vm.state.value.picked(ModelRole.Vision, qwen.id, "qwen-plain"))
        assertEquals(listOf(ModelRole.Vision), vm.state.value.rolesOf(qwen))
        vm.choose(ModelRole.Vision, RoleChoice.SameAsMain); runCurrent()
        assertEquals("deepseek-chat", store.configFor(ModelRole.Vision)?.model)
        assertFalse(vm.state.value.picked(ModelRole.Vision, qwen.id, "qwen-plain"))
        assertEquals(1, store.list().size)
        assertEquals(emptyList<ModelRole>(), vm.state.value.rolesOf(qwen))
        vm.choose(ModelRole.Vision, RoleChoice.Off); runCurrent()
        assertNull(store.configFor(ModelRole.Vision))
        assertEquals(RoleChoice.Off, vm.state.value.roles.vision)
    }

    @Test fun pickingMainMarksToolCallsAndSwitchesProvider() = runTest {
        listing[deepseekUrl] = deepseek
        val store = store()
        val vm = vm(store)
        vm.setApiKey("sk"); vm.testAndSave(); runCurrent()
        val p = store.providers.value.single()
        vm.pick(ModelRole.Main, p.id, "deepseek-coder"); runCurrent()
        val main = store.configFor(ModelRole.Main)!!
        assertEquals("deepseek-coder", main.model)
        assertTrue(main.capabilities.toolCalls)
        vm.pick(ModelRole.Main, p.id, "deepseek-chat"); runCurrent()
        assertEquals("deepseek-chat", store.configFor(ModelRole.Main)?.model)
        assertEquals("没人用的配置删掉", 1, store.list().size)
    }

    @Test fun nextNeedsAMainModel() = runTest {
        val store = store()
        val vm = vm(store)
        vm.selectPreset("自定义")
        vm.setBaseUrl("http://192.168.1.5:8000/v1")
        assertTrue("自定义的 OpenAI 兼容接口可以不填 Key", vm.state.value.form.canTest)
        listing["http://192.168.1.5:8000/v1"] = ModelListResult.Failed(ListFailure.NotSupported)
        vm.testAndSave(); runCurrent()
        assertTrue(store.providers.value.isEmpty())
        assertFalse(vm.state.value.canNext)
        vm.setModel("chatty"); vm.saveWithoutTest(); runCurrent()
        val p = store.providers.value.single()
        assertEquals("192.168.1.5", p.name)
        assertEquals(emptyList<ListedModel>(), p.models)
        assertFalse(vm.state.value.canNext)
        vm.pick(ModelRole.Main, p.id, " qwen3 "); runCurrent()
        assertEquals("qwen3", store.configFor(ModelRole.Main)?.model)
        assertTrue(vm.state.value.canNext)
        assertEquals(listOf("qwen3"), built.map { it.first })
        assertEquals(setOf("qwen3", "chatty"), vm.state.value.options(vm.state.value.providers.single()).map { it.id }.toSet())
    }

    @Test fun pickerListsProvidersWithoutRememberedListOnce() = runTest {
        val store = store()
        store.save(ProviderConfig("old", ProviderConfig.Kind.Anthropic, "https://api.anthropic.com", "claude-x",
            Capabilities(true, true, 200_000, false), "Anthropic"), "ak")
        store.choose(ModelRole.Main, RoleChoice.Model("old"))
        listing["https://api.anthropic.com"] = ModelListResult.Ok(listOf(ListedModel("claude-x"), ListedModel("claude-y")))
        val vm = vm(store)
        runCurrent()
        val p = vm.state.value.providers.single()
        assertNull(p.models)
        assertEquals(listOf("claude-x"), vm.state.value.options(p).map { it.id })
        vm.ensureListed(); runCurrent()
        vm.ensureListed(); runCurrent()
        assertEquals(1, listCalls.size)
        assertEquals("ak", listCalls.single().third)
        assertEquals(listOf("claude-x", "claude-y"), vm.state.value.options(vm.state.value.providers.single()).map { it.id })
        assertTrue("已有的配置保留它的能力", vm.state.value.options(vm.state.value.providers.single()).first().capabilities.vision)
    }

    @Test fun refreshFailureIsShownAndRemovingProviderDropsItsRoles() = runTest {
        listing[deepseekUrl] = deepseek
        val store = store()
        val vm = vm(store)
        vm.setApiKey("sk"); vm.testAndSave(); runCurrent()
        val p = store.providers.value.single()
        listing[deepseekUrl] = ModelListResult.Failed(ListFailure.Network)
        vm.refresh(p.id); runCurrent()
        assertEquals(ListState.Failed(ListFailure.Network.text), vm.state.value.listing[p.id])
        assertEquals("失败时保留原来的列表", 3, store.providers.value.single().models?.size)
        vm.changeKey(p.id, "sk2"); runCurrent()
        assertEquals("sk2", store.providerKey(p.id))
        vm.removeProvider(p.id); runCurrent()
        assertTrue(store.providers.value.isEmpty())
        assertTrue(store.list().isEmpty())
        assertEquals(com.anztdree.anztdroid.settings.RoleChoices(), store.roles.value)
        assertFalse(vm.state.value.canNext)
        assertTrue(vm.state.value.showForm)
    }

    @Test fun copyTagsMarkGuessedCapabilities() {
        val o = com.anztdree.anztdroid.settings.ModelOptions.merge(
            listOf(ListedModel("a"), ListedModel("b", toolCalls = true, contextTokens = 64_000), ListedModel("c", toolCalls = false)),
            Capabilities(true, false, 64_000, false),
        )
        assertEquals(listOf("工具调用 · 未确认" to false), ModelSetupCopy.tags(o[0]))
        assertEquals(listOf("工具调用" to true, "64K" to false), ModelSetupCopy.tags(o[1]))
        assertEquals(listOf("不支持工具调用" to false), ModelSetupCopy.tags(o[2]))
    }

    @Test fun customProviderUsesTheGivenNameOrFallsBackToTheHost() = runTest {
        val url = "https://relay.example.com/v1"
        listing[url] = ModelListResult.Ok(listOf(ListedModel("m1")))
        val store = store()
        val vm = vm(store)
        vm.selectPreset(ProviderPresets.custom.label); vm.setBaseUrl(url); vm.setApiKey("k1")
        assertEquals("relay.example.com", vm.state.value.form.defaultName)
        vm.setName("  我的中转  ")
        vm.testAndSave(); runCurrent()
        assertEquals(listOf("我的中转"), store.providers.value.map { it.name })
        assertEquals("", vm.state.value.form.name)

        vm.openForm()
        vm.selectPreset(ProviderPresets.custom.label); vm.setBaseUrl(url); vm.setApiKey("k2"); vm.setName("   ")
        vm.testAndSave(); runCurrent()
        val names = store.providers.value.map { it.name }
        assertEquals(listOf("我的中转", "relay.example.com"), names)
        assertEquals(listOf("k1", "k2"), store.providers.value.map { store.providerKey(it.id) })
    }

    @Test fun customNameIsCappedAndOnlyAppliesToCustom() = runTest {
        val vm = vm()
        vm.selectPreset(ProviderPresets.custom.label)
        vm.setName("名".repeat(ModelSetupViewModel.MAX_NAME + 8))
        assertEquals(ModelSetupViewModel.MAX_NAME, vm.state.value.form.name.length)
        vm.setName("😀".repeat(ModelSetupViewModel.MAX_NAME + 3))
        val capped = vm.state.value.form.name
        assertEquals(ModelSetupViewModel.MAX_NAME, capped.codePointCount(0, capped.length))
        assertEquals("😀".repeat(ModelSetupViewModel.MAX_NAME), capped)
        vm.setBaseUrl(deepseekUrl)
        assertEquals("DeepSeek", vm.state.value.form.defaultName)
        vm.selectPreset("DeepSeek")
        assertEquals("", vm.state.value.form.name)
        assertEquals("DeepSeek", vm.state.value.form.copy(name = "别的名字").providerName)
    }

    @Test fun listErrorShowsTheReasonAndOpensTheModelField() = runTest {
        for ((i, failure) in listOf(ListFailure.Auth, ListFailure.Server, ListFailure.BadResponse).withIndex()) {
            val url = "https://relay$i.example.com/v1"
            listing[url] = ModelListResult.Failed(failure)
            val store = store()
            val vm = vm(store)
            vm.selectPreset(ProviderPresets.custom.label); vm.setBaseUrl(url); vm.setApiKey("k")
            vm.testAndSave(); runCurrent()
            val f = vm.state.value.form
            assertEquals(ListState.Failed(failure.text), f.test)
            assertTrue("出错后可以手填", f.showModel)
            assertTrue(store.providers.value.isEmpty())
            vm.setModel("plan-model"); vm.testAndSave(); runCurrent()
            assertEquals(ListState.Failed(failure.text), vm.state.value.form.test)
            assertTrue(store.providers.value.isEmpty())
            assertTrue(built.isEmpty())
            vm.closeForm()
        }
    }

    @Test fun typedModelThatIsListedIsNotMarkedTyped() = runTest {
        listing[deepseekUrl] = deepseek
        val store = store()
        val vm = vm(store)
        vm.setApiKey("sk"); vm.setManual(true); vm.setModel("deepseek-reasoner"); vm.testAndSave(); runCurrent()
        assertEquals(listOf("deepseek-reasoner"), built.map { it.first })
        val p = store.providers.value.single()
        assertEquals(emptySet<String>(), p.typedModels)
        assertEquals("deepseek-reasoner", store.configFor(ModelRole.Main)?.model)
        vm.openForm(); vm.setApiKey("sk"); vm.setManual(true); vm.setModel("x"); vm.setManual(false)
        assertEquals("", vm.state.value.form.typedModel)
    }

    @Test fun pickerAllowsTypingAModelForAListedProvider() = runTest {
        val store = store()
        val p = store.connect("DeepSeek", ProviderConfig.Kind.OpenAiCompat, deepseekUrl, "sk", deepseek.models)
        val vm = vm(store)
        runCurrent()
        vm.pick(ModelRole.Light, p.id, "deepseek-v9"); runCurrent()
        assertEquals(setOf("deepseek-v9"), store.provider(p.id)?.typedModels)
        assertEquals("存进文件", setOf("deepseek-v9"), store().provider(p.id)?.typedModels)
        store.rememberModels(p.id, deepseek.models)
        vm.pick(ModelRole.Light, p.id, "deepseek-chat"); runCurrent()
        val options = vm.state.value.options(store.provider(p.id)!!)
        assertTrue(options.single { it.id == "deepseek-v9" }.typed)
        assertFalse(options.single { it.id == "deepseek-chat" }.typed)
        vm.pick(ModelRole.Main, p.id, "deepseek-chat"); runCurrent()
        assertEquals(setOf("deepseek-v9"), store.provider(p.id)?.typedModels)
    }


    @Test fun saveWithoutTestStoresProviderWithoutListingOrProbe() = runTest {
        val store = store()
        val vm = vm(store)
        vm.setApiKey("sk-1"); vm.saveWithoutTest(); runCurrent()
        assertTrue("一次列模型都没调", listCalls.isEmpty())
        assertTrue("一次试调用都没有", built.isEmpty())
        val p = store.providers.value.single()
        assertEquals("DeepSeek", p.name)
        assertEquals("sk-1", store.providerKey(p.id))
        assertEquals(emptyList<ListedModel>(), p.models)
        assertEquals(emptySet<String>(), p.verifiedModels)
        assertTrue("标成没测过", p.savedUntested)
        assertTrue(store().provider(p.id)!!.savedUntested)
        assertNull(store.roles.value.main)
        val s = vm.state.value
        assertFalse("保存后表单收起", s.showForm)
        assertEquals("", s.form.apiKey)
        assertEquals(ListState.Idle, s.form.test)
        assertTrue("存好后说清它没测过", s.probeNote?.contains(p.name) == true)
    }

    @Test fun savedManualModelIsProbedOnceBeforeBecomingMainAfterReload() = runTest {
        val store = store()
        val vm = vm(store)
        vm.setApiKey("sk")
        vm.setManual(true)
        vm.setModel("deepseek-v9")
        vm.saveWithoutTest()
        runCurrent()
        assertTrue(listCalls.isEmpty())
        val p = store.providers.value.single()
        assertEquals(setOf("deepseek-v9"), p.typedModels)
        assertNull(store.roles.value.main)

        val reloaded = store()
        val again = vm(reloaded)
        again.pick(ModelRole.Main, p.id, "deepseek-v9")
        runCurrent()

        assertEquals("deepseek-v9", reloaded.configFor(ModelRole.Main)?.model)
        assertFalse(reloaded.provider(p.id)!!.savedUntested)
        assertEquals(setOf("deepseek-v9"), reloaded.provider(p.id)!!.verifiedModels)
        assertEquals(listOf("deepseek-v9"), built.map { it.first })
    }

    @Test fun saveWithoutTestKeepsTheCurrentMainModel() = runTest {
        listing[deepseekUrl] = deepseek
        val store = store()
        val vm = vm(store)
        vm.setApiKey("sk-1"); vm.testAndSave(); runCurrent()
        vm.pick(ModelRole.Main, store.providers.value.single().id, "deepseek-chat"); runCurrent()
        val main = store.configFor(ModelRole.Main)
        assertEquals("deepseek-chat", main?.model)
        vm.openForm(); vm.selectPreset(ProviderPresets.custom.label)
        vm.setBaseUrl("http://127.0.0.1:11434/v1"); vm.setManual(true); vm.setModel("local-model")
        vm.saveWithoutTest(); runCurrent()
        assertEquals(main, store.configFor(ModelRole.Main))
    }

    @Test fun saveWithoutTestRefusesAnInvalidForm() = runTest {
        val store = store()
        val vm = vm(store)
        assertFalse("还没填 Key", vm.state.value.form.canSaveUntested)
        vm.saveWithoutTest(); runCurrent()
        assertTrue(store.providers.value.isEmpty())
        vm.selectPreset(ProviderPresets.custom.label)
        vm.setBaseUrl("api.deepseek.com")
        vm.setApiKey("sk")
        assertFalse("地址没写协议", vm.state.value.form.canSaveUntested)
        vm.saveWithoutTest(); runCurrent()
        assertTrue(store.providers.value.isEmpty())
        vm.setBaseUrl("http://127.0.0.1:11434/v1")
        vm.setApiKey("")
        assertTrue(vm.state.value.form.canSaveUntested)
    }

    @Test fun saveWithoutTestKeepsExistingProviderAndItsVerifiedModels() = runTest {
        listing[deepseekUrl] = deepseek
        val store = store()
        val vm = vm(store)
        vm.setApiKey("sk-1"); vm.testAndSave(); runCurrent()
        val p = store.providers.value.single()
        store.markVerified(p.id, "deepseek-chat")
        assertFalse(p.savedUntested)
        vm.openForm(); vm.setApiKey("sk-2"); vm.saveWithoutTest(); runCurrent()
        assertEquals("不重复添加", 1, store.providers.value.size)
        val after = store.provider(p.id)!!
        assertEquals("sk-2", store.providerKey(p.id))
        assertEquals("列过的列表留着", listOf("deepseek-chat", "deepseek-reasoner", "deepseek-coder"), after.models!!.map { it.id })
        assertEquals(setOf("deepseek-chat"), after.verifiedModels)
        assertFalse("核实过的模型让这家不算没测过", after.savedUntested)
    }


    @Test fun newlineInTheKeyIsRejectedAndNotSaved() = runTest {
        listing[deepseekUrl] = deepseek
        val store = store()
        val vm = vm(store)
        vm.setApiKey("sk-ab\ncd")
        val form = vm.state.value.form
        assertEquals("sk-ab\ncd", form.apiKey)
        assertEquals(ApiKeyText.Notice.IllegalCharacters, form.keyNotice)
        assertFalse(form.canTest)
        assertFalse(form.canSaveUntested)
        vm.testAndSave(); runCurrent()
        vm.saveWithoutTest(); runCurrent()
        assertTrue(listCalls.isEmpty())
        assertTrue(built.isEmpty())
        assertTrue(store.providers.value.isEmpty())
        assertTrue(vm.state.value.showForm)
    }

    @Test fun crlfInTheKeyIsRejectedAndDoesNotCrash() = runTest {
        listing[deepseekUrl] = deepseek
        val store = store()
        val vm = vm(store)
        vm.setApiKey("sk-ab\r\ncd")
        assertEquals("sk-ab\r\ncd", vm.state.value.form.apiKey)
        assertEquals(ApiKeyText.Notice.IllegalCharacters, vm.state.value.form.keyNotice)
        assertFalse(vm.state.value.form.canTest)
        assertFalse(vm.state.value.form.canSaveUntested)
        vm.testAndSave(); runCurrent()
        vm.saveWithoutTest(); runCurrent()
        assertTrue(listCalls.isEmpty())
        assertTrue(store.providers.value.isEmpty())
        vm.setApiKey("sk-\rcd")
        assertEquals("sk-\rcd", vm.state.value.form.apiKey)
        assertEquals(ApiKeyText.Notice.IllegalCharacters, vm.state.value.form.keyNotice)
        assertFalse(vm.state.value.form.canSaveUntested)
    }

    @Test fun chinesePrefixIsRejectedAndNotSaved() = runTest {
        listing[deepseekUrl] = deepseek
        val store = store()
        val vm = vm(store)
        vm.setApiKey("密钥：sk-abc123")
        val form = vm.state.value.form
        assertEquals("密钥：sk-abc123", form.apiKey)
        assertEquals(ApiKeyText.Notice.IllegalCharacters, form.keyNotice)
        assertFalse(form.canTest)
        assertFalse(form.canSaveUntested)
        vm.testAndSave(); runCurrent()
        vm.saveWithoutTest(); runCurrent()
        assertTrue(listCalls.isEmpty())
        assertTrue(built.isEmpty())
        assertTrue(store.providers.value.isEmpty())
        assertTrue(vm.state.value.showForm)
        vm.setApiKey("sk-abc123")
        assertEquals(ApiKeyText.Notice.None, vm.state.value.form.keyNotice)
        assertTrue(vm.state.value.form.canTest)
    }

    @Test fun clearingTheKeyDropsHintsAndLeavesSaveDisabled() = runTest {
        val store = store()
        val vm = vm(store)
        vm.setApiKey("密钥：sk-\nabc")
        assertEquals(ApiKeyText.Notice.IllegalCharacters, vm.state.value.form.keyNotice)
        vm.setApiKey("")
        assertEquals("", vm.state.value.form.apiKey)
        assertEquals(ApiKeyText.Notice.None, vm.state.value.form.keyNotice)
        assertFalse(vm.state.value.form.canTest)
        assertFalse(vm.state.value.form.canSaveUntested)
        vm.testAndSave(); runCurrent()
        vm.saveWithoutTest(); runCurrent()
        assertTrue(listCalls.isEmpty())
        assertTrue(store.providers.value.isEmpty())

        vm.setApiKey("sk-\u200Babc")
        assertEquals("sk-abc", vm.state.value.form.apiKey)
        assertEquals(ApiKeyText.Notice.InvisibleRemoved, vm.state.value.form.keyNotice)
        assertTrue(vm.state.value.form.canTest)
        vm.setApiKey("")
        assertEquals("", vm.state.value.form.apiKey)
        assertEquals(ApiKeyText.Notice.None, vm.state.value.form.keyNotice)
        assertFalse(vm.state.value.form.canTest)
        assertFalse(vm.state.value.form.canSaveUntested)
    }

    @Test fun zeroWidthSpaceIsStrippedAndTreatedAsANormalKey() = runTest {
        listing[deepseekUrl] = deepseek
        val store = store()
        val vm = vm(store)
        vm.setApiKey("sk-\u200Babc")
        assertEquals("sk-abc", vm.state.value.form.apiKey)
        assertEquals(ApiKeyText.Notice.InvisibleRemoved, vm.state.value.form.keyNotice)
        assertTrue(vm.state.value.form.canTest)
        vm.testAndSave(); runCurrent()
        assertEquals("sk-abc", listCalls.single().third)
        assertEquals("sk-abc", store.providerKey(store.providers.value.single().id))
    }

    @Test fun spaceInsideTheKeyStillHitsTheProvider() = runTest {
        listing[deepseekUrl] = ModelListResult.Failed(ListFailure.Auth)
        val store = store()
        val vm = vm(store)
        vm.setApiKey("sk-1 2")
        assertEquals(ApiKeyText.Notice.None, vm.state.value.form.keyNotice)
        assertTrue(vm.state.value.form.canTest)
        vm.testAndSave(); runCurrent()
        assertEquals("sk-1 2", listCalls.single().third)
        assertEquals(ListState.Failed(ListFailure.Auth.text), vm.state.value.form.test)
        assertTrue(store.providers.value.isEmpty())
    }

    @Test fun changeKeyRefusesNewlinesAndIllegalCharacters() = runTest {
        listing[deepseekUrl] = deepseek
        val store = store()
        val vm = vm(store)
        vm.setApiKey("sk"); vm.testAndSave(); runCurrent()
        val id = store.providers.value.single().id
        val listed = listCalls.size
        vm.changeKey(id, "sk-\n2"); runCurrent()
        assertEquals("换行的 Key 不存", "sk", store.providerKey(id))
        assertEquals("换行的 Key 不重新列模型", listed, listCalls.size)
        vm.changeKey(id, "密钥：sk-3"); runCurrent()
        assertEquals("没存非法的 Key", "sk", store.providerKey(id))
        assertEquals("非法的 Key 不重新列模型", listed, listCalls.size)
        vm.changeKey(id, "sk-\u200B2"); runCurrent()
        assertEquals("sk-2", store.providerKey(id))
        assertEquals(listed + 1, listCalls.size)
        assertEquals("sk-2", listCalls.last().third)
    }

    @Test fun listingExceptionDoesNotCrashAndHidesTheHeaderValue() = runTest {
        listing[deepseekUrl] = deepseek
        val store = store()
        val vm = vm(store)
        vm.setApiKey("sk"); vm.testAndSave(); runCurrent()
        val id = store.providers.value.single().id
        listBoom = IllegalArgumentException("Unexpected char 0x0a in Authorization value: Bearer sk-\nabc")
        vm.refresh(id); runCurrent()
        val failed = vm.state.value.listing[id] as ListState.Failed
        assertEquals("Key 里有无法使用的字符，请只粘贴密钥本身。", failed.message)
        assertFalse(failed.message.contains("Bearer"))
        assertEquals("sk", store.providerKey(id))
    }

    @Test fun providerDeletionPreviewsDependentVoiceModels() = runTest {
        val catalog = VoiceCatalogStore(MemoryVoiceCatalogBackend(), migrated = true)
        catalog.upsertService(VoiceService("provider:p1", "One", VoiceAccount.ExistingProvider("p1")))
        catalog.upsertService(VoiceService("local", "Local", VoiceAccount.None))
        catalog.upsertModel(VoiceModel("provider:p1", "m1", "M1", stt = SttBinding(SttProtocol.AudioTranscriptions)))
        catalog.upsertModel(VoiceModel("provider:p1", "m2", "M2", tts = com.anztdree.anztdroid.voice.model.TtsBinding(com.anztdree.anztdroid.voice.model.TtsProtocol.OpenAiSpeech)))
        catalog.upsertModel(VoiceModel("local", "m3", "M3", stt = SttBinding(SttProtocol.FunAsrStreaming)))
        val store = store()
        val manager = VoiceAccountManager(catalog, voiceCredentialStore())
        val vm = ModelSetupViewModel(
            store, backgroundScope, io = StandardTestDispatcher(testScheduler), voiceAccounts = manager,
        )

        val usage = vm.providerVoiceUsage("p1")

        assertEquals(
            setOf(
                VoiceModelRef("provider:p1", "m1", VoiceCapability.STT),
                VoiceModelRef("provider:p1", "m2", VoiceCapability.TTS),
            ),
            usage.toSet(),
        )
        assertEquals("本地服务商的模型不算进来", emptyList<VoiceModelRef>(), vm.providerVoiceUsage("local"))
    }

    private fun voiceCredentialStore(): VoiceCredentialStore = VoiceCredentialStore(
        object : VoiceCredentialBackend {
            override fun read(secretId: String): String? = null
            override fun write(secretId: String, value: String): Boolean = true
            override fun delete(secretId: String) {}
        },
        object : KeyCipher {
            override fun encrypt(plain: ByteArray): ByteArray = plain.reversedArray()
            override fun decrypt(data: ByteArray): ByteArray = data.reversedArray()
        },
    )
}
