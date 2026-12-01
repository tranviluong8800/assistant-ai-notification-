package com.liquidglass.aiassistant.logic

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import java.util.Locale

object RomCompatibilityHelper {

    fun isXiaomiOrHyperOs(): Boolean {
        val brand = Build.BRAND.orEmpty().lowercase(Locale.ROOT)
        val manufacturer = Build.MANUFACTURER.orEmpty().lowercase(Locale.ROOT)
        val hasMiuiProp = runCatching {
            val clazz = Class.forName("android.os.SystemProperties")
            val method = clazz.getMethod("get", String::class.java)
            val version = method.invoke(null, "ro.miui.ui.version.name") as? String
            !version.isNullOrBlank()
        }.getOrDefault(false)

        return hasMiuiProp ||
            brand.contains("xiaomi") ||
            brand.contains("redmi") ||
            brand.contains("poco") ||
            manufacturer.contains("xiaomi")
    }

    fun getRomStatusHint(): String {
        return if (isXiaomiOrHyperOs()) {
            "Phát hiện ROM Xiaomi / HyperOS / MIUI: hãy bật Tự khởi chạy, chọn Không hạn chế pin và khóa nền ứng dụng trong Đa nhiệm."
        } else {
            "Phát hiện ROM Android chuẩn: cấp quyền Thông báo, Vẽ đè màn hình khóa và Tắt tối ưu hóa pin để duy trì chạy nền."
        }
    }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        val enabledListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        return enabledListeners.contains(context.packageName)
    }

    fun canDrawOverlays(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    fun isDndAccessGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        return nm?.isNotificationPolicyAccessGranted == true
    }

    fun openNotificationListenerSettings(context: Context): Boolean {
        val candidates = listOf(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
        )
        return launchFirstAvailable(context, candidates)
    }

    fun openOverlaySettings(context: Context): Boolean {
        val packageUri = Uri.parse("package:${context.packageName}")
        val candidates = buildList {
            if (isXiaomiOrHyperOs()) {
                add(
                    Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                        setClassName(
                            "com.miui.securitycenter",
                            "com.miui.permcenter.permissions.PermissionsEditorActivity"
                        )
                        putExtra("extra_pkgname", context.packageName)
                    }
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                add(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri))
            }
            add(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = packageUri
                }
            )
        }
        return launchFirstAvailable(context, candidates)
    }

    fun openDndPolicySettings(context: Context): Boolean {
        val candidates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            listOf(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS),
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            )
        } else {
            listOf(Intent(Settings.ACTION_SOUND_SETTINGS))
        }
        return launchFirstAvailable(context, candidates)
    }

    fun openAutostartAndBatterySettings(context: Context): Boolean {
        val packageUri = Uri.parse("package:${context.packageName}")
        val candidates = buildList {
            if (isXiaomiOrHyperOs()) {
                add(
                    Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                        component = ComponentName(
                            "com.miui.securitycenter",
                            "com.miui.permcenter.autostart.AutoStartManagementActivity"
                        )
                        putExtra("extra_pkgname", context.packageName)
                    }
                )
                add(
                    Intent().apply {
                        component = ComponentName(
                            "com.miui.securitycenter",
                            "com.miui.powercenter.PowerSettings"
                        )
                    }
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                add(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri))
                add(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
            add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri))
        }
        return launchFirstAvailable(context, candidates)
    }

    private fun launchFirstAvailable(context: Context, intents: List<Intent>): Boolean {
        for (intent in intents) {
            val candidate = Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val resolved = runCatching {
                candidate.resolveActivity(context.packageManager) != null
            }.getOrDefault(false)
            if (resolved) {
                val started = runCatching {
                    context.startActivity(candidate)
                    true
                }.getOrDefault(false)
                if (started) return true
            }
        }
        return false
    }
}
