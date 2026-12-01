package com.viluong.liquidglassassistant

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class AssistantApp : Application() {

    lateinit var stateStore: AssistantStateStore
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        stateStore = AssistantStateStore(this)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return

        val assistantChannel = NotificationChannel(
            CHANNEL_ASSISTANT_SERVICE,
            "Trợ Lý AI Chạy Nền",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Duy trì lắng nghe trọn câu, từ đánh thức và âm lượng riêng"
            setShowBadge(false)
        }

        val weatherAlertChannel = NotificationChannel(
            CHANNEL_WEATHER_ALERT,
            "Cảnh Báo Thời Tiết Trước 1 Tiếng",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Cảnh báo mưa/gió/sấm chớp/ngập trên thanh trạng thái và viên nang kính trong suốt"
            enableVibration(true)
        }

        val apiStatusChannel = NotificationChannel(
            CHANNEL_API_STATUS,
            "Trạng Thái Google API Key",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Thông báo khi Google API Key hết hạn hoặc không hợp lệ"
        }

        manager.createNotificationChannels(
            listOf(assistantChannel, weatherAlertChannel, apiStatusChannel)
        )
    }

    companion object {
        const val CHANNEL_ASSISTANT_SERVICE = "channel_assistant_service"
        const val CHANNEL_WEATHER_ALERT = "channel_weather_alert"
        const val CHANNEL_API_STATUS = "channel_api_status"

        lateinit var instance: AssistantApp
            private set
    }
}
