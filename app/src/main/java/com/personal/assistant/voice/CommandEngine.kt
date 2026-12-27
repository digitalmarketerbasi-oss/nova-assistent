package com.personal.assistant.voice

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CommandEngine(private val context: Context) {

    /**
     * Executes only real device/phone actions (apps, torch, camera, volume, search, time, battery, etc.).
     * Returns null if the query is a general question/chat so Hybrid Mode can send it to Gemini Online AI.
     */
    fun executeDeviceAction(rawText: String, speakerName: String?): String? {
        val text = rawText.lowercase(Locale.getDefault()).trim()
        if (text.isEmpty()) return null
        val name = if (!speakerName.isNullOrBlank()) speakerName else "ബാസി"

        return when {
            // Time
            hasAny(text, "time", "samayam", "സമയം", "മണി എത്ര", "എത്ര മണി") -> {
                val now = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                "ഇപ്പോൾ സമയം $now ആണ്, $name."
            }

            // Date
            hasAny(text, "date", "thiyathi", "തീയതി", "ഇന്നത്തെ ദിവസം", "ഏത് ദിവസം") -> {
                val today = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault()).format(Date())
                "ഇന്ന് $today ആണ്."
            }

            // Battery
            hasAny(text, "battery", "charge", "ബാറ്ററി", "ചാർജ്") -> {
                val pct = getBatteryLevel()
                val note = if (pct < 25) " ചാർജ് കുറവാണ്, ചാർജർ കുത്തിക്കോളൂ." else " നല്ല ചാർജ് ഉണ്ട്."
                "നിങ്ങളുടെ ഫോൺ ബാറ്ററി $pct ശതമാനമാണ്.$note"
            }

            // Torch ON / OFF
            hasAny(text, "torch", "flashlight", "flash", "ടോർച്ച്", "ഫ്ലാഷ്", "ലൈറ്റ്") &&
                hasAny(text, "off", "stop", "close", "ഓഫ്", "നിർത്തു", "നിർത്തൂ", "അണയ്ക്ക", "അണയ്ക്", "ക്ലോസ്") -> {
                setTorch(false)
                "ടോർച്ച് ഓഫ് ആക്കി."
            }
            hasAny(text, "torch", "flashlight", "flash", "ടോർച്ച്", "ഫ്ലാഷ്") -> {
                setTorch(true)
                "ടോർച്ച് ഓൺ ആക്കി."
            }

            // Volume Controls
            hasAny(text, "volume", "sound", "വോളിയം", "ശബ്ദം", "സൗണ്ട്") &&
                hasAny(text, "mute", "silent", "zero", "മ്യൂട്ട്", "സൈലന്റ്", "ഓഫ്") -> {
                adjustVolume(AudioManager.ADJUST_MUTE)
                "ഫോൺ ശബ്ദം മ്യൂട്ട് ആക്കി."
            }
            hasAny(text, "volume", "sound", "വോളിയം", "ശബ്ദം", "സൗണ്ട്") &&
                hasAny(text, "up", "increase", "high", "കൂട്ട", "കൂട്", "കൂട്ടൂ", "ഉയർ") -> {
                adjustVolume(AudioManager.ADJUST_RAISE)
                "വോളിയം കൂട്ടി."
            }
            hasAny(text, "volume", "sound", "വോളിയം", "ശബ്ദം", "സൗണ്ട്") &&
                hasAny(text, "down", "decrease", "low", "കുറ", "കുറയ്") -> {
                adjustVolume(AudioManager.ADJUST_LOWER)
                "വോളിയം കുറച്ചു."
            }

            // Camera
            hasAny(text, "camera", "photo", "selfie", "ക്യാമറ", "ഫോട്ടോ", "സെൽഫി") -> {
                launchIntent(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
                "ക്യാമറ തുറക്കുന്നു."
            }

            // YouTube Search
            hasAny(text, "youtube", "യൂട്യൂബ്", "യൂട്യൂബിൽ") &&
                hasAny(text, "search", "play", "find", "തിരയ", "സെർച്ച്", "കാണിക്ക", "പാട്ട്", "വീഡിയോ") -> {
                val query = stripKeywords(
                    rawText,
                    listOf("youtube", "on youtube", "in youtube", "search", "play", "find",
                        "യൂട്യൂബ്", "യൂട്യൂബിൽ", "തിരയൂ", "തിരയുക", "സെർച്ച്", "കാണിക്കൂ", "ചെയ്യൂ")
                )
                if (query.isNotBlank()) {
                    openYouTubeSearch(query)
                    "യൂട്യൂബിൽ '$query' തിരയുന്നു."
                } else {
                    openApp("com.google.android.youtube", "യൂട്യൂബ്")
                }
            }

            // Web / Google Search
            hasAny(text, "google search", "search google", "search for", "search ", "തിരയൂ", "തിരയുക", "സെർച്ച്", "ഗൂഗിളിൽ") -> {
                val query = stripKeywords(
                    rawText,
                    listOf("google search", "search google", "search for", "search", "in google", "on google",
                        "ഗൂഗിളിൽ", "ഗൂഗിൾ", "തിരയൂ", "തിരയുക", "സെർച്ച്", "ചെയ്യൂ", "നോക്കൂ")
                )
                if (query.isNotBlank()) {
                    openWebSearch(query)
                    "ഗൂഗിളിൽ '$query' തിരയുന്നു."
                } else {
                    openApp("com.google.android.googlequicksearchbox", "ഗൂഗിൾ")
                }
            }

            // System Settings
            hasAny(text, "wifi", "wi-fi", "വൈഫൈ") -> {
                launchIntent(Intent(Settings.ACTION_WIFI_SETTINGS))
                "വൈഫൈ സെറ്റിംഗ്സ് തുറക്കുന്നു."
            }
            hasAny(text, "bluetooth", "ബ്ലൂടൂത്ത്") -> {
                launchIntent(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                "ബ്ലൂടൂത്ത് സെറ്റിംഗ്സ് തുറക്കുന്നു."
            }
            hasAny(text, "airplane", "flight mode", "ഫ്ലൈറ്റ് മോഡ്", "എയർപ്ലെയിൻ") -> {
                launchIntent(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS))
                "എയർപ്ലെയിൻ മോഡ് സെറ്റിംഗ്സ് തുറക്കുന്നു."
            }
            hasAny(text, "hotspot", "ഹോട്ട്സ്പോട്ട്") -> {
                launchIntent(Intent(Settings.ACTION_WIRELESS_SETTINGS))
                "നെറ്റ്‌വർക്ക് സെറ്റിംഗ്സ് തുറക്കുന്നു."
            }
            hasAny(text, "settings", "സെറ്റിംഗ്സ്", "സെറ്റിങ്") -> {
                launchIntent(Intent(Settings.ACTION_SETTINGS))
                "സെറ്റിംഗ്സ് തുറക്കുന്നു."
            }

            // Alarm & Timer
            hasAny(text, "alarm", "അലാറം") -> {
                launchIntent(Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                })
                "അലാറം സെറ്റ് ചെയ്യാൻ തുറന്നു."
            }
            hasAny(text, "timer", "ടൈമർ") -> {
                launchIntent(Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, 60)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                })
                "ടൈമർ തുറന്നു, സമയം സെറ്റ് ചെയ്തോളൂ."
            }

            // Phone Dialer
            hasAny(text, "dialer", "phone app", "call log", "ഡയലർ", "ഫോൺ ആപ്പ്") -> {
                launchIntent(Intent(Intent.ACTION_DIAL))
                "ഫോൺ ഡയലർ തുറക്കുന്നു."
            }

            // Common Apps (explicit quick map)
            hasAny(text, "youtube", "യൂട്യൂബ്") -> openApp("com.google.android.youtube", "യൂട്യൂബ്")
            hasAny(text, "whatsapp", "വാട്സാപ്പ്", "വാട്സ്ആപ്പ്") -> openApp("com.whatsapp", "വാട്സാപ്പ്")
            hasAny(text, "instagram", "ഇൻസ്റ്റാഗ്രാം", "ഇൻസ്റ്റാ") -> openApp("com.instagram.android", "ഇൻസ്റ്റാഗ്രാം")
            hasAny(text, "maps", "map", "മാപ്പ്", "മാപ്സ്") -> openApp("com.google.android.apps.maps", "ഗൂഗിൾ മാപ്സ്")
            hasAny(text, "chrome", "browser", "ക്രോം", "ബ്രൗസർ") -> openApp("com.android.chrome", "ക്രോം")
            hasAny(text, "telegram", "ടെലിഗ്രാം") -> openApp("org.telegram.messenger", "ടെലിഗ്രാം")
            hasAny(text, "spotify", "സ്പോട്ടിഫൈ") -> openApp("com.spotify.music", "സ്പോട്ടിഫൈ")
            hasAny(text, "gmail", "mail", "email", "ജിമെയിൽ", "ഇമെയിൽ") -> openApp("com.google.android.gm", "ജിമെയിൽ")
            hasAny(text, "gallery", "photos", "ഗാലറി", "ഫോട്ടോസ്") -> openApp("com.google.android.apps.photos", "ഗൂഗിൾ ഫോട്ടോസ്")
            hasAny(text, "play store", "playstore", "പ്ലേ സ്റ്റോർ") -> openApp("com.android.vending", "പ്ലേ സ്റ്റോർ")
            hasAny(text, "calculator", "കാൽക്കുലേറ്റർ") -> openApp("com.google.android.calculator", "കാൽക്കുലേറ്റർ")

            // Dynamic App Launcher: handles "open <any app>" / "<any app> thurakku" / "<any app> തുറക്കൂ"
            hasAny(text, "open ", "thurakku", "thurakka", "തുറക്ക", "തുറക്ക്", "ഓപ്പൺ") -> {
                val appQuery = stripKeywords(
                    rawText,
                    listOf("open", "app", "please", "thurakku", "thurakkoo", "thurakka", "thurakkuka",
                        "തുറക്കൂ", "തുറക്കുക", "തുറക്ക്", "തുറക്കാമോ", "ഓപ്പൺ", "ചെയ്യൂ", "ആപ്പ്")
                )
                if (appQuery.isNotBlank()) tryOpenInstalledApp(appQuery) else null
            }

            else -> null
        }
    }

    /**
     * Full offline execution (device action first, then offline conversational replies).
     */
    fun execute(rawText: String, speakerName: String?): String {
        val deviceReply = executeDeviceAction(rawText, speakerName)
        if (deviceReply != null) return deviceReply

        val text = rawText.lowercase(Locale.getDefault()).trim()
        val name = if (!speakerName.isNullOrBlank()) speakerName else "ബാസി"

        return when {
            hasAny(text, "hello", "hi", "hey", "namaskaram", "ഹലോ", "ഹായ്", "നമസ്കാരം") ->
                "ഹലോ $name! ഞാൻ ഇവിടെയുണ്ട്, എന്താണ് സഹായം വേണ്ടത്?"
            hasAny(text, "sugamano", "how are you", "vishesham", "സുഖമാണോ", "വിശേഷം", "എന്തൊക്കെയുണ്ട്") ->
                "എനിക്ക് വളരെ സുഖമാണ് $name! നിങ്ങൾക്ക് എങ്ങനെയുണ്ട്?"
            hasAny(text, "good morning", "suprabhatham", "സുപ്രഭാതം") ->
                "സുപ്രഭാതം $name! ഇന്നത്തെ ദിവസം മികച്ചതാകട്ടെ."
            hasAny(text, "good night", "shubarathri", "ശുഭരാത്രി") ->
                "ശുഭരാത്രി $name! നന്നായി ഉറങ്ങിക്കോളൂ, നാളെ കാണാം."
            hasAny(text, "who are you", "your name", "nee aara", "നീ ആരാണ്", "നിന്റെ പേര്") ->
                "ഞാൻ നോവയാണ് — നിങ്ങളുടെ പേഴ്സണൽ മലയാളം വോയിസ് അസിസ്റ്റന്റ്."
            hasAny(text, "help", "what can you do", "enthokke", "എന്തൊക്കെ ചെയ്യാം", "സഹായം") ->
                "എനിക്ക് ഏത് ആപ്പും തുറക്കാനും, ടോർച്ച്/വോളിയം നിയന്ത്രിക്കാനും, യൂട്യൂബിലും ഗൂഗിളിലും തിരയാനും, ബാറ്ററി, സമയം എന്നിവ പറയാനും, ജെമിനി ഓൺലൈൻ എഐ വഴി ഏത് ചോദ്യത്തിനും മറുപടി തരാനും കഴിയും."
            hasAny(text, "joke", "thamasha", "തമാശ", "ജോക്ക്") ->
                "ഒരു ഫോൺ ചാർജർ മറ്റൊരു ചാർജറിനോട് ചോദിച്ചു: പവർ ഇല്ലാത്തപ്പോൾ എന്തുചെയ്യും? മറ്റേത് പറഞ്ഞു: ഞാൻ ചിൽ ആയി പ്ലഗ് ഇൻ ചെയ്യും!"
            hasAny(text, "thank", "thanks", "nanni", "നന്ദി") ->
                "സന്തോഷം $name! എപ്പോൾ വേണമെങ്കിലും വിളിച്ചോളൂ."
            hasAny(text, "sad", "bored", "stress", "സങ്കടം", "ബോറടി", "ടെൻഷൻ") ->
                "ടെൻഷൻ വേണ്ട $name, കുറച്ച് വെള്ളം കുടിച്ച് റിലാക്സ് ചെയ്യൂ. പാട്ട് കേൾക്കാൻ യൂട്യൂബ് തുറക്കണോ?"
            hasAny(text, "bye", "see you", "ബൈ", "പോകുവാ") ->
                "ശരി $name, പിന്നെ കാണാം!"
            else ->
                "നിങ്ങൾ പറഞ്ഞത് '$rawText' എന്നാണ്. ഇന്റർനെറ്റ് ഓൺ ആണെങ്കിൽ സെറ്റിംഗ്സിൽ Gemini API Key ചേർത്താൽ എല്ലാ ചോദ്യങ്ങൾക്കും കൃത്യമായ മറുപടി ഞാൻ തരാം."
        }
    }

    private fun hasAny(text: String, vararg keys: String): Boolean {
        return keys.any { text.contains(it) }
    }

    private fun stripKeywords(input: String, keywords: List<String>): String {
        var result = input.lowercase(Locale.getDefault())
        for (kw in keywords) {
            result = result.replace(kw.lowercase(Locale.getDefault()), " ")
        }
        return result.replace(Regex("\\s+"), " ").trim()
    }

    private fun tryOpenInstalledApp(query: String): String? {
        val pm = context.packageManager
        val q = query.lowercase(Locale.getDefault()).trim()
        return try {
            val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            val match = apps.firstOrNull { info ->
                val label = pm.getApplicationLabel(info).toString().lowercase(Locale.getDefault())
                val hasLaunch = pm.getLaunchIntentForPackage(info.packageName) != null
                hasLaunch && (label == q || label.contains(q) || q.contains(label))
            }
            if (match != null) {
                val label = pm.getApplicationLabel(match).toString()
                val intent = pm.getLaunchIntentForPackage(match.packageName)
                if (intent != null) {
                    launchIntent(intent)
                    "$label തുറക്കുന്നു."
                } else null
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun openYouTubeSearch(query: String) {
        val encoded = Uri.encode(query)
        val appIntent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra("query", query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(appIntent)
        } catch (_: Exception) {
            launchIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")))
        }
    }

    private fun openWebSearch(query: String) {
        val encoded = Uri.encode(query)
        launchIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$encoded")))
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

    private fun adjustVolume(direction: Int) {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        } catch (_: Exception) {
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
