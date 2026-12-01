package com.liquidglass.aiassistant.logic

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StoredNotificationItem(
    val id: String,
    val appName: String,
    val title: String,
    val body: String,
    val category: String,
    val extractedSummary: String?,
    val firstUrl: String?,
    val spokenText: String,
    val timeText: String,
    val timestampMs: Long
)

data class StoredHistoryItem(
    val id: String,
    val modeName: String,
    val sourceLabel: String,
    val userQuery: String,
    val aiReply: String,
    val timeText: String,
    val timestampMs: Long
)

class LocalStorageManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val timeFormatter = SimpleDateFormat("HH:mm", Locale("vi", "VN"))

    fun getCurrentMode(): AssistantMode {
        val raw = prefs.getString(KEY_CURRENT_MODE, AssistantMode.MAIN.name) ?: AssistantMode.MAIN.name
        return runCatching { AssistantMode.valueOf(raw) }.getOrDefault(AssistantMode.MAIN)
    }

    fun setCurrentMode(mode: AssistantMode) {
        prefs.edit().putString(KEY_CURRENT_MODE, mode.name).apply()
    }

    fun isAutoReadNotificationsEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_READ_NOTIF, true)
    fun setAutoReadNotificationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_READ_NOTIF, enabled).apply()
    }

    fun isWakeWordEnabled(): Boolean = prefs.getBoolean(KEY_WAKE_WORD, true)
    fun setWakeWordEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WAKE_WORD, enabled).apply()
    }

    fun isLockOverlayEnabled(): Boolean = prefs.getBoolean(KEY_LOCK_OVERLAY, true)
    fun setLockOverlayEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK_OVERLAY, enabled).apply()
    }

    fun isInternalWebViewEnabled(): Boolean = prefs.getBoolean(KEY_INTERNAL_WEBVIEW, true)
    fun setInternalWebViewEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INTERNAL_WEBVIEW, enabled).apply()
    }

    fun getLastAiReply(): String {
        return prefs.getString(
            KEY_LAST_AI_REPLY,
            "Trợ lý AI sẵn sàng phân tích thông báo, tìm kiếm sản phẩm Shopee/Lazada, mở bản đồ hoặc điều khiển chế độ."
        ) ?: ""
    }

    fun setLastAiReply(reply: String) {
        prefs.edit().putString(KEY_LAST_AI_REPLY, reply).apply()
    }

    fun addNotification(item: StoredNotificationItem) {
        val current = getNotifications().toMutableList()
        current.removeAll { it.id == item.id }
        current.add(0, item)
        val trimmed = current.take(MAX_NOTIFICATIONS)
        val array = JSONArray()
        trimmed.forEach { entry ->
            array.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("appName", entry.appName)
                    put("title", entry.title)
                    put("body", entry.body)
                    put("category", entry.category)
                    put("extractedSummary", entry.extractedSummary ?: JSONObject.NULL)
                    put("firstUrl", entry.firstUrl ?: JSONObject.NULL)
                    put("spokenText", entry.spokenText)
                    put("timeText", entry.timeText)
                    put("timestampMs", entry.timestampMs)
                }
            )
        }
        prefs.edit().putString(KEY_NOTIFICATIONS_JSON, array.toString()).apply()
    }

    fun getNotifications(): List<StoredNotificationItem> {
        val raw = prefs.getString(KEY_NOTIFICATIONS_JSON, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val result = mutableListOf<StoredNotificationItem>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val extracted = if (obj.isNull("extractedSummary")) null else obj.optString("extractedSummary", "")
                val url = if (obj.isNull("firstUrl")) null else obj.optString("firstUrl", "")
                result.add(
                    StoredNotificationItem(
                        id = obj.optString("id", "notif_$i"),
                        appName = obj.optString("appName", "Ứng dụng"),
                        title = obj.optString("title", ""),
                        body = obj.optString("body", ""),
                        category = obj.optString("category", "Tổng hợp"),
                        extractedSummary = extracted?.takeIf { it.isNotBlank() },
                        firstUrl = url?.takeIf { it.isNotBlank() },
                        spokenText = obj.optString("spokenText", ""),
                        timeText = obj.optString("timeText", formatTime(System.currentTimeMillis())),
                        timestampMs = obj.optLong("timestampMs", 0L)
                    )
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    fun clearNotifications() {
        prefs.edit().remove(KEY_NOTIFICATIONS_JSON).apply()
    }

    fun addHistory(
        mode: AssistantMode,
        sourceLabel: String,
        userQuery: String,
        aiReply: String
    ): StoredHistoryItem {
        val now = System.currentTimeMillis()
        val entry = StoredHistoryItem(
            id = "hist_$now",
            modeName = mode.labelVi,
            sourceLabel = sourceLabel,
            userQuery = userQuery.trim(),
            aiReply = aiReply.trim(),
            timeText = formatTime(now),
            timestampMs = now
        )
        val current = getHistory().toMutableList()
        current.add(0, entry)
        val trimmed = current.take(MAX_HISTORY)
        val array = JSONArray()
        trimmed.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("modeName", item.modeName)
                    put("sourceLabel", item.sourceLabel)
                    put("userQuery", item.userQuery)
                    put("aiReply", item.aiReply)
                    put("timeText", item.timeText)
                    put("timestampMs", item.timestampMs)
                }
            )
        }
        prefs.edit()
            .putString(KEY_HISTORY_JSON, array.toString())
            .putString(KEY_LAST_AI_REPLY, entry.aiReply)
            .apply()
        return entry
    }

    fun getHistory(): List<StoredHistoryItem> {
        val raw = prefs.getString(KEY_HISTORY_JSON, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val result = mutableListOf<StoredHistoryItem>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                result.add(
                    StoredHistoryItem(
                        id = obj.optString("id", "hist_$i"),
                        modeName = obj.optString("modeName", AssistantMode.MAIN.labelVi),
                        sourceLabel = obj.optString("sourceLabel", "Giọng nói"),
                        userQuery = obj.optString("userQuery", ""),
                        aiReply = obj.optString("aiReply", ""),
                        timeText = obj.optString("timeText", formatTime(System.currentTimeMillis())),
                        timestampMs = obj.optLong("timestampMs", 0L)
                    )
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    fun clearHistory() {
        prefs.edit().remove(KEY_HISTORY_JSON).apply()
    }

    private fun formatTime(timestampMs: Long): String {
        return runCatching { timeFormatter.format(Date(timestampMs)) }.getOrDefault("--:--")
    }

    companion object {
        private const val PREFS_NAME = "liquid_glass_ai_assistant_prefs"
        private const val MAX_NOTIFICATIONS = 100
        private const val MAX_HISTORY = 100

        private const val KEY_CURRENT_MODE = "current_mode"
        private const val KEY_AUTO_READ_NOTIF = "auto_read_notif"
        private const val KEY_WAKE_WORD = "wake_word"
        private const val KEY_LOCK_OVERLAY = "lock_overlay"
        private const val KEY_INTERNAL_WEBVIEW = "internal_webview"
        private const val KEY_LAST_AI_REPLY = "last_ai_reply"
        private const val KEY_NOTIFICATIONS_JSON = "notifications_json"
        private const val KEY_HISTORY_JSON = "history_json"
    }
}
