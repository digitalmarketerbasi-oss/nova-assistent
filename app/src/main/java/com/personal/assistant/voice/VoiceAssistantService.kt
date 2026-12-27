package com.personal.assistant.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import com.personal.assistant.LockscreenActivity
import com.personal.assistant.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

class VoiceAssistantService : Service(), TextToSpeech.OnInitListener {

    private lateinit var repository: VoiceRepository
    private lateinit var commandEngine: CommandEngine
    private lateinit var audioManager: AudioManager
    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var isListening = false
    private var isSpeaking = false
    private var awaitingCommandUntil = 0L

    companion object {
        const val CHANNEL_ID = "nova_assistant_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.personal.assistant.START"
        const val ACTION_STOP = "com.personal.assistant.STOP"

        val isRunningFlow = MutableStateFlow(false)
        val statusFlow = MutableStateFlow("Waiting for 'Hey Bassi'")
        val transcriptFlow = MutableStateFlow("")

        var isRunning: Boolean
            get() = isRunningFlow.value
            set(value) { isRunningFlow.value = value }

        var lastStatus: String
            get() = statusFlow.value
            set(value) { statusFlow.value = value }

        var lastTranscript: String
            get() = transcriptFlow.value
            set(value) { transcriptFlow.value = value }
    }

    override fun onCreate() {
        super.onCreate()
        repository = VoiceRepository(this)
        commandEngine = CommandEngine(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        tts = TextToSpeech(this, this)
        createNotificationChannel()
        acquireWakeLock()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, buildNotification("Listening in Malayalam for wake word"))
        isRunning = true
        lastStatus = "Waiting for '${repository.wakeWord}' / 'ഹേ ബാസി'"
        scheduleListen(500L)
        return START_STICKY
    }

    private fun isAudioBusy(): Boolean {
        if (isSpeaking) return false
        val inCall = audioManager.mode != AudioManager.MODE_NORMAL
        val playingAudio = audioManager.isMusicActive
        return inCall || playingAudio
    }

    private fun wakeTriggers(): List<String> {
        val custom = repository.wakeWord.lowercase(Locale.getDefault()).trim()
        return listOf(
            custom,
            "hey bassi", "hey basi", "hey basy", "hey bossy",
            "hi bassi", "hi basi", "hello bassi", "bassi", "basi",
            "ഹേ ബാസി", "ഹേയ് ബാസി", "ഹായ് ബാസി", "ഹലോ ബാസി",
            "ബാസി", "ബസി", "ബസ്സി", "നോവ", "nova"
        ).filter { it.isNotEmpty() }.distinct()
    }

    private fun findWakeWordMatch(candidates: List<String>): String? {
        val triggers = wakeTriggers()
        for (candidate in candidates) {
            val lower = candidate.lowercase(Locale.getDefault()).trim()
            if (triggers.any { lower.contains(it) }) {
                return candidate.trim()
            }
        }
        return null
    }

    private fun extractCommand(spoken: String): String {
        val lower = spoken.lowercase(Locale.getDefault()).trim()
        for (t in wakeTriggers().sortedByDescending { it.length }) {
            if (lower.contains(t)) {
                val idx = lower.indexOf(t)
                return spoken.substring(idx + t.length).trim(' ', ',', '.', '!', '?', ':')
            }
        }
        return ""
    }

    private fun scheduleListen(delayMs: Long) {
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (!isRunning || isListening || isSpeaking) return@postDelayed
            if (isAudioBusy()) {
                lastStatus = "Paused (call / WhatsApp voice playing)"
                scheduleListen(2500L)
                return@postDelayed
            }
            startSpeechSession()
        }, delayMs)
    }

    private fun startSpeechSession() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            lastStatus = "Speech recognition unavailable"
            return
        }
        try {
            isListening = true
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        val awaiting = System.currentTimeMillis() < awaitingCommandUntil
                        lastStatus = if (awaiting) {
                            "കേൾക്കുന്നു... കമാൻഡ് പറയൂ"
                        } else {
                            "Waiting for '${repository.wakeWord}' / 'ഹേ ബാസി'..."
                        }
                    }

                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}

                    override fun onError(error: Int) {
                        isListening = false
                        val retryMs = when (error) {
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 2500L
                            SpeechRecognizer.ERROR_NO_MATCH,
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 800L
                            else -> 1800L
                        }
                        scheduleListen(retryMs)
                    }

                    override fun onResults(results: Bundle?) {
                        isListening = false
                        val candidates = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.map { it.trim() }
                            ?.filter { it.isNotEmpty() }
                            .orEmpty()

                        if (candidates.isEmpty()) {
                            scheduleListen(800L)
                            return
                        }

                        val awaitingFollowUp = System.currentTimeMillis() < awaitingCommandUntil
                        val wakeMatchedText = findWakeWordMatch(candidates)

                        if (wakeMatchedText != null) {
                            // Wake word heard (English or Malayalam)
                            awaitingCommandUntil = 0L
                            lastTranscript = wakeMatchedText
                            val cmd = extractCommand(wakeMatchedText)
                            if (cmd.isNotEmpty()) {
                                handleUserCommand(cmd)
                            } else {
                                // Open 12-second follow-up window so next sentence doesn't need wake word!
                                awaitingCommandUntil = System.currentTimeMillis() + 12_000L
                                val promptReply = "അതെ ബാസി, പറയൂ! ഞാൻ കേൾക്കുന്നു."
                                lastStatus = promptReply
                                speak(promptReply)
                                showLockscreenOverlay(promptReply)
                            }
                        } else if (awaitingFollowUp) {
                            // Follow-up command immediately after wake word!
                            awaitingCommandUntil = 0L
                            val spoken = candidates.first()
                            lastTranscript = spoken
                            handleUserCommand(spoken)
                        } else {
                            scheduleListen(800L)
                        }
                    }
                })
            }
            val recIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ml-IN")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ml-IN")
                putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            }
            speechRecognizer?.startListening(recIntent)
        } catch (e: Exception) {
            isListening = false
            lastStatus = "Mic error: ${e.message}"
            scheduleListen(3000L)
        }
    }

    private fun handleUserCommand(cmd: String) {
        // 1. Check real device actions first (apps, torch, volume, search, battery, time, etc.)
        val deviceReply = commandEngine.executeDeviceAction(cmd, "ബാസി")
        if (deviceReply != null) {
            lastStatus = deviceReply
            speak(deviceReply)
            showLockscreenOverlay(deviceReply)
            return
        }

        // 2. Hybrid Online AI (Gemini) in background when API key is configured
        val apiKey = repository.geminiApiKey
        if (apiKey.isNotBlank()) {
            lastStatus = "ആലോചിക്കുന്നു... (Gemini AI)"
            serviceScope.launch {
                val aiReply = OnlineBrain.askGemini(cmd, apiKey)
                val finalReply = aiReply ?: commandEngine.execute(cmd, "ബാസി")
                lastStatus = finalReply
                speak(finalReply)
                showLockscreenOverlay(finalReply)
            }
        } else {
            val offlineReply = commandEngine.execute(cmd, "ബാസി")
            lastStatus = offlineReply
            speak(offlineReply)
            showLockscreenOverlay(offlineReply)
        }
    }

    private fun showLockscreenOverlay(message: String) {
        val overlayIntent = Intent(this, LockscreenActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("status_text", message)
        }
        try {
            startActivity(overlayIntent)
        } catch (_: Exception) {
        }
    }

    private fun speak(text: String) {
        isSpeaking = true
        val engine = tts
        if (engine == null) {
            isSpeaking = false
            scheduleListen(1200L)
            return
        }
        val params = Bundle()
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "nova_bg_reply")
        // Safety fallback in case TTS callback doesn't fire on some ROMs
        mainHandler.postDelayed({
            if (isSpeaking) {
                isSpeaking = false
                scheduleListen(600L)
            }
        }, 12_000L)
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NovaAssistant::MicWakeLock").apply {
            acquire(10 * 60 * 1000L)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Nova Voice Assistant",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Nova Assistant")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("ml", "IN")
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    isSpeaking = true
                }

                override fun onDone(utteranceId: String?) {
                    isSpeaking = false
                    scheduleListen(400L)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    isSpeaking = false
                    scheduleListen(800L)
                }
            })
        }
    }

    override fun onDestroy() {
        isRunning = false
        isListening = false
        isSpeaking = false
        lastStatus = "Stopped"
        serviceScope.cancel()
        mainHandler.removeCallbacksAndMessages(null)
        speechRecognizer?.destroy()
        tts?.shutdown()
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
