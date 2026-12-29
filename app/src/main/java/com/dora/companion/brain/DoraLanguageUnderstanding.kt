package com.dora.companion.brain

import com.dora.companion.core.SupportedLanguage
import java.util.Locale

sealed class DoraIntent {
    data class YouTubePlay(val query: String) : DoraIntent()
    data class OpenApp(val appName: String) : DoraIntent()
    data class CloseApp(val appName: String) : DoraIntent()
    data class OpenSettings(val section: String) : DoraIntent()
    data class ToggleDarkMode(val enable: Boolean) : DoraIntent()
    data class FindFile(val query: String, val extension: String?) : DoraIntent()
    data class MoveFile(val query: String, val extension: String?, val targetFolder: String) : DoraIntent()
    data class WebSearch(val query: String) : DoraIntent()
    data class OpenAndSummarizeUrl(val url: String, val topicHint: String) : DoraIntent()
    data class OpenWebsite(val url: String) : DoraIntent()
    data class DownloadUrl(val url: String) : DoraIntent()
    data object ReadScreen : DoraIntent()
    data class TapElement(val label: String) : DoraIntent()
    data class ScrollScreen(val direction: String) : DoraIntent()
    data class TypeText(val text: String) : DoraIntent()
    data object GoBack : DoraIntent()
    data object GoHome : DoraIntent()
    data class AdjustVolume(val direction: String) : DoraIntent()
    data class SetTimer(val minutes: Int, val label: String) : DoraIntent()
    data class SaveMemory(val fact: String) : DoraIntent()
    data class RecallMemory(val query: String) : DoraIntent()
    data class ForgetMemory(val query: String) : DoraIntent()
    data object DeviceStatus : DoraIntent()
    data class Calculate(val expression: String) : DoraIntent()
    data class FinancialBlocked(val reason: String) : DoraIntent()
    data class SensitiveSendOrDelete(val action: String, val raw: String) : DoraIntent()
    data class Conversation(val topic: String) : DoraIntent()
}

/**
 * Lightweight, zero-dependency multilingual NLU covering English, Hindi (Devanagari), and Hinglish.
 * Designed specifically for fast execution on low-RAM Android devices (Redmi A5).
 */
object DoraLanguageUnderstanding {

    private val hinglishMarkers = setOf(
        "kya", "kaise", "kaisa", "kaisi", "kholo", "khol", "band", "karo", "kar", "mujhe", "mera", "meri",
        "mere", "batao", "bata", "sunao", "chalao", "chala", "dhoondo", "dhundho", "yaad", "rakhna", "rakho",
        "bhool", "jao", "bhai", "dost", "shukriya", "namaste", "achha", "accha", "theek", "thik", "hai", "hain",
        "nahi", "haan", "abhi", "thoda", "video", "gaana", "dekhna", "kuch", "aur", "please", "yaar", "mast",
        "karna", "dikhao", "bhejo", "hatao", "gussa", "dukhi", "khush", "madad"
    )

    fun detectLanguage(text: String, preferred: SupportedLanguage): SupportedLanguage {
        if (preferred != SupportedLanguage.AUTO) return preferred
        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        if (hasDevanagari) return SupportedLanguage.HINDI
        val tokens = text.lowercase(Locale.ROOT).split(Regex("[^a-z]+")).filter { it.isNotBlank() }
        val markerHits = tokens.count { it in hinglishMarkers }
        return if (markerHits >= 2 || (markerHits == 1 && tokens.size <= 4)) {
            SupportedLanguage.HINGLISH
        } else {
            SupportedLanguage.ENGLISH
        }
    }

    fun parseIntent(rawInput: String): DoraIntent {
        val text = rawInput.trim()
        val lower = text.lowercase(Locale.ROOT)

        // 1. Strict safety screen: never perform autonomous financial transactions
        val financialPatterns = listOf(
            "transfer money", "send money", "upi pay", "pay rs", "pay ₹", "paise bhejo",
            "bank transfer", "buy now", "checkout", "credit card", "enter otp", "otp batao",
            "hack ", "bypass password", "bypass captcha", "solve captcha"
        )
        if (financialPatterns.any { lower.contains(it) }) {
            return DoraIntent.FinancialBlocked(
                "Financial transactions, OTP/password handling, and bypassing security or CAPTCHAs cannot be executed autonomously."
            )
        }

        // 2. Sensitive send/delete confirmation routing
        if (Regex("\\b(delete|remove|erase|hatao|mita)\\b.*\\b(file|photo|pdf|video|contact|message|data|folder)\\b").containsMatchIn(lower) ||
            Regex("\\b(send|bhejo)\\b.*\\b(message|sms|whatsapp|email|mail)\\b").containsMatchIn(lower)
        ) {
            val action = if (lower.contains("send") || lower.contains("bhejo")) "Send message/email" else "Delete file/data"
            return DoraIntent.SensitiveSendOrDelete(action, text)
        }

        // 3. Extract URL if present
        val urlRegex = Regex("https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+", RegexOption.IGNORE_CASE)
        val urlMatch = urlRegex.find(text)?.value
        val bareDomainMatch = if (urlMatch == null) {
            Regex("\\b([a-z0-9-]+\\.(?:com|org|net|in|io|ai|gov|edu)(?:/[\\w\\-./?%&=]*)?)\\b", RegexOption.IGNORE_CASE)
                .find(text)?.value?.takeIf { !lower.endsWith(".pdf") && !it.endsWith(".apk") }
        } else null
        val detectedUrl = urlMatch ?: bareDomainMatch?.let { "https://$it" }

        if (detectedUrl != null) {
            return when {
                lower.contains("download") -> DoraIntent.DownloadUrl(detectedUrl)
                lower.contains("summar") || lower.contains("latest") || lower.contains("find ") ||
                    lower.contains("read ") || lower.contains("check ") || lower.contains("batao") ||
                    lower.contains("information") || lower.contains("about") ->
                    DoraIntent.OpenAndSummarizeUrl(detectedUrl, text)
                else -> DoraIntent.OpenWebsite(detectedUrl)
            }
        }

        // 4. YouTube search & play (English + Hinglish)
        if (lower.contains("youtube") && (lower.contains("play") || lower.contains("search") || lower.contains("watch") || lower.contains("find") || lower.contains("show") || lower.contains("chalao") || lower.contains("lagao") || lower.contains("dikhao") || lower.contains("video"))) {
            val query = extractYouTubeQuery(text)
            if (query.isNotBlank()) return DoraIntent.YouTubePlay(query)
            return DoraIntent.OpenApp("YouTube")
        }

        // 5. Dark mode toggle
        if (lower.contains("dark mode") || lower.contains("night mode") || lower.contains("dark theme")) {
            val disable = lower.contains("off") || lower.contains("disable") || lower.contains("light mode") || lower.contains("band")
            return DoraIntent.ToggleDarkMode(!disable)
        }
        if (lower.contains("light mode") || lower.contains("light theme")) {
            return DoraIntent.ToggleDarkMode(false)
        }

        // 6. File management: move / find PDF or other files
        val ext = when {
            lower.contains("pdf") -> "pdf"
            lower.contains("apk") -> "apk"
            lower.contains("photo") || lower.contains("image") || lower.contains("jpg") || lower.contains("png") -> "jpg"
            lower.contains("music") || lower.contains("mp3") || lower.contains("song") -> "mp3"
            lower.contains("video") && !lower.contains("youtube") -> "mp4"
            else -> null
        }
        if (lower.contains("move") && (lower.contains("file") || ext != null || lower.contains("download") || lower.contains("folder"))) {
            val target = when {
                lower.contains("document") -> "Documents"
                lower.contains("music") -> "Music"
                lower.contains("picture") || lower.contains("photo") -> "Pictures"
                lower.contains("download") && !lower.contains("downloaded") -> "Download"
                else -> "Documents"
            }
            return DoraIntent.MoveFile(query = ext ?: "", extension = ext, targetFolder = target)
        }
        if ((lower.contains("find") || lower.contains("locate") || lower.contains("dhoondo") || lower.contains("dhundho") || lower.contains("list")) &&
            (lower.contains("file") || lower.contains("pdf") || lower.contains("downloaded") || lower.contains("download"))
        ) {
            return DoraIntent.FindFile(query = ext ?: "", extension = ext)
        }

        // 7. Settings panels
        if (lower.contains("setting")) {
            val section = when {
                lower.contains("wifi") || lower.contains("wi-fi") -> "wifi"
                lower.contains("bluetooth") -> "bluetooth"
                lower.contains("display") || lower.contains("brightness") || lower.contains("screen") -> "display"
                lower.contains("sound") || lower.contains("volume") -> "sound"
                lower.contains("battery") -> "battery"
                lower.contains("accessibility") -> "accessibility"
                lower.contains("storage") -> "storage"
                lower.contains("notification") -> "notifications"
                lower.contains("app") -> "apps"
                else -> "main"
            }
            return DoraIntent.OpenSettings(section)
        }

        // 8. Screen observation & Accessibility actions
        if (lower.contains("read screen") || lower.contains("what is on screen") || lower.contains("what's on my screen") ||
            lower.contains("screen pe kya") || lower.contains("screen padho")
        ) {
            return DoraIntent.ReadScreen
        }
        Regex("^(?:tap|click|press)(?: on)?\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val label = m.groupValues[1].trim().trim('"', '\'', '.')
            if (label.equals("back", true)) return DoraIntent.GoBack
            if (label.equals("home", true)) return DoraIntent.GoHome
            if (label.isNotBlank()) return DoraIntent.TapElement(label)
        }
        if (lower.startsWith("scroll ") || lower.contains("scroll down") || lower.contains("scroll up") || lower.contains("neeche scroll") || lower.contains("upar scroll")) {
            val dir = if (lower.contains("up") || lower.contains("upar")) "up" else "down"
            return DoraIntent.ScrollScreen(dir)
        }
        Regex("^(?:type|write|likho)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            return DoraIntent.TypeText(m.groupValues[1].trim())
        }
        if (lower == "go back" || lower == "press back" || lower == "back jao" || lower == "piche jao") return DoraIntent.GoBack
        if (lower == "go home" || lower == "home screen" || lower == "home jao") return DoraIntent.GoHome

        // 9. Volume control
        if (lower.contains("volume") || lower.contains("awaz") || lower.contains("awaaz")) {
            val dir = when {
                lower.contains("mute") || lower.contains("silent") || lower.contains("zero") -> "mute"
                lower.contains("down") || lower.contains("low") || lower.contains("kam") || lower.contains("decrease") -> "down"
                else -> "up"
            }
            return DoraIntent.AdjustVolume(dir)
        }

        // 10. Timers
        Regex("set (?:a )?timer(?: for)?\\s+(\\d+)\\s*(minute|min|second|sec|hour|hr)?", RegexOption.IGNORE_CASE)
            .find(text)?.let { m ->
                val n = m.groupValues[1].toIntOrNull() ?: 5
                val unit = m.groupValues[2].lowercase(Locale.ROOT)
                val minutes = when {
                    unit.startsWith("hour") || unit.startsWith("hr") -> n * 60
                    unit.startsWith("sec") -> 1
                    else -> n
                }.coerceIn(1, 720)
                return DoraIntent.SetTimer(minutes, "DORA Timer")
            }

        // 11. Memory commands
        Regex("^(?:remember(?: that)?|yaad rakhna|yaad rakho|save this:?|याद रखना|याद रखो)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(text)?.let { m -> return DoraIntent.SaveMemory(m.groupValues[1].trim()) }
        Regex("^(?:forget|delete memory(?: about)?|bhool jao)\\s+(.+)$", RegexOption.IGNORE_CASE)
            .find(text)?.let { m -> return DoraIntent.ForgetMemory(m.groupValues[1].trim()) }
        if (lower.contains("what do you remember") || lower.contains("my memories") || lower.contains("kya yaad hai") || lower.contains("do you remember")) {
            val q = text
                .replace(Regex("(?i)(what do you remember|do you remember|about|my memories|kya yaad hai|tell me)"), "")
                .trim().trim('?', '.')
            return DoraIntent.RecallMemory(q)
        }

        // 12. Device / RAM / Battery status
        if (lower.contains("ram") || lower.contains("memory usage") || lower.contains("battery") ||
            lower.contains("device status") || lower.contains("phone status") || lower.contains("storage")
        ) {
            return DoraIntent.DeviceStatus
        }

        // 13. Open / Close app (English + Hinglish)
        Regex("^(?:open|launch|start|kholo|khol)\\s+([a-zA-Z0-9 ._+\\-]{2,32}?)(?:\\s+app|\\s+ko|\\s+please)?$", RegexOption.IGNORE_CASE)
            .find(text)?.let { m ->
                val target = m.groupValues[1].trim()
                if (!target.startsWith("http") && target.lowercase(Locale.ROOT) != "this website") {
                    return DoraIntent.OpenApp(target)
                }
            }
        Regex("^([a-zA-Z0-9 ]{2,24})\\s+(?:kholo|khol do|open karo)$", RegexOption.IGNORE_CASE)
            .find(text)?.let { m ->
                return DoraIntent.OpenApp(m.groupValues[1].trim())
            }
        Regex("^(?:close|exit|band karo)\\s+([a-zA-Z0-9 ]{2,28})$", RegexOption.IGNORE_CASE)
            .find(text)?.let { m ->
                return DoraIntent.CloseApp(m.groupValues[1].trim())
            }

        // 14. Web search (explicit or question about latest info/news/weather/AI)
        val searchPrefixes = listOf(
            "search for ", "search ", "google ", "look up ", "find info about ",
            "latest news about ", "latest news on ", "latest information about ",
            "internet par ", "web search ", "search online "
        )
        for (p in searchPrefixes) {
            if (lower.startsWith(p)) {
                val q = text.substring(p.length).trim().trimEnd('?')
                if (q.isNotBlank()) return DoraIntent.WebSearch(q)
            }
        }
        if (lower.contains("latest ") && (lower.contains("news") || lower.contains("information") || lower.contains("about"))) {
            return DoraIntent.WebSearch(text)
        }

        // 15. Quick arithmetic expression
        val calcMatch = Regex("^(?:calculate|what is|kitna hota hai)?\\s*([0-9]+(?:\\.[0-9]+)?\\s*[+\\-*/×÷]\\s*[0-9]+(?:\\.[0-9]+)?(?:\\s*[+\\-*/×÷]\\s*[0-9]+(?:\\.[0-9]+)?)*)\\s*[=?]?$", RegexOption.IGNORE_CASE)
            .find(text)
        if (calcMatch != null) {
            return DoraIntent.Calculate(calcMatch.groupValues[1].trim())
        }

        return DoraIntent.Conversation(text)
    }

    private fun extractYouTubeQuery(text: String): String {
        val cleaned = text
            .replace(Regex("(?i)\\b(dora|please|can you|could you|open youtube|on youtube|in youtube|youtube|and play|play|search for|search|find|watch|show me|any video that shows|any video about|a video about|video about|videos about|chalao|lagao|dikhao|par|pe|aur)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.', ',', '?', '!')
        return cleaned
    }
}
