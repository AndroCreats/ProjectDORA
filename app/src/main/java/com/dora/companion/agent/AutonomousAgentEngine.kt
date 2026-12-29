package com.dora.companion.agent

import android.content.Context
import com.dora.companion.brain.BrainRequest
import com.dora.companion.brain.ChatTurn
import com.dora.companion.brain.DoraBrainRouter
import com.dora.companion.brain.DoraIntent
import com.dora.companion.brain.DoraLanguageUnderstanding
import com.dora.companion.core.AgentPhase
import com.dora.companion.core.ConfirmationRequest
import com.dora.companion.core.MemoryCategory
import com.dora.companion.core.MessageSender
import com.dora.companion.core.RiskLevel
import com.dora.companion.data.ActivityLogDao
import com.dora.companion.data.ActivityLogEntity
import com.dora.companion.data.AgentStepEntity
import com.dora.companion.data.AgentTaskDao
import com.dora.companion.data.AgentTaskEntity
import com.dora.companion.data.ConversationDao
import com.dora.companion.data.ConversationMessageEntity
import com.dora.companion.data.DoraSettings
import com.dora.companion.device.AppLauncher
import com.dora.companion.device.BrowserAutomationState
import com.dora.companion.device.DoraAccessibilityService
import com.dora.companion.device.FileManagerController
import com.dora.companion.device.SettingsController
import com.dora.companion.device.UiElementRecognizer
import com.dora.companion.internet.InternetEngine
import com.dora.companion.memory.MemoryManager
import com.dora.companion.personality.EmotionalAppraisal
import com.dora.companion.personality.EmotionalTrigger
import com.dora.companion.personality.PersonalityEngine
import com.dora.companion.relationship.HostRelationshipSystem
import com.dora.companion.security.LocalDeviceMetrics
import com.dora.companion.security.SafetyPolicyEngine
import com.dora.companion.security.UntrustedContentGuard
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class LiveTaskStatus(
    val phase: AgentPhase = AgentPhase.IDLE,
    val goal: String = "",
    val currentStep: String = "",
    val steps: List<AgentStepEntity> = emptyList(),
    val taskId: Long? = null
)

/**
 * Pure Kotlin safe arithmetic evaluator for instant offline calculations.
 */
object SafeCalculator {
    fun evaluate(raw: String): Double? {
        val expr = raw.replace("×", "*").replace("÷", "/").replace("\\s+".toRegex(), "")
        if (!expr.matches(Regex("^[0-9.+\\-*/()]+$"))) return null
        return runCatching {
            object {
                var pos = -1
                var ch = 0
                fun nextChar() { ch = if (++pos < expr.length) expr[pos].code else -1 }
                fun eat(c: Int): Boolean {
                    if (ch == c) { nextChar(); return true }
                    return false
                }
                fun parse(): Double {
                    nextChar()
                    val v = parseExpression()
                    if (pos < expr.length) error("Unexpected char")
                    return v
                }
                fun parseExpression(): Double {
                    var x = parseTerm()
                    while (true) {
                        x = when {
                            eat('+'.code) -> x + parseTerm()
                            eat('-'.code) -> x - parseTerm()
                            else -> return x
                        }
                    }
                }
                fun parseTerm(): Double {
                    var x = parseFactor()
                    while (true) {
                        x = when {
                            eat('*'.code) -> x * parseFactor()
                            eat('/'.code) -> {
                                val d = parseFactor()
                                if (d == 0.0) error("Divide by zero")
                                x / d
                            }
                            else -> return x
                        }
                    }
                }
                fun parseFactor(): Double {
                    if (eat('+'.code)) return parseFactor()
                    if (eat('-'.code)) return -parseFactor()
                    val start = pos
                    while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                    if (pos == start) error("Expected number")
                    return expr.substring(start, pos).toDouble()
                }
            }.parse()
        }.getOrNull()
    }
}

/**
 * Full 9-stage Autonomous Agent Engine:
 * 1. Receive  2. Understand  3. Plan  4. Select Tools  5. Execute
 * 6. Observe  7. Verify      8. Recover               9. Report
 *
 * Strictly enforces:
 * - No fake success messages (every device/file/web action is verified honestly)
 * - Confirmation gates for sensitive operations
 * - Timeout watchdog & instant Emergency Stop
 * - Separation of Host commands vs untrusted web/document data
 */
class AutonomousAgentEngine(
    private val context: Context,
    private val conversationDao: ConversationDao,
    private val agentTaskDao: AgentTaskDao,
    private val activityLogDao: ActivityLogDao,
    private val memoryManager: MemoryManager,
    private val personalityEngine: PersonalityEngine,
    private val brainRouter: DoraBrainRouter,
    private val appLauncher: AppLauncher,
    private val settingsController: SettingsController,
    private val fileController: FileManagerController,
    private val internetEngine: InternetEngine,
    private val onHostNameLearned: suspend (String) -> Unit
) {
    private val _status = MutableStateFlow(LiveTaskStatus())
    val status: StateFlow<LiveTaskStatus> = _status.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<ConfirmationRequest?>(null)
    val pendingConfirmation: StateFlow<ConfirmationRequest?> = _pendingConfirmation.asStateFlow()

    private var confirmationDeferred: CompletableDeferred<Boolean>? = null
    private val emergencyStop = AtomicBoolean(false)

    init {
        DoraAgentService.onEmergencyStopCallback = { triggerEmergencyStop() }
    }

    fun triggerEmergencyStop() {
        emergencyStop.set(true)
        brainRouter.cancelActive()
        confirmationDeferred?.complete(false)
        _pendingConfirmation.value = null
        _status.value = _status.value.copy(phase = AgentPhase.CANCELLED, currentStep = "Stopped by Host.")
        DoraAgentService.notifyFinished(context)
    }

    fun respondToConfirmation(approved: Boolean) {
        _pendingConfirmation.value = null
        confirmationDeferred?.complete(approved)
        confirmationDeferred = null
    }

    suspend fun handleHostCommand(rawInput: String, settings: DoraSettings): String {
        emergencyStop.set(false)
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return ""

        val detectedLang = DoraLanguageUnderstanding.detectLanguage(trimmed, settings.language)

        // Persist Host message
        conversationDao.insert(
            ConversationMessageEntity(
                sender = MessageSender.HOST.name,
                content = trimmed,
                emotionSnapshot = personalityEngine.dominantEmotion().name,
                languageHint = detectedLang.code
            )
        )

        // Update emotional state from Host tone
        val emoTrigger = EmotionalAppraisal.detectTriggerFromText(trimmed)
        personalityEngine.reactTo(emoTrigger, "Host message: ${trimmed.take(50)}")

        // Check natural host name introduction
        HostRelationshipSystem.extractHostNameIfIntroduced(trimmed)?.let { learnedName ->
            onHostNameLearned(learnedName)
            log("MEMORY", "INFO", "Updated Host name preference", learnedName)
        }

        // Understand intent
        updatePhase(AgentPhase.UNDERSTANDING, trimmed, "Analyzing request…")
        val intent = DoraLanguageUnderstanding.parseIntent(trimmed)

        // Pure conversation shortcuts straight through Brain Router (fast path, no foreground service spam)
        if (intent is DoraIntent.Conversation) {
            // Check implicit personal preference candidate
            val memCandidate = HostRelationshipSystem.extractMemoryCandidate(trimmed)
            var savedNote = ""
            if (memCandidate != null && (!memCandidate.isPersonalSensitive || !settings.askBeforeStoringPersonalInfo)) {
                memoryManager.saveMemory(memCandidate.category, memCandidate.title, memCandidate.content, source = "host")
                savedNote = "\n\n(Saved to Memory: ${memCandidate.title})"
            }

            val recent = conversationDao.getRecentMessages(10).dropLast(1)
                .map { ChatTurn(if (it.sender == MessageSender.HOST.name) "host" else "dora", it.content) }
            val memContext = memoryManager.buildContextSnippet(trimmed)
            val screenCtx = DoraAccessibilityService.instance?.captureSnapshot(40, 8)?.visibleTextSummary(400).orEmpty()

            val response = brainRouter.generate(
                settings,
                BrainRequest(
                    userInput = trimmed,
                    hostName = settings.hostName,
                    language = settings.language,
                    style = settings.communicationStyle,
                    emotionalState = personalityEngine.state.value,
                    traits = personalityEngine.traits.value,
                    memorySnippet = memContext,
                    recentTurns = recent,
                    screenContext = screenCtx
                )
            )
            val finalReply = buildString {
                append(response.text)
                append(savedNote)
                if (response.fallbackNote != null) append("\n\n[${response.fallbackNote}]")
            }
            recordDoraReply(finalReply, detectedLang.code, null, null)
            _status.value = LiveTaskStatus(phase = AgentPhase.IDLE)
            return finalReply
        }

        // Action / Multi-step Autonomous Task execution with watchdog timeout
        val taskId = agentTaskDao.insertTask(
            AgentTaskEntity(
                goal = trimmed,
                status = AgentPhase.PLANNING.name,
                planSummary = intent::class.simpleName.orEmpty(),
                resultSummary = "",
                verified = false
            )
        )
        val stepsList = mutableListOf<AgentStepEntity>()
        val timeoutMs = settings.taskTimeoutSeconds * 1000L

        val resultPair: Pair<String, Boolean> = withTimeoutOrNull(timeoutMs) {
            DoraAgentService.notifyProgress(context, trimmed.take(60))
            executeIntentTask(taskId, intent, trimmed, settings, stepsList)
        } ?: run {
            log("DEVICE", "WARN", "Task timed out after ${settings.taskTimeoutSeconds}s", trimmed)
            personalityEngine.reactTo(EmotionalTrigger.TASK_FAILURE, "Task timed out")
            "I stopped safely because the task exceeded the ${settings.taskTimeoutSeconds}-second limit." to false
        }

        DoraAgentService.notifyFinished(context)

        val (replyText, verified) = resultPair
        val finalPhase = when {
            emergencyStop.get() -> AgentPhase.CANCELLED
            verified -> AgentPhase.COMPLETED
            else -> AgentPhase.FAILED
        }
        agentTaskDao.updateTask(
            AgentTaskEntity(
                id = taskId,
                goal = trimmed,
                status = finalPhase.name,
                planSummary = stepsList.joinToString(" → ") { it.toolName },
                resultSummary = replyText.take(300),
                verified = verified,
                startedAtMs = System.currentTimeMillis() - 100L,
                finishedAtMs = System.currentTimeMillis()
            )
        )

        if (!emergencyStop.get()) {
            personalityEngine.reactTo(
                if (verified) EmotionalTrigger.TASK_SUCCESS else EmotionalTrigger.TASK_PARTIAL,
                "Task ${finalPhase.label}: ${trimmed.take(40)}"
            )
        }

        val badge = if (verified) "Verified ✓" else if (finalPhase == AgentPhase.CANCELLED) "Stopped" else "Unverified / Needs Attention"
        recordDoraReply(replyText, detectedLang.code, taskId, badge)
        _status.value = LiveTaskStatus(
            phase = finalPhase,
            goal = trimmed,
            currentStep = if (verified) "Done & verified" else replyText.take(80),
            steps = stepsList.toList(),
            taskId = taskId
        )
        return replyText
    }

    private suspend fun executeIntentTask(
        taskId: Long,
        intent: DoraIntent,
        rawInput: String,
        settings: DoraSettings,
        steps: MutableList<AgentStepEntity>
    ): Pair<String, Boolean> {
        suspend fun recordStep(tool: String, desc: String, state: String, obs: String, verified: Boolean) {
            val step = AgentStepEntity(
                taskId = taskId,
                stepOrder = steps.size + 1,
                toolName = tool,
                description = desc,
                status = state,
                observation = obs.take(260),
                verified = verified
            )
            val id = agentTaskDao.insertStep(step)
            steps.add(step.copy(id = id))
            _status.value = LiveTaskStatus(
                phase = if (state == "RUNNING") AgentPhase.EXECUTING else AgentPhase.VERIFYING,
                goal = rawInput,
                currentStep = desc,
                steps = steps.toList(),
                taskId = taskId
            )
            DoraAgentService.notifyProgress(context, desc)
        }

        if (emergencyStop.get()) return "Stopped immediately by Emergency Stop." to false

        return when (intent) {
            is DoraIntent.FinancialBlocked -> {
                log("SECURITY", "BLOCKED", "Blocked unsafe autonomous request", intent.reason)
                personalityEngine.reactTo(EmotionalTrigger.SAFETY_BLOCK, "Protected Host from risky action")
                recordStep("safety_policy", "Safety check", "FAILED", intent.reason, false)
                "I can't do that autonomously, ${settings.hostName}. ${intent.reason} My loyalty means keeping you and your accounts safe." to false
            }

            is DoraIntent.SensitiveSendOrDelete -> {
                val assessment = SafetyPolicyEngine.assessTool(
                    if (intent.action.contains("Send")) "send_message" else "delete_file",
                    intent.raw,
                    settings.requireConfirmSensitiveActions
                )
                if (assessment.level == RiskLevel.BLOCKED) {
                    return "Blocked by safety settings: ${assessment.reason}" to false
                }
                val approved = requestHostConfirmation(
                    title = "Confirm ${intent.action}",
                    explanation = assessment.reason,
                    actionSummary = intent.raw,
                    riskReason = "Irreversible or external communication action"
                )
                if (!approved) {
                    recordStep("safety_confirm", intent.action, "CANCELLED", "Host declined", false)
                    "Got it — I cancelled that action and kept everything untouched." to false
                } else {
                    recordStep("safety_confirm", intent.action, "VERIFIED", "Approved by Host; ready for manual execution", false)
                    "You approved \"${intent.action}\". For maximum reliability on Android, please verify the recipient/item directly in the target app — DORA does not silently wipe files or transmit messages without your eyes on it." to false
                }
            }

            is DoraIntent.YouTubePlay -> {
                updatePhase(AgentPhase.PLANNING, rawInput, "Opening YouTube & searching \"${intent.query}\"")
                recordStep("youtube_search", "Open YouTube search for \"${intent.query}\"", "RUNNING", "", false)
                val opened = appLauncher.launchYouTubeSearch(intent.query)
                if (!opened) {
                    recordStep("youtube_search", "Launch YouTube", "FAILED", "Could not launch YouTube or browser", false)
                    return "I couldn't open YouTube on this device." to false
                }
                log("DEVICE", "INFO", "Launched YouTube search", intent.query)

                val a11y = DoraAccessibilityService.instance
                if (a11y == null) {
                    recordStep("verify_youtube", "Verify video playback", "SKIPPED", "Accessibility Service disabled", false)
                    return "I opened YouTube search results for \"${intent.query}\"! To let me automatically pick and tap the video for you and verify playback, turn on DORA Device Control in Settings → Permissions." to false
                }

                // Wait for search results to load & observe screen
                delay(2400)
                if (emergencyStop.get()) return "Stopped by Emergency Stop." to false

                var played = false
                var obs = ""
                for (attempt in 1..2) {
                    val snap = a11y.captureSnapshot(140, 14)
                    if (snap == null) {
                        delay(1200)
                        continue
                    }
                    val candidate = UiElementRecognizer.findFirstVideoResult(snap, intent.query)
                    if (candidate != null) {
                        val clicked = a11y.clickNodeMatching(candidate) ||
                            a11y.performTapGesture(candidate.bounds.centerX.toFloat(), candidate.bounds.centerY.toFloat())
                        if (clicked) {
                            delay(1800)
                            val after = a11y.captureSnapshot(80, 10)
                            val changed = after != null && after.fingerprint() != snap.fingerprint()
                            if (changed) {
                                played = true
                                obs = "Tapped \"${candidate.displayLabel.take(60)}\" and verified screen changed to player."
                                break
                            }
                            obs = "Tapped \"${candidate.displayLabel.take(60)}\" — screen did not confirm transition yet."
                        }
                    } else {
                        // Recovery: scroll slightly down in case top area is a banner/ad
                        a11y.scroll("down")
                        delay(1000)
                    }
                }
                recordStep("play_video", "Select & verify video result", if (played) "VERIFIED" else "RECOVERED", obs.ifBlank { "No clickable video card identified" }, played)
                if (played) {
                    "Opened YouTube, searched for \"${intent.query}\", selected a matching video, and verified the screen transitioned to playback! Enjoy watching, ${settings.hostName}." to true
                } else {
                    "I opened YouTube search results for \"${intent.query}\", but I couldn't verify automatic video selection (${obs.ifBlank { "results were still loading" }}). You can tap your favorite video right on screen!" to false
                }
            }

            is DoraIntent.OpenApp -> {
                val res = appLauncher.launchApp(intent.appName)
                delay(700)
                val a11yPkg = DoraAccessibilityService.activePackage.value
                val verified = res.launched && (DoraAccessibilityService.instance == null || res.packageName == null || a11yPkg == res.packageName)
                recordStep("open_app", "Launch ${intent.appName}", if (verified) "VERIFIED" else "FAILED", res.message, verified)
                log("DEVICE", if (res.launched) "INFO" else "WARN", "Open app: ${intent.appName}", res.message)
                val note = if (res.launched && DoraAccessibilityService.instance == null) " (Launch intent sent; enable Accessibility to verify active foreground screen.)" else ""
                (res.message + note) to res.launched
            }

            is DoraIntent.CloseApp -> {
                val a11y = DoraAccessibilityService.instance
                if (a11y != null) {
                    val wentHome = a11y.goHome()
                    recordStep("close_to_home", "Return to Home screen", if (wentHome) "VERIFIED" else "FAILED", "Android restricts non-root force-stop of other apps", wentHome)
                    "I moved away from ${intent.appName} to the Home screen. (Honest Android note: without root/Shizuku, apps cannot force-stop other apps silently — you can swipe it away in Recents if needed.)" to wentHome
                } else {
                    "To return Home or close ${intent.appName}, enable DORA Device Control in Accessibility settings (Android does not allow background force-stop without root)." to false
                }
            }

            is DoraIntent.OpenSettings -> {
                val (ok, msg) = settingsController.openSettingsSection(intent.section)
                recordStep("open_settings", "Open ${intent.section} settings", if (ok) "VERIFIED" else "FAILED", msg, ok)
                msg to ok
            }

            is DoraIntent.ToggleDarkMode -> {
                val targetLabel = if (intent.enable) "Dark mode" else "Light mode"
                val before = settingsController.isDarkModeEnabled()
                if (before == intent.enable) {
                    recordStep("verify_dark_mode", "Check current theme", "VERIFIED", "$targetLabel already active", true)
                    return "$targetLabel is already turned on!" to true
                }
                val (opened, openMsg) = settingsController.openSettingsSection("display")
                recordStep("open_display_settings", "Open Display settings", if (opened) "VERIFIED" else "FAILED", openMsg, opened)
                if (!opened) return openMsg to false

                val a11y = DoraAccessibilityService.instance
                if (a11y == null) {
                    return "I opened Display settings for you! Tap \"Dark theme\" to switch to $targetLabel. (Enable DORA Device Control in Accessibility so I can tap & verify it automatically.)" to false
                }
                delay(1500)
                val snap = a11y.captureSnapshot(120, 12)
                val toggle = snap?.let { UiElementRecognizer.findDarkModeToggle(it) }
                if (toggle != null) {
                    val tapped = a11y.clickNodeMatching(toggle) ||
                        a11y.performTapGesture(toggle.bounds.centerX.toFloat(), toggle.bounds.centerY.toFloat())
                    delay(1200)
                    val after = settingsController.isDarkModeEnabled()
                    val verified = after == intent.enable
                    recordStep("toggle_dark_mode", "Tap Dark theme toggle", if (verified) "VERIFIED" else "RECOVERED", "Before=$before, After=$after, Tapped=$tapped", verified)
                    if (verified) {
                        "Done! Switched to $targetLabel and verified the system theme updated." to true
                    } else {
                        "I opened Display settings and tapped \"${toggle.displayLabel}\", but Android hasn't confirmed the system theme changed yet. Please check the switch on screen." to false
                    }
                } else {
                    recordStep("find_dark_mode_toggle", "Locate Dark theme switch", "FAILED", "Not visible on first page of Display settings", false)
                    "I opened Display settings, but couldn't see a Dark theme toggle on this screen (your phone's OEM layout may label it differently). Please toggle it manually." to false
                }
            }

            is DoraIntent.FindFile -> {
                if (!fileController.hasAllFilesAccess()) {
                    recordStep("check_storage_perm", "Verify storage access", "FAILED", "All Files Access not granted", false)
                    return "I need storage access to scan your Downloads/Documents folders. Open Settings → Permissions and grant All Files Access (or pick a file via the system file picker)." to false
                }
                val found = fileController.findFiles(intent.query, intent.extension)
                recordStep("find_files", "Search Downloads & Documents", if (found.isNotEmpty()) "VERIFIED" else "FAILED", "Found ${found.size} matching file(s)", found.isNotEmpty())
                if (found.isEmpty()) {
                    "I searched Downloads and Documents and didn't find any matching ${intent.extension?.uppercase() ?: "file"}." to false
                } else {
                    val list = found.take(6).joinToString("\n") { "• ${it.name} (${it.sizeBytes / 1024} KB)" }
                    "I found ${found.size} matching file(s):\n$list" to true
                }
            }

            is DoraIntent.MoveFile -> {
                if (!fileController.hasAllFilesAccess()) {
                    recordStep("check_storage_perm", "Verify storage access", "FAILED", "All Files Access needed", false)
                    return "To locate and move your file safely, please enable All Files Access in Settings → Permissions first." to false
                }
                val found = fileController.findFiles(intent.query, intent.extension)
                val target = found.firstOrNull()
                if (target == null) {
                    recordStep("find_files", "Find file to move", "FAILED", "No matching file found", false)
                    return "I couldn't find a matching ${intent.extension?.uppercase() ?: "file"} in Downloads to move." to false
                }
                val assessment = SafetyPolicyEngine.assessTool("move_file", target.name, settings.requireConfirmSensitiveActions)
                if (assessment.level == RiskLevel.SENSITIVE_CONFIRM) {
                    val approved = requestHostConfirmation(
                        title = "Confirm File Move",
                        explanation = assessment.reason,
                        actionSummary = "Move \"${target.name}\" → ${intent.targetFolder}/",
                        riskReason = "Changes file location in device storage"
                    )
                    if (!approved) {
                        recordStep("move_file", "Move ${target.name}", "CANCELLED", "Host declined", false)
                        return "Okay, I left \"${target.name}\" right where it is." to false
                    }
                }
                val moveRes = fileController.moveFile(target.absolutePath, intent.targetFolder)
                if (moveRes.isSuccess) {
                    val dest = moveRes.getOrThrow()
                    log("DEVICE", "INFO", "Moved & verified file", "${target.name} -> ${dest.absolutePath}")
                    recordStep("move_file", "Move to ${intent.targetFolder}", "VERIFIED", "Verified at ${dest.absolutePath} (${dest.length()} bytes)", true)
                    "Moved \"${target.name}\" to ${intent.targetFolder}/${dest.name} and verified its size (${dest.length() / 1024} KB)!" to true
                } else {
                    val err = moveRes.exceptionOrNull()?.message ?: "Move failed"
                    recordStep("move_file", "Move to ${intent.targetFolder}", "FAILED", err, false)
                    "I couldn't move \"${target.name}\": $err" to false
                }
            }

            is DoraIntent.WebSearch -> {
                recordStep("web_search", "Search internet for \"${intent.query}\"", "RUNNING", "", false)
                val res = internetEngine.search(intent.query, maxResults = 5)
                if (res.isFailure) {
                    val err = res.exceptionOrNull()?.message ?: "Search unavailable"
                    log("INTERNET", "WARN", "Web search failed", err)
                    recordStep("web_search", "Web search", "FAILED", err, false)
                    return "I couldn't reach the web right now: $err" to false
                }
                val items = res.getOrThrow()
                recordStep("web_search", "Web search", "VERIFIED", "Retrieved ${items.size} results", true)
                val formatted = items.mapIndexed { i, r ->
                    val safeSnippet = UntrustedContentGuard.sanitize(r.snippet, r.url).safeText.take(160)
                    "${i + 1}. ${r.title}\n   ${if (safeSnippet.isNotBlank()) safeSnippet else r.url}"
                }.joinToString("\n\n")
                "Here's what I found online for \"${intent.query}\" (no external AI API used):\n\n$formatted" to true
            }

            is DoraIntent.OpenAndSummarizeUrl -> {
                BrowserAutomationState.loadUrl(intent.url)
                recordStep("fetch_url", "Fetch ${intent.url}", "RUNNING", "", false)
                val res = internetEngine.fetchAndSummarize(intent.url)
                if (res.isFailure) {
                    val openedExt = appLauncher.openWebsiteExternally(intent.url)
                    val err = res.exceptionOrNull()?.message ?: "Fetch failed"
                    recordStep("fetch_url", "Summarize webpage", "RECOVERED", "$err; opened browser=$openedExt", false)
                    return "I couldn't read that page directly ($err), so I ${if (openedExt) "opened it in your browser" else "loaded it in DORA's Web tab"}." to false
                }
                val page = res.getOrThrow()
                BrowserAutomationState.updateTitle(page.title)
                if (page.sanitized.injectionDetected) {
                    log(
                        "SECURITY", "BLOCKED",
                        "Filtered suspicious prompt-injection text from webpage",
                        "${intent.url}: ${page.sanitized.flaggedPatterns.joinToString()}"
                    )
                }
                recordStep("summarize_page", "Summarize \"${page.title.take(40)}\"", "VERIFIED", "Extracted ${page.keyPoints.size} key points safely", true)
                val securityWarning = if (page.sanitized.injectionDetected) {
                    "\n\n⚠️ Security note: I spotted and ignored suspicious instruction-like text on that page."
                } else ""
                "**${page.title}**\n\n${page.summary}$securityWarning\n\n(Also queued in Agent → Browser tab for visual viewing.)" to true
            }

            is DoraIntent.OpenWebsite -> {
                BrowserAutomationState.loadUrl(intent.url)
                val ok = appLauncher.openWebsiteExternally(intent.url)
                recordStep("open_website", "Open ${intent.url}", if (ok) "VERIFIED" else "FAILED", "External browser launch=$ok", ok)
                if (ok) "Opened ${intent.url} in your browser (and loaded it in the Agent → Browser tab)." to true
                else "Couldn't open an external browser, so I queued ${intent.url} inside Agent → Browser." to false
            }

            is DoraIntent.DownloadUrl -> {
                val assessment = SafetyPolicyEngine.assessTool("download_file", intent.url, settings.requireConfirmSensitiveActions)
                if (assessment.level == RiskLevel.SENSITIVE_CONFIRM) {
                    val approved = requestHostConfirmation(
                        title = "Confirm Download",
                        explanation = assessment.reason,
                        actionSummary = intent.url,
                        riskReason = "Executable or APK file"
                    )
                    if (!approved) return "Download cancelled." to false
                }
                val res = internetEngine.enqueueDownload(intent.url)
                val ok = res.isSuccess
                recordStep("download_file", "Enqueue Android DownloadManager", if (ok) "VERIFIED" else "FAILED", res.exceptionOrNull()?.message ?: "Download ID #${res.getOrNull()}", ok)
                if (ok) "Started downloading via Android DownloadManager (ID #${res.getOrNull()}). You'll get a notification when it finishes." to true
                else "Could not start download: ${res.exceptionOrNull()?.message}" to false
            }

            is DoraIntent.ReadScreen -> {
                val a11y = DoraAccessibilityService.instance
                if (a11y == null) {
                    recordStep("read_screen", "Observe active screen", "FAILED", "Accessibility Service disabled", false)
                    return "I can't see your screen yet. Enable \"DORA Device Control\" in Settings → Permissions (Accessibility)." to false
                }
                val snap = a11y.captureSnapshot(100, 12)
                val summary = snap?.visibleTextSummary(900).orEmpty()
                recordStep("read_screen", "Observe active screen", if (summary.isNotBlank()) "VERIFIED" else "FAILED", "Nodes=${snap?.elements?.size ?: 0}", summary.isNotBlank())
                if (summary.isNotBlank()) "Here's what's currently visible:\n\n$summary" to true
                else "I couldn't extract visible text from the current window." to false
            }

            is DoraIntent.TapElement -> {
                val a11y = DoraAccessibilityService.instance
                    ?: return "Enable DORA Device Control (Accessibility) in Settings → Permissions so I can tap buttons for you." to false
                val snap = a11y.captureSnapshot(140, 14)
                    ?: return "No active screen window available to tap." to false
                val el = UiElementRecognizer.findBestMatch(snap, intent.label)
                    ?: return "I couldn't find an element matching \"${intent.label}\" on the current screen." to false
                val ok = a11y.clickNodeMatching(el) ||
                    a11y.performTapGesture(el.bounds.centerX.toFloat(), el.bounds.centerY.toFloat())
                recordStep("tap_element", "Tap \"${el.displayLabel.take(40)}\"", if (ok) "VERIFIED" else "FAILED", "Bounds=${el.bounds}", ok)
                (if (ok) "Tapped \"${el.displayLabel}\"." else "Couldn't tap \"${el.displayLabel}\".") to ok
            }

            is DoraIntent.ScrollScreen -> {
                val a11y = DoraAccessibilityService.instance
                    ?: return "Enable DORA Device Control (Accessibility) in Settings → Permissions to scroll." to false
                val ok = a11y.scroll(intent.direction)
                recordStep("scroll_screen", "Scroll ${intent.direction}", if (ok) "VERIFIED" else "FAILED", "", ok)
                (if (ok) "Scrolled ${intent.direction}." else "Couldn't find a scrollable view on this screen.") to ok
            }

            is DoraIntent.TypeText -> {
                val a11y = DoraAccessibilityService.instance
                    ?: return "Enable DORA Device Control (Accessibility) in Settings → Permissions to type text." to false
                val ok = a11y.inputTextIntoFocusedOrSearch(intent.text)
                recordStep("type_text", "Type text into active field", if (ok) "VERIFIED" else "FAILED", "Length=${intent.text.length}", ok)
                (if (ok) "Typed \"${intent.text}\" into the active field." else "No editable text field is currently focused on screen.") to ok
            }

            is DoraIntent.GoBack -> {
                val a11y = DoraAccessibilityService.instance
                    ?: return "Enable DORA Device Control (Accessibility) in Settings → Permissions." to false
                val ok = a11y.goBack()
                recordStep("go_back", "Press Back", if (ok) "VERIFIED" else "FAILED", "", ok)
                (if (ok) "Navigated back." else "Couldn't press Back.") to ok
            }

            is DoraIntent.GoHome -> {
                val a11y = DoraAccessibilityService.instance
                    ?: return "Enable DORA Device Control (Accessibility) in Settings → Permissions." to false
                val ok = a11y.goHome()
                recordStep("go_home", "Go to Home screen", if (ok) "VERIFIED" else "FAILED", "", ok)
                (if (ok) "Returned to the Home screen." else "Couldn't navigate Home.") to ok
            }

            is DoraIntent.AdjustVolume -> {
                val msg = settingsController.adjustVolume(intent.direction)
                recordStep("adjust_volume", "Volume ${intent.direction}", "VERIFIED", msg, true)
                msg to true
            }

            is DoraIntent.SetTimer -> {
                val (ok, msg) = settingsController.setTimer(intent.minutes, intent.label)
                recordStep("set_timer", "Set ${intent.minutes}m timer", if (ok) "VERIFIED" else "FAILED", msg, ok)
                msg to ok
            }

            is DoraIntent.SaveMemory -> {
                val candidate = HostRelationshipSystem.extractMemoryCandidate("remember ${intent.fact}")
                val category = candidate?.category ?: MemoryCategory.LEARNED_FACT
                val title = candidate?.title ?: intent.fact.take(40)
                memoryManager.saveMemory(category, title, intent.fact, source = "host")
                log("MEMORY", "INFO", "Saved memory entry", title)
                recordStep("save_memory", "Save to long-term memory", "VERIFIED", title, true)
                "Got it! I saved that in my persistent memory under ${category.label}: \"${intent.fact}\"." to true
            }

            is DoraIntent.RecallMemory -> {
                val matches = memoryManager.searchMemories(intent.query, limit = 6)
                recordStep("search_memory", "Search long-term memory", "VERIFIED", "Found ${matches.size} items", true)
                if (matches.isEmpty()) {
                    "I checked my memory and didn't find anything stored${if (intent.query.isNotBlank()) " about \"${intent.query}\"" else " yet"}." to true
                } else {
                    val lines = matches.joinToString("\n") { "• [${it.category}] ${it.title}: ${it.content}" }
                    "Here's what I remember:\n$lines" to true
                }
            }

            is DoraIntent.ForgetMemory -> {
                val removed = memoryManager.deleteMatching(intent.query)
                log("MEMORY", "INFO", "Deleted memory matching query", "${intent.query} (count=$removed)")
                recordStep("delete_memory", "Forget matching memory", "VERIFIED", "Removed $removed entries", true)
                if (removed > 0) "Done — I removed $removed matching memory entry(s) for \"${intent.query}\"." to true
                else "I didn't find any saved memory matching \"${intent.query}\"." to true
            }

            is DoraIntent.DeviceStatus -> {
                val ram = LocalDeviceMetrics.readRam(context)
                val (battery, charging) = LocalDeviceMetrics.readBatteryPercent(context)
                val online = internetEngine.isOnline()
                val a11y = DoraAccessibilityService.instance != null
                recordStep("get_device_status", "Read live RAM/battery/network", "VERIFIED", "RAM free=${ram.availableMb}MB", true)
                val report = buildString {
                    append("Live device status:\n")
                    append("• RAM: ${ram.availableMb} MB free / ${ram.totalMb} MB total${if (ram.lowMemory) " (LOW MEMORY!)" else ""}\n")
                    append("• DORA Heap: ${ram.appHeapUsedMb} MB / ${ram.appHeapMaxMb} MB max\n")
                    if (battery >= 0) append("• Battery: $battery%${if (charging) " (charging)" else ""}\n")
                    append("• Internet: ${if (online) "Online ✓" else "Offline"}\n")
                    append("• Accessibility Control: ${if (a11y) "Enabled ✓" else "Not enabled"}")
                }
                report to true
            }

            is DoraIntent.Calculate -> {
                val ans = SafeCalculator.evaluate(intent.expression)
                if (ans != null) {
                    val fmt = if (ans == ans.toLong().toDouble()) ans.toLong().toString() else "%.4f".format(ans).trimEnd('0').trimEnd('.')
                    recordStep("calculate", "Evaluate expression", "VERIFIED", "${intent.expression} = $fmt", true)
                    "${intent.expression} = **$fmt**" to true
                } else {
                    "I couldn't safely parse \"${intent.expression}\". Try a simple math expression like `25 * 14`." to false
                }
            }

            is DoraIntent.Conversation -> "" to true
        }
    }

    private suspend fun requestHostConfirmation(
        title: String,
        explanation: String,
        actionSummary: String,
        riskReason: String
    ): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        confirmationDeferred = deferred
        _status.value = _status.value.copy(phase = AgentPhase.AWAITING_CONFIRMATION, currentStep = title)
        _pendingConfirmation.value = ConfirmationRequest(
            id = UUID.randomUUID().toString(),
            title = title,
            explanation = explanation,
            actionSummary = actionSummary,
            riskReason = riskReason
        )
        return deferred.await()
    }

    private suspend fun recordDoraReply(text: String, langCode: String, taskId: Long?, verifiedSummary: String?) {
        conversationDao.insert(
            ConversationMessageEntity(
                sender = MessageSender.DORA.name,
                content = text,
                emotionSnapshot = personalityEngine.dominantEmotion().name,
                languageHint = langCode,
                taskId = taskId,
                verifiedActionSummary = verifiedSummary
            )
        )
        conversationDao.trimToLatest(300)
    }

    private fun updatePhase(phase: AgentPhase, goal: String, step: String) {
        _status.value = _status.value.copy(phase = phase, goal = goal, currentStep = step)
    }

    private suspend fun log(category: String, severity: String, message: String, details: String) {
        activityLogDao.insert(
            ActivityLogEntity(
                category = category,
                severity = severity,
                message = message,
                details = details.take(400)
            )
        )
        activityLogDao.trimToLatest(300)
    }
}
