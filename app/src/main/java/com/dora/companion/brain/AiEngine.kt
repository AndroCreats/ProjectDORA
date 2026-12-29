package com.dora.companion.brain

import com.dora.companion.core.BrainEngineMode
import com.dora.companion.core.CommunicationStyle
import com.dora.companion.core.EmotionalState
import com.dora.companion.core.SupportedLanguage
import com.dora.companion.personality.PersonalityTraits

data class ChatTurn(
    val role: String, // "host" or "dora"
    val content: String
)

data class BrainRequest(
    val userInput: String,
    val hostName: String,
    val language: SupportedLanguage,
    val style: CommunicationStyle,
    val emotionalState: EmotionalState,
    val traits: PersonalityTraits,
    val memorySnippet: String = "",
    val recentTurns: List<ChatTurn> = emptyList(),
    val screenContext: String = "",
    val untrustedReferenceData: String = ""
)

data class BrainResponse(
    val text: String,
    val engineUsed: BrainEngineMode,
    val detectedLanguage: SupportedLanguage,
    val fallbackNote: String? = null
)

data class EngineStatus(
    val mode: BrainEngineMode,
    val ready: Boolean,
    val details: String
)

/**
 * Modular AI interface so DORA's reasoning backend can be swapped or upgraded
 * (llama.cpp GGUF, local loopback server, future NNAPI/LiteRT model, or offline core)
 * without modifying the UI, memory, personality, or agent architecture.
 */
interface AiEngine {
    val mode: BrainEngineMode
    suspend fun status(): EngineStatus
    suspend fun generate(request: BrainRequest): Result<BrainResponse>
    fun cancel() {}
}
