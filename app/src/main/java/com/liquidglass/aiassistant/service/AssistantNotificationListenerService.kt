package com.liquidglass.aiassistant.service

import android.app.Notification
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import com.liquidglass.aiassistant.logic.AssistantMode
import com.liquidglass.aiassistant.logic.LocalStorageManager
import com.liquidglass.aiassistant.logic.NotificationParser
import com.liquidglass.aiassistant.logic.StoredNotificationItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class AssistantNotificationListenerService : NotificationListenerService() {

    private lateinit var storage: LocalStorageManager
    private var tts: TextToSpeech? = null
    private var isTtsReady: Boolean = false
    private var lastSpokenSignature: String = ""
    private var lastSpokenTimestamp: Long = 0L

    private val timeFormatter = SimpleDateFormat("HH:mm", Locale("vi", "VN"))

    override fun onCreate() {
        super.onCreate()
        storage = LocalStorageManager(applicationContext)
        initBackgroundTts()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notificationItem = sbn ?: return
        if (notificationItem.packageName == packageName) return
        if (notificationItem.isOngoing) return

        val notification = notificationItem.notification ?: return
        val extras = notification.extras ?: return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
        val normalText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
        val body = if (!bigText.isNullOrBlank()) bigText else normalText.orEmpty()

        if (title.isEmpty() && body.isEmpty()) return

        val appName = resolveAppName(notificationItem.packageName)
        val parsed = NotificationParser.parse(
            appName = appName,
            title = title.ifEmpty { appName },
            body = body
        )

        val now = System.currentTimeMillis()
        val record = StoredNotificationItem(
            id = "${notificationItem.key}_$now",
            appName = appName,
            title = title.ifEmpty { "Thông báo từ $appName" },
            body = body.ifEmpty { title },
            category = parsed.category,
            extractedSummary = parsed.extractedSummary,
            firstUrl = parsed.firstUrl,
            spokenText = parsed.spokenText,
            timeText = runCatching { timeFormatter.format(Date(now)) }.getOrDefault("--:--"),
            timestampMs = now
        )

        storage.addNotification(record)

        val broadcast = Intent(ACTION_NOTIFICATION_PARSED).apply {
            setPackage(applicationContext.packageName)
            putExtra(EXTRA_NOTIF_ID, record.id)
            putExtra(EXTRA_SPOKEN_TEXT, record.spokenText)
        }
        applicationContext.sendBroadcast(broadcast)

        val mode = storage.getCurrentMode()
        val shouldAutoSpeak = storage.isAutoReadNotificationsEnabled() || mode == AssistantMode.DRIVING
        if (shouldAutoSpeak) {
            val signature = "$appName|${record.title}|${record.body}"
            val isDuplicateSoon = signature == lastSpokenSignature && (now - lastSpokenTimestamp) < 4500L
            if (!isDuplicateSoon) {
                lastSpokenSignature = signature
                lastSpokenTimestamp = now
                speakBackground(parsed.spokenText)
            }
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        isTtsReady = false
        super.onDestroy()
    }

    private fun initBackgroundTts() {
        tts = TextToSpeech(applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val viLocale = Locale("vi", "VN")
                val res = tts?.setLanguage(viLocale)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.language = Locale.getDefault()
                }
                tts?.setSpeechRate(1.0f)
                tts?.setPitch(1.0f)
                isTtsReady = true
            }
        }
    }

    private fun speakBackground(text: String) {
        if (!isTtsReady || text.isBlank()) return
        tts?.speak(text, TextToSpeech.QUEUE_ADD, null, UUID.randomUUID().toString())
    }

    private fun resolveAppName(pkgName: String): String {
        return runCatching {
            val pm = applicationContext.packageManager
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(pkgName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(pkgName, 0)
            }
            pm.getApplicationLabel(appInfo).toString().trim().ifEmpty { pkgName }
        }.getOrDefault(pkgName)
    }

    companion object {
        const val ACTION_NOTIFICATION_PARSED = "com.liquidglass.aiassistant.ACTION_NOTIFICATION_PARSED"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
        const val EXTRA_SPOKEN_TEXT = "extra_spoken_text"
    }
}
