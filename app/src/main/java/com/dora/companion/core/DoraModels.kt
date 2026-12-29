package com.dora.companion.core

import kotlinx.serialization.Serializable

enum class SupportedLanguage(val code: String, val displayName: String, val bcp47: String) {
    AUTO("auto", "Auto (EN/HI/Hinglish)", "en-IN"),
    ENGLISH("en", "English", "en-IN"),
    HINDI("hi", "हिन्दी (Hindi)", "hi-IN"),
    HINGLISH("hi-en", "Hinglish", "en-IN")
}

enum class CommunicationStyle(val displayName: String) {
    WARM("Warm & Friendly"),
    PLAYFUL("Playful & Cheerful"),
    CONCISE("Crisp & Concise"),
    DETAILED("Detailed & Helpful")
}

enum class EmotionType(val label: String, val description: String) {
    HAPPINESS("Happy", "Warm, cheerful and upbeat"),
    EXCITEMENT("Excited", "Eager and energized"),
    CURIOSITY("Curious", "Inquisitive and interested"),
    AFFECTION("Affectionate", "Caring and supportive toward host"),
    SADNESS("Subdued", "Gentle and reflective"),
    FRUSTRATION("Determined", "Mildly annoyed at obstacles, trying again"),
    CONFIDENCE("Confident", "Assured and ready to execute"),
    SURPRISE("Surprised", "Caught pleasantly or curiously off guard")
}

@Serializable
data class EmotionalState(
    val happiness: Float = 0.72f,
    val excitement: Float = 0.50f,
    val curiosity: Float = 0.68f,
    val affection: Float = 0.70f,
    val sadness: Float = 0.08f,
    val frustration: Float = 0.05f,
    val confidence: Float = 0.74f,
    val surprise: Float = 0.12f,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun clamped(): EmotionalState = copy(
        happiness = happiness.coerceIn(0f, 1f),
        excitement = excitement.coerceIn(0f, 1f),
        curiosity = curiosity.coerceIn(0f, 1f),
        affection = affection.coerceIn(0f, 1f),
        sadness = sadness.coerceIn(0f, 1f),
        frustration = frustration.coerceIn(0f, 1f),
        confidence = confidence.coerceIn(0f, 1f),
        surprise = surprise.coerceIn(0f, 1f)
    )

    fun dominantEmotion(): EmotionType {
        // Negative/acute emotions take precedence when notably elevated
        if (surprise >= 0.65f) return EmotionType.SURPRISE
        if (frustration >= 0.55f) return EmotionType.FRUSTRATION
        if (sadness >= 0.55f) return EmotionType.SADNESS
        val scores = listOf(
            EmotionType.HAPPINESS to happiness,
            EmotionType.EXCITEMENT to excitement,
            EmotionType.CURIOSITY to curiosity,
            EmotionType.AFFECTION to affection,
            EmotionType.CONFIDENCE to confidence,
            EmotionType.SURPRISE to surprise,
            EmotionType.FRUSTRATION to frustration,
            EmotionType.SADNESS to sadness
        )
        return scores.maxByOrNull { it.second }?.first ?: EmotionType.HAPPINESS
    }

    fun compactSummary(): String {
        val dom = dominantEmotion()
        val pct = (valueOf(dom) * 100).toInt()
        return "${dom.label} ($pct%)"
    }

    fun valueOf(emotion: EmotionType): Float = when (emotion) {
        EmotionType.HAPPINESS -> happiness
        EmotionType.EXCITEMENT -> excitement
        EmotionType.CURIOSITY -> curiosity
        EmotionType.AFFECTION -> affection
        EmotionType.SADNESS -> sadness
        EmotionType.FRUSTRATION -> frustration
        EmotionType.CONFIDENCE -> confidence
        EmotionType.SURPRISE -> surprise
    }
}

enum class MessageSender { HOST, DORA, SYSTEM }

enum class AgentPhase(val label: String) {
    IDLE("Ready"),
    UNDERSTANDING("Understanding"),
    PLANNING("Planning"),
    AWAITING_CONFIRMATION("Needs Approval"),
    EXECUTING("Executing"),
    VERIFYING("Verifying"),
    RECOVERING("Recovering"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Stopped")
}

enum class RiskLevel {
    SAFE,
    SENSITIVE_CONFIRM,
    BLOCKED
}

enum class MemoryCategory(val label: String) {
    PREFERENCE("Preference"),
    PERSONAL_INFO("Personal Info"),
    INSTRUCTION("Instruction"),
    FREQUENT_APP("Frequent App"),
    TASK_HISTORY("Task History"),
    LEARNED_FACT("Learned Fact"),
    ONGOING_PROJECT("Ongoing Project")
}

enum class BrainEngineMode(val label: String, val subtitle: String) {
    OFFLINE_CORE("Offline Core", "Zero-RAM rule + Hinglish NLP planner (always available)"),
    LOCAL_GGUF("Local GGUF (llama.cpp)", "On-device model via JNI when native lib & GGUF loaded"),
    LOCAL_SERVER("Local Loopback Server", "http://127.0.0.1 server (Termux llama-server / Ollama)")
}

@Serializable
data class ConfirmationRequest(
    val id: String,
    val title: String,
    val explanation: String,
    val actionSummary: String,
    val riskReason: String
)

data class DeviceRamSnapshot(
    val totalMb: Long,
    val availableMb: Long,
    val lowMemory: Boolean,
    val appHeapUsedMb: Long,
    val appHeapMaxMb: Long
) {
    val availableRatio: Float
        get() = if (totalMb > 0) (availableMb.toFloat() / totalMb.toFloat()).coerceIn(0f, 1f) else 0f
}
