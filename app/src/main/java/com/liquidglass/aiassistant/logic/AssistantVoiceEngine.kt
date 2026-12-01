package com.liquidglass.aiassistant.logic

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID

class AssistantVoiceEngine(
    private val context: Context,
    private val onSpeakingStateChanged: (Boolean) -> Unit = {},
    private val onListeningStateChanged: (Boolean) -> Unit = {},
    private val onPartialResult: (String) -> Unit = {},
    private val onFinalResult: (String) -> Unit = {},
    private val onVoiceError: (String) -> Unit = {}
) {

    private var tts: TextToSpeech? = null
    private var isTtsReady: Boolean = false
    private val pendingSpeechQueue = mutableListOf<String>()

    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening: Boolean = false

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val viLocale = Locale("vi", "VN")
                val langResult = tts?.setLanguage(viLocale)
                if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.language = Locale.getDefault()
                }
                tts?.setSpeechRate(1.0f)
                tts?.setPitch(1.0f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        onSpeakingStateChanged(true)
                    }

                    override fun onDone(utteranceId: String?) {
                        onSpeakingStateChanged(false)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        onSpeakingStateChanged(false)
                    }
                })
                isTtsReady = true
                flushPendingSpeech()
            } else {
                isTtsReady = false
            }
        }
    }

    fun speak(text: String, flushQueue: Boolean = true) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return

        if (!isTtsReady || tts == null) {
            if (flushQueue) pendingSpeechQueue.clear()
            pendingSpeechQueue.add(cleanText)
            return
        }

        val queueMode = if (flushQueue) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val utteranceId = UUID.randomUUID().toString()
        onSpeakingStateChanged(true)
        tts?.speak(cleanText, queueMode, null, utteranceId)
    }

    fun stopSpeaking() {
        tts?.stop()
        pendingSpeechQueue.clear()
        onSpeakingStateChanged(false)
    }

    fun startListening(promptHint: String = "Đang nghe lệnh...") {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onVoiceError("Thiết bị chưa hỗ trợ nhận diện giọng nói")
            return
        }

        stopSpeaking()

        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(createRecognitionListener())
            }
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "vi-VN")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PROMPT, promptHint)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }

        try {
            speechRecognizer?.startListening(intent)
            isListening = true
            onListeningStateChanged(true)
        } catch (e: Exception) {
            isListening = false
            onListeningStateChanged(false)
            onVoiceError("Không thể khởi động micro: ${e.message ?: "lỗi không xác định"}")
        }
    }

    fun stopListening() {
        if (isListening) {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
            }
        }
        isListening = false
        onListeningStateChanged(false)
    }

    fun release() {
        stopListening()
        speechRecognizer?.destroy()
        speechRecognizer = null

        tts?.stop()
        tts?.shutdown()
        tts = null
        isTtsReady = false
        pendingSpeechQueue.clear()
        onSpeakingStateChanged(false)
    }

    private fun flushPendingSpeech() {
        if (pendingSpeechQueue.isEmpty()) return
        val items = pendingSpeechQueue.toList()
        pendingSpeechQueue.clear()
        items.forEachIndexed { index, text ->
            speak(text, flushQueue = index == 0)
        }
    }

    private fun createRecognitionListener(): RecognitionListener {
        return object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
                onListeningStateChanged(true)
            }

            override fun onBeginningOfSpeech() {
                onPartialResult("Đang nghe...")
            }

            override fun onRmsChanged(rmsdB: Float) = Unit

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                isListening = false
                onListeningStateChanged(false)
            }

            override fun onError(error: Int) {
                isListening = false
                onListeningStateChanged(false)
                val message = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "Không nghe rõ, hãy thử lại"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Hết thời gian chờ giọng nói"
                    SpeechRecognizer.ERROR_AUDIO -> "Lỗi thu âm từ micro"
                    SpeechRecognizer.ERROR_CLIENT -> "Đã hủy phiên nghe"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Thiếu quyền ghi âm (RECORD_AUDIO)"
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Lỗi mạng khi nhận diện giọng nói"
                    SpeechRecognizer.ERROR_SERVER -> "Máy chủ nhận diện giọng nói bận"
                    else -> "Lỗi nhận diện giọng nói ($error)"
                }
                onVoiceError(message)
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                onListeningStateChanged(false)
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = matches?.firstOrNull()?.trim().orEmpty()
                if (best.isNotEmpty()) {
                    onFinalResult(best)
                } else {
                    onVoiceError("Không nhận được nội dung giọng nói")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull()?.trim().orEmpty()
                if (partial.isNotEmpty()) {
                    onPartialResult(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        }
    }
}
