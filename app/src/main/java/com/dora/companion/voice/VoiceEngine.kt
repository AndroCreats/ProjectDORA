package com.dora.companion.voice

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
import com.dora.companion.brain.DoraLanguageUnderstanding
import com.dora.companion.core.EmotionType
import com.dora.companion.core.SupportedLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

enum class VoiceState {
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING,
    ERROR
}

class VoiceEngine(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val _voiceState = MutableStateFlow(VoiceState.IDLE)
    val voiceState: StateFlow<VoiceState> = _voiceState.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _ttsAvailable = MutableStateFlow(false)
    val ttsAvailable: StateFlow<Boolean> = _ttsAvailable.asStateFlow()

    private var onFinalResultCallback: ((String) -> Unit)? = null
    private var onSpeakCompleteCallback: (() -> Unit)? = null

    fun initTts() {
        if (tts != null) return
        mainHandler.post {
            tts = TextToSpeech(context.applicationContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                _ttsAvailable.value = ttsReady
                if (ttsReady) {
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _voiceState.value = VoiceState.SPEAKING
                        }

                        override fun onDone(utteranceId: String?) {
                            _voiceState.value = VoiceState.IDLE
                            onSpeakCompleteCallback?.invoke()
                            onSpeakCompleteCallback = null
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _voiceState.value = VoiceState.IDLE
                            onSpeakCompleteCallback = null
                        }
                    })
                }
            }
        }
    }

    fun isSpeechRecognitionAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(
        preferredLanguage: SupportedLanguage,
        onResult: (String) -> Unit
    ) {
        mainHandler.post {
            // Interrupt speaking immediately on user barge-in!
            stopSpeaking()
            _lastError.value = null
            _partialTranscript.value = ""
            onFinalResultCallback = onResult

            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                _voiceState.value = VoiceState.ERROR
                _lastError.value = "Speech recognition service is not available on this device. Install Google Speech Services or type commands."
                return@post
            }

            try {
                if (recognizer == null) {
                    recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext).apply {
                        setRecognitionListener(recognitionListener)
                    }
                }
                val localeTag = when (preferredLanguage) {
                    SupportedLanguage.HINDI -> "hi-IN"
                    SupportedLanguage.ENGLISH, SupportedLanguage.HINGLISH, SupportedLanguage.AUTO -> "en-IN"
                }
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                }
                _voiceState.value = VoiceState.LISTENING
                recognizer?.startListening(intent)
            } catch (e: Exception) {
                _voiceState.value = VoiceState.ERROR
                _lastError.value = "Could not start microphone: ${e.message ?: "unknown error"}"
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            runCatching { recognizer?.stopListening() }
            if (_voiceState.value == VoiceState.LISTENING) {
                _voiceState.value = VoiceState.IDLE
            }
            _rmsLevel.value = 0f
        }
    }

    fun cancelListening() {
        mainHandler.post {
            runCatching { recognizer?.cancel() }
            _rmsLevel.value = 0f
            _partialTranscript.value = ""
            if (_voiceState.value == VoiceState.LISTENING) {
                _voiceState.value = VoiceState.IDLE
            }
        }
    }

    fun speak(
        text: String,
        emotion: EmotionType,
        preferredLanguage: SupportedLanguage,
        baseRate: Float = 1.0f,
        basePitch: Float = 1.06f,
        onComplete: (() -> Unit)? = null
    ) {
        if (!ttsReady) initTts()
        mainHandler.post {
            val engine = tts ?: return@post
            if (!ttsReady) {
                onComplete?.invoke()
                return@post
            }
            val cleaned = text
                .replace(Regex("[*_`#•]"), "")
                .replace(Regex("https?://\\S+"), "link")
                .take(700)

            if (cleaned.isBlank()) {
                onComplete?.invoke()
                return@post
            }

            val detected = DoraLanguageUnderstanding.detectLanguage(cleaned, preferredLanguage)
            val targetLocale = when (detected) {
                SupportedLanguage.HINDI -> Locale("hi", "IN")
                SupportedLanguage.HINGLISH -> Locale("en", "IN")
                else -> Locale("en", "IN")
            }
            val langSupport = engine.setLanguage(targetLocale)
            if (langSupport == TextToSpeech.LANG_MISSING_DATA || langSupport == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }

            // Emotion-modulated natural pitch & speech rate
            val (pitchMod, rateMod) = when (emotion) {
                EmotionType.HAPPINESS -> 0.06f to 0.04f
                EmotionType.EXCITEMENT -> 0.12f to 0.10f
                EmotionType.CURIOSITY -> 0.08f to 0.0f
                EmotionType.AFFECTION -> 0.03f to -0.05f
                EmotionType.SADNESS -> -0.08f to -0.12f
                EmotionType.FRUSTRATION -> -0.04f to 0.06f
                EmotionType.SURPRISE -> 0.14f to 0.06f
                EmotionType.CONFIDENCE -> 0.0f to 0.02f
            }
            engine.setPitch((basePitch + pitchMod).coerceIn(0.65f, 1.5f))
            engine.setSpeechRate((baseRate + rateMod).coerceIn(0.7f, 1.5f))

            onSpeakCompleteCallback = onComplete
            _voiceState.value = VoiceState.SPEAKING
            engine.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            runCatching { tts?.stop() }
            onSpeakCompleteCallback = null
            if (_voiceState.value == VoiceState.SPEAKING) {
                _voiceState.value = VoiceState.IDLE
            }
        }
    }

    fun clearError() {
        _lastError.value = null
        if (_voiceState.value == VoiceState.ERROR) {
            _voiceState.value = VoiceState.IDLE
        }
    }

    fun release() {
        mainHandler.post {
            runCatching { recognizer?.destroy() }
            recognizer = null
            runCatching { tts?.stop(); tts?.shutdown() }
            tts = null
            ttsReady = false
            _ttsAvailable.value = false
        }
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _voiceState.value = VoiceState.LISTENING
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            // Normalize roughly -2..10 dB into 0..1 for avatar audio halo
            _rmsLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            _rmsLevel.value = 0f
            _voiceState.value = VoiceState.PROCESSING
        }

        override fun onError(error: Int) {
            _rmsLevel.value = 0f
            val msg = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error"
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission needed"
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network needed by speech engine (enable offline Hindi/English pack in Android settings)"
                SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that — try speaking clearly"
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected"
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer busy"
                else -> "Speech recognition error ($error)"
            }
            _lastError.value = msg
            _voiceState.value = VoiceState.IDLE
        }

        override fun onResults(results: Bundle?) {
            _rmsLevel.value = 0f
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
            _partialTranscript.value = ""
            _voiceState.value = VoiceState.IDLE
            if (text.isNotBlank()) {
                onFinalResultCallback?.invoke(text)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (partial.isNotBlank()) _partialTranscript.value = partial
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
