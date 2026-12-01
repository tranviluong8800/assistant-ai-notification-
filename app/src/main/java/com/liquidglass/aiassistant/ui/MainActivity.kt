package com.liquidglass.aiassistant.ui

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.liquidglass.aiassistant.logic.RomCompatibilityHelper
import com.liquidglass.aiassistant.service.AssistantForegroundService

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0A0E17"))
            setPadding(48, 48, 48, 48)
        }

        val tvTitle = TextView(this).apply {
            text = "Liquid Glass 3D"
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val tvDevice = TextView(this).apply {
            text = RomCompatibilityHelper.getDeviceSummary()
            textSize = 14f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 24)
        }

        tvStatus = TextView(this).apply {
            text = RomCompatibilityHelper.getCompatibilityHint()
            textSize = 14f
            setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 32)
        }

        val btnStart = Button(this).apply {
            text = "Khởi động dịch vụ trợ lý"
            setOnClickListener {
                startAssistantService()
            }
        }

        val btnStop = Button(this).apply {
            text = "Dừng dịch vụ"
            setOnClickListener {
                stopService(Intent(this@MainActivity, AssistantForegroundService::class.java))
                tvStatus.text = "Đã dừng dịch vụ nền."
            }
        }

        root.addView(tvTitle)
        root.addView(tvDevice)
        root.addView(tvStatus)
        root.addView(btnStart)
        root.addView(btnStop)

        setContentView(root)
    }

    private fun startAssistantService() {
        val intent = Intent(this, AssistantForegroundService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        tvStatus.text = "Dịch vụ trợ lý đang chạy."
    }
}
