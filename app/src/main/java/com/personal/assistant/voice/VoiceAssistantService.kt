package com.personal.assistant.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import com.personal.assistant.LockscreenActivity
import com.personal.assistant.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

class VoiceAssistantService : Service(), TextToSpeech.OnInitListener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var repository: VoiceRepository
    private lateinit var verifier: SpeakerVerifier
    private lateinit var commandEngine: CommandEngine
    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var isListeningLoopActive = false

    companion object {
        const val CHANNEL_ID = "nova_assistant_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.personal.assistant.START"
        const val ACTION_STOP = "com.personal.assistant.STOP"
        const val ACTION_TRIGGER_ONCE = "com.personal.assistant.TRIGGER_ONCE"
        @Volatile var isRunning: Boolean = false
        @Volatile var lastStatus: String = "Stopped"
        @Volatile var lastTranscript: String = ""
    }

    override fun onCreate() {
        super.onCreate()
        repository = VoiceRepository(this)
        verifier = SpeakerVerifier(repository)
        commandEngine = CommandEngine(this)
        tts = TextToSpeech(this, this)
        createNotificationChannel()
        acquireWakeLock()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TRIGGER_ONCE -> {
                startForeground(NOTIFICATION_ID, buildNotification("Listening for command..."))
                isRunning = true
                verifyAndListenCommand()
            }
            else -> {
                startForeground(NOTIFICATION_ID, buildNotification("Offline voice guard active"))
                isRunning = true
                lastStatus = "Listening in background"
                if (!isListeningLoopActive) {
                    isListeningLoopActive = true
                    startWakeWordLoop()
                }
            }
        }
        return START_STICKY
    }

    private fun startWakeWordLoop() {
        serviceScope.launch {
            while (isListeningLoopActive && isRunning) {
                startOfflineSpeechRecognition()
                delay(4500L)
            }
        }
    }

    private fun startOfflineSpeechRecognition() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            lastStatus = "SpeechRecognizer unavailable on device"
            return
        }
        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onError(error: Int) {}
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val heard = matches?.firstOrNull()?.trim() ?: return
                        lastTranscript = heard
                        val wake = repository.wakeWord
                        if (heard.lowercase(Locale.getDefault()).contains(wake)) {
                            val cleanCmd = heard.lowercase(Locale.getDefault())
                                .substringAfter(wake)
                                .trim()
                            verifyAndExecute(cleanCmd.ifEmpty { null })
                        }
                    }
                })
            }

            val recIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            }
            speechRecognizer?.startListening(recIntent)
        } catch (_: Exception) {
        }
    }

    private fun verifyAndListenCommand() {
        verifyAndExecute(null)
    }

    private fun verifyAndExecute(commandAfterWake: String?) {
        serviceScope.launch {
            val hasProfiles = repository.getProfiles().isNotEmpty()
            var speakerName: String? = null
            if (hasProfiles) {
                lastStatus = "Verifying voiceprint..."
                val sample = verifier.recordSample(durationMs = 1800L)
                val match = verifier.identifySpeaker(sample)
                if (match.profile == null) {
                    lastStatus = "Rejected unknown voice (${(match.score * 100).toInt()}%)"
                    return@launch
                }
                speakerName = match.profile.name
                lastStatus = "Verified: $speakerName (${(match.score * 100).toInt()}%)"
            }

            showLockscreenOverlay(commandAfterWake ?: "Listening...")
            if (!commandAfterWake.isNullOrBlank()) {
                val reply = commandEngine.execute(commandAfterWake, speakerName)
                lastStatus = reply
                speak(reply)
            } else {
                speak("Enthenkilum parayu")
            }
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
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nova_reply")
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
                "Nova Offline Voice Assistant",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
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
            tts?.language = Locale.getDefault()
        }
    }

    override fun onDestroy() {
        isRunning = false
        isListeningLoopActive = false
        lastStatus = "Stopped"
        speechRecognizer?.destroy()
        tts?.shutdown()
        wakeLock?.let { if (it.isHeld) it.release() }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
