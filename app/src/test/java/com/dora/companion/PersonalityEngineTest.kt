package com.dora.companion

import com.dora.companion.core.EmotionType
import com.dora.companion.core.EmotionalState
import com.dora.companion.data.EmotionalSnapshotEntity
import com.dora.companion.personality.EmotionalAppraisal
import com.dora.companion.personality.EmotionalTrigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalityEngineTest {

    @Test
    fun praiseBoostsHappinessAffectionAndConfidence() {
        val base = EmotionalState(happiness = 0.6f, affection = 0.5f, confidence = 0.55f, frustration = 0.25f)
        val updated = EmotionalAppraisal.applyTrigger(base, EmotionalTrigger.HOST_PRAISE)
        assertTrue(updated.happiness > base.happiness)
        assertTrue(updated.affection > base.affection)
        assertTrue(updated.confidence > base.confidence)
        assertTrue(updated.frustration < base.frustration)
    }

    @Test
    fun taskFailureElevatesFrustrationWithinBounds() {
        val base = EmotionalState(frustration = 0.1f, confidence = 0.8f)
        val after = EmotionalAppraisal.applyTrigger(base, EmotionalTrigger.TASK_FAILURE)
        assertTrue(after.frustration > base.frustration)
        assertTrue(after.confidence < base.confidence)
        assertTrue(after.frustration in 0f..1f)
    }

    @Test
    fun decayMovesExtremeStateBackTowardFriendlyBaseline() {
        val extreme = EmotionalState(happiness = 0.2f, frustration = 0.9f, updatedAtMs = 0L)
        val afterFourHours = EmotionalAppraisal.decayTowardBaseline(extreme, 4L * 3_600_000L)
        assertTrue(afterFourHours.happiness > extreme.happiness)
        assertTrue(afterFourHours.frustration < extreme.frustration)
    }

    @Test
    fun detectTriggerRecognizesEnglishAndHinglishCues() {
        assertEquals(EmotionalTrigger.HOST_PRAISE, EmotionalAppraisal.detectTriggerFromText("Shukriya DORA, great job!"))
        assertEquals(EmotionalTrigger.HOST_SADNESS, EmotionalAppraisal.detectTriggerFromText("Aaj bahut dukhi aur tired hoon"))
        assertEquals(EmotionalTrigger.INTERESTING_CHALLENGE, EmotionalAppraisal.detectTriggerFromText("Research the growth of AI algorithms"))
        assertEquals(EmotionalTrigger.HOST_GREETING, EmotionalAppraisal.detectTriggerFromText("Namaste DORA"))
    }

    @Test
    fun dominantEmotionPrioritizesHighSurpriseAndFrustration() {
        val surprised = EmotionalState(happiness = 0.8f, surprise = 0.72f)
        assertEquals(EmotionType.SURPRISE, surprised.dominantEmotion())
        val frustrated = EmotionalState(happiness = 0.8f, frustration = 0.65f)
        assertEquals(EmotionType.FRUSTRATION, frustrated.dominantEmotion())
    }

    @Test
    fun traitsEvolveFromPersistentHistory() {
        val history = List(5) {
            EmotionalSnapshotEntity(
                happiness = 0.95f, excitement = 0.9f, curiosity = 0.92f, affection = 0.9f,
                sadness = 0.02f, frustration = 0.02f, confidence = 0.9f, surprise = 0.1f,
                dominantEmotion = "HAPPINESS", triggerReason = "test"
            )
        }
        val traits = EmotionalAppraisal.computeTraitsFromHistory(history)
        assertTrue(traits.warmth > 0.9f)
        assertTrue(traits.curiosity > 0.9f)
        assertTrue(traits.resilience > 0.9f)
    }
}
