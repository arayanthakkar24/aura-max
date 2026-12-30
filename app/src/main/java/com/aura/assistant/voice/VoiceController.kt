package com.aura.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.aura.assistant.core.AuraIdentity
import com.aura.assistant.core.AuraPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages SpeechRecognizer (single reused instance to prevent ERROR_SERVER_DISCONNECTED)
 * and Android TextToSpeech with English/Hindi/Hinglish voice selection and barge-in.
 */
class VoiceController(
    private val context: Context,
    private val prefs: AuraPreferences,
) {
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    @Volatile private var ttsReady = false
    private val brokenVoices = ConcurrentHashMap.newKeySet<String>()
    private var disconnects = 0
    private var activeSpeechId: String? = null
    private var pendingChunks: ArrayDeque<String> = ArrayDeque()

    private val _state = MutableStateFlow(VoiceState.IDLE)
    val state: StateFlow<VoiceState> = _state.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _statusMessage = MutableStateFlow("")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private var onFinalResult: ((String) -> Unit)? = null

    init {
        main.post {
            tts = TextToSpeech(context.applicationContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        if (utteranceId == activeSpeechId) speakNextChunk()
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (utteranceId == activeSpeechId) speakNextChunk()
                    }
                    override fun onStop(utteranceId: String?, interrupted: Boolean) {
                        if (interrupted && _state.value == VoiceState.SPEAKING) {
                            transitionTo(VoiceState.INTERRUPTED)
                        }
                    }
                })
            }
        }
    }

    private fun transitionTo(next: VoiceState) {
        _state.value = VoiceStateMachine.transition(_state.value, next)
    }

    fun setProcessing() {
        main.post { transitionTo(VoiceState.PROCESSING) }
    }

    fun setCompleted() {
        main.post { transitionTo(VoiceState.COMPLETED) }
    }

    /** Starts listening for one spoken command; automatically interrupts active TTS (barge-in). */
    fun startListening(onResult: (String) -> Unit) {
        main.post {
            stopSpeakingInternal(markInterrupted = _state.value == VoiceState.SPEAKING)
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                _statusMessage.value = "Speech recognition service is not available on this device."
                transitionTo(VoiceState.IDLE)
                return@post
            }
            onFinalResult = onResult
            _partialText.value = ""
            _statusMessage.value = "Listening…"
            transitionTo(VoiceState.LISTENING)
            beginRecognition()
        }
    }

    private fun beginRecognition() {
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context.applicationContext).also { recognizer = it }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _statusMessage.value = "Listening (${prefs.voiceLanguage})…"
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                _rmsLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                _rmsLevel.value = 0f
                _statusMessage.value = "Processing speech…"
            }
            override fun onError(error: Int) {
                if (recognizer !== r) return
                _rmsLevel.value = 0f
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        _statusMessage.value = "No speech heard."
                        transitionTo(VoiceState.IDLE)
                    }
                    SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> {
                        recognizer?.destroy()
                        recognizer = null
                        if (++disconnects <= 2) {
                            main.postDelayed({ beginRecognition() }, 900L * disconnects)
                        } else {
                            disconnects = 0
                            _statusMessage.value = "Speech service disconnected. Tap the orb to retry."
                            transitionTo(VoiceState.IDLE)
                        }
                    }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        _statusMessage.value = "Microphone permission required."
                        transitionTo(VoiceState.IDLE)
                    }
                    else -> {
                        _statusMessage.value = "Speech error ($error)."
                        transitionTo(VoiceState.IDLE)
                    }
                }
            }
            override fun onResults(results: Bundle?) {
                disconnects = 0
                _rmsLevel.value = 0f
                val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
                _partialText.value = heard
                if (heard.isNotEmpty()) {
                    transitionTo(VoiceState.PROCESSING)
                    _statusMessage.value = "Heard: $heard"
                    val cb = onFinalResult
                    onFinalResult = null
                    cb?.invoke(heard)
                } else {
                    transitionTo(VoiceState.IDLE)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (partial.isNotBlank()) _partialText.value = partial
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, prefs.voiceLanguage)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                putStringArrayListExtra(
                    "android.speech.extra.BIASING_STRINGS",
                    arrayListOf(AuraIdentity.NAME, AuraIdentity.WAKE_PHRASE, "Show Numbers", "Screen Assist"),
                )
            }
        }
        try {
            r.startListening(intent)
        } catch (_: Exception) {
            _statusMessage.value = "Unable to start speech recognizer."
            transitionTo(VoiceState.IDLE)
        }
    }

    fun speak(text: String) {
        val chunks = VoiceStateMachine.splitForSpeech(text)
        if (chunks.isEmpty()) return
        main.post {
            val t = tts
            if (t == null || !ttsReady) {
                _statusMessage.value = "Text-to-speech engine not ready."
                return@post
            }
            stopSpeakingInternal(markInterrupted = false)
            pendingChunks = ArrayDeque(chunks)
            chooseVoice(t, Locale.forLanguageTag(prefs.voiceLanguage), prefs.voiceMale)
            t.setSpeechRate(prefs.voiceRate)
            transitionTo(VoiceState.SPEAKING)
            _statusMessage.value = "Speaking…"
            speakNextChunk()
        }
    }

    private fun speakNextChunk() {
        val next = pendingChunks.removeFirstOrNull()
        if (next == null) {
            activeSpeechId = null
            main.post {
                _statusMessage.value = ""
                transitionTo(VoiceState.COMPLETED)
            }
            return
        }
        val id = UUID.randomUUID().toString()
        activeSpeechId = id
        val res = tts?.speak(next, TextToSpeech.QUEUE_FLUSH, null, id)
        if (res != TextToSpeech.SUCCESS) {
            tts?.voice?.name?.let { brokenVoices.add(it) }
            activeSpeechId = null
            main.post { transitionTo(VoiceState.IDLE) }
        }
    }

    fun stopAll() {
        main.post {
            onFinalResult = null
            recognizer?.cancel()
            _rmsLevel.value = 0f
            stopSpeakingInternal(markInterrupted = _state.value == VoiceState.SPEAKING)
            _statusMessage.value = ""
            transitionTo(VoiceState.IDLE)
        }
    }

    private fun stopSpeakingInternal(markInterrupted: Boolean) {
        pendingChunks.clear()
        activeSpeechId = null
        tts?.stop()
        if (markInterrupted) transitionTo(VoiceState.INTERRUPTED)
    }

    private fun chooseVoice(t: TextToSpeech, desired: Locale, male: Boolean) {
        val locale = if (t.setLanguage(desired) >= TextToSpeech.LANG_AVAILABLE) {
            desired
        } else {
            Locale.US.also { t.language = it }
        }
        val voices = runCatching { t.voices.orEmpty().filterNotNull() }.getOrDefault(emptyList())
            .filter { it.name !in brokenVoices }
        val pickedInfo = VoiceRules.pick(
            voices = voices.map {
                VoiceInfo(
                    name = it.name,
                    lang = runCatching { it.locale.isO3Language }.getOrDefault(it.locale.language),
                    country = runCatching { it.locale.isO3Country }.getOrDefault(it.locale.country),
                    quality = it.quality,
                    network = it.isNetworkConnectionRequired,
                    installed = TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty(),
                )
            },
            lang = runCatching { locale.isO3Language }.getOrDefault(locale.language),
            country = runCatching { locale.isO3Country }.getOrDefault(locale.country),
            male = male,
        )
        val picked: Voice? = voices.firstOrNull { it.name == pickedInfo?.name }
        val applied = picked != null && t.setVoice(picked) == TextToSpeech.SUCCESS
        val actualMale = if (applied) male else runCatching { t.voice?.name }.getOrNull()?.let { VoiceRules.isMale(it) }
        t.setPitch(if (actualMale == male) 1.0f else if (male) 0.8f else 1.15f)
    }

    fun release() {
        main.post {
            recognizer?.destroy()
            recognizer = null
            tts?.shutdown()
            tts = null
        }
    }
}
