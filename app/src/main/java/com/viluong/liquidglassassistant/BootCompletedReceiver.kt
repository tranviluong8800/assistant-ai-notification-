package com.viluong.liquidglassassistant

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (
            action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON"
        ) {
            val store = AssistantApp.instance.stateStore
            if (store.isAssistantEnabled) {
                val serviceIntent = Intent(context, AssistantForegroundService::class.java).apply {
                    this.action = AssistantForegroundService.ACTION_START_SERVICE
                }
                context.startForegroundService(serviceIntent)
            }
        }
    }
}
