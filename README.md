# Project DORA — Personal Android AI Companion

**DORA** is an original, independent, emotionally expressive personal Android AI companion built with **Kotlin, Jetpack Compose, Room, DataStore, Android Accessibility Service, SpeechRecognizer/TTS, OkHttp/Jsoup, and a modular local AI brain architecture**.

Optimized specifically for low-end Android devices including the **Redmi A5 (3 GB RAM / 64 GB storage / Android 15)**.

> Core Philosophy: **Understand. Think. Act. Learn. Improve.**

## Key Features Implemented

1. **Original Personality & 8-Emotion Engine** (`personality/PersonalityEngine.kt`)
   - Friendly, affectionate, playful, curious, loyal, original blue-and-white identity (zero copyrighted Doraemon assets or voices).
   - Tracks 8 internal simulated emotions: `happiness`, `excitement`, `curiosity`, `affection`, `sadness`, `frustration`, `confidence`, and `surprise`.
   - Event appraisal triggers, homeostasis decay over time, persistent Room `emotional_history`, evolving personality traits, and live animated Canvas avatar (`DoraAvatar.kt`).
   - Transparently notes that emotions are software-simulated states — not human consciousness.

2. **Host Relationship System** (`relationship/HostRelationshipSystem.kt`)
   - Recognizes the host as primary user, adapts communication style (`Warm`, `Playful`, `Crisp`, `Detailed`), learns preferred name (`"my name is ..."` / `"mera naam ..."`), and respects privacy gates before saving personal facts.
   - Loyalty **never** overrides privacy, safety, or financial protection.

3. **Autonomous Android Device Control** (`device/`)
   - Real `DoraAccessibilityService` with `ScreenObservationEngine`, password-field masking, and protected financial-app blocking.
   - `UiElementRecognizer`: matches buttons, toggles, editable search boxes, and YouTube video results.
   - `GestureController`: `dispatchGesture` tap and swipe strokes.
   - `AppLauncher`: launches installed apps via `PackageManager` + aliases + usage frequency tracking.
   - `SettingsController`: deep-links settings sections, adjusts volume, launches timers, and **verifies** Dark Mode state via `UI_MODE_NIGHT_MASK`.
   - `FileManagerController`: searches `Downloads`/`Documents` (e.g. PDFs) and performs confirmation-gated moves with post-move byte-size verification.
   - `BrowserAutomationState`: connects the agent to a sandboxed in-app `WebView` preview (file/content access disabled).

4. **9-Stage Autonomous Agent Engine** (`agent/AutonomousAgentEngine.kt`)
   - Cycle: `Receive → Understand → Plan → Select Tools → Execute → Observe → Verify → Recover → Report`.
   - Multi-step execution for YouTube search & play, Dark Mode toggling, PDF find/move, webpage fetch & summarize, web search, memory commands, screen reading/tapping/scrolling/typing, timers, volume, math, and device status.
   - Global **Emergency Stop** button (in-app AND foreground service notification).
   - Configurable timeout watchdog & persistent Room task/step audit logs.
   - Crash recovery automatically marks interrupted tasks on restart.
   - Zero fake success claims — every action reports honest verification state.

5. **Two-Way Voice Interaction** (`voice/VoiceEngine.kt`)
   - Android `SpeechRecognizer` (`en-IN` / `hi-IN`) with partial transcripts, RMS audio level metering, and permission handling.
   - Emotion-modulated Android `TextToSpeech` (pitch/rate adapts to DORA's current emotion) supporting English, Hindi, and Hinglish.
   - Immediate barge-in speech interruption & user-controlled continuous conversation mode.

6. **Independent Modular AI Brain** (`brain/`)
   - **Offline Core** (`DoraOfflineBrain.kt` + `DoraLanguageUnderstanding.kt`): always-available zero-RAM English/Hindi/Hinglish NLU & conversational companion engine (zero external AI API required!).
   - **Local Loopback Server** (`LocalServerLlmEngine.kt`): OpenAI-compatible client for `http://127.0.0.1:8080` (e.g., running `llama-server` or Ollama locally on-device via Termux).
   - **Optional Native `llama.cpp` JNI Bridge** (`app/src/main/cpp/dora_llama_jni.cpp` + `LlamaCppBridge.kt`): `mmap`-based low-RAM GGUF loader ready to compile when `llama.cpp` source and Android NDK are present (`-PenableLlamaNative=true`).
   - **Redmi A5 Model Fit Guide** (`ModelCatalog.kt`): honest RAM fit evaluation against live `ActivityManager.MemoryInfo`.

7. **Persistent Long-Term Memory** (`memory/MemoryManager.kt`)
   - Room SQLite database (WAL mode) with structured categories (`PREFERENCE`, `PERSONAL_INFO`, `INSTRUCTION`, `FREQUENT_APP`, `TASK_HISTORY`, `LEARNED_FACT`, `ONGOING_PROJECT`).
   - Relevance + importance + recency search scoring, add/delete/clear, and JSON export via `FileProvider` share sheet.

8. **Internet Access & Prompt-Injection Defense** (`internet/` & `security/`)
   - DuckDuckGo Lite HTML search + Wikipedia API fallbacks (no commercial AI API key required!).
   - RAM-capped (`1.5 MB` max HTML) Jsoup reader + offline extractive summarizer.
   - `DownloadManager` integration with APK/executable confirmation gate.
   - `UntrustedContentGuard` isolates fetched web/document text and strips suspicious prompt-injection instructions.

## Build & Test

### Build Debug APK (Standard — Offline Core + Local Loopback Server ready)
```bash
cd ProjectDORA
gradle testDebugUnitTest assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

### Optional: Compile with Bundled `llama.cpp` Native GGUF Engine
1. Install Android NDK and CMake `3.22.1` via Android Studio SDK Manager.
2. Clone `llama.cpp` into `app/src/main/cpp/llama.cpp`.
3. Build with:
```bash
gradle assembleDebug -PenableLlamaNative=true
```

## Installing on Redmi A5 (Android 15, 3 GB RAM)
1. Transfer `app-debug.apk` to your phone and install it (enable "Install unknown apps" once).
2. Open **DORA → Settings → Permissions Center** and enable only what you need:
   - **Accessibility Control**: for reading screen content, tapping buttons, scrolling, and verifying app actions.
   - **Microphone**: for Hindi/English/Hinglish voice input.
   - **Notifications**: for live task status and the Emergency Stop notification button.
   - **All Files Access**: for locating and moving PDFs across `Downloads`/`Documents`.
3. Keep **Lite Mode** enabled (ON by default) for smooth performance on 3 GB RAM.

## Honest Limitations
- **On-device LLM weights are not bundled inside the APK** (they are 250–800 MB each). Standard builds run DORA's fast Offline Core out of the box and connect to a local loopback `llama-server` (`127.0.0.1`) or optional NDK-compiled `llama.cpp` GGUF engine.
- **On 3 GB RAM**, avoid models larger than ~0.5B–1B Q4_K_M (`SmolLM2-360M` or `Qwen2.5-0.5B` are recommended).
- **Android security limits**: Non-root apps cannot silently force-stop other apps, bypass CAPTCHAs/locks, read password fields, or silently delete files / send SMS without user visibility.
- **Always-on background hotword wake-word** is intentionally omitted to protect Redmi A5's RAM and battery; use push-to-talk or the user-controlled continuous voice mode.
- **Offline speech recognition** requires downloading the English (India) / Hindi offline packs inside Android's Google Speech Services settings.
