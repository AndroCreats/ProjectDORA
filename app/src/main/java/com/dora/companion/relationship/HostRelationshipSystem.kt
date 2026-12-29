package com.dora.companion.relationship

import com.dora.companion.core.CommunicationStyle
import com.dora.companion.core.MemoryCategory
import com.dora.companion.data.DoraSettings
import com.dora.companion.memory.MemoryManager
import java.util.Locale

data class ExtractedMemoryCandidate(
    val category: MemoryCategory,
    val title: String,
    val content: String,
    val isPersonalSensitive: Boolean
)

/**
 * Host Relationship System:
 * - Recognizes the host as primary user and adapts warmth/style.
 * - Detects explicit "remember this" / "yaad rakhna" instructions and personal preference statements.
 * - Strictly enforces that loyalty NEVER overrides privacy, security, or safety boundaries.
 */
object HostRelationshipSystem {

    const val HONESTY_NOTE =
        "DORA's emotions are software-simulated personality states designed to make interaction warm and responsive — not human consciousness."

    fun adaptGreetingPrefix(settings: DoraSettings): String {
        val name = settings.hostName.ifBlank { "Friend" }
        return when (settings.communicationStyle) {
            CommunicationStyle.PLAYFUL -> "Hey $name!"
            CommunicationStyle.CONCISE -> "$name,"
            CommunicationStyle.DETAILED -> "Hello $name —"
            CommunicationStyle.WARM -> "Hi $name!"
        }
    }

    fun extractMemoryCandidate(input: String): ExtractedMemoryCandidate? {
        val trimmed = input.trim()
        val lower = trimmed.lowercase(Locale.ROOT)

        // Explicit remember triggers (English + Hinglish + Hindi)
        val explicitPrefixes = listOf(
            "remember that ", "remember ", "save this:", "note that ",
            "yaad rakhna ", "yaad rakho ", "yaad rakh ", "याद रखना ", "याद रखो "
        )
        for (prefix in explicitPrefixes) {
            if (lower.startsWith(prefix)) {
                val fact = trimmed.substring(prefix.length).trim().trimEnd('.')
                if (fact.length >= 3) {
                    val isPersonal = listOf("my ", "mera ", "meri ", "i am ", "i live ", "phone", "address", "birthday", "email", "family")
                        .any { fact.lowercase(Locale.ROOT).contains(it) }
                    val category = when {
                        fact.lowercase(Locale.ROOT).contains("prefer") || fact.lowercase(Locale.ROOT).contains("like") || fact.lowercase(Locale.ROOT).contains("pasand") -> MemoryCategory.PREFERENCE
                        fact.lowercase(Locale.ROOT).contains("always ") || fact.lowercase(Locale.ROOT).contains("call me ") || fact.lowercase(Locale.ROOT).contains("never ") -> MemoryCategory.INSTRUCTION
                        fact.lowercase(Locale.ROOT).contains("project") || fact.lowercase(Locale.ROOT).contains("building") -> MemoryCategory.ONGOING_PROJECT
                        isPersonal -> MemoryCategory.PERSONAL_INFO
                        else -> MemoryCategory.LEARNED_FACT
                    }
                    return ExtractedMemoryCandidate(
                        category = category,
                        title = fact.take(40),
                        content = fact,
                        isPersonalSensitive = isPersonal
                    )
                }
            }
        }

        // Natural name introduction: "my name is X" / "mera naam X hai"
        val nameRegexEn = Regex("(?:my name is|call me)\\s+([A-Za-z][A-Za-z\\s]{1,28})", RegexOption.IGNORE_CASE)
        val nameRegexHi = Regex("mera naam\\s+([A-Za-z][A-Za-z\\s]{1,28})\\s*(?:hai)?", RegexOption.IGNORE_CASE)
        val nameMatch = nameRegexEn.find(trimmed) ?: nameRegexHi.find(trimmed)
        if (nameMatch != null) {
            val hostName = nameMatch.groupValues[1].trim().replace(Regex("\\s+(and|please|ok|hai)$", RegexOption.IGNORE_CASE), "")
            if (hostName.length in 2..28) {
                return ExtractedMemoryCandidate(
                    category = MemoryCategory.PERSONAL_INFO,
                    title = "Host Name",
                    content = "Preferred name: $hostName",
                    isPersonalSensitive = true
                )
            }
        }

        // Favorite / preference capture
        val favRegex = Regex("i (?:really )?(?:love|like|prefer)\\s+(.{3,60})", RegexOption.IGNORE_CASE)
        favRegex.find(trimmed)?.let { m ->
            val pref = m.groupValues[1].trim().trimEnd('.')
            if (!pref.startsWith("when you ") && !pref.startsWith("dora") && !pref.startsWith("you")) {
                return ExtractedMemoryCandidate(
                    category = MemoryCategory.PREFERENCE,
                    title = "Preference: ${pref.take(28)}",
                    content = "Host prefers/likes $pref",
                    isPersonalSensitive = true
                )
            }
        }

        return null
    }

    fun extractHostNameIfIntroduced(input: String): String? {
        val trimmed = input.trim()
        val r1 = Regex("(?:my name is|call me)\\s+([A-Za-z][A-Za-z]{1,24})", RegexOption.IGNORE_CASE)
        val r2 = Regex("mera naam\\s+([A-Za-z][A-Za-z]{1,24})", RegexOption.IGNORE_CASE)
        val match = r1.find(trimmed) ?: r2.find(trimmed) ?: return null
        return match.groupValues[1].replaceFirstChar { it.titlecase(Locale.ROOT) }
    }

    suspend fun getHostSummary(settings: DoraSettings, memoryManager: MemoryManager): String {
        val prefs = memoryManager.searchMemories("preference", limit = 3)
        val projects = memoryManager.searchMemories("project", limit = 2)
        val sb = StringBuilder()
        sb.append("Host: ${settings.hostName} • Style: ${settings.communicationStyle.displayName} • Language: ${settings.language.displayName}")
        if (prefs.isNotEmpty()) sb.append("\nKnown preferences: ${prefs.joinToString { it.title }}")
        if (projects.isNotEmpty()) sb.append("\nOngoing projects: ${projects.joinToString { it.title }}")
        return sb.toString()
    }
}
