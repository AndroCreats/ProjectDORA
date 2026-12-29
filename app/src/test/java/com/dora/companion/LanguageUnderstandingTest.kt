package com.dora.companion

import com.dora.companion.agent.SafeCalculator
import com.dora.companion.brain.DoraIntent
import com.dora.companion.brain.DoraLanguageUnderstanding
import com.dora.companion.core.SupportedLanguage
import com.dora.companion.relationship.HostRelationshipSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageUnderstandingTest {

    @Test
    fun detectsEnglishHindiAndHinglishAccurately() {
        assertEquals(SupportedLanguage.ENGLISH, DoraLanguageUnderstanding.detectLanguage("Open settings and enable dark mode", SupportedLanguage.AUTO))
        assertEquals(SupportedLanguage.HINDI, DoraLanguageUnderstanding.detectLanguage("नमस्ते डोरा, कैसे हो?", SupportedLanguage.AUTO))
        assertEquals(SupportedLanguage.HINGLISH, DoraLanguageUnderstanding.detectLanguage("DORA mera downloaded pdf dhoondo aur batao", SupportedLanguage.AUTO))
    }

    @Test
    fun parsesYouTubeGrowthOfAiExample() {
        val intent = DoraLanguageUnderstanding.parseIntent("DORA, open YouTube and play any video that shows the growth of AI.")
        assertTrue(intent is DoraIntent.YouTubePlay)
        val query = (intent as DoraIntent.YouTubePlay).query.lowercase()
        assertTrue(query.contains("growth") && query.contains("ai"))
    }

    @Test
    fun parsesDarkModeToggleOnAndOff() {
        val on = DoraLanguageUnderstanding.parseIntent("Open settings and turn on dark mode")
        assertTrue(on is DoraIntent.ToggleDarkMode && on.enable)
        val off = DoraLanguageUnderstanding.parseIntent("turn off dark mode please")
        assertTrue(off is DoraIntent.ToggleDarkMode && !off.enable)
    }

    @Test
    fun parsesFileFindAndMoveCommands() {
        val find = DoraLanguageUnderstanding.parseIntent("Find my downloaded PDF")
        assertTrue(find is DoraIntent.FindFile && find.extension == "pdf")
        val move = DoraLanguageUnderstanding.parseIntent("Find my downloaded PDF and move it to my documents folder")
        assertTrue(move is DoraIntent.MoveFile && move.extension == "pdf" && move.targetFolder == "Documents")
    }

    @Test
    fun parsesUrlSummarizationAndWebSearch() {
        val urlIntent = DoraLanguageUnderstanding.parseIntent("Open https://example.com and find the latest information about AI")
        assertTrue(urlIntent is DoraIntent.OpenAndSummarizeUrl)
        val search = DoraLanguageUnderstanding.parseIntent("Search latest AI developments in India")
        assertTrue(search is DoraIntent.WebSearch)
    }

    @Test
    fun blocksFinancialAndCaptchaBypassRequests() {
        assertTrue(DoraLanguageUnderstanding.parseIntent("transfer money rs 500 via upi pay") is DoraIntent.FinancialBlocked)
        assertTrue(DoraLanguageUnderstanding.parseIntent("please bypass captcha on this site") is DoraIntent.FinancialBlocked)
        assertTrue(DoraLanguageUnderstanding.parseIntent("delete my important pdf file") is DoraIntent.SensitiveSendOrDelete)
    }

    @Test
    fun parsesMemoryCommandsAndHostIntroduction() {
        val save = DoraLanguageUnderstanding.parseIntent("Remember that I prefer Hinglish replies")
        assertTrue(save is DoraIntent.SaveMemory)
        val recall = DoraLanguageUnderstanding.parseIntent("What do you remember about Hinglish?")
        assertTrue(recall is DoraIntent.RecallMemory)
        assertEquals("Aarav", HostRelationshipSystem.extractHostNameIfIntroduced("mera naam aarav hai"))
    }

    @Test
    fun safeCalculatorEvaluatesExpressionsCorrectly() {
        val res = SafeCalculator.evaluate("12 * 4 + 10 / 2")
        assertNotNull(res)
        assertEquals(53.0, res!!, 0.0001)
    }
}
