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
        val greetPrefix = if (!speakerName.isNullOrBlank()) "$speakerName, " else ""

        return when {
            text.contains("time") || text.contains("samayam") -> {
                val now = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                "${greetPrefix}ippol samayam $now aanu."
            }

            text.contains("date") || text.contains("thiyathi") -> {
                val today = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault()).format(Date())
                "${greetPrefix}innu $today aanu."
            }

            text.contains("battery") -> {
                val pct = getBatteryLevel()
                "${greetPrefix}phone battery $pct percent aanu."
            }

            text.contains("torch on") || text.contains("flashlight on") || text.contains("flash on") -> {
                setTorch(true)
                "Torch on aakki."
            }

            text.contains("torch off") || text.contains("flashlight off") || text.contains("flash off") -> {
                setTorch(false)
                "Torch off aakki."
            }

            text.contains("camera") -> {
                launchIntent(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
                "Camera open cheyyunnu."
            }

            text.contains("youtube") -> {
                openApp("com.google.android.youtube", "YouTube")
            }

            text.contains("whatsapp") -> {
                openApp("com.whatsapp", "WhatsApp")
            }

            text.contains("settings") -> {
                launchIntent(Intent(Settings.ACTION_SETTINGS))
                "Settings open cheyyunnu."
            }

            text.contains("wifi") || text.contains("wi-fi") -> {
                launchIntent(Intent(Settings.ACTION_WIFI_SETTINGS))
                "Wi-Fi settings open cheyyunnu."
            }

            text.contains("alarm") -> {
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                }
                launchIntent(intent)
                "Alarm open cheyyunnu."
            }

            text.contains("timer") -> {
                val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, 60)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                }
                launchIntent(intent)
                "Timer set cheyyan open aakki."
            }

            else -> {
                "${greetPrefix}ningal paranjathu: $rawText"
            }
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
