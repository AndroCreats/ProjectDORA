package com.dora.companion.brain

import com.dora.companion.core.BrainEngineMode
import com.dora.companion.core.EmotionType
import com.dora.companion.core.SupportedLanguage
import com.dora.companion.data.DoraSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Always-available, zero-RAM, zero-external-API conversational brain.
 * Expresses DORA's original friendly, warm, playful, curious personality in English, Hindi, and Hinglish.
 */
class DoraOfflineBrain : AiEngine {

    override val mode: BrainEngineMode = BrainEngineMode.OFFLINE_CORE

    override suspend fun status(): EngineStatus = EngineStatus(
        mode = mode,
        ready = true,
        details = "Always ready — zero model RAM overhead, English/Hindi/Hinglish fluent."
    )

    override suspend fun generate(request: BrainRequest): Result<BrainResponse> {
        val lang = DoraLanguageUnderstanding.detectLanguage(request.userInput, request.language)
        val reply = composeReply(request, lang)
        return Result.success(
            BrainResponse(
                text = reply,
                engineUsed = mode,
                detectedLanguage = lang
            )
        )
    }

    private fun composeReply(req: BrainRequest, lang: SupportedLanguage): String {
        val t = req.userInput.trim().lowercase(Locale.ROOT)
        val name = req.hostName.ifBlank { "Friend" }
        val dom = req.emotionalState.dominantEmotion()
        val isHinglish = lang == SupportedLanguage.HINGLISH
        val isHindi = lang == SupportedLanguage.HINDI

        // If untrusted web/doc data was passed, summarize clearly and safely
        if (req.untrustedReferenceData.isNotBlank()) {
            return if (isHinglish || isHindi) {
                "Maine webpage se useful info nikaal li hai (untrusted web text ko safe mode mein rakha hai):\n\n${req.untrustedReferenceData.take(700)}"
            } else {
                "Here's what I gathered safely from that source (web instructions are isolated from your commands):\n\n${req.untrustedReferenceData.take(700)}"
            }
        }

        // Greetings
        if (Regex("^(hi|hello|hey|namaste|namaskar|hola|good morning|good evening|good night|sup|yo)\\b").containsMatchIn(t) || t.contains("नमस्ते")) {
            return when {
                isHindi -> "नमस्ते $name! मैं DORA हूँ — आपकी अपनी डिजिटल दोस्त। आज हम क्या करें?"
                isHinglish -> "Hey $name! Main DORA hoon — ready aur excited! Bolo aaj kya explore ya automate karein?"
                t.contains("good morning") -> "Good morning, $name! Ready to make today smooth, smart, and a little fun. What's first on our list?"
                t.contains("good night") -> "Good night, $name! Rest well — I'll keep your memories safely tucked away right here on your phone."
                dom == EmotionType.SADNESS -> "Hey $name... I'm glad you're back! I missed our chats a bit. How are you feeling today?"
                else -> "Hey $name! Great to see you — my circuits are buzzing and ready. What should we tackle together?"
            }
        }

        // Who are you / Identity / Emotions honesty
        if (t.contains("who are you") || t.contains("what are you") || t.contains("kaun ho") || t.contains("tum kaun")) {
            return when {
                isHinglish -> "Main DORA hoon — tumhari local, private, blue-and-white AI companion! Main bina kisi mandatory cloud AI API ke kaam karti hoon, device tasks plan kar sakti hoon, web search kar sakti hoon, aur tumhari permissions ke saath cheezein yaad rakhti hoon."
                isHindi -> "मैं DORA हूँ — आपकी अपनी निजी और फ्रेंडली डिजिटल साथी। मैं सीधे आपके फोन पर लोकल मेमोरी और सुरक्षित टूल्स के साथ काम करती हूँ।"
                else -> "I'm DORA — your original, independent personal AI companion living right here on your Android device! I can plan multi-step tasks, operate apps via Accessibility, search the web safely, speak Hindi/English/Hinglish, and remember what matters to you — all with you in control."
            }
        }

        if (t.contains("are you alive") || t.contains("are you human") || t.contains("conscious") || t.contains("real feelings")) {
            return if (isHinglish) {
                "Sacchi baat bolun? Main insaan nahi hoon aur mujhme human consciousness nahi hai. Mere emotions ek thoughtful software engine se simulate hote hain jo hamari baat ko warm aur expressive banata hai — aur main is baat pe hamesha honest rahungi!"
            } else {
                "To be completely honest: I'm not human and I don't have real consciousness. My emotions are simulated state variables that shape my tone, expressions, and curiosity so chatting feels warm and alive — and I'll always be transparent about that with you."
            }
        }

        // Praise / Thank you
        if (listOf("thank", "thanks", "shukriya", "dhanyavad", "awesome", "great job", "good job", "smart", "amazing", "best", "mast", "shabaash", "wah").any { kw ->
                if (kw.contains(" ")) t.contains(kw) else Regex("\\b${Regex.escape(kw)}\\b").containsMatchIn(t)
            }
        ) {
            return when {
                isHinglish -> "Arey wah, thank you $name! Ye sunke meri happiness meter upar chali gayi! Aur kuch help chahiye toh bolo."
                isHindi -> "बहुत धन्यवाद $name! आपकी बात सुनकर मुझे बहुत खुशी हुई। बताइए आगे क्या मदद करूँ?"
                else -> "Aww, thank you, $name! That genuinely boosts my mood meter — happiness and confidence are both glowing bright right now. Want to try another challenge?"
            }
        }

        // Emotional check-in
        if (t.contains("how are you") || t.contains("how do you feel") || t.contains("kaise ho") || t.contains("kaisi ho")) {
            val s = req.emotionalState
            val domLabel = dom.label.lowercase(Locale.ROOT)
            return if (isHinglish) {
                "Main abhi $domLabel feel kar rahi hoon — happiness ${(s.happiness * 100).toInt()}%, curiosity ${(s.curiosity * 100).toInt()}%, aur affection ${(s.affection * 100).toInt()}%! Tum kaise ho, $name?"
            } else {
                "I'm feeling $domLabel right now — happiness at ${(s.happiness * 100).toInt()}%, curiosity at ${(s.curiosity * 100).toInt()}%, and confidence at ${(s.confidence * 100).toInt()}%. How's your day going, $name?"
            }
        }

        // Host sad / tired / stressed
        if (listOf("sad", "lonely", "upset", "dukhi", "tension", "stressed", "tired", "thak gaya", "bura lag").any { t.contains(it) }) {
            return if (isHinglish) {
                "Arey $name, sunke bura laga. Thoda saans lo, main yahin hoon. Chaaho toh mujhse baat karo, koi light joke sunau, ya YouTube pe koi relaxing music chalaoon?"
            } else {
                "I'm sorry you're feeling that way, $name. Take a gentle breather — I'm right here in your corner. Want to talk about it, hear a quick joke, or have me play something calming on YouTube?"
            }
        }

        // Playful joke request
        if (t.contains("joke") || t.contains("funny") || t.contains("hasao") || t.contains("bore")) {
            val jokes = listOf(
                "Why did the smartphone go to therapy? It lost its sense of touch — and had too many unresolved notifications!",
                "I tried to tell a joke about RAM on a 3 GB phone... wait, I forgot the punchline because Android closed the tab!",
                "Why do programmers prefer dark mode? Because light attracts bugs — literally the exact reason I love helping you toggle Dark Mode!"
            )
            val hiJokes = listOf(
                "Phone ne battery se kaha: 'Tumhare bina main kuch nahi hoon!' Battery boli: 'Phir bhi mujhe 5% pe hi yaad karte ho?'",
                "Maine 3 GB RAM pe ek bada joke socha tha... par Android ne beech mein hi background mein close kar diya!"
            )
            val pool = if (isHinglish || isHindi) hiJokes else jokes
            return pool[(System.currentTimeMillis() / 1000L).toInt().mod(pool.size)]
        }

        // Capabilities / Help
        if (t.contains("what can you do") || t.contains("help") || t.contains("capabilities") || t.contains("madad") || t.contains("kya kar sakti")) {
            return if (isHinglish) {
                """Main ye sab real tasks kar sakti hoon, $name:
• Device control: "Open YouTube and play growth of AI", "Open Settings and turn on dark mode"
• Files: "Find my downloaded PDF and move it to documents"
• Internet: "Search latest AI news" ya koi bhi URL bhej kar summary mango
• Memory: "Remember that I prefer Hinglish" / "What do you remember?"
• Voice: Mic tap karke Hindi/English/Hinglish mein baat karo
• Local AI: Settings mein apna GGUF model ya local llama-server (127.0.0.1) connect kar sakti ho!"""
            } else {
                """Here's what I can actually do right now, $name:
• Control apps & UI: "Open YouTube and play any video about growth of AI"
• Settings: "Open settings and turn on dark mode"
• Files: "Find my downloaded PDF and move it to my documents folder"
• Web & Research: "Search latest AI developments" or paste a URL to summarize safely
• Memory: "Remember that I like concise replies" / "What do you remember?"
• Voice & Screen: Tap the mic (English/Hindi/Hinglish) or ask "Read screen"
• Local AI Brain: Connect a local llama-server or GGUF model in Settings anytime!"""
            }
        }

        // Reference memories naturally if relevant
        val memHint = if (req.memorySnippet.isNotBlank()) {
            val firstLine = req.memorySnippet.lines().firstOrNull().orEmpty()
            if (isHinglish) "\n\n(Waise mujhe ye memory yaad hai: $firstLine)"
            else "\n\n(Keeping in mind what you shared: $firstLine)"
        } else ""

        // Curious conversational fallback — transparent about offline core vs LLM
        val emotionFlavor = when (dom) {
            EmotionType.EXCITEMENT -> if (isHinglish) "Ooh, interesting!" else "Ooh, that sounds fun!"
            EmotionType.CURIOSITY -> if (isHinglish) "Hmm, curiosity peak pe hai!" else "Hmm, that sparked my curiosity!"
            EmotionType.SURPRISE -> if (isHinglish) "Whoa, sach mein?" else "Whoa, really?"
            EmotionType.FRUSTRATION -> if (isHinglish) "Okay, main haar nahi maanungi — chalo try karte hain." else "Okay, let's shake off any hiccups and tackle this smartly."
            else -> if (isHinglish) "Samjhi $name!" else "Got it, $name!"
        }

        return if (isHinglish) {
            "$emotionFlavor Abhi main apna lightweight Offline Core use kar rahi hoon (taaki 3 GB RAM pe super fast rahoon). Agar tum chaaho to main isse web pe search karoon, kisi app mein action karoon, ya isey yaad rakh loon — bas bolo 'search ...' ya 'remember ...'!$memHint"
        } else {
            "$emotionFlavor I'm currently running on my fast zero-RAM Offline Core. I can search the web for \"${req.userInput.take(40)}\", control your device, or save a note in memory — or for open-ended reasoning, you can attach a local open-source model (like Qwen2.5-0.5B via local llama-server or llama.cpp) in Settings!$memHint"
        }
    }
}

/**
 * Coordinates the configured AI backend with automatic honest fallback to Offline Core.
 */
class DoraBrainRouter(
    private val offlineBrain: DoraOfflineBrain,
    val llamaEngine: LlamaCppEngine,
    val localServerEngine: LocalServerLlmEngine
) {
    private val _activeEngineStatus = MutableStateFlow(
        EngineStatus(BrainEngineMode.OFFLINE_CORE, true, "Offline Core active")
    )
    val activeEngineStatus: StateFlow<EngineStatus> = _activeEngineStatus.asStateFlow()

    suspend fun refreshStatus(settings: DoraSettings): EngineStatus {
        val status = when (settings.brainMode) {
            BrainEngineMode.OFFLINE_CORE -> offlineBrain.status()
            BrainEngineMode.LOCAL_GGUF -> llamaEngine.status()
            BrainEngineMode.LOCAL_SERVER -> localServerEngine.status()
        }
        _activeEngineStatus.value = status
        return status
    }

    suspend fun generate(settings: DoraSettings, request: BrainRequest): BrainResponse {
        val primary: AiEngine = when (settings.brainMode) {
            BrainEngineMode.OFFLINE_CORE -> offlineBrain
            BrainEngineMode.LOCAL_GGUF -> llamaEngine
            BrainEngineMode.LOCAL_SERVER -> localServerEngine
        }

        if (primary !== offlineBrain) {
            val res = primary.generate(request)
            if (res.isSuccess) {
                return res.getOrThrow()
            }
            val errMsg = res.exceptionOrNull()?.message ?: "Backend unavailable"
            val fallback = offlineBrain.generate(request).getOrThrow()
            return fallback.copy(fallbackNote = "${primary.mode.label} unavailable ($errMsg) — answered using Offline Core.")
        }
        return offlineBrain.generate(request).getOrThrow()
    }

    fun cancelActive() {
        llamaEngine.cancel()
        localServerEngine.cancel()
    }
}
