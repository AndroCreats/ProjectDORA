package com.dora.companion.memory

import com.dora.companion.core.MemoryCategory
import com.dora.companion.data.MemoryDao
import com.dora.companion.data.MemoryEntryEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

@Serializable
data class ExportedMemoryItem(
    val category: String,
    val title: String,
    val content: String,
    val tags: String,
    val importance: Int,
    val source: String,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Serializable
data class MemoryExportBundle(
    val app: String = "DORA Companion",
    val version: Int = 1,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val memories: List<ExportedMemoryItem>
)

/**
 * Pure Kotlin relevance scorer so memory search can be thoroughly unit-tested without Android runtime.
 */
object MemorySearchScorer {
    private val stopWords = setOf(
        "the", "is", "are", "a", "an", "and", "or", "to", "for", "of", "in", "on", "at",
        "my", "me", "i", "you", "your", "that", "this", "what", "about", "remember",
        "kya", "mera", "meri", "mere", "hai", "hain", "ko", "ke", "ka", "ki", "se", "aur", "yaad"
    )

    fun tokenize(text: String): Set<String> = text
        .lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9\\u0900-\\u097F\\s]"), " ")
        .split(Regex("\\s+"))
        .filter { it.length >= 2 && it !in stopWords }
        .toSet()

    fun score(entry: MemoryEntryEntity, query: String, nowMs: Long = System.currentTimeMillis()): Double {
        val qNorm = query.trim().lowercase(Locale.ROOT)
        if (qNorm.isBlank()) return entry.importance.toDouble()
        val haystack = "${entry.title} ${entry.content} ${entry.tags} ${entry.category}".lowercase(Locale.ROOT)
        val queryTokens = tokenize(qNorm)
        if (queryTokens.isEmpty() && !haystack.contains(qNorm)) return 0.0

        var score = 0.0
        if (haystack.contains(qNorm)) score += 6.0
        val entryTokens = tokenize(haystack)
        val overlap = queryTokens.intersect(entryTokens).size
        score += overlap * 3.0

        // Partial prefix match for Hinglish/typos
        for (qt in queryTokens) {
            if (entryTokens.any { it.startsWith(qt) || (qt.length >= 4 && it.contains(qt)) }) {
                score += 1.2
            }
        }
        if (score <= 0.0) return 0.0

        // Importance & gentle recency boost
        val ageDays = ((nowMs - entry.updatedAtMs).coerceAtLeast(0L)) / 86_400_000.0
        val recencyBoost = 1.5 / (1.0 + ageDays / 14.0)
        return score + entry.importance * 0.45 + recencyBoost
    }
}

class MemoryManager(private val memoryDao: MemoryDao) {

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    val allMemories: Flow<List<MemoryEntryEntity>> = memoryDao.observeAll()

    suspend fun saveMemory(
        category: MemoryCategory,
        title: String,
        content: String,
        tags: String = "",
        importance: Int = 3,
        source: String = "host",
        userVerified: Boolean = true
    ): Long {
        val cleanTitle = title.trim().take(100)
        val cleanContent = content.trim().take(1000)
        val existing = memoryDao.getByCategory(category.name)
            .firstOrNull { it.title.equals(cleanTitle, ignoreCase = true) }

        return if (existing != null) {
            memoryDao.update(
                existing.copy(
                    content = cleanContent,
                    tags = tags.ifBlank { existing.tags },
                    importance = importance.coerceIn(1, 5),
                    userVerified = userVerified,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            existing.id
        } else {
            memoryDao.insert(
                MemoryEntryEntity(
                    category = category.name,
                    title = cleanTitle.ifBlank { cleanContent.take(36) },
                    content = cleanContent,
                    tags = tags,
                    importance = importance.coerceIn(1, 5),
                    source = source,
                    userVerified = userVerified
                )
            )
        }
    }

    suspend fun searchMemories(query: String, limit: Int = 6): List<MemoryEntryEntity> {
        val all = memoryDao.getAll()
        if (query.isBlank()) return all.take(limit)
        return all
            .map { it to MemorySearchScorer.score(it, query) }
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    suspend fun deleteMemoryById(id: Long) = memoryDao.deleteById(id)

    suspend fun deleteMatching(query: String): Int {
        val matches = searchMemories(query, limit = 5)
        matches.forEach { memoryDao.deleteById(it.id) }
        return matches.size
    }

    suspend fun clearAll() = memoryDao.clearAll()

    suspend fun exportToJson(): String {
        val items = memoryDao.getAll().map {
            ExportedMemoryItem(
                category = it.category,
                title = it.title,
                content = it.content,
                tags = it.tags,
                importance = it.importance,
                source = it.source,
                createdAtMs = it.createdAtMs,
                updatedAtMs = it.updatedAtMs
            )
        }
        return json.encodeToString(MemoryExportBundle(memories = items))
    }

    suspend fun importFromJson(rawJson: String): Int {
        val bundle = json.decodeFromString<MemoryExportBundle>(rawJson)
        var imported = 0
        for (item in bundle.memories) {
            val cat = runCatching { MemoryCategory.valueOf(item.category) }.getOrDefault(MemoryCategory.LEARNED_FACT)
            saveMemory(
                category = cat,
                title = item.title,
                content = item.content,
                tags = item.tags,
                importance = item.importance,
                source = "import",
                userVerified = true
            )
            imported++
        }
        return imported
    }

    suspend fun buildContextSnippet(query: String, maxChars: Int = 600): String {
        val relevant = searchMemories(query, limit = 5)
        if (relevant.isEmpty()) return ""
        val sb = StringBuilder()
        for (m in relevant) {
            val line = "- [${m.category}] ${m.title}: ${m.content}\n"
            if (sb.length + line.length > maxChars) break
            sb.append(line)
        }
        return sb.toString().trim()
    }
}
