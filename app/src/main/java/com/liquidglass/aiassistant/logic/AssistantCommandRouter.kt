package com.liquidglass.aiassistant.logic

import java.util.Locale

enum class AssistantMode(val labelVi: String) {
    MAIN("Chính"),
    LOCK("Khóa máy"),
    DRIVING("Lái xe"),
    BACKGROUND("Chạy nền")
}

sealed interface CommandAction {
    data class ReplyOnly(val speechText: String) : CommandAction
    data class SwitchMode(val mode: AssistantMode, val speechText: String) : CommandAction
    data class OpenWebUrl(val url: String, val title: String, val speechText: String) : CommandAction
    data class ReadLatestNotifications(val speechText: String) : CommandAction
    data class SetDoNotDisturb(val enable: Boolean, val speechText: String) : CommandAction
    data class OpenLockScreenOverlay(val speechText: String) : CommandAction
}

object AssistantCommandRouter {

    private val wakePrefixes = listOf(
        "ê trợ lý",
        "hey trợ lý",
        "trợ lý ơi",
        "trợ lý",
        "ai ơi"
    )

    fun stripWakeWord(rawText: String): String {
        var text = rawText.trim()
        val lower = text.lowercase(Locale.ROOT)
        for (prefix in wakePrefixes) {
            if (lower.startsWith(prefix)) {
                text = text.substring(prefix.length).trimStart(',', ':', ' ', '-')
                break
            }
        }
        return text.trim()
    }

    fun route(rawCommand: String, currentMode: AssistantMode = AssistantMode.MAIN): CommandAction {
        val cleaned = stripWakeWord(rawCommand)
        if (cleaned.isEmpty()) {
            return CommandAction.ReplyOnly("Tôi đang nghe đây, bạn cần hỗ trợ gì?")
        }

        val lower = cleaned.lowercase(Locale.ROOT)

        // 1. Chuyển chế độ hoạt động
        if (lower.contains("chế độ lái xe") || lower.contains("bật lái xe") || lower.contains("vào lái xe")) {
            return CommandAction.SwitchMode(
                mode = AssistantMode.DRIVING,
                speechText = "Đã chuyển sang chế độ lái xe. Tôi sẽ ưu tiên đọc ngắn gọn và giữ rảnh tay."
            )
        }
        if (lower.contains("chế độ khóa máy") || lower.contains("màn hình khóa") || lower.contains("khóa màn hình")) {
            return CommandAction.OpenLockScreenOverlay(
                speechText = "Đang mở giao diện trợ lý trên màn hình khóa."
            )
        }
        if (lower.contains("chế độ chạy nền") || lower.contains("chạy nền")) {
            return CommandAction.SwitchMode(
                mode = AssistantMode.BACKGROUND,
                speechText = "Đã chuyển sang chế độ chạy nền để theo dõi thông báo liên tục."
            )
        }
        if (lower.contains("chế độ chính") || lower.contains("về chế độ chính")) {
            return CommandAction.SwitchMode(
                mode = AssistantMode.MAIN,
                speechText = "Đã chuyển về chế độ chính."
            )
        }

        // 2. Đọc thông báo mới nhất
        if (lower.contains("đọc thông báo") || lower.contains("có thông báo gì") || lower.contains("thông báo mới")) {
            return CommandAction.ReadLatestNotifications(
                speechText = "Đang kiểm tra và đọc các thông báo mới nhất."
            )
        }

        // 3. Điều khiển Không làm phiền (DND)
        if (lower.contains("tắt không làm phiền") || lower.contains("hủy không làm phiền")) {
            return CommandAction.SetDoNotDisturb(
                enable = false,
                speechText = "Đã tắt chế độ không làm phiền."
            )
        }
        if (lower.contains("không làm phiền") || lower.contains("im lặng") || lower.contains("bật dnd")) {
            return CommandAction.SetDoNotDisturb(
                enable = true,
                speechText = "Đã bật chế độ không làm phiền."
            )
        }

        // 4. Tìm kiếm / mở Shopee
        if (lower.contains("shopee")) {
            val keyword = extractKeyword(
                cleaned = cleaned,
                platformHints = listOf("tìm trên shopee", "mở shopee", "shopee")
            ).ifEmpty { "khuyến mãi" }
            val url = NotificationParser.buildShopeeSearchUrl(keyword)
            return CommandAction.OpenWebUrl(
                url = url,
                title = "Shopee: $keyword",
                speechText = "Đang mở Shopee tìm kiếm $keyword."
            )
        }

        // 5. Tìm kiếm / mở Lazada
        if (lower.contains("lazada")) {
            val keyword = extractKeyword(
                cleaned = cleaned,
                platformHints = listOf("tìm trên lazada", "mở lazada", "lazada")
            ).ifEmpty { "khuyến mãi" }
            val url = NotificationParser.buildLazadaSearchUrl(keyword)
            return CommandAction.OpenWebUrl(
                url = url,
                title = "Lazada: $keyword",
                speechText = "Đang mở Lazada tìm kiếm $keyword."
            )
        }

        // 6. Tìm kiếm / mở Bản đồ
        if (lower.contains("bản đồ") || lower.contains("maps") || lower.contains("chỉ đường") || lower.contains("đường đi")) {
            val destination = extractKeyword(
                cleaned = cleaned,
                platformHints = listOf("chỉ đường tới", "chỉ đường đến", "tìm trên bản đồ", "mở bản đồ", "bản đồ", "maps", "đường đi")
            ).ifEmpty { "vị trí hiện tại" }
            val url = NotificationParser.buildMapSearchUrl(destination)
            return CommandAction.OpenWebUrl(
                url = url,
                title = "Bản đồ: $destination",
                speechText = "Đang mở bản đồ tìm $destination."
            )
        }

        // 7. Phản hồi mặc định theo ngữ cảnh chế độ hiện tại
        val reply = when (currentMode) {
            AssistantMode.DRIVING -> "Đã ghi nhận lệnh: $cleaned. Khi đang lái xe, bạn có thể ra lệnh đọc thông báo, tìm trên Shopee, Lazada hoặc chỉ đường trên bản đồ."
            else -> "Đã nhận lệnh: $cleaned. Bạn có thể yêu cầu đọc thông báo, tìm sản phẩm trên Shopee hoặc Lazada, mở bản đồ hoặc chuyển chế độ."
        }
        return CommandAction.ReplyOnly(speechText = reply)
    }

    private fun extractKeyword(cleaned: String, platformHints: List<String>): String {
        var result = cleaned
        val lower = cleaned.lowercase(Locale.ROOT)
        for (hint in platformHints.sortedByDescending { it.length }) {
            val idx = lower.indexOf(hint)
            if (idx >= 0) {
                val before = result.substring(0, idx).trim()
                val after = result.substring(idx + hint.length).trim()
                result = when {
                    after.isNotEmpty() -> after
                    before.isNotEmpty() -> before
                    else -> ""
                }
                break
            }
        }
        return result
            .removePrefix("tìm")
            .removePrefix("mở")
            .removePrefix("giúp tôi")
            .removePrefix("cho mình")
            .trim()
    }
}
