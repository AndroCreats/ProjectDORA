package com.dora.companion.device

import java.util.Locale

data class UiBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
}

data class UiElement(
    val index: Int,
    val text: String,
    val contentDescription: String,
    val viewId: String,
    val className: String,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val checked: Boolean?,
    val isPassword: Boolean,
    val bounds: UiBounds
) {
    val displayLabel: String
        get() = when {
            isPassword -> "[Protected Password Field]"
            text.isNotBlank() -> text
            contentDescription.isNotBlank() -> contentDescription
            viewId.isNotBlank() -> viewId.substringAfterLast("/")
            else -> ""
        }
}

data class ScreenSnapshot(
    val packageName: String,
    val elements: List<UiElement>,
    val timestampMs: Long = System.currentTimeMillis()
) {
    fun visibleTextSummary(maxChars: Int = 900): String {
        val sb = StringBuilder()
        if (packageName.isNotBlank()) {
            sb.append("Active app: $packageName\n")
        }
        val labels = elements
            .filter { !it.isPassword && it.displayLabel.isNotBlank() }
            .map { it.displayLabel.trim() }
            .distinct()
        for (lbl in labels) {
            if (sb.length + lbl.length + 3 > maxChars) break
            sb.append("• ").append(lbl).append('\n')
        }
        return sb.toString().trim()
    }

    fun fingerprint(): String = "$packageName:${elements.size}:${elements.take(12).joinToString("|") { it.displayLabel.take(20) }}"
}

/**
 * Pure Kotlin UI element matching/ranking engine (unit-testable).
 */
object UiElementRecognizer {

    fun findBestMatch(snapshot: ScreenSnapshot, query: String): UiElement? {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) return null

        val scored = snapshot.elements
            .filter { !it.isPassword }
            .mapNotNull { el ->
                val text = el.text.lowercase(Locale.ROOT)
                val desc = el.contentDescription.lowercase(Locale.ROOT)
                val id = el.viewId.substringAfterLast("/").lowercase(Locale.ROOT)
                var score = 0
                if (text == q || desc == q) score += 100
                else if (text.contains(q) || desc.contains(q)) score += 65
                else if (id.contains(q)) score += 35
                else {
                    val qTokens = q.split(Regex("\\s+")).filter { it.length >= 2 }
                    val hay = "$text $desc $id"
                    val hits = qTokens.count { hay.contains(it) }
                    if (hits == 0) return@mapNotNull null
                    score += hits * 18
                }
                if (el.clickable) score += 20
                if (el.editable && (q.contains("search") || q.contains("type") || q.contains("input"))) score += 18
                el to score
            }
        return scored.maxByOrNull { it.second }?.first
    }

    fun findEditableSearchBox(snapshot: ScreenSnapshot): UiElement? {
        return snapshot.elements.firstOrNull {
            !it.isPassword && it.editable && (
                it.viewId.contains("search", true) ||
                    it.contentDescription.contains("search", true) ||
                    it.text.contains("search", true)
                )
        } ?: snapshot.elements.firstOrNull {
            !it.isPassword && it.clickable && (
                it.viewId.contains("search_button", true) ||
                    it.contentDescription.equals("Search", true)
                )
        } ?: snapshot.elements.firstOrNull { !it.isPassword && it.editable }
    }

    fun findFirstVideoResult(snapshot: ScreenSnapshot, query: String): UiElement? {
        val tokens = query.lowercase(Locale.ROOT).split(Regex("\\s+")).filter { it.length >= 3 }
        return snapshot.elements
            .filter { !it.isPassword && it.clickable && it.bounds.height >= 80 }
            .filter { el ->
                val label = "${el.text} ${el.contentDescription}".lowercase(Locale.ROOT)
                // Avoid header chrome / nav bar / ads / search box
                !el.editable &&
                    !label.startsWith("search") &&
                    !label.contains("sponsored") &&
                    label.length >= 12 &&
                    !listOf("home", "shorts", "subscriptions", "library", "you", "back", "navigate up", "filters").contains(label.trim())
            }
            .maxByOrNull { el ->
                val hay = "${el.text} ${el.contentDescription}".lowercase(Locale.ROOT)
                val tokenHits = tokens.count { hay.contains(it) }
                val isVideoHint = if (el.viewId.contains("video", true) || hay.contains("minutes") || hay.contains("views") || hay.contains("watch")) 25 else 0
                tokenHits * 20 + isVideoHint + (el.bounds.width / 200)
            }
    }

    fun findDarkModeToggle(snapshot: ScreenSnapshot): UiElement? {
        return snapshot.elements.firstOrNull { el ->
            val hay = "${el.text} ${el.contentDescription} ${el.viewId}".lowercase(Locale.ROOT)
            (hay.contains("dark theme") || hay.contains("dark mode") || hay.contains("night mode")) && !el.isPassword
        }
    }
}
