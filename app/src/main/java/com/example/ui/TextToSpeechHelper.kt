package com.example.ui

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

class TextToSpeechHelper(context: Context) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var isReady = false

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("id", "ID"))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.e("TextToSpeechHelper", "Indonesian language is not supported or missing data. Falling back to English.")
                tts?.setLanguage(Locale.US)
            }
            isReady = true
        } else {
            Log.e("TextToSpeechHelper", "TTS Initialization failed!")
        }
    }

    fun speak(text: String, pitch: Float = 1.0f, speed: Float = 1.0f) {
        if (isReady && tts != null) {
            try {
                tts?.setPitch(pitch)
                tts?.setSpeechRate(speed)
                // Use absolute clean text without emojis for TTS to avoid reading emoji names aloud!
                val cleanText = text.replace(Regex("[\\p{So}\\p{Cn}]"), "")
                tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "CampBuddyTTS")
            } catch (e: Exception) {
                Log.e("TextToSpeechHelper", "Error speaking text", e)
            }
        }
    }

    fun stop() {
        if (isReady && tts != null) {
            tts?.stop()
        }
    }

    fun shutdown() {
        if (tts != null) {
            tts?.stop()
            tts?.shutdown()
            tts = null
        }
    }
}
