# Project DORA — Architecture & Phase Map

## Module Layout

| Package | Responsibility |
|---|---|
| `core/` | Domain enums, `EmotionalState`, `ConfirmationRequest`, `DeviceRamSnapshot` |
| `data/` | Room entities, DAOs, WAL database, DataStore `DoraPreferences` |
| `memory/` | `MemoryManager`, `MemorySearchScorer`, JSON export/import |
| `personality/` | `PersonalityEngine`, `EmotionalAppraisal`, homeostasis decay, trait drift |
| `relationship/` | `HostRelationshipSystem` (name/preference extraction, privacy gate) |
| `brain/` | `AiEngine` interface, `DoraLanguageUnderstanding` (EN/HI/Hinglish), `DoraOfflineBrain`, `LlamaCppBridge`, `LocalServerLlmEngine`, `ModelCatalog` |
| `voice/` | `VoiceEngine` (`SpeechRecognizer` + emotion-modulated `TextToSpeech`) |
| `internet/` | `InternetEngine` (DuckDuckGo Lite + Wikipedia fallback, Jsoup reader, `ExtractiveSummarizer`, `DownloadManager`) |
| `security/` | `UntrustedContentGuard`, `SafetyPolicyEngine`, `LocalDeviceMetrics` |
| `device/` | `DoraAccessibilityService`, `ScreenModels` + `UiElementRecognizer`, `AppLauncher`, `SettingsController`, `FileManagerController`, `BrowserAutomationState` |
| `agent/` | `AutonomousAgentEngine` (9-stage loop), `SafeCalculator`, `DoraAgentService` |
| `ui/` | Futuristic blue-and-white `DoraTheme`, animated Canvas `DoraAvatar`, 5 screens (`Chat`, `Voice`, `Agent`, `Memory`, `Settings`) |

## 10 Development Phases Status

1. **Foundation** — Gradle Android 15 project, Compose UI, navigation, settings, Room DB. ✅
2. **Personality** — Original identity, 8-emotion appraisal + decay, persistent history & mood chart. ✅
3. **AI Brain** — Modular `AiEngine`, `llama.cpp` JNI bridge + CMake, local loopback server client, offline multilingual core, Redmi A5 RAM fit guide. ✅ (Native `.so` compilation requires NDK + `llama.cpp` source checkout.)
4. **Memory** — Short-term context + structured searchable Room memory + JSON export/delete/privacy toggle. ✅
5. **Voice** — Two-way Hindi/English/Hinglish `SpeechRecognizer` + emotion-modulated TTS + barge-in interrupt + continuous mode. ✅
6. **Device Control** — Real `AccessibilityService`, node tree reader with password masking, gestures, `AppLauncher`, `SettingsController`, `FileManagerController`, verification & recovery. ✅
7. **Internet** — Web search (no external AI API), RAM-capped reader, extractive summarizer, sandboxed WebView preview, `DownloadManager`. ✅
8. **Autonomy** — 9-stage agent loop, tool execution, verification badges, confirmation gates, timeout watchdog, Emergency Stop, crash recovery. ✅
9. **Optimization** — Lite Mode default ON, `largeHeap="false"`, bounded DB retention trimming, capped HTML reads (1.5 MB), `onTrimMemory` model unload, lean icon set. ✅
10. **Testing** — Unit tests for personality/emotions, multilingual NLU/intents/safety, memory search, prompt-injection defense, RAM fit guide, extractive summarizer, and UI recognizer. (On-device Redmi A5 instrumented tests should be run once connected via ADB.)
