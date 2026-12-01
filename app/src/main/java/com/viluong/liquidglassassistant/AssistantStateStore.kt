package com.viluong.liquidglassassistant

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class HistoryItem(
    val id: String,
    val timestamp: Long,
    val title: String,
    val userPrompt: String,
    val assistantReply: String,
    val actionUrl: String? = null,
    val isWeatherAlert: Boolean = false
)

enum class ApiKeyState {
    UNSET_OR_PAUSED,
    ACTIVE,
    EXPIRED_OR_INVALID
}

class AssistantStateStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("liquid_glass_assistant_state", Context.MODE_PRIVATE)

    // --- 1. Âm lượng riêng bền bỉ (tách biệt phim/nhạc, lưu khi đóng app hẳn) ---
    var assistantVolumePercent: Int
        get() = prefs.getInt(KEY_ASSISTANT_VOLUME, 67).coerceIn(0, 100)
        set(value) {
            prefs.edit().putInt(KEY_ASSISTANT_VOLUME, value.coerceIn(0, 100)).apply()
        }

    // --- 2. Trạng thái bật/tắt trợ lý, màn hình khóa & màn hình tắt ---
    var isAssistantEnabled: Boolean
        get() = prefs.getBoolean(KEY_ASSISTANT_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_ASSISTANT_ENABLED, value).apply()
        }

    var allowOnLockScreen: Boolean
        get() = prefs.getBoolean(KEY_ALLOW_LOCK_SCREEN, true)
        set(value) {
            prefs.edit().putBoolean(KEY_ALLOW_LOCK_SCREEN, value).apply()
        }

    var allowWhenScreenOff: Boolean
        get() = prefs.getBoolean(KEY_ALLOW_SCREEN_OFF, true)
        set(value) {
            prefs.edit().putBoolean(KEY_ALLOW_SCREEN_OFF, value).apply()
        }

    var listenFullSentence: Boolean
        get() = prefs.getBoolean(KEY_LISTEN_FULL_SENTENCE, true)
        set(value) {
            prefs.edit().putBoolean(KEY_LISTEN_FULL_SENTENCE, value).apply()
        }

    var romChinaMode: Boolean
        get() = prefs.getBoolean(KEY_ROM_CHINA_MODE, true)
        set(value) {
            prefs.edit().putBoolean(KEY_ROM_CHINA_MODE, value).apply()
        }

    // --- 3. Từ đánh thức tùy chỉnh ---
    var wakeWord: String
        get() = prefs.getString(KEY_WAKE_WORD, "ok trợ lý")?.trim().orEmpty().ifEmpty { "ok trợ lý" }
        set(value) {
            val clean = value.trim().ifEmpty { "ok trợ lý" }
            prefs.edit().putString(KEY_WAKE_WORD, clean).apply()
        }

    // --- 4. TTS riêng & màu giao diện ---
    var selectedTtsPack: String
        get() = prefs.getString(KEY_TTS_PACK, "standard_offline_online") ?: "standard_offline_online"
        set(value) {
            prefs.edit().putString(KEY_TTS_PACK, value).apply()
        }

    var themePreset: String
        get() = prefs.getString(KEY_THEME_PRESET, "purple_liquid_3d") ?: "purple_liquid_3d"
        set(value) {
            prefs.edit().putString(KEY_THEME_PRESET, value).apply()
        }

    // --- 5. Google API Key & trạng thái ---
    var googleApiKey: String
        get() = prefs.getString(KEY_GOOGLE_API_KEY, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_GOOGLE_API_KEY, value.trim()).apply()
        }

    var apiKeyState: ApiKeyState
        get() {
            val raw = prefs.getString(KEY_API_KEY_STATE, ApiKeyState.UNSET_OR_PAUSED.name)
            return runCatching { ApiKeyState.valueOf(raw ?: "") }
                .getOrDefault(ApiKeyState.UNSET_OR_PAUSED)
        }
        set(value) {
            prefs.edit().putString(KEY_API_KEY_STATE, value.name).apply()
        }

    // --- 6. Tùy chọn đọc thông minh ---
    var readPhoneDigitByDigit: Boolean
        get() = prefs.getBoolean(KEY_READ_PHONE_DIGITS, true)
        set(value) {
            prefs.edit().putBoolean(KEY_READ_PHONE_DIGITS, value).apply()
        }

    var readMoneyClean: Boolean
        get() = prefs.getBoolean(KEY_READ_MONEY_CLEAN, true)
        set(value) {
            prefs.edit().putBoolean(KEY_READ_MONEY_CLEAN, value).apply()
        }

    // --- 7. Lịch đọc thông báo theo giờ (0g - 23g) & DND ---
    fun getEnabledHours(): Set<Int> {
        val raw = prefs.getString(KEY_ENABLED_HOURS, null)
        if (raw == null) {
            return (6..22).toSet()
        }
        return raw.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 0..23 }
            .toSet()
    }

    fun setEnabledHours(hours: Set<Int>) {
        val serialized = hours.filter { it in 0..23 }.sorted().joinToString(",")
        prefs.edit().putString(KEY_ENABLED_HOURS, serialized).apply()
    }

    var readDuringDnd: Boolean
        get() = prefs.getBoolean(KEY_READ_DURING_DND, false)
        set(value) {
            prefs.edit().putBoolean(KEY_READ_DURING_DND, value).apply()
        }

    // --- 8. Danh sách ứng dụng được quét & rút gọn sau khi lưu ---
    fun getSelectedPackages(): Set<String> {
        val raw = prefs.getString(KEY_SELECTED_PACKAGES, null)
            ?: return setOf("com.zing.zalo", "com.facebook.orca")
        return raw.split("|").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    fun setSelectedPackages(packages: Set<String>) {
        prefs.edit().putString(KEY_SELECTED_PACKAGES, packages.joinToString("|")).apply()
    }

    // --- 9. Cảnh báo thời tiết trước 1 tiếng & lặp lại 15/30 phút ---
    var weatherRepeatEnabled: Boolean
        get() = prefs.getBoolean(KEY_WEATHER_REPEAT_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_WEATHER_REPEAT_ENABLED, value).apply()
        }

    var weatherRepeatMinutes: Int
        get() = prefs.getInt(KEY_WEATHER_REPEAT_MINUTES, 15).let { if (it == 30) 30 else 15 }
        set(value) {
            prefs.edit().putInt(KEY_WEATHER_REPEAT_MINUTES, if (value == 30) 30 else 15).apply()
        }

    var lastWeatherLocation: String
        get() = prefs.getString(KEY_LAST_WEATHER_LOC, "Bình Tân, TP. Hồ Chí Minh")
            ?: "Bình Tân, TP. Hồ Chí Minh"
        set(value) {
            prefs.edit().putString(KEY_LAST_WEATHER_LOC, value).apply()
        }

    var lastWeatherSummary: String
        get() = prefs.getString(
            KEY_LAST_WEATHER_SUMMARY,
            "Trời sẽ sắp mưa vào lúc 4g, bạn ra đường nhớ mang theo ô"
        ) ?: "Trời sẽ sắp mưa vào lúc 4g, bạn ra đường nhớ mang theo ô"
        set(value) {
            prefs.edit().putString(KEY_LAST_WEATHER_SUMMARY, value).apply()
        }

    // --- 10. Phản hồi gần nhất & Lịch sử ---
    var lastReplyText: String
        get() = prefs.getString(
            KEY_LAST_REPLY,
            "Trong 1 tiếng nữa sẽ có mưa, bạn nhớ mang theo ô hoặc áo mưa nhé."
        ) ?: ""
        set(value) {
            prefs.edit().putString(KEY_LAST_REPLY, value).apply()
        }

    fun getHistory(): List<HistoryItem> {
        val raw = prefs.getString(KEY_HISTORY_JSON, "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        val out = mutableListOf<HistoryItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            out.add(
                HistoryItem(
                    id = obj.optString("id"),
                    timestamp = obj.optLong("timestamp"),
                    title = obj.optString("title"),
                    userPrompt = obj.optString("userPrompt"),
                    assistantReply = obj.optString("assistantReply"),
                    actionUrl = obj.optString("actionUrl").takeIf { it.isNotBlank() },
                    isWeatherAlert = obj.optBoolean("isWeatherAlert", false)
                )
            )
        }
        return out
    }

    fun appendHistory(item: HistoryItem) {
        val current = getHistory().toMutableList()
        current.add(0, item)
        val trimmed = current.take(150)
        val arr = JSONArray()
        for (entry in trimmed) {
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("timestamp", entry.timestamp)
                    put("title", entry.title)
                    put("userPrompt", entry.userPrompt)
                    put("assistantReply", entry.assistantReply)
                    put("actionUrl", entry.actionUrl ?: "")
                    put("isWeatherAlert", entry.isWeatherAlert)
                }
            )
        }
        prefs.edit().putString(KEY_HISTORY_JSON, arr.toString()).apply()
    }

    fun clearHistory() {
        prefs.edit().putString(KEY_HISTORY_JSON, "[]").apply()
    }

    companion object {
        private const val KEY_ASSISTANT_VOLUME = "assistant_volume"
        private const val KEY_ASSISTANT_ENABLED = "assistant_enabled"
        private const val KEY_ALLOW_LOCK_SCREEN = "allow_lock_screen"
        private const val KEY_ALLOW_SCREEN_OFF = "allow_screen_off"
        private const val KEY_LISTEN_FULL_SENTENCE = "listen_full_sentence"
        private const val KEY_ROM_CHINA_MODE = "rom_china_mode"
        private const val KEY_WAKE_WORD = "wake_word"
        private const val KEY_TTS_PACK = "tts_pack"
        private const val KEY_THEME_PRESET = "theme_preset"
        private const val KEY_GOOGLE_API_KEY = "google_api_key"
        private const val KEY_API_KEY_STATE = "api_key_state"
        private const val KEY_READ_PHONE_DIGITS = "read_phone_digits"
        private const val KEY_READ_MONEY_CLEAN = "read_money_clean"
        private const val KEY_ENABLED_HOURS = "enabled_hours"
        private const val KEY_READ_DURING_DND = "read_during_dnd"
        private const val KEY_SELECTED_PACKAGES = "selected_packages"
        private const val KEY_WEATHER_REPEAT_ENABLED = "weather_repeat_enabled"
        private const val KEY_WEATHER_REPEAT_MINUTES = "weather_repeat_minutes"
        private const val KEY_LAST_WEATHER_LOC = "last_weather_loc"
        private const val KEY_LAST_WEATHER_SUMMARY = "last_weather_summary"
        private const val KEY_LAST_REPLY = "last_reply"
        private const val KEY_HISTORY_JSON = "history_json"
    }
}
