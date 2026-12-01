package com.liquidglass.aiassistant.ui

import android.Manifest
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.liquidglass.aiassistant.R
import com.liquidglass.aiassistant.logic.AssistantCommandRouter
import com.liquidglass.aiassistant.logic.AssistantMode
import com.liquidglass.aiassistant.logic.AssistantVoiceEngine
import com.liquidglass.aiassistant.logic.CommandAction
import com.liquidglass.aiassistant.logic.LocalStorageManager
import com.liquidglass.aiassistant.logic.NotificationParser
import com.liquidglass.aiassistant.logic.RomCompatibilityHelper
import com.liquidglass.aiassistant.service.AssistantForegroundService
import com.liquidglass.aiassistant.service.AssistantNotificationListenerService

class MainActivity : AppCompatActivity() {

    private enum class AppTab {
        ASSISTANT,
        NOTIFICATIONS,
        HISTORY,
        SETTINGS
    }

    private lateinit var storage: LocalStorageManager
    private lateinit var voiceEngine: AssistantVoiceEngine
    private lateinit var notificationAdapter: NotificationAdapter
    private lateinit var historyAdapter: HistoryAdapter

    // Thanh trạng thái & chế độ
    private lateinit var tvActiveModeStatus: TextView
    private lateinit var tvRomCompatibilityHint: TextView
    private lateinit var modeButtons: Map<AssistantMode, TextView>

    // Các khung nội dung theo tab
    private lateinit var sectionAssistant: LinearLayout
    private lateinit var sectionNotifications: LinearLayout
    private lateinit var sectionHistory: LinearLayout
    private lateinit var sectionSettings: LinearLayout
    private lateinit var tabButtons: Map<AppTab, TextView>

    // Tab Trợ lý
    private lateinit var tvAiResponseText: TextView
    private lateinit var tvMicStateLabel: TextView
    private lateinit var btnMicOrb: FrameLayout
    private lateinit var etCommandInput: EditText

    // Tab Thông báo
    private lateinit var rvNotifications: RecyclerView
    private lateinit var tvEmptyNotifications: TextView

    // Tab Lịch sử
    private lateinit var rvHistory: RecyclerView
    private lateinit var tvEmptyHistory: TextView

    // Tab Cài đặt
    private lateinit var tvPermissionSummary: TextView
    private lateinit var switchAutoReadNotif: SwitchCompat
    private lateinit var switchWakeWord: SwitchCompat
    private lateinit var switchLockOverlay: SwitchCompat
    private lateinit var switchInternalWebView: SwitchCompat

    private var currentTab: AppTab = AppTab.ASSISTANT
    private var currentMode: AssistantMode = AssistantMode.MAIN

    private val notificationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AssistantNotificationListenerService.ACTION_NOTIFICATION_PARSED) {
                refreshNotificationsUi()
            }
        }
    }

    private val recordAudioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                voiceEngine.startListening("Đang nghe lệnh giọng nói...")
            } else {
                updateAiResponse("Chưa được cấp quyền ghi âm. Hãy bật quyền Micro để dùng giọng nói.")
            }
        }

    private val postNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            refreshPermissionSummary()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        storage = LocalStorageManager(applicationContext)
        currentMode = storage.getCurrentMode()

        bindViews()
        setupAdapters()
        setupVoiceEngine()
        setupListeners()

        applyModeUi(currentMode, startBackgroundIfNeeded = false)
        switchTab(AppTab.ASSISTANT)
        refreshNotificationsUi()
        refreshHistoryUi()
        bindSettingsSwitches()
        refreshPermissionSummary()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasNotifPerm = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasNotifPerm) {
                postNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(AssistantNotificationListenerService.ACTION_NOTIFICATION_PARSED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(notificationReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(notificationReceiver, filter)
        }
        refreshNotificationsUi()
        refreshHistoryUi()
        refreshPermissionSummary()
    }

    override fun onStop() {
        runCatching { unregisterReceiver(notificationReceiver) }
        voiceEngine.stopListening()
        super.onStop()
    }

    override fun onDestroy() {
        voiceEngine.release()
        super.onDestroy()
    }

    private fun bindViews() {
        tvActiveModeStatus = findViewById(R.id.tvActiveModeStatus)
        tvRomCompatibilityHint = findViewById(R.id.tvRomCompatibilityHint)
        tvRomCompatibilityHint.text = RomCompatibilityHelper.getRomStatusHint()

        modeButtons = mapOf(
            AssistantMode.MAIN to findViewById(R.id.btnModeMain),
            AssistantMode.LOCK to findViewById(R.id.btnModeLock),
            AssistantMode.DRIVING to findViewById(R.id.btnModeDriving),
            AssistantMode.BACKGROUND to findViewById(R.id.btnModeBackground)
        )

        sectionAssistant = findViewById(R.id.sectionAssistant)
        sectionNotifications = findViewById(R.id.sectionNotifications)
        sectionHistory = findViewById(R.id.sectionHistory)
        sectionSettings = findViewById(R.id.sectionSettings)

        tabButtons = mapOf(
            AppTab.ASSISTANT to findViewById(R.id.tabAssistant),
            AppTab.NOTIFICATIONS to findViewById(R.id.tabNotifications),
            AppTab.HISTORY to findViewById(R.id.tabHistory),
            AppTab.SETTINGS to findViewById(R.id.tabSettings)
        )

        tvAiResponseText = findViewById(R.id.tvAiResponseText)
        tvAiResponseText.text = storage.getLastAiReply()
        tvMicStateLabel = findViewById(R.id.tvMicStateLabel)
        btnMicOrb = findViewById(R.id.btnMicOrb)
        etCommandInput = findViewById(R.id.etCommandInput)

        rvNotifications = findViewById(R.id.rvNotifications)
        tvEmptyNotifications = findViewById(R.id.tvEmptyNotifications)

        rvHistory = findViewById(R.id.rvHistory)
        tvEmptyHistory = findViewById(R.id.tvEmptyHistory)

        tvPermissionSummary = findViewById(R.id.tvPermissionSummary)
        switchAutoReadNotif = findViewById(R.id.switchAutoReadNotif)
        switchWakeWord = findViewById(R.id.switchWakeWord)
        switchLockOverlay = findViewById(R.id.switchLockOverlay)
        switchInternalWebView = findViewById(R.id.switchInternalWebView)
    }

    private fun setupAdapters() {
        notificationAdapter = NotificationAdapter(
            onSpeakClick = { item ->
                updateAiResponse(item.spokenText)
                voiceEngine.speak(item.spokenText)
            },
            onOpenUrlClick = { url, title ->
                openDestination(url, title)
            }
        )
        rvNotifications.layoutManager = LinearLayoutManager(this)
        rvNotifications.adapter = notificationAdapter

        historyAdapter = HistoryAdapter(
            onReplayClick = { item ->
                updateAiResponse(item.aiReply)
                voiceEngine.speak(item.aiReply)
            }
        )
        rvHistory.layoutManager = LinearLayoutManager(this)
        rvHistory.adapter = historyAdapter
    }

    private fun setupVoiceEngine() {
        voiceEngine = AssistantVoiceEngine(
            context = applicationContext,
            onListeningStateChanged = { listening ->
                tvMicStateLabel.text = if (listening) "Đang nghe..." else "Chạm micro để nói"
            },
            onPartialResult = { partial ->
                tvAiResponseText.text = partial
            },
            onFinalResult = { spoken ->
                processUserCommand(rawText = spoken, sourceLabel = "Giọng nói")
            },
            onVoiceError = { errMsg ->
                tvMicStateLabel.text = "Chạm micro để nói"
                updateAiResponse(errMsg)
            }
        )
    }

    private fun setupListeners() {
        modeButtons.forEach { (mode, view) ->
            view.setOnClickListener {
                if (mode == AssistantMode.LOCK) {
                    applyModeUi(AssistantMode.LOCK, startBackgroundIfNeeded = true)
                    openLockScreenOverlay()
                } else {
                    applyModeUi(mode, startBackgroundIfNeeded = true)
                }
            }
        }

        tabButtons.forEach { (tab, view) ->
            view.setOnClickListener {
                switchTab(tab)
            }
        }

        btnMicOrb.setOnClickListener {
            startVoiceWithPermission()
        }

        findViewById<TextView>(R.id.btnSendCommand).setOnClickListener {
            val typed = etCommandInput.text?.toString()?.trim().orEmpty()
            if (typed.isNotEmpty()) {
                etCommandInput.setText("")
                processUserCommand(rawText = typed, sourceLabel = "Văn bản")
            }
        }

        findViewById<TextView>(R.id.btnQuickShopee).setOnClickListener {
            openDestination(
                url = NotificationParser.buildShopeeSearchUrl("thiết bị điện tử"),
                title = "Shopee"
            )
        }

        findViewById<TextView>(R.id.btnQuickLazada).setOnClickListener {
            openDestination(
                url = NotificationParser.buildLazadaSearchUrl("phụ kiện"),
                title = "Lazada"
            )
        }

        findViewById<TextView>(R.id.btnQuickMap).setOnClickListener {
            openDestination(
                url = NotificationParser.buildMapSearchUrl("TP. Hồ Chí Minh"),
                title = "Bản đồ"
            )
        }

        findViewById<TextView>(R.id.btnQuickReadNotif).setOnClickListener {
            readLatestNotificationsSummary()
        }

        findViewById<TextView>(R.id.btnClearNotifications).setOnClickListener {
            storage.clearNotifications()
            refreshNotificationsUi()
        }

        findViewById<TextView>(R.id.btnClearHistory).setOnClickListener {
            storage.clearHistory()
            refreshHistoryUi()
        }

        findViewById<TextView>(R.id.btnPermNotificationListener).setOnClickListener {
            RomCompatibilityHelper.openNotificationListenerSettings(this)
        }

        findViewById<TextView>(R.id.btnPermOverlayLock).setOnClickListener {
            RomCompatibilityHelper.openOverlaySettings(this)
        }

        findViewById<TextView>(R.id.btnPermAutostartBattery).setOnClickListener {
            RomCompatibilityHelper.openAutostartAndBatterySettings(this)
        }

        findViewById<TextView>(R.id.btnPermDnd).setOnClickListener {
            RomCompatibilityHelper.openDndPolicySettings(this)
        }
    }

    private fun bindSettingsSwitches() {
        switchAutoReadNotif.isChecked = storage.isAutoReadNotificationsEnabled()
        switchWakeWord.isChecked = storage.isWakeWordEnabled()
        switchLockOverlay.isChecked = storage.isLockOverlayEnabled()
        switchInternalWebView.isChecked = storage.isInternalWebViewEnabled()

        switchAutoReadNotif.setOnCheckedChangeListener { _, isChecked ->
            storage.setAutoReadNotificationsEnabled(isChecked)
        }

        switchWakeWord.setOnCheckedChangeListener { _, isChecked ->
            storage.setWakeWordEnabled(isChecked)
            if (isChecked) {
                AssistantForegroundService.start(applicationContext, AssistantForegroundService.ACTION_START_SERVICE)
            }
        }

        switchLockOverlay.setOnCheckedChangeListener { _, isChecked ->
            storage.setLockOverlayEnabled(isChecked)
        }

        switchInternalWebView.setOnCheckedChangeListener { _, isChecked ->
            storage.setInternalWebViewEnabled(isChecked)
        }
    }

    private fun switchTab(target: AppTab) {
        currentTab = target
        sectionAssistant.visibility = if (target == AppTab.ASSISTANT) View.VISIBLE else View.GONE
        sectionNotifications.visibility = if (target == AppTab.NOTIFICATIONS) View.VISIBLE else View.GONE
        sectionHistory.visibility = if (target == AppTab.HISTORY) View.VISIBLE else View.GONE
        sectionSettings.visibility = if (target == AppTab.SETTINGS) View.VISIBLE else View.GONE

        tabButtons.forEach { (tab, view) ->
            val selected = tab == target
            view.setBackgroundResource(
                if (selected) R.drawable.bg_status_pill_active else R.drawable.bg_glass_pill_clear
            )
            view.setTextColor(
                ContextCompat.getColor(
                    this,
                    if (selected) R.color.text_primary else R.color.text_secondary
                )
            )
        }

        when (target) {
            AppTab.NOTIFICATIONS -> refreshNotificationsUi()
            AppTab.HISTORY -> refreshHistoryUi()
            AppTab.SETTINGS -> refreshPermissionSummary()
            AppTab.ASSISTANT -> Unit
        }
    }

    private fun applyModeUi(mode: AssistantMode, startBackgroundIfNeeded: Boolean) {
        currentMode = mode
        storage.setCurrentMode(mode)

        tvActiveModeStatus.text = when (mode) {
            AssistantMode.MAIN -> "Chế độ: Chính • Sẵn sàng"
            AssistantMode.LOCK -> "Chế độ: Khóa máy • Màn hình khóa"
            AssistantMode.DRIVING -> "Chế độ: Lái xe • Ưu tiên đọc & rảnh tay"
            AssistantMode.BACKGROUND -> "Chế độ: Chạy nền • Theo dõi liên tục"
        }

        modeButtons.forEach { (btnMode, view) ->
            val active = btnMode == mode
            view.setBackgroundResource(
                if (active) R.drawable.bg_status_pill_active else R.drawable.bg_glass_pill_clear
            )
            view.setTextColor(
                ContextCompat.getColor(
                    this,
                    if (active) R.color.status_active else R.color.text_secondary
                )
            )
        }

        if (startBackgroundIfNeeded) {
            if (mode == AssistantMode.BACKGROUND || mode == AssistantMode.DRIVING || storage.isWakeWordEnabled()) {
                AssistantForegroundService.start(applicationContext, AssistantForegroundService.ACTION_START_SERVICE)
            }
        }
    }

    private fun processUserCommand(rawText: String, sourceLabel: String) {
        val action = AssistantCommandRouter.route(rawText, currentMode)
        when (action) {
            is CommandAction.ReplyOnly -> {
                updateAiResponse(action.speechText)
                storage.addHistory(currentMode, sourceLabel, rawText, action.speechText)
                refreshHistoryUi()
                voiceEngine.speak(action.speechText)
            }

            is CommandAction.SwitchMode -> {
                applyModeUi(action.mode, startBackgroundIfNeeded = true)
                updateAiResponse(action.speechText)
                storage.addHistory(action.mode, sourceLabel, rawText, action.speechText)
                refreshHistoryUi()
                voiceEngine.speak(action.speechText)
            }

            is CommandAction.OpenLockScreenOverlay -> {
                updateAiResponse(action.speechText)
                storage.addHistory(currentMode, sourceLabel, rawText, action.speechText)
                refreshHistoryUi()
                voiceEngine.speak(action.speechText)
                openLockScreenOverlay()
            }

            is CommandAction.ReadLatestNotifications -> {
                storage.addHistory(currentMode, sourceLabel, rawText, action.speechText)
                refreshHistoryUi()
                readLatestNotificationsSummary()
            }

            is CommandAction.SetDoNotDisturb -> {
                val appliedText = applyDoNotDisturb(action.enable, action.speechText)
                updateAiResponse(appliedText)
                storage.addHistory(currentMode, sourceLabel, rawText, appliedText)
                refreshHistoryUi()
                voiceEngine.speak(appliedText)
            }

            is CommandAction.OpenWebUrl -> {
                updateAiResponse(action.speechText)
                storage.addHistory(currentMode, sourceLabel, rawText, action.speechText)
                refreshHistoryUi()
                voiceEngine.speak(action.speechText)
                openDestination(action.url, action.title)
            }
        }
    }

    private fun readLatestNotificationsSummary() {
        val list = storage.getNotifications()
        if (list.isEmpty()) {
            val msg = "Hiện chưa có thông báo mới nào được ghi nhận."
            updateAiResponse(msg)
            voiceEngine.speak(msg)
            return
        }
        val topThree = list.take(3)
        val combinedSpeech = topThree.joinToString(" ") { it.spokenText }
        updateAiResponse(combinedSpeech)
        voiceEngine.speak(combinedSpeech)
    }

    private fun applyDoNotDisturb(enable: Boolean, defaultReply: String): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return defaultReply
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return defaultReply
        if (!nm.isNotificationPolicyAccessGranted) {
            RomCompatibilityHelper.openDndPolicySettings(this)
            return "Cần cấp quyền truy cập Không làm phiền trước khi thay đổi trạng thái DND."
        }
        return runCatching {
            val filter = if (enable) {
                NotificationManager.INTERRUPTION_FILTER_PRIORITY
            } else {
                NotificationManager.INTERRUPTION_FILTER_ALL
            }
            nm.setInterruptionFilter(filter)
            defaultReply
        }.getOrDefault(defaultReply)
    }

    private fun openLockScreenOverlay() {
        val intent = Intent(this, LockScreenOverlayActivity::class.java)
        startActivity(intent)
    }

    private fun openDestination(url: String, title: String) {
        if (storage.isInternalWebViewEnabled()) {
            val intent = Intent(this, WebBrowserActivity::class.java).apply {
                putExtra(WebBrowserActivity.EXTRA_URL, url)
                putExtra(WebBrowserActivity.EXTRA_TITLE, title)
            }
            startActivity(intent)
        } else {
            val externalIntent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
            runCatching { startActivity(externalIntent) }
        }
    }

    private fun refreshNotificationsUi() {
        val list = storage.getNotifications()
        notificationAdapter.submitList(list)
        tvEmptyNotifications.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun refreshHistoryUi() {
        val list = storage.getHistory()
        historyAdapter.submitList(list)
        tvEmptyHistory.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun refreshPermissionSummary() {
        val notifListenerOk = RomCompatibilityHelper.isNotificationListenerEnabled(this)
        val overlayOk = RomCompatibilityHelper.canDrawOverlays(this)
        val dndOk = RomCompatibilityHelper.isDndAccessGranted(this)
        val micOk = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        tvPermissionSummary.text = buildString {
            append("• Đọc thông báo nền: ${if (notifListenerOk) "Đã bật" else "Chưa cấp"}\n")
            append("• Vẽ đè / Màn hình khóa: ${if (overlayOk) "Đã bật" else "Chưa cấp"}\n")
            append("• Quyền Micro giọng nói: ${if (micOk) "Đã cấp" else "Chưa cấp"}\n")
            append("• Quyền Không làm phiền (DND): ${if (dndOk) "Đã cấp" else "Chưa cấp"}")
        }
    }

    private fun updateAiResponse(text: String) {
        tvAiResponseText.text = text
        storage.setLastAiReply(text)
    }

    private fun startVoiceWithPermission() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            voiceEngine.startListening("Đang nghe lệnh giọng nói...")
        } else {
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val openUrl = intent?.getStringExtra(AssistantForegroundService.EXTRA_OPEN_URL)
        val openTitle = intent?.getStringExtra(AssistantForegroundService.EXTRA_OPEN_TITLE)
            ?: "Trình duyệt"
        if (!openUrl.isNullOrBlank()) {
            intent.removeExtra(AssistantForegroundService.EXTRA_OPEN_URL)
            intent.removeExtra(AssistantForegroundService.EXTRA_OPEN_TITLE)
            openDestination(openUrl, openTitle)
        }
    }
}
