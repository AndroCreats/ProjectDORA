package com.dora.companion.brain

import java.io.File
import java.security.MessageDigest

enum class RamFitLevel(val label: String) {
    COMFORTABLE("Great fit for 3 GB RAM"),
    TIGHT("Tight — close other apps first"),
    TOO_LARGE("Not recommended for 3 GB RAM")
}

data class LocalModelSpec(
    val id: String,
    val name: String,
    val fileSizeMb: Int,
    val estimatedRamMb: Int,
    val recommendedCtx: Int,
    val languages: String,
    val quant: String,
    val notes: String,
    val downloadHint: String
)

/**
 * Curated open-source small models realistically evaluated for Redmi A5 (3 GB RAM / 64 GB storage).
 * Note: Honest sizing — a 3 GB Android phone typically has ~800–1300 MB free RAM after OS overhead.
 */
object ModelCatalog {
    val curatedModels = listOf(
        LocalModelSpec(
            id = "smollm2-360m-q4",
            name = "SmolLM2-360M-Instruct",
            fileSizeMb = 258,
            estimatedRamMb = 430,
            recommendedCtx = 1024,
            languages = "English (light Hinglish)",
            quant = "Q4_K_M",
            notes = "Fastest & lightest option for 3 GB RAM. Good for short replies & basic reasoning.",
            downloadHint = "HuggingFaceTB/SmolLM2-360M-Instruct-GGUF"
        ),
        LocalModelSpec(
            id = "qwen2.5-0.5b-q4",
            name = "Qwen2.5-0.5B-Instruct",
            fileSizeMb = 398,
            estimatedRamMb = 620,
            recommendedCtx = 1024,
            languages = "English, Hindi & multilingual",
            quant = "Q4_K_M",
            notes = "Best overall balance for Redmi A5: stronger Hindi/English understanding while staying under 700 MB RAM.",
            downloadHint = "Qwen/Qwen2.5-0.5B-Instruct-GGUF"
        ),
        LocalModelSpec(
            id = "llama-3.2-1b-q4",
            name = "Llama-3.2-1B-Instruct",
            fileSizeMb = 770,
            estimatedRamMb = 1080,
            recommendedCtx = 768,
            languages = "English & basic Hindi",
            quant = "Q4_K_M",
            notes = "Higher reasoning quality, but tight on 3 GB RAM. Keep n_ctx low and close background apps.",
            downloadHint = "bartowski/Llama-3.2-1B-Instruct-GGUF"
        ),
        LocalModelSpec(
            id = "gemma-2-2b-q4",
            name = "Gemma-2-2B-Instruct",
            fileSizeMb = 1600,
            estimatedRamMb = 2100,
            recommendedCtx = 512,
            languages = "Multilingual",
            quant = "Q4_K_M",
            notes = "Exceeds safe RAM headroom on a 3 GB device — likely to trigger Android low-memory kill (OOM).",
            downloadHint = "Recommended only for 6 GB+ RAM devices"
        )
    )

    fun evaluateRamFit(spec: LocalModelSpec, availableRamMb: Long, totalRamMb: Long): RamFitLevel {
        val safeCeiling = if (totalRamMb <= 3500L) 750L else (availableRamMb * 0.7).toLong()
        return when {
            spec.estimatedRamMb <= safeCeiling && spec.estimatedRamMb <= availableRamMb - 200 -> RamFitLevel.COMFORTABLE
            spec.estimatedRamMb <= availableRamMb + 150 && totalRamMb >= 2800L && spec.estimatedRamMb <= 1150 -> RamFitLevel.TIGHT
            else -> RamFitLevel.TOO_LARGE
        }
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(64 * 1024).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
