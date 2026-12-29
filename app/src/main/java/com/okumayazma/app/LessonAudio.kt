package com.okumayazma.app

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

class LessonAudio(private val context: Context) : AutoCloseable {
    companion object {
        val Turkish: Locale = Locale.forLanguageTag("tr-TR")
    }

    private var player: MediaPlayer? = null
    private var recognizer: SpeechRecognizer? = null
    private var recordingTimeout: Runnable? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var offlineVoiceReady = false
    var listening by mutableStateOf(false)
        private set
    private val tts = TextToSpeech(context) { status ->
        handler.post { if (status == TextToSpeech.SUCCESS) configureVoice() }
    }

    private fun configureVoice() {
        val voice = tts.voices?.firstOrNull {
            it.locale.language == Turkish.language &&
                !it.isNetworkConnectionRequired &&
                !it.features.contains("notInstalled")
        }
        offlineVoiceReady = voice != null && tts.setVoice(voice) == TextToSpeech.SUCCESS
        tts.setSpeechRate(0.8f)
    }

    fun play(key: String, fallback: String) {
        stopListening()
        stopPlayback()
        val ready = runCatching {
            val media = MediaPlayer()
            player = media
            context.assets.openFd("voice/$key.wav").use {
                media.setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
            media.setOnCompletionListener { if (player === it) stopPlayback() }
            media.prepare()
            media.start()
        }.isSuccess
        if (!ready) {
            stopPlayback()
            if (offlineVoiceReady) tts.speak(fallback, TextToSpeech.QUEUE_FLUSH, null, key)
        }
    }

    fun speakText(text: String, backupRecording: String): Boolean {
        stopListening()
        stopPlayback()
        if (offlineVoiceReady &&
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "dynamic") == TextToSpeech.SUCCESS
        ) return true
        play(backupRecording, "")
        return false
    }

    private fun stopPlayback() {
        player?.release()
        player = null
        tts.stop()
    }

    fun listen(result: (List<String>?) -> Unit): Boolean {
        stopPlayback()
        stopListening()
        if (Build.VERSION.SDK_INT < 31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            return false
        }
        val active = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }
            .getOrNull() ?: return false
        recognizer = active
        fun finish(words: List<String>?) {
            if (recognizer !== active) return
            stopListening()
            result(words)
        }
        active.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
            override fun onResults(results: Bundle?) =
                finish(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))

            override fun onError(error: Int) = finish(
                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                    emptyList() else null,
            )
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Turkish.toLanguageTag())
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        if (runCatching { active.startListening(intent) }.isFailure) {
            stopListening()
            return false
        }
        recordingTimeout = Runnable { finish(emptyList()) }.also { handler.postDelayed(it, 9_000) }
        listening = true
        return true
    }

    fun stopListening() {
        recordingTimeout?.let(handler::removeCallbacks)
        recordingTimeout = null
        val active = recognizer
        recognizer = null
        listening = false
        active?.cancel()
        active?.destroy()
    }

    fun pause() {
        stopListening()
        stopPlayback()
    }

    override fun close() {
        pause()
        handler.removeCallbacksAndMessages(null)
        tts.shutdown()
    }
}
