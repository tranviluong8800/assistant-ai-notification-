package com.liquidglass.aiassistant.ui

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.liquidglass.aiassistant.R
import com.liquidglass.aiassistant.logic.AssistantCommandRouter
import com.liquidglass.aiassistant.logic.AssistantMode
import com.liquidglass.aiassistant.logic.AssistantVoiceEngine
import com.liquidglass.aiassistant.logic.CommandAction
import com.liquidglass.aiassistant.logic.LocalStorageManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LockScreenOverlayActivity : AppCompatActivity() {

    private lateinit var storage: LocalStorageManager
    private lateinit var tvLockClock: TextView
    private lateinit var tvLockModeBadge: TextView
    private lateinit var tvLockPrompt: TextView
    private lateinit var tvLockLatestMessage: TextView
    private lateinit var tvLockMicHint: TextView

    private var voiceEngine: AssistantVoiceEngine? = null
    private val clockHandler = Handler(Looper.getMainLooper())
    private val clockFormatter = SimpleDateFormat("HH:mm", Locale("vi", "VN"))

    private val clockRunnable = object : Runnable {
        override fun run() {
            tvLockClock.text = clockFormatter.format(Date())
            clockHandler.postDelayed(this, 15_000L)
        }
    }

    private val recordAudioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                voiceEngine?.startListening("Đang nghe trên màn hình khóa...")
            } else {
                tvLockPrompt.text = "Chưa có quyền micro"
                tvLockLatestMessage.text = "Hãy cấp quyền Ghi âm để ra lệnh giọng nói trên màn hình khóa."
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        configureLockScreenWindow()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_lock_screen_overlay)

        storage = LocalStorageManager(applicationContext)

        val btnClose: TextView = findViewById(R.id.btnCloseLockOverlay)
        tvLockClock = findViewById(R.id.tvLockClock)
        tvLockModeBadge = findViewById(R.id.tvLockModeBadge)
        tvLockPrompt = findViewById(R.id.tvLockPrompt)
        tvLockLatestMessage = findViewById(R.id.tvLockLatestMessage)
        tvLockMicHint = findViewById(R.id.tvLockMicHint)

        val btnMicOrb: FrameLayout = findViewById(R.id.btnLockMicOrb)
        val btnReadNotif: TextView = findViewById(R.id.btnLockReadNotif)
        val btnOpenApp: TextView = findViewById(R.id.btnLockOpenApp)

        tvLockClock.text = clockFormatter.format(Date())
        tvLockModeBadge.text = "Chế độ ${storage.getCurrentMode().labelVi}"
        renderLatestContent()

        voiceEngine = AssistantVoiceEngine(
            context = applicationContext,
            onListeningStateChanged = { listening ->
                tvLockMicHint.text = if (listening) "Đang nghe..." else "Chạm để nói"
                tvLockPrompt.text = if (listening) {
                    "Đang lắng nghe giọng nói..."
                } else {
                    "Sẵn sàng nhận lệnh giọng nói"
                }
            },
            onPartialResult = { partial ->
                tvLockLatestMessage.text = partial
            },
            onFinalResult = { spokenText ->
                handleVoiceCommand(spokenText)
            },
            onVoiceError = { errorMsg ->
                tvLockPrompt.text = "Lỗi giọng nói"
                tvLockLatestMessage.text = errorMsg
            }
        )

        btnClose.setOnClickListener {
            voiceEngine?.stopListening()
            finish()
        }

        btnMicOrb.setOnClickListener {
            startVoiceWithPermissionCheck()
        }

        btnReadNotif.setOnClickListener {
            readLatestNotification()
        }

        btnOpenApp.setOnClickListener {
            openMainActivity()
        }
    }

    override fun onStart() {
        super.onStart()
        clockHandler.post(clockRunnable)
        renderLatestContent()
    }

    override fun onStop() {
        clockHandler.removeCallbacks(clockRunnable)
        voiceEngine?.stopListening()
        super.onStop()
    }

    override fun onDestroy() {
        clockHandler.removeCallbacks(clockRunnable)
        voiceEngine?.release()
        voiceEngine = null
        super.onDestroy()
    }

    private fun configureLockScreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            keyguardManager?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
    }

    private fun renderLatestContent() {
        val latestNotif = storage.getNotifications().firstOrNull()
        if (latestNotif != null) {
            tvLockPrompt.text = "${latestNotif.appName} • ${latestNotif.category}"
            tvLockLatestMessage.text = latestNotif.extractedSummary?.let {
                "${latestNotif.title}\n$it"
            } ?: "${latestNotif.title}: ${latestNotif.body}"
        } else {
            tvLockPrompt.text = "Phản hồi gần nhất"
            tvLockLatestMessage.text = storage.getLastAiReply()
        }
    }

    private fun readLatestNotification() {
        val latest = storage.getNotifications().firstOrNull()
        if (latest != null) {
            tvLockPrompt.text = "Đang đọc thông báo từ ${latest.appName}"
            tvLockLatestMessage.text = latest.spokenText
            voiceEngine?.speak(latest.spokenText)
        } else {
            val fallback = "Hiện chưa có thông báo mới nào được lưu."
            tvLockPrompt.text = "Thông báo"
            tvLockLatestMessage.text = fallback
            voiceEngine?.speak(fallback)
        }
    }

    private fun handleVoiceCommand(spokenText: String) {
        val routed = AssistantCommandRouter.route(spokenText, AssistantMode.LOCK)
        when (routed) {
            is CommandAction.ReadLatestNotifications -> {
                readLatestNotification()
                storage.addHistory(AssistantMode.LOCK, "Màn hình khóa", spokenText, routed.speechText)
            }

            is CommandAction.OpenLockScreenOverlay -> {
                tvLockPrompt.text = "Màn hình khóa"
                tvLockLatestMessage.text = routed.speechText
                voiceEngine?.speak(routed.speechText)
            }

            is CommandAction.SwitchMode -> {
                storage.setCurrentMode(routed.mode)
                tvLockModeBadge.text = "Chế độ ${routed.mode.labelVi}"
                tvLockPrompt.text = "Đã đổi chế độ"
                tvLockLatestMessage.text = routed.speechText
                storage.addHistory(routed.mode, "Màn hình khóa", spokenText, routed.speechText)
                voiceEngine?.speak(routed.speechText)
            }

            is CommandAction.SetDoNotDisturb -> {
                tvLockPrompt.text = "Không làm phiền"
                tvLockLatestMessage.text = routed.speechText
                storage.addHistory(AssistantMode.LOCK, "Màn hình khóa", spokenText, routed.speechText)
                voiceEngine?.speak(routed.speechText)
            }

            is CommandAction.OpenWebUrl -> {
                storage.addHistory(AssistantMode.LOCK, "Màn hình khóa", spokenText, routed.speechText)
                voiceEngine?.speak(routed.speechText)
                openMainActivity(url = routed.url, title = routed.title)
            }

            is CommandAction.ReplyOnly -> {
                tvLockPrompt.text = "Lệnh: $spokenText"
                tvLockLatestMessage.text = routed.speechText
                storage.addHistory(AssistantMode.LOCK, "Màn hình khóa", spokenText, routed.speechText)
                voiceEngine?.speak(routed.speechText)
            }
        }
    }

    private fun startVoiceWithPermissionCheck() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            voiceEngine?.startListening("Đang nghe trên màn hình khóa...")
        } else {
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun openMainActivity(url: String? = null, title: String? = null) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (!url.isNullOrBlank()) {
                putExtra(com.liquidglass.aiassistant.service.AssistantForegroundService.EXTRA_OPEN_URL, url)
            }
            if (!title.isNullOrBlank()) {
                putExtra(com.liquidglass.aiassistant.service.AssistantForegroundService.EXTRA_OPEN_TITLE, title)
            }
        }
        startActivity(intent)
        finish()
    }
}
