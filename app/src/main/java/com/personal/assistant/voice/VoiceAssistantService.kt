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
import androidx.core.app.NotificationCompat
import com.personal.assistant.LockscreenActivity
import com.personal.assistant.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale

class VoiceAssistantService : Service(), TextToSpeech.OnInitListener {

    private lateinit var repository: VoiceRepository
    private lateinit var commandEngine: CommandEngine
    private lateinit var audioManager: AudioManager
    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isListening = false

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
        startForeground(NOTIFICATION_ID, buildNotification("Waiting for wake word"))
        isRunning = true
        lastStatus = "Waiting for '${repository.wakeWord}'"
        scheduleListen(500L)
        return START_STICKY
    }

    private fun isAudioBusy(): Boolean {
        val inCall = audioManager.mode != AudioManager.MODE_NORMAL
        val playingAudio = audioManager.isMusicActive
        return inCall || playingAudio
    }

    private fun matchesWakeWord(spoken: String): Boolean {
        val text = spoken.lowercase(Locale.getDefault())
        val customWake = repository.wakeWord.lowercase(Locale.getDefault()).trim()
        if (customWake.isNotEmpty() && text.contains(customWake)) return true
        // Accept common speech-to-text spellings of "Hey Bassi"
        return text.contains("hey bassi") ||
            text.contains("hey basi") ||
            text.contains("hey basy") ||
            text.contains("hey bossy") ||
            text.contains("hi bassi") ||
            text.contains("hi basi")
    }

    private fun extractCommand(spoken: String): String {
        val text = spoken.lowercase(Locale.getDefault())
        val triggers = listOf(
            repository.wakeWord.lowercase(Locale.getDefault()).trim(),
            "hey bassi", "hey basi", "hey basy", "hey bossy", "hi bassi", "hi basi"
        ).filter { it.isNotEmpty() }
        for (t in triggers) {
            if (text.contains(t)) {
                return text.substringAfter(t).trim()
            }
        }
        return ""
    }

    private fun scheduleListen(delayMs: Long) {
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (!isRunning || isListening) return@postDelayed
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
                        lastStatus = "Waiting for '${repository.wakeWord}'..."
                    }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}

                    override fun onError(error: Int) {
                        isListening = false
                        val retryMs = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 3000L else 1800L
                        scheduleListen(retryMs)
                    }

                    override fun onResults(results: Bundle?) {
                        isListening = false
                        val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()?.trim().orEmpty()
                        if (heard.isNotEmpty() && matchesWakeWord(heard)) {
                            // Only activate when wake word is heard!
                            lastTranscript = heard
                            val cmd = extractCommand(heard)
                            val reply = if (cmd.isNotEmpty()) {
                                commandEngine.execute(cmd, "Bassi")
                            } else {
                                "Yes Bassi, parayu! Njan kelkkunnu."
                            }
                            lastStatus = reply
                            speak(reply)
                            showLockscreenOverlay(reply)
                        }
                        scheduleListen(1500L)
                    }
                })
            }
            val recIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            }
            speechRecognizer?.startListening(recIntent)
        } catch (e: Exception) {
            isListening = false
            lastStatus = "Mic error: ${e.message}"
            scheduleListen(3000L)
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
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nova_bg_reply")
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
        }
    }

    override fun onDestroy() {
        isRunning = false
        isListening = false
        lastStatus = "Stopped"
        mainHandler.removeCallbacksAndMessages(null)
        speechRecognizer?.destroy()
        tts?.shutdown()
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
