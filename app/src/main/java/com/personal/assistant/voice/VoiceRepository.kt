package com.personal.assistant.voice

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class VoiceProfile(
    val id: String,
    val name: String,
    val isOwner: Boolean,
    val embedding: FloatArray
)

class VoiceRepository(context: Context) {
    private val prefs = context.getSharedPreferences("nova_voice_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_VOICES = "saved_voices"
        private const val KEY_THRESHOLD = "verify_threshold"
        private const val KEY_WAKE_WORD = "wake_word"
        private const val KEY_UPDATE_URL = "update_json_url"
        private const val KEY_AUTO_START = "auto_start_boot"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        const val DEFAULT_UPDATE_URL =
            "https://raw.githubusercontent.com/digitalmarketerbasi-oss/nova-assistent/main/update.json"
    }

    fun getProfiles(): List<VoiceProfile> {
        val raw = prefs.getString(KEY_VOICES, "[]") ?: "[]"
        val array = JSONArray(raw)
        val result = mutableListOf<VoiceProfile>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val embArray = obj.getJSONArray("embedding")
            val vec = FloatArray(embArray.length()) { idx -> embArray.getDouble(idx).toFloat() }
            result.add(
                VoiceProfile(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    isOwner = obj.optBoolean("isOwner", false),
                    embedding = vec
                )
            )
        }
        return result
    }

    fun saveProfile(profile: VoiceProfile) {
        val list = getProfiles().toMutableList()
        val existingIndex = list.indexOfFirst { it.id == profile.id }
        if (existingIndex >= 0) {
            list[existingIndex] = profile
        } else {
            list.add(profile)
        }
        persist(list)
    }

    fun deleteProfile(id: String) {
        val list = getProfiles().filterNot { it.id == id }
        persist(list)
    }

    private fun persist(list: List<VoiceProfile>) {
        val array = JSONArray()
        for (p in list) {
            val obj = JSONObject()
            obj.put("id", p.id)
            obj.put("name", p.name)
            obj.put("isOwner", p.isOwner)
            val emb = JSONArray()
            p.embedding.forEach { emb.put(it.toDouble()) }
            obj.put("embedding", emb)
            array.put(obj)
        }
        prefs.edit().putString(KEY_VOICES, array.toString()).apply()
    }

    var threshold: Float
        get() = prefs.getFloat(KEY_THRESHOLD, 0.72f)
        set(value) = prefs.edit().putFloat(KEY_THRESHOLD, value.coerceIn(0.45f, 0.95f)).apply()

    var wakeWord: String
        get() = prefs.getString(KEY_WAKE_WORD, "hey bassi") ?: "hey bassi"
        set(value) = prefs.edit().putString(KEY_WAKE_WORD, value.trim().lowercase()).apply()

    var updateUrl: String
        get() = prefs.getString(KEY_UPDATE_URL, DEFAULT_UPDATE_URL)
            ?.ifBlank { DEFAULT_UPDATE_URL } ?: DEFAULT_UPDATE_URL
        set(value) = prefs.edit().putString(KEY_UPDATE_URL, value.trim()).apply()

    var autoStartOnBoot: Boolean
        get() = prefs.getBoolean(KEY_AUTO_START, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_START, value).apply()

    var geminiApiKey: String
        get() = prefs.getString(KEY_GEMINI_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_GEMINI_API_KEY, value.trim()).apply()
}
