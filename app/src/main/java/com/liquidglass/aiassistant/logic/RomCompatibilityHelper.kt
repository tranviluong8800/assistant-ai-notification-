package com.liquidglass.aiassistant.logic

import android.os.Build

object RomCompatibilityHelper {
    fun getDeviceSummary(): String {
        return "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT})"
    }

    fun isSupportedRom(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
    }

    fun getCompatibilityHint(): String {
        return if (isSupportedRom()) {
            "Tương thích dịch vụ nền và thông báo."
        } else {
            "Phiên bản Android cũ, một số tính năng nền có thể bị hạn chế."
        }
    }
}
