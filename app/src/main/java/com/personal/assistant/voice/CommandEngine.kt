package com.personal.assistant.voice

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CommandEngine(private val context: Context) {

    fun execute(rawText: String, speakerName: String?): String {
        val text = rawText.lowercase(Locale.getDefault()).trim()
        val name = if (!speakerName.isNullOrBlank()) speakerName else "boss"

        return when {
            // Device Actions
            text.contains("time") || text.contains("samayam") -> {
                val now = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                "Ippol samayam $now aanu, $name."
            }
            text.contains("date") || text.contains("thiyathi") || text.contains("day") -> {
                val today = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault()).format(Date())
                "Innu $today aanu."
            }
            text.contains("battery") || text.contains("charge") -> {
                val pct = getBatteryLevel()
                val note = if (pct < 25) " Charge kuravaanu, charger kuthikko." else " Nalla charge und."
                "Ningalude phone battery $pct percent aanu.$note"
            }
            text.contains("torch on") || text.contains("flashlight on") || text.contains("flash on") -> {
                setTorch(true)
                "Torch on aakki."
            }
            text.contains("torch off") || text.contains("flashlight off") || text.contains("flash off") -> {
                setTorch(false)
                "Torch off aakki."
            }
            text.contains("camera") || text.contains("photo") || text.contains("selfie") -> {
                launchIntent(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
                "Camera open cheyyunnu."
            }
            text.contains("youtube") -> openApp("com.google.android.youtube", "YouTube")
            text.contains("whatsapp") -> openApp("com.whatsapp", "WhatsApp")
            text.contains("instagram") -> openApp("com.instagram.android", "Instagram")
            text.contains("maps") || text.contains("map") -> openApp("com.google.android.apps.maps", "Google Maps")
            text.contains("wifi") || text.contains("wi-fi") -> {
                launchIntent(Intent(Settings.ACTION_WIFI_SETTINGS))
                "Wi-Fi settings open cheyyunnu."
            }
            text.contains("bluetooth") -> {
                launchIntent(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                "Bluetooth settings open cheyyunnu."
            }
            text.contains("settings") -> {
                launchIntent(Intent(Settings.ACTION_SETTINGS))
                "Settings open cheyyunnu."
            }
            text.contains("alarm") -> {
                launchIntent(Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                })
                "Alarm set cheyyan open aakki."
            }
            text.contains("timer") -> {
                launchIntent(Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, 60)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                })
                "Timer open aakki, ethra neram venamenkil set cheyyoo."
            }

            // Conversational Voice Agent Replies
            text.contains("hello") || text.contains("hi") || text.contains("hey") || text.contains("namaskaram") ->
                "Hey $name! Njan ivide und, enthaanu sahayam vendath?"
            text.contains("sugamano") || text.contains("how are you") || text.contains("vishesham") ->
                "Enikku super aanu $name! Ningalude phone ellam smooth aayi pokunnund. Ningalkku engane und?"
            text.contains("good morning") || text.contains("suprabhatham") ->
                "Good morning $name! Innathe divasam kidilam aakatte."
            text.contains("good night") || text.contains("shubarathri") ->
                "Good night $name! Nannayi urangikko, naale kaanam."
            text.contains("who are you") || text.contains("your name") || text.contains("nee aara") ->
                "Njan Nova aanu — ningalude personal offline voice assistant."
            text.contains("help") || text.contains("what can you do") || text.contains("enthokke") ->
                "Enikku YouTube, WhatsApp, Instagram, Camera open cheyyanum, torch on-off aakkanum, battery, time, date parayanum, pinne ningalodu thirichu samsarikkanum kazhiyum."
            text.contains("joke") || text.contains("thamasha") ->
                "Oru phone charger mattoru charger-nodu chodichu: ninakku power illathappol entha cheyyuka? Mattethu paranju: njan chill aayi plug-in cheyyum!"
            text.contains("thank") || text.contains("thanks") || text.contains("nanni") ->
                "You're always welcome $name! Eppo venamenkilum vilicholu."
            text.contains("sad") || text.contains("bored") || text.contains("stress") ->
                "Tension adikanda $name, kurachu vellam kudichu deep breath edukku. Oru music kekkano, allengil YouTube open cheyyano?"
            text.contains("bye") || text.contains("see you") ->
                "Okay $name, pinne kaanam! Stay awesome."
            else ->
                "Ningal paranjathu '$rawText' ennalle? Athu oru phone task aayitt enikku manasilayilla — 'open youtube', 'torch on', 'battery', allengil 'joke' ennu try cheythu nokkoo."
        }
    }

    private fun openApp(packageName: String, label: String): String {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        return if (intent != null) {
            launchIntent(intent)
            "$label open cheyyunnu."
        } else {
            "$label ee phone-il install cheythittilla."
        }
    }

    private fun launchIntent(intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun setTorch(enabled: Boolean) {
        try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull() ?: return
            cm.setTorchMode(cameraId, enabled)
        } catch (_: Exception) {
        }
    }

    private fun getBatteryLevel(): Int {
        val status = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = status?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = status?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level >= 0 && scale > 0) (level * 100 / scale) else 0
    }
}
