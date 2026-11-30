package com.anztdree.anztdroid.voicecall

import android.media.MediaRecorder
import com.anztdree.anztdroid.calls.CallInputPacer
import com.anztdree.anztdroid.calls.CallPlaybackQueue
import com.anztdree.anztdroid.calls.CallRealtimeSession
import com.anztdree.anztdroid.calls.VolcRealtimeEvent
import com.anztdree.anztdroid.calls.VolcRealtimeException
import com.anztdree.anztdroid.calls.VolcRealtimeProtocol
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

sealed interface VoiceCallState {
    data object Connecting : VoiceCallState
    data object MicCheck : VoiceCallState
    data class Active(val startedAt: Long) : VoiceCallState
    data class Ended(val reason: EndReason, val idleMinutes: Int = 0) : VoiceCallState
    data class Failed(val error: VoiceCallError, val attempt: Int) : VoiceCallState
}

/**
 */
enum class VoiceCallTurn { Listening, Thinking, Speaking }

enum class EndReason { Hangup, Notification, IncomingCall, Idle, Background;

    val wire: String get() = when (this) {
        Idle -> com.anztdree.anztdroid.chat.ConversationCall.END_IDLE
        Hangup -> com.anztdree.anztdroid.chat.ConversationCall.END_HANGUP
        else -> name.lowercase()
    }
}

enum class VoiceCallError { Auth, ConnectTimeout, Disconnected, RateLimited, Provider, MicSilent, AudioFocus, Playback, Busy }

/**
 *
 *
 */
class VoiceCallSession(
    private val scope: CoroutineScope,
    private val audio: VoiceCallAudio,
    private val foregroundResumed: StateFlow<Boolean>,
    private val connect: suspend (attempt: Int) -> CallRealtimeSession,
    private val greeting: String,
    private val echoWindow: RingBuffer<String> = RingBuffer(ECHO_WINDOW_CAPACITY_CHARS),
    private val requestGate: VoiceCallRequest = VoiceCallRequest(echoWindow),
    private val onDeskCall: (callId: String, name: String, args: JsonObject) -> Unit = { _, _, _ -> },
    private val onTypedText: (text: String) -> Unit = {},
    private val onUserTranscript: (text: String, isFinal: Boolean) -> Unit = { _, _ -> },
    private val onAssistantTranscript: (text: String, isFinal: Boolean) -> Unit = { _, _ -> },
    private val onAssistantDraft: (text: String) -> Unit = {},
    /**
     */
    private val idleMs: Long? = DEFAULT_IDLE_MS,
    private val idleCue: String = "",
    private val idleLine: String = "",
    private val resumedTimeoutMs: Long = RESUMED_TIMEOUT_MS,
    private val micCheckTimeoutMs: Long = MIC_CHECK_TIMEOUT_MS,
    private val clockNanos: () -> Long = System::nanoTime,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow<VoiceCallState>(VoiceCallState.Connecting)
    val state: StateFlow<VoiceCallState> = _state
    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel
    private val _speakerLevel = MutableStateFlow(0f)
    val speakerLevel: StateFlow<Float> = _speakerLevel
    private val _turn = MutableStateFlow(VoiceCallTurn.Listening)
    val turn: StateFlow<VoiceCallTurn> = _turn
    private val _muted = MutableStateFlow(false)

    val muted: StateFlow<Boolean> = _muted

    @Volatile private var lastSpokeNanos = 0L

    @Volatile private var lastActivityNanos = 0L

    @Volatile private var idleWarned = false

    private val lock = Any()
    private var runJob: Job? = null
    private var terminal = false
    private var retryScheduled = false
    private var greeted = false

    init {
        startAttempt(1)
    }

    fun hangup() = end(EndReason.Hangup)

    fun onActivity() = markActivity(fromApp = false)

    private fun markActivity(fromApp: Boolean) {
        if (fromApp && idleWarned) return
        if (!fromApp) idleWarned = false
        lastActivityNanos = clockNanos()
    }

    fun setMuted(muted: Boolean) {
        _muted.value = muted
        if (muted) _micLevel.value = 0f
    }

    /**
     */
    fun onLocalReply() {
        _turn.compareAndSet(VoiceCallTurn.Thinking, VoiceCallTurn.Listening)
    }

    @Volatile private var live: CallRealtimeSession? = null

    /**
     */
    fun sendUserText(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (_state.value !is VoiceCallState.Active) return
        markActivity(fromApp = false)
        onUserTranscript(clean, true)
        _turn.value = VoiceCallTurn.Thinking
        requestGate.onUserTranscript(clean)
        if (live?.sendUserText(clean) == true) return
        requestGate.acceptTyped(clean)
        onTypedText(clean)
    }

    /**
     */
    fun end(reason: EndReason) {
        val job = synchronized(lock) {
            if (terminal) {
                if (_state.value is VoiceCallState.Failed) _state.value = endedFor(reason)
                return
            }
            terminal = true
            _state.value = endedFor(reason)
            runJob
        }
        job?.cancel()
    }

    /**
     */
    suspend fun awaitFinished() {
        val job = synchronized(lock) { runJob }
        job?.join()
    }

    fun retry() {
        val oldJob: Job?
        val attempt: Int
        synchronized(lock) {
            val failed = _state.value as? VoiceCallState.Failed ?: return
            if (!terminal || retryScheduled) return
            retryScheduled = true
            oldJob = runJob
            attempt = failed.attempt
        }
        val job = scope.launch {
            oldJob?.join() // 等上一次尝试的收尾跑完再重新占音频设备
            runAttempt(attempt + 1)
        }
        synchronized(lock) { runJob = job }
    }

    private fun startAttempt(attempt: Int) {
        val job = scope.launch { runAttempt(attempt) }
        synchronized(lock) { runJob = job }
    }

    private fun fail(error: VoiceCallError, attempt: Int) {
        val job = synchronized(lock) {
            if (terminal) return
            terminal = true
            _state.value = VoiceCallState.Failed(error, attempt)
            runJob
        }
        job?.cancel()
    }

    private suspend fun runAttempt(attempt: Int) {
        var realtime: CallRealtimeSession? = null
        try {
            synchronized(lock) {
                retryScheduled = false
                if (terminal && _state.value !is VoiceCallState.Failed) return
                terminal = false
            }
            _state.value = VoiceCallState.Connecting
            _turn.value = VoiceCallTurn.Listening
            if (!awaitResumed()) {
                end(EndReason.Background)
                return
            }
            if (audio.isTelephonyBusy()) throw VoiceCallFailure(VoiceCallError.Busy)
            if (!audio.requestCallAudio()) throw VoiceCallFailure(VoiceCallError.AudioFocus)
            audio.onFocusLost = { fail(VoiceCallError.AudioFocus, attempt) }
            realtime = connect(attempt)
            _state.value = VoiceCallState.MicCheck
            startCaptureWithFallback()
            checkMic()
            if (!audio.startPlayback()) throw VoiceCallFailure(VoiceCallError.Playback)
            if (!realtime.setMuted(false)) throw VoiceCallFailure(VoiceCallError.Provider)
            playTone()
            greetOnce(realtime)
            _state.value = VoiceCallState.Active(nowMillis())
            live = realtime
            runActive(realtime)
        } catch (cancelled: CancellationException) {
            throw cancelled // 外部取消不是失败,终态由取消方决定
        } catch (failure: VoiceCallFailure) {
            fail(failure.error, attempt)
        } catch (error: VolcRealtimeException) {
            fail(error.kind.toVoiceCallError(), attempt)
        } catch (error: Exception) {
            currentCoroutineContext().ensureActive()
            fail(VoiceCallError.Provider, attempt)
        } finally {
            audio.onFocusLost = null
            live = null
            runCatching { realtime?.close() }
            audio.stopCapture()
            audio.stopPlayback()
            audio.abandonCallAudio()
            _micLevel.value = 0f
            _speakerLevel.value = 0f
        }
    }

    private suspend fun awaitResumed(): Boolean {
        if (foregroundResumed.value) return true
        return withTimeoutOrNull(resumedTimeoutMs) {
            foregroundResumed.first { it }
            true
        } ?: false
    }

    private fun startCaptureWithFallback() {
        if (audio.startCapture(MediaRecorder.AudioSource.VOICE_COMMUNICATION)) return
        if (audio.startCapture(MediaRecorder.AudioSource.MIC)) return
        throw VoiceCallFailure(VoiceCallError.MicSilent)
    }

    /**
     */
    private suspend fun checkMic() {
        val heard = withTimeoutOrNull(micCheckTimeoutMs) {
            var chunk: ShortArray
            do {
                chunk = audio.captureChunks.receiveCatching().getOrNull()
                    ?: throw VoiceCallFailure(VoiceCallError.MicSilent)
                if (audio.micSilenced.value) throw VoiceCallFailure(VoiceCallError.MicSilent)
            } while (chunk.all { it == 0.toShort() })
            chunk
        } ?: throw VoiceCallFailure(VoiceCallError.MicSilent)
        _micLevel.value = levelOf(heard)
    }

    private suspend fun playTone() {
        val tone = VoiceCallTone.connectTonePcm()
        try {
            audio.writePlayback(tone, tone.size)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            currentCoroutineContext().ensureActive()
            throw VoiceCallFailure(VoiceCallError.Playback)
        }
    }

    private fun greetOnce(realtime: CallRealtimeSession) {
        if (greeted || greeting.isBlank()) return
        if (!realtime.sendGreeting(greeting)) throw VoiceCallFailure(VoiceCallError.Provider)
        echoWindow.append(greeting) // 问候语也是助手已说内容,进回声窗
        greeted = true
    }

    private suspend fun runActive(realtime: CallRealtimeSession) {
        val queue = CallPlaybackQueue()
        try {
            coroutineScope {
                launch { writeLoop(queue) }
                launch { pumpMic(realtime) }
                launch { watchSpeaking() }
                idleMs?.let { limit -> launch { watchIdle(realtime, limit) } }
                launch {
                    while (true) {
                        delay(PHONE_CALL_POLL_MS)
                        if (audio.isTelephonyBusy()) {
                            end(EndReason.IncomingCall)
                            return@launch
                        }
                    }
                }
                readEvents(realtime, queue)
            }
        } finally {
            queue.close()
        }
    }

    private suspend fun watchIdle(realtime: CallRealtimeSession, limit: Long) {
        val warnAfter = (limit - IDLE_WARNING_MS).coerceAtLeast(limit / 2)
        idleWarned = false
        lastActivityNanos = clockNanos()
        while (true) {
            delay(IDLE_POLL_MS)
            val quietMs = (clockNanos() - lastActivityNanos) / 1_000_000L
            if (quietMs >= limit) {
                end(EndReason.Idle)
                return
            }
            if (quietMs >= warnAfter && !idleWarned) {
                idleWarned = true
                if (idleCue.isNotBlank() && realtime.sendCue(idleCue)) continue
                if (idleLine.isNotBlank() && realtime.sendNotice(idleLine)) echoWindow.append(idleLine)
            }
        }
    }

    private suspend fun readEvents(realtime: CallRealtimeSession, queue: CallPlaybackQueue) {
        val assistantText = StringBuilder()
        fun flushAssistantText(final: Boolean) {
            if (assistantText.isEmpty()) return
            val text = assistantText.toString()
            assistantText.clear()
            echoWindow.append(text)
            onAssistantTranscript(text, final)
        }
        fun listen() {
            _turn.value = VoiceCallTurn.Listening
        }
        realtime.events.collect { event ->
            when (event) {
                is VolcRealtimeEvent.Audio -> {
                    markActivity(fromApp = true)
                    if (queue.offer(event.pcm) == null) throw VoiceCallFailure(VoiceCallError.Playback)
                }
                VolcRealtimeEvent.UserSpeaking, VolcRealtimeEvent.AssistantInterrupted -> {
                    if (event == VolcRealtimeEvent.UserSpeaking) markActivity(fromApp = false)
                    if (event == VolcRealtimeEvent.UserSpeaking) requestGate.onUserTurnStart()
                    queue.invalidate()
                    audio.interruptPlayback()
                    _speakerLevel.value = 0f
                    flushAssistantText(final = false)
                    listen()
                }
                is VolcRealtimeEvent.UserTranscript -> {
                    markActivity(fromApp = false)
                    onUserTranscript(event.text, event.isFinal)
                    if (event.isFinal && event.isCurrentTurn) _turn.value = VoiceCallTurn.Thinking
                    if (event.isFinal && event.isCompleteFinal && event.isCurrentTurn && !event.hasUnresolvedPriorTurn) {
                        requestGate.onUserTranscript(event.text)
                    }
                }
                is VolcRealtimeEvent.AssistantTranscript -> {
                    markActivity(fromApp = true)
                    val room = MAX_ASSISTANT_TURN_CHARS - assistantText.length
                    if (room > 0) {
                        assistantText.append(event.delta.take(room))
                        onAssistantDraft(assistantText.toString())
                    }
                }
                VolcRealtimeEvent.AssistantTextEnded -> flushAssistantText(final = true)
                VolcRealtimeEvent.UserTranscriptionEmpty, VolcRealtimeEvent.UserTranscriptionFailed -> listen()
                is VolcRealtimeEvent.FunctionCall -> handleFunctionCall(realtime, event)
                is VolcRealtimeEvent.Failed -> throw event.error
                VolcRealtimeEvent.Closed -> throw VolcRealtimeException(VolcRealtimeException.Kind.NETWORK)
                else -> Unit
            }
        }
        throw VolcRealtimeException(VolcRealtimeException.Kind.NETWORK)
    }

    /**
     */
    private fun handleFunctionCall(realtime: CallRealtimeSession, event: VolcRealtimeEvent.FunctionCall) {
        if (event.name !in VolcRealtimeProtocol.deskToolNames) return
        val words = event.arguments["words"] ?: return onDeskCall(event.callId, event.name, event.arguments)
        val utterance = (words as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
        when (val decision = requestGate.offer(event.callId, utterance)) {
            is VoiceCallDecision.Accept ->
                onDeskCall(event.callId, event.name, JsonObject(event.arguments + ("words" to JsonPrimitive(decision.text))))
            VoiceCallDecision.Reject -> realtime.sendToolResult(event.callId, buildJsonObject {
                put("status", "rejected")
                put("reason", "words_not_verified")
                put("next", "Do not act on this. Only if the user says it again as a new utterance, call the tool once more with their words; the retry must use the new call_id.")
            })
        }
    }

    private suspend fun pumpMic(realtime: CallRealtimeSession) {
        val frameBytes = realtime.inputChunkBytes
        val pacer = CallInputPacer(frameBytes, realtime.inputSampleRate, nowNanos = clockNanos)
        val frame = ByteArray(frameBytes)
        var position = 0
        while (true) {
            val chunk = audio.captureChunks.receiveCatching().getOrNull()
                ?: throw VoiceCallFailure(VoiceCallError.MicSilent)
            val muted = _muted.value
            _micLevel.value = if (muted) 0f else levelOf(chunk)
            var index = 0
            while (index < chunk.size) {
                val count = minOf(chunk.size - index, (frameBytes - position) / 2)
                for (k in 0 until count) {
                    val sample = if (muted) 0 else chunk[index + k].toInt()
                    frame[position + 2 * k] = (sample and 0xFF).toByte()
                    frame[position + 2 * k + 1] = (sample shr 8 and 0xFF).toByte()
                }
                position += count * 2
                index += count
                if (position == frameBytes) {
                    if (!pacer.send { realtime.sendPcm16(frame) }) {
                        throw VolcRealtimeException(VolcRealtimeException.Kind.NETWORK)
                    }
                    position = 0
                }
            }
        }
    }

    private suspend fun writeLoop(queue: CallPlaybackQueue) {
        val pcm = ByteArray(CallPlaybackQueue.WRITE_BYTES)
        while (true) {
            val block = queue.take(pcm) ?: break
            try {
                if (queue.isCurrent(block)) {
                    audio.writePlayback(pcm, block.byteCount)
                    _speakerLevel.value = levelOf(pcm, block.byteCount)
                    lastSpokeNanos = clockNanos()
                    markActivity(fromApp = true)
                    _turn.value = VoiceCallTurn.Speaking
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                currentCoroutineContext().ensureActive()
                throw VoiceCallFailure(VoiceCallError.Playback)
            } finally {
                queue.release(block)
            }
        }
    }

    private suspend fun watchSpeaking() {
        while (true) {
            delay(TURN_POLL_MS)
            if (_turn.value == VoiceCallTurn.Speaking && clockNanos() - lastSpokeNanos >= SPEAKING_IDLE_MS * 1_000_000L) {
                _turn.value = VoiceCallTurn.Listening
                _speakerLevel.value = 0f
            }
        }
    }

    private fun levelOf(chunk: ShortArray): Float {
        if (chunk.isEmpty()) return 0f
        var sum = 0.0
        for (sample in chunk) sum += sample.toDouble() * sample
        return (sqrt(sum / chunk.size) / LEVEL_FULL_SCALE).coerceIn(0.0, 1.0).toFloat()
    }

    private fun levelOf(pcm: ByteArray, byteCount: Int): Float {
        val samples = byteCount / 2
        if (samples <= 0) return 0f
        var sum = 0.0
        for (i in 0 until samples) {
            val sample = ((pcm[2 * i].toInt() and 0xFF) or (pcm[2 * i + 1].toInt() shl 8)).toShort()
            sum += sample.toDouble() * sample
        }
        return (sqrt(sum / samples) / LEVEL_FULL_SCALE).coerceIn(0.0, 1.0).toFloat()
    }

    private fun endedFor(reason: EndReason) = VoiceCallState.Ended(
        reason,
        idleMinutes = if (reason == EndReason.Idle) idleMs?.let { ((it + 30_000L) / 60_000L).toInt().coerceAtLeast(1) } ?: 0 else 0,
    )

    private class VoiceCallFailure(val error: VoiceCallError) : Exception()

    companion object {
        const val DEFAULT_IDLE_MS = 5 * 60_000L
        const val IDLE_WARNING_MS = 30_000L
        const val IDLE_POLL_MS = 1_000L
        const val RESUMED_TIMEOUT_MS = 3_000L
        const val MIC_CHECK_TIMEOUT_MS = 3_000L
        const val PHONE_CALL_POLL_MS = 1_000L
        const val SPEAKING_IDLE_MS = 700L
        const val TURN_POLL_MS = 100L
        private const val MAX_ASSISTANT_TURN_CHARS = 1_024
        private const val LEVEL_FULL_SCALE = 8_000.0
    }
}

private fun VolcRealtimeException.Kind.toVoiceCallError(): VoiceCallError = when (this) {
    VolcRealtimeException.Kind.AUTH -> VoiceCallError.Auth
    VolcRealtimeException.Kind.TIMEOUT -> VoiceCallError.ConnectTimeout
    VolcRealtimeException.Kind.RATE_LIMITED -> VoiceCallError.RateLimited
    VolcRealtimeException.Kind.NETWORK -> VoiceCallError.Disconnected
    VolcRealtimeException.Kind.PROTOCOL,
    VolcRealtimeException.Kind.PROVIDER,
    VolcRealtimeException.Kind.BACKPRESSURE,
    -> VoiceCallError.Provider
}
