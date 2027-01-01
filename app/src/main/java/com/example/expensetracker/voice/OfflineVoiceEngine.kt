package com.example.expensetracker.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale
import java.util.concurrent.Executors

data class OfflineSpeechStatus(
    val isServiceAvailable: Boolean = false,
    val installedLanguages: List<String> = emptyList(),
    val activeLocaleTag: String? = null,
    val needsLanguagePack: Boolean = false
)

class OfflineVoiceEngine(
    context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onPartialText: (String) -> Unit,
    private val onFinalText: (String) -> Unit,
    private val onError: (message: String, showDownloadAction: Boolean) -> Unit,
    private val onStatusChanged: (OfflineSpeechStatus) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var isTtsReady = false

    private val candidateLocales: List<String> = listOf(
        "en-IN",
        "en-US",
        Locale.getDefault().toLanguageTag()
    ).distinct()

    private var activeLocaleIndex = 0
    private var currentStatus = OfflineSpeechStatus(
        isServiceAvailable = isServicePresent()
    )

    val isOnDeviceSupported: Boolean
        get() = currentStatus.isServiceAvailable

    init {
        onStatusChanged(currentStatus)
        textToSpeech = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val indiaLocale = Locale.Builder().setLanguage("en").setRegion("IN").build()
                val res = textToSpeech?.setLanguage(indiaLocale)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    textToSpeech?.setLanguage(Locale.getDefault())
                }
                isTtsReady = true
            }
        }
        checkInstalledOfflineModels()
    }

    private fun isServicePresent(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
        } else {
            SpeechRecognizer.isRecognitionAvailable(appContext)
        }

    private fun checkInstalledOfflineModels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val recognizer = ensureRecognizer() ?: return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        try {
            recognizer.checkRecognitionSupport(
                intent,
                Executors.newSingleThreadExecutor(),
                object : RecognitionSupportCallback {
                    override fun onSupportResult(support: RecognitionSupport) {
                        val installed = support.installedOnDeviceLanguages
                        val preferred = installed.firstOrNull { it.equals("en-IN", ignoreCase = true) }
                            ?: installed.firstOrNull { it.equals("en-US", ignoreCase = true) }
                            ?: installed.firstOrNull { it.startsWith("en", ignoreCase = true) }
                            ?: installed.firstOrNull()
                        currentStatus = OfflineSpeechStatus(
                            isServiceAvailable = true,
                            installedLanguages = installed,
                            activeLocaleTag = preferred,
                            needsLanguagePack = preferred == null
                        )
                        onStatusChanged(currentStatus)
                    }

                    override fun onError(error: Int) {
                        currentStatus = currentStatus.copy(needsLanguagePack = false)
                        onStatusChanged(currentStatus)
                    }
                }
            )
        } catch (_: Throwable) {
            // Device may not implement checkRecognitionSupport; fallback handles it at runtime
        }
    }

    private fun ensureRecognizer(): SpeechRecognizer? {
        if (speechRecognizer != null) return speechRecognizer
        val recognizer = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
            ) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
            } else if (SpeechRecognizer.isRecognitionAvailable(appContext)) {
                SpeechRecognizer.createSpeechRecognizer(appContext)
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } ?: return null

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                onListeningChanged(true)
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                onListeningChanged(false)
            }

            override fun onError(error: Int) {
                onListeningChanged(false)
                val isLangError = error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                    error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE

                // Automatically try fallback offline English locale (e.g. en-IN -> en-US)
                if (isLangError && activeLocaleIndex + 1 < candidateLocales.size) {
                    activeLocaleIndex++
                    startListeningWithLocale(candidateLocales[activeLocaleIndex])
                    return
                }

                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH ->
                        onError("Didn't catch that. Tap the mic to try again or type your command below.", false)
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        onError("No speech heard. Tap the mic when you're ready.", false)
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                        currentStatus = currentStatus.copy(needsLanguagePack = true)
                        onStatusChanged(currentStatus)
                        onError(
                            "Offline English voice pack is not downloaded on this device. Tap below to install it once — or type commands offline anytime.",
                            true
                        )
                    }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        onError("Microphone permission is required for voice commands.", false)
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                        onError("Mic is busy. Wait a second and tap again.", false)
                    else ->
                        onError("Voice input unavailable right now. You can still type commands below offline.", false)
                }
            }

            override fun onResults(results: Bundle?) {
                onListeningChanged(false)
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = matches?.firstOrNull()?.trim()
                if (!best.isNullOrEmpty()) {
                    onFinalText(best)
                } else {
                    onError("Couldn't understand the speech. Please try again.", false)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (!partial.isNullOrEmpty()) {
                    onPartialText(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        speechRecognizer = recognizer
        return recognizer
    }

    fun startListening() {
        val preferredInstalled = currentStatus.activeLocaleTag
        activeLocaleIndex = 0
        val startLocale = preferredInstalled ?: candidateLocales.first()
        startListeningWithLocale(startLocale)
    }

    private fun startListeningWithLocale(localeTag: String) {
        val recognizer = ensureRecognizer()
        if (recognizer == null) {
            onError(
                "No on-device speech recognizer found on this device. Tap below to check Voice Input settings, or type commands below offline.",
                true
            )
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            // Strictly offline on-device recognition (no internet required).
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        try {
            textToSpeech?.stop()
            recognizer.startListening(intent)
            onListeningChanged(true)
        } catch (_: Throwable) {
            onListeningChanged(false)
            onError("Couldn't start offline microphone listener. You can type your command below.", true)
        }
    }

    fun triggerOfflinePackDownload() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val recognizer = ensureRecognizer()
            if (recognizer != null) {
                try {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    }
                    recognizer.triggerModelDownload(intent)
                    return
                } catch (_: Throwable) {
                    // Fall through to opening settings
                }
            }
        }
        openVoiceInputSettings()
    }

    fun openVoiceInputSettings() {
        val intents = listOf(
            Intent("com.android.settings.TTS_SETTINGS"),
            Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
            Intent(Settings.ACTION_INPUT_METHOD_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in intents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                appContext.startActivity(intent)
                return
            } catch (_: Throwable) {
                // try next
            }
        }
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
        } catch (_: Throwable) {
            // ignore
        }
        onListeningChanged(false)
    }

    fun speak(text: String) {
        if (isTtsReady && text.isNotBlank()) {
            textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "voice_reply")
        }
    }

    fun destroy() {
        try {
            speechRecognizer?.destroy()
            speechRecognizer = null
        } catch (_: Throwable) {
            // ignore
        }
        try {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
            textToSpeech = null
        } catch (_: Throwable) {
            // ignore
        }
    }
}
