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
        val name = if (!speakerName.isNullOrBlank()) speakerName else "ബാസി"

        return when {
            text.contains("time") || text.contains("samayam") || text.contains("സമയം") -> {
                val now = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                "ഇപ്പോൾ സമയം $now ആണ്, $name."
            }
            text.contains("date") || text.contains("thiyathi") || text.contains("day") || text.contains("തീയതി") -> {
                val today = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault()).format(Date())
                "ഇന്ന് $today ആണ്."
            }
            text.contains("battery") || text.contains("charge") || text.contains("ബാറ്ററി") -> {
                val pct = getBatteryLevel()
                val note = if (pct < 25) " ചാർജ് കുറവാണ്, ചാർജർ കുത്തിക്കോളൂ." else " നല്ല ചാർജ് ഉണ്ട്."
                "നിങ്ങളുടെ ഫോൺ ബാറ്ററി $pct ശതമാനമാണ്.$note"
            }
            text.contains("torch on") || text.contains("flashlight on") || text.contains("flash on") -> {
                setTorch(true)
                "ടോർച്ച് ഓൺ ആക്കി."
            }
            text.contains("torch off") || text.contains("flashlight off") || text.contains("flash off") -> {
                setTorch(false)
                "ടോർച്ച് ഓഫ് ആക്കി."
            }
            text.contains("camera") || text.contains("photo") || text.contains("selfie") || text.contains("ക്യാമറ") -> {
                launchIntent(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
                "ക്യാമറ തുറക്കുന്നു."
            }
            text.contains("youtube") || text.contains("യൂട്യൂബ്") -> openApp("com.google.android.youtube", "യൂട്യൂബ്")
            text.contains("whatsapp") || text.contains("വാട്സാപ്പ്") -> openApp("com.whatsapp", "വാട്സാപ്പ്")
            text.contains("instagram") || text.contains("ഇൻസ്റ്റാഗ്രാം") -> openApp("com.instagram.android", "ഇൻസ്റ്റാഗ്രാം")
            text.contains("maps") || text.contains("map") -> openApp("com.google.android.apps.maps", "ഗൂഗിൾ മാപ്സ്")
            text.contains("wifi") || text.contains("wi-fi") -> {
                launchIntent(Intent(Settings.ACTION_WIFI_SETTINGS))
                "വൈഫൈ സെറ്റിംഗ്സ് തുറക്കുന്നു."
            }
            text.contains("bluetooth") -> {
                launchIntent(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                "ബ്ലൂടൂത്ത് സെറ്റിംഗ്സ് തുറക്കുന്നു."
            }
            text.contains("settings") -> {
                launchIntent(Intent(Settings.ACTION_SETTINGS))
                "സെറ്റിംഗ്സ് തുറക്കുന്നു."
            }
            text.contains("alarm") || text.contains("അലാറം") -> {
                launchIntent(Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                })
                "അലാറം സെറ്റ് ചെയ്യാൻ തുറന്നു."
            }
            text.contains("timer") -> {
                launchIntent(Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, 60)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                })
                "ടൈമർ തുറന്നു, സമയം സെറ്റ് ചെയ്തോളൂ."
            }
            text.contains("hello") || text.contains("hi") || text.contains("hey") || text.contains("namaskaram") || text.contains("ഹലോ") ->
                "ഹലോ $name! ഞാൻ ഇവിടെയുണ്ട്, എന്താണ് സഹായം വേണ്ടത്?"
            text.contains("sugamano") || text.contains("how are you") || text.contains("vishesham") || text.contains("സുഖമാണോ") ->
                "എനിക്ക് വളരെ സുഖമാണ് $name! നിങ്ങൾക്ക് എങ്ങനെയുണ്ട്?"
            text.contains("good morning") || text.contains("suprabhatham") ->
                "സുപ്രഭാതം $name! ഇന്നത്തെ ദിവസം മികച്ചതാകട്ടെ."
            text.contains("good night") || text.contains("shubarathri") ->
                "ശുഭരാത്രി $name! നന്നായി ഉറങ്ങിക്കോളൂ, നാളെ കാണാം."
            text.contains("who are you") || text.contains("your name") || text.contains("nee aara") ->
                "ഞാൻ നോവയാണ് — നിങ്ങളുടെ പേഴ്സണൽ ഓഫ്‌ലൈൻ വോയിസ് അസിസ്റ്റന്റ്."
            text.contains("help") || text.contains("what can you do") || text.contains("enthokke") ->
                "എനിക്ക് യൂട്യൂബ്, വാട്സാപ്പ്, ക്യാമറ എന്നിവ തുറക്കാനും, ടോർച്ച് ഓൺ-ഓഫ് ആക്കാനും, ബാറ്ററി, സമയം എന്നിവ പറയാനും, നിങ്ങളോട് സംസാരിക്കാനും കഴിയും."
            text.contains("joke") || text.contains("thamasha") || text.contains("തമാശ") ->
                "ഒരു ഫോൺ ചാർജർ മറ്റൊരു ചാർജറിനോട് ചോദിച്ചു: പവർ ഇല്ലാത്തപ്പോൾ എന്തുചെയ്യും? മറ്റേത് പറഞ്ഞു: ഞാൻ ചിൽ ആയി പ്ലഗ് ഇൻ ചെയ്യും!"
            text.contains("thank") || text.contains("thanks") || text.contains("nanni") || text.contains("നന്ദി") ->
                "സന്തോഷം $name! എപ്പോൾ വേണമെങ്കിലും വിളിച്ചോളൂ."
            text.contains("sad") || text.contains("bored") || text.contains("stress") ->
                "ടെൻഷൻ വേണ്ട $name, കുറച്ച് വെള്ളം കുടിച്ച് റിലാക്സ് ചെയ്യൂ. പാട്ട് കേൾക്കാൻ യൂട്യൂബ് തുറക്കണോ?"
            text.contains("bye") || text.contains("see you") ->
                "ശരി $name, പിന്നെ കാണാം!"
            else ->
                "നിങ്ങൾ പറഞ്ഞത് '$rawText' എന്നാണ്. യൂട്യൂബ് തുറക്കാൻ, ടോർച്ച് ഓൺ ആക്കാൻ, ബാറ്ററി അറിയാൻ അല്ലെങ്കിൽ തമാശ പറയാൻ ചോദിച്ചു നോക്കൂ."
        }
    }

    private fun openApp(packageName: String, label: String): String {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        return if (intent != null) {
            launchIntent(intent)
            "$label തുറക്കുന്നു."
        } else {
            "$label ഈ ഫോണിൽ ഇൻസ്റ്റാൾ ചെയ്തിട്ടില്ല."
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
