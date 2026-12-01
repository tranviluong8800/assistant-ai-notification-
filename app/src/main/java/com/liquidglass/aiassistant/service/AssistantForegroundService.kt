package com.liquidglass.aiassistant.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.liquidglass.aiassistant.R
import com.liquidglass.aiassistant.logic.AssistantCommandRouter
import com.liquidglass.aiassistant.logic.AssistantMode
import com.liquidglass.aiassistant.logic.AssistantVoiceEngine
import com.liquidglass.aiassistant.logic.LocalStorageManager
import com.liquidglass.aiassistant.ui.LockScreenOverlayActivity
import com.liquidglass.aiassistant.ui.MainActivity

class AssistantForegroundService : Service() {

    private lateinit var storage: LocalStorageManager
    private var voiceEngine: AssistantVoiceEngine? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isServiceRunning = false

    private val restartWakeListenerRunnable = Runnable {
        if (!isServiceRunning) return@Runnable
        if (storage.isWakeWordEnabled() && storage.getCurrentMode() != AssistantMode.BACKGROUND) {
            voiceEngine?.startListening("Đang lắng nghe từ khóa đánh thức...")
        }
    }

    override fun onCreate() {
        super.onCreate()
        storage = LocalStorageManager(applicationContext)
        createNotificationChannel()
        initVoiceEngine()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action.orEmpty()
        val mode = storage.getCurrentMode()

        isServiceRunning = true
        val notification = buildForegroundNotification(mode)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        when (action) {
            ACTION_STOP_SERVICE -> {
                stopForegroundServiceSafely()
                return START_NOT_STICKY
            }

            ACTION_OPEN_LOCK_OVERLAY -> {
                if (storage.isLockOverlayEnabled()) {
                    launchLockScreenOverlay()
                }
            }

            ACTION_TRIGGER_VOICE -> {
                voiceEngine?.startListening("Đang nghe lệnh...")
            }

            else -> {
                if (storage.isWakeWordEnabled() && mode != AssistantMode.BACKGROUND) {
                    scheduleWakeListen(delayMs = 400L)
                }
            }
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isServiceRunning = false
        mainHandler.removeCallbacks(restartWakeListenerRunnable)
        voiceEngine?.release()
        voiceEngine = null
        super.onDestroy()
    }

    private fun initVoiceEngine() {
        voiceEngine = AssistantVoiceEngine(
            context = applicationContext,
            onFinalResult = { spoken ->
                val mode = storage.getCurrentMode()
                val routed = AssistantCommandRouter.route(spoken, mode)
                when (routed) {
                    is com.liquidglass.aiassistant.logic.CommandAction.ReplyOnly -> {
                        storage.addHistory(mode, "Giọng nói nền", spoken, routed.speechText)
                        voiceEngine?.speak(routed.speechText)
                    }

                    is com.liquidglass.aiassistant.logic.CommandAction.SwitchMode -> {
                        storage.setCurrentMode(routed.mode)
                        storage.addHistory(routed.mode, "Giọng nói nền", spoken, routed.speechText)
                        updateNotification(routed.mode)
                        voiceEngine?.speak(routed.speechText)
                    }

                    is com.liquidglass.aiassistant.logic.CommandAction.OpenLockScreenOverlay -> {
                        storage.addHistory(mode, "Giọng nói nền", spoken, routed.speechText)
                        voiceEngine?.speak(routed.speechText)
                        if (storage.isLockOverlayEnabled()) {
                            launchLockScreenOverlay()
                        }
                    }

                    is com.liquidglass.aiassistant.logic.CommandAction.ReadLatestNotifications -> {
                        val latest = storage.getNotifications().firstOrNull()
                        val speech = latest?.spokenText ?: "Hiện chưa có thông báo mới nào."
                        storage.addHistory(mode, "Giọng nói nền", spoken, speech)
                        voiceEngine?.speak(speech)
                    }

                    is com.liquidglass.aiassistant.logic.CommandAction.SetDoNotDisturb -> {
                        storage.addHistory(mode, "Giọng nói nền", spoken, routed.speechText)
                        voiceEngine?.speak(routed.speechText)
                    }

                    is com.liquidglass.aiassistant.logic.CommandAction.OpenWebUrl -> {
                        storage.addHistory(mode, "Giọng nói nền", spoken, routed.speechText)
                        voiceEngine?.speak(routed.speechText)
                        openMainAppWithUrl(routed.url, routed.title)
                    }
                }
                scheduleWakeListen(delayMs = 1500L)
            },
            onVoiceError = {
                scheduleWakeListen(delayMs = 2500L)
            }
        )
    }

    private fun scheduleWakeListen(delayMs: Long) {
        if (!isServiceRunning || !storage.isWakeWordEnabled()) return
        mainHandler.removeCallbacks(restartWakeListenerRunnable)
        mainHandler.postDelayed(restartWakeListenerRunnable, delayMs)
    }

    private fun launchLockScreenOverlay() {
        val intent = Intent(applicationContext, LockScreenOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { applicationContext.startActivity(intent) }
    }

    private fun openMainAppWithUrl(url: String, title: String) {
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_OPEN_URL, url)
            putExtra(EXTRA_OPEN_TITLE, title)
        }
        runCatching { applicationContext.startActivity(intent) }
    }

    private fun updateNotification(mode: AssistantMode) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.notify(NOTIFICATION_ID, buildForegroundNotification(mode))
    }

    private fun buildForegroundNotification(mode: AssistantMode): Notification {
        val openAppIntent = Intent(applicationContext, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusText = when (mode) {
            AssistantMode.DRIVING -> "Chế độ Lái xe đang bật • Đọc thông báo & hỗ trợ rảnh tay"
            AssistantMode.BACKGROUND -> "Chế độ Chạy nền • Đang theo dõi thông báo hệ thống"
            AssistantMode.LOCK -> "Chế độ Khóa máy • Sẵn sàng hỗ trợ trên màn hình khóa"
            AssistantMode.MAIN -> "Trợ lý AI Liquid Glass đang hoạt động"
        }

        return NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_3d_sparkle)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(statusText)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Dịch vụ Trợ lý AI nền",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Duy trì chế độ chạy nền, lái xe và đánh thức trợ lý AI"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
        }
    }

    private fun stopForegroundServiceSafely() {
        isServiceRunning = false
        mainHandler.removeCallbacks(restartWakeListenerRunnable)
        voiceEngine?.stopListening()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    companion object {
        const val CHANNEL_ID = "liquid_glass_ai_service_channel"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START_SERVICE = "com.liquidglass.aiassistant.action.START_SERVICE"
        const val ACTION_STOP_SERVICE = "com.liquidglass.aiassistant.action.STOP_SERVICE"
        const val ACTION_TRIGGER_VOICE = "com.liquidglass.aiassistant.action.TRIGGER_VOICE"
        const val ACTION_OPEN_LOCK_OVERLAY = "com.liquidglass.aiassistant.action.OPEN_LOCK_OVERLAY"

        const val EXTRA_OPEN_URL = "extra_open_url"
        const val EXTRA_OPEN_TITLE = "extra_open_title"

        fun start(context: Context, action: String = ACTION_START_SERVICE) {
            val intent = Intent(context.applicationContext, AssistantForegroundService::class.java).apply {
                this.action = action
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.applicationContext.startForegroundService(intent)
            } else {
                context.applicationContext.startService(intent)
            }
        }
    }
}
