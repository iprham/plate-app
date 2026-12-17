package com.platelog.offline.voice

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.platelog.offline.util.AudioStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

enum class VoiceMode { SINGLE, CONTINUOUS }
enum class VoicePhase { IDLE, LOADING, LISTENING, SPEECH, PROCESSING }

/** One understood utterance: the parsed plate, its complete recording (temporary file) and its length. */
data class VoiceResult(val parse: VoiceParse, val wav: File, val speechMs: Long)

sealed class VoiceOutcome {
    data class Saved(val id: Long, val text: String, val needsReview: Boolean, val heard: String) : VoiceOutcome()
    object Ignored : VoiceOutcome()
    /** The screen shows the result and the user decides. */
    object Pending : VoiceOutcome()
}

data class SessionItem(
    val seq: Int, val recordId: Long, val text: String, val needsReview: Boolean, val heard: String
)

data class VoiceUi(
    val phase: VoicePhase = VoicePhase.IDLE,
    val mode: VoiceMode? = null,
    val level: Float = 0f,
    /** Translation key of an error or notice, or null. */
    val messageKey: String? = null,
    val pending: VoiceResult? = null,
    val items: List<SessionItem> = emptyList(),
    val ignored: Int = 0,
    /** Increases with every saved record (lets screens show a "saved" message once). */
    val savedSeq: Int = 0
) {
    val active: Boolean get() = phase != VoicePhase.IDLE
}

/**
 * Microphone capture + offline recognition. SINGLE: listens until one utterance is finished, then the
 * microphone turns off. CONTINUOUS: keeps listening and handles every utterance until stopped.
 * The recording of each utterance = [1.5 s before speech] + speech + [1.5 s after speech].
 */
class VoiceController(
    private val app: Application,
    private val scope: CoroutineScope,
    /** Decides what happens with a result (save / ignore / show). */
    private val handler: suspend (VoiceResult, VoiceMode, Boolean) -> VoiceOutcome
) {
    companion object {
        private const val SR = AudioStore.SAMPLE_RATE
        private const val WAIT_FOR_SPEECH_MS = 12_000L
    }

    val state = MutableStateFlow(VoiceUi())

    private val vocab: VoiceVocab by lazy {
        VoiceVocab.fromJson(app.assets.open("voice/words.json").bufferedReader(Charsets.UTF_8).use { it.readText() })
    }
    val parser: VoiceParser by lazy { VoiceParser(vocab) }

    private var transcriber: VoskTranscriber? = null
    private var job: Job? = null
    @Volatile private var stopRequested = false
    @Volatile private var discard = false
    private var seq = 0

    fun modelAvailable(): Boolean = VoskTranscriber.modelAvailable(app)

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun start(mode: VoiceMode, quickAllowed: Boolean) {
        if (job?.isActive == true) return
        clearPending(deleteAudio = true)
        if (!modelAvailable()) { state.update { it.copy(messageKey = "err_voice_model") }; return }
        if (!hasPermission()) { state.update { it.copy(messageKey = "err_mic_perm") }; return }
        stopRequested = false
        discard = false
        state.update { it.copy(phase = VoicePhase.LOADING, mode = mode, messageKey = null, level = 0f) }
        job = scope.launch(Dispatchers.Default) { run(mode, quickAllowed) }
    }

    /** Stop listening; an utterance that is in progress is still processed. */
    fun stop() { stopRequested = true }

    /** Stop listening and throw everything away. */
    fun cancel() { discard = true; stopRequested = true }

    fun postMessage(key: String) { state.update { it.copy(messageKey = key) } }

    fun clearMessage() { state.update { it.copy(messageKey = null) } }

    fun clearPending(deleteAudio: Boolean) {
        val p = state.value.pending ?: return
        if (deleteAudio) AudioStore.deleteTemp(p.wav)
        state.update { it.copy(pending = null) }
    }

    fun removeItem(seq: Int) { state.update { s -> s.copy(items = s.items.filter { it.seq != seq }) } }

    fun clearSession() { state.update { it.copy(items = emptyList(), ignored = 0) } }

    private suspend fun run(mode: VoiceMode, quickAllowed: Boolean) {
        try {
            coroutineScope {
                val tr = transcriber ?: withContext(Dispatchers.IO) {
                    VoskTranscriber(app, vocab).also { it.load() }
                }.also { transcriber = it }

                val ch = Channel<ShortArray>(Channel.UNLIMITED)
                val decoder = launch {
                    for (pcm in ch) {
                        if (discard) continue
                        state.update { it.copy(phase = VoicePhase.PROCESSING) }
                        process(tr, pcm, mode, quickAllowed)
                        if (mode == VoiceMode.CONTINUOUS && !stopRequested) {
                            state.update { it.copy(phase = VoicePhase.LISTENING) }
                        }
                    }
                }
                try {
                    withContext(Dispatchers.IO) { capture(mode, ch) }
                } finally {
                    ch.close()
                }
                decoder.join()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            state.update { it.copy(messageKey = "err_voice") }
        } finally {
            state.update { it.copy(phase = VoicePhase.IDLE, level = 0f) }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun capture(mode: VoiceMode, out: Channel<ShortArray>) {
        val minBuf = AudioRecord.getMinBufferSize(SR, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, SR,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
            max(minBuf, SR * 2 * 2)
        )
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            state.update { it.copy(messageKey = "err_mic") }
            return
        }
        val seg = SpeechSegmenter(SR)
        val frame = ShortArray(seg.frameSamples)
        var waitedMs = 0L
        try {
            rec.startRecording()
            state.update { it.copy(phase = VoicePhase.LISTENING) }
            loop@ while (!stopRequested && kotlinx.coroutines.currentCoroutineContext().isActive) {
                var got = 0
                while (got < frame.size) {
                    val n = rec.read(frame, got, frame.size - got)
                    if (n <= 0) {
                        state.update { it.copy(messageKey = "err_mic") }
                        break@loop
                    }
                    got += n
                }
                val done = seg.push(frame.copyOf())
                state.update {
                    it.copy(level = seg.level, phase = if (seg.inSpeech) VoicePhase.SPEECH else VoicePhase.LISTENING)
                }
                if (done != null) {
                    out.trySend(done)
                    if (mode == VoiceMode.SINGLE) return
                } else if (mode == VoiceMode.SINGLE && !seg.inSpeech) {
                    waitedMs += SpeechSegmenter.FRAME_MS
                    if (waitedMs >= WAIT_FOR_SPEECH_MS) {
                        state.update { it.copy(messageKey = "voice_no_speech") }
                        return
                    }
                }
            }
            // Stop pressed while the user was speaking: keep what was said.
            if (!discard) seg.flush()?.let { out.trySend(it) }
        } finally {
            try { rec.stop() } catch (e: Exception) { }
            rec.release()
        }
    }

    private suspend fun process(tr: VoskTranscriber, pcm: ShortArray, mode: VoiceMode, quickAllowed: Boolean) {
        val wav = withContext(Dispatchers.IO) { AudioStore.writeTemp(app, pcm) }
        val text = try { tr.transcribe(pcm) } catch (e: Exception) { "" }
        val res = VoiceResult(parser.parse(text), wav, pcm.size * 1000L / SR)
        when (val o = handler(res, mode, quickAllowed)) {
            is VoiceOutcome.Saved -> {
                seq++
                val item = SessionItem(seq, o.id, o.text, o.needsReview, o.heard)
                state.update { it.copy(items = (listOf(item) + it.items).take(30), savedSeq = it.savedSeq + 1) }
            }
            VoiceOutcome.Ignored -> {
                AudioStore.deleteTemp(wav)
                state.update { it.copy(ignored = it.ignored + 1) }
            }
            VoiceOutcome.Pending -> state.update { it.copy(pending = res) }
        }
    }

    fun release() {
        cancel()
        transcriber?.close()
        transcriber = null
    }
}
