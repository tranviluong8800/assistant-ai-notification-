package com.liquidglass.aiassistant.logic

import java.util.Locale

data class ParsedNotificationResult(
    val category: String,
    val extractedSummary: String?,
    val firstUrl: String?,
    val spokenText: String
)

object NotificationParser {

    private val urlRegex = Regex("""(https?://[^\s<>"]+)""", RegexOption.IGNORE_CASE)
    private val otpRegex = Regex("""(?i)\b(?:otp|mã\s*(?:xác\s*thực|otp|giao\s*dịch)|code|pin)\b[^\d]{0,12}(\d{4,8})\b""")
    private val standaloneOtpRegex = Regex("""\b(\d{6})\b""")
    private val orderCodeRegex = Regex("""(?i)\b(?:đơn\s*hàng|mã\s*đơn|vận\s*đơn|order|tracking)\b[:\s#-]*([A-Z0-9]{6,18})\b""")
    private val moneyRegex = Regex("""(?i)(?:[+-]?\s?\d{1,3}(?:[.,]\d{3})+|\d+)\s?(?:đ|vnd|₫)\b""")

    fun parse(
        appName: String,
        title: String,
        body: String
    ): ParsedNotificationResult {
        val cleanApp = appName.trim().ifEmpty { "Ứng dụng" }
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        val combined = "$cleanTitle $cleanBody".trim()
        val lower = combined.lowercase(Locale.ROOT)

        val urls = urlRegex.findAll(combined).map { it.value.trimEnd('.', ',', ';', ')') }.toList()
        val firstUrl = urls.firstOrNull()

        val otpMatch = otpRegex.find(combined)?.groupValues?.getOrNull(1)
            ?: if (lower.contains("otp") || lower.contains("xác thực") || lower.contains("verify")) {
                standaloneOtpRegex.find(combined)?.groupValues?.getOrNull(1)
            } else {
                null
            }

        val orderCode = orderCodeRegex.find(combined)?.groupValues?.getOrNull(1)
        val moneyMatches = moneyRegex.findAll(combined).map { it.value.trim() }.distinct().take(2).toList()

        val category = when {
            otpMatch != null -> "Mã OTP"
            lower.contains("shopee") || lower.contains("lazada") || lower.contains("đơn hàng") ||
                lower.contains("giao hàng") || lower.contains("shipper") || orderCode != null -> "Đơn & Mua sắm"
            moneyMatches.isNotEmpty() || lower.contains("biến động số dư") || lower.contains("chuyển khoản") ||
                lower.contains("ngân hàng") || lower.contains("thanh toán") -> "Tài chính"
            lower.contains("bản đồ") || lower.contains("maps") || lower.contains("địa chỉ") ||
                lower.contains("kẹt xe") || lower.contains("chỉ đường") -> "Bản đồ & Di chuyển"
            else -> "Tổng hợp"
        }

        val extractedParts = mutableListOf<String>()
        if (otpMatch != null) extractedParts += "OTP: $otpMatch"
        if (orderCode != null) extractedParts += "Mã: $orderCode"
        if (moneyMatches.isNotEmpty()) extractedParts += "Số tiền: ${moneyMatches.joinToString(", ")}"
        if (firstUrl != null) {
            val host = extractHostLabel(firstUrl)
            extractedParts += "Liên kết: $host"
        }

        val extractedSummary = if (extractedParts.isNotEmpty()) {
            extractedParts.joinToString(" • ")
        } else {
            null
        }

        val contentForSpeech = when {
            cleanTitle.isNotEmpty() && cleanBody.isNotEmpty() -> "$cleanTitle. $cleanBody"
            cleanBody.isNotEmpty() -> cleanBody
            cleanTitle.isNotEmpty() -> cleanTitle
            else -> "có thông báo mới"
        }.take(240)

        val spokenText = buildString {
            append("Thông báo từ $cleanApp: $contentForSpeech")
            if (otpMatch != null) {
                append(". Mã xác thực là ${otpMatch.toCharArray().joinToString(" ")}")
            }
        }

        return ParsedNotificationResult(
            category = category,
            extractedSummary = extractedSummary,
            firstUrl = firstUrl,
            spokenText = spokenText
        )
    }

    fun buildShopeeSearchUrl(query: String): String {
        val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
        return "https://shopee.vn/search?keyword=$encoded"
    }

    fun buildLazadaSearchUrl(query: String): String {
        val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
        return "https://www.lazada.vn/catalog/?q=$encoded"
    }

    fun buildMapSearchUrl(query: String): String {
        val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
        return "https://www.google.com/maps/search/?api=1&query=$encoded"
    }

    private fun extractHostLabel(url: String): String {
        val withoutScheme = url.substringAfter("://", url)
        val host = withoutScheme.substringBefore("/").removePrefix("www.")
        return when {
            host.contains("shopee", ignoreCase = true) -> "Shopee"
            host.contains("lazada", ignoreCase = true) -> "Lazada"
            host.contains("maps.google", ignoreCase = true) || host.contains("goo.gl/maps", ignoreCase = true) -> "Google Maps"
            host.isNotEmpty() -> host
            else -> "Web"
        }
    }
}
