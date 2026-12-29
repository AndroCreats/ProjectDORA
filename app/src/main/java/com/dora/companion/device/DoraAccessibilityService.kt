package com.dora.companion.device

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.dora.companion.security.SafetyPolicyEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Real Android AccessibilityService powering DORA's:
 * - Screen observation engine (bounded depth & node count for 3 GB RAM)
 * - Accessibility interaction engine (tap, scroll, type, global actions)
 * - Gesture controller (tap, swipe, long-press)
 * Enforces password masking and blocks interaction inside protected financial apps.
 */
class DoraAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()
        if (!pkg.isNullOrBlank()) {
            _activePackage.value = pkg
        }
    }

    override fun onInterrupt() {
        // Service interrupted by system
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) instance = null
        _isConnected.value = false
    }

    fun captureSnapshot(maxNodes: Int = 140, maxDepth: Int = 14): ScreenSnapshot? {
        val root = rootInActiveWindow ?: return null
        val pkg = root.packageName?.toString().orEmpty()
        if (SafetyPolicyEngine.isProtectedPackage(pkg)) {
            return ScreenSnapshot(
                packageName = pkg,
                elements = listOf(
                    UiElement(
                        index = 0,
                        text = "[Protected financial app — screen reading paused for Host privacy]",
                        contentDescription = "",
                        viewId = "",
                        className = "",
                        clickable = false,
                        editable = false,
                        scrollable = false,
                        checked = null,
                        isPassword = true,
                        bounds = UiBounds(0, 0, 0, 0)
                    )
                )
            )
        }

        val collected = mutableListOf<UiElement>()
        val rect = Rect()

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > maxDepth || collected.size >= maxNodes) return
            if (!node.isVisibleToUser) return

            node.getBoundsInScreen(rect)
            val isPwd = node.isPassword
            val text = if (isPwd) "" else node.text?.toString().orEmpty().take(120)
            val desc = if (isPwd) "" else node.contentDescription?.toString().orEmpty().take(120)
            val viewId = node.viewIdResourceName.orEmpty().take(80)
            val cls = node.className?.toString().orEmpty().substringAfterLast('.')
            val interesting = node.isClickable || node.isEditable || node.isScrollable ||
                text.isNotBlank() || desc.isNotBlank() || isPwd

            if (interesting) {
                collected.add(
                    UiElement(
                        index = collected.size,
                        text = text,
                        contentDescription = desc,
                        viewId = viewId,
                        className = cls,
                        clickable = node.isClickable,
                        editable = node.isEditable,
                        scrollable = node.isScrollable,
                        checked = if (node.isCheckable) node.isChecked else null,
                        isPassword = isPwd,
                        bounds = UiBounds(rect.left, rect.top, rect.right, rect.bottom)
                    )
                )
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                traverse(child, depth + 1)
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    child.recycle()
                }
            }
        }

        traverse(root, 0)
        return ScreenSnapshot(packageName = pkg, elements = collected)
    }

    fun clickNodeMatching(target: UiElement): Boolean {
        val root = rootInActiveWindow ?: return false
        if (SafetyPolicyEngine.isProtectedPackage(root.packageName?.toString())) return false
        val rect = Rect()

        fun findAndClick(node: AccessibilityNodeInfo?, depth: Int): Boolean {
            if (node == null || depth > 16) return false
            if (!node.isVisibleToUser || node.isPassword) return false
            node.getBoundsInScreen(rect)
            val boundsMatch = kotlin.math.abs(rect.left - target.bounds.left) <= 8 &&
                kotlin.math.abs(rect.top - target.bounds.top) <= 8 &&
                kotlin.math.abs(rect.right - target.bounds.right) <= 8 &&
                kotlin.math.abs(rect.bottom - target.bounds.bottom) <= 8
            val labelMatch = (target.text.isNotBlank() && node.text?.toString() == target.text) ||
                (target.contentDescription.isNotBlank() && node.contentDescription?.toString() == target.contentDescription)

            if (boundsMatch || (labelMatch && target.bounds.width == 0)) {
                var clickable: AccessibilityNodeInfo? = node
                var hops = 0
                while (clickable != null && !clickable.isClickable && hops < 5) {
                    clickable = clickable.parent
                    hops++
                }
                if (clickable != null && clickable.isClickable) {
                    return clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                val clicked = findAndClick(child, depth + 1)
                if (clicked) return true
            }
            return false
        }

        return findAndClick(root, 0)
    }

    fun inputTextIntoFocusedOrSearch(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        if (SafetyPolicyEngine.isProtectedPackage(root.packageName?.toString())) return false

        fun findEditable(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
            if (node == null || depth > 16 || node.isPassword) return null
            if (node.isEditable && node.isFocused) return node
            for (i in 0 until node.childCount) {
                val found = findEditable(node.getChild(i), depth + 1)
                if (found != null) return found
            }
            return null
        }

        fun findAnyEditable(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
            if (node == null || depth > 16 || node.isPassword) return null
            if (node.isEditable && node.isVisibleToUser) return node
            for (i in 0 until node.childCount) {
                val found = findAnyEditable(node.getChild(i), depth + 1)
                if (found != null) return found
            }
            return null
        }

        val target = findEditable(root, 0) ?: findAnyEditable(root, 0) ?: return false
        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val setOk = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (setOk) return true

        // Clipboard fallback for apps that block ACTION_SET_TEXT
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
        cm.setPrimaryClip(ClipData.newPlainText("dora_input", text))
        return target.performAction(AccessibilityNodeInfo.ACTION_PASTE)
    }

    fun scroll(direction: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val forward = direction.lowercase() != "up" && direction.lowercase() != "backward"
        val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD

        fun findScrollable(node: AccessibilityNodeInfo?, depth: Int): Boolean {
            if (node == null || depth > 14) return false
            if (node.isScrollable && node.isVisibleToUser) {
                if (node.performAction(action)) return true
            }
            for (i in 0 until node.childCount) {
                if (findScrollable(node.getChild(i), depth + 1)) return true
            }
            return false
        }

        return findScrollable(root, 0)
    }

    suspend fun performTapGesture(x: Float, y: Float): Boolean = suspendCancellableCoroutine { cont ->
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 80)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (cont.isActive) cont.resume(true)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                if (cont.isActive) cont.resume(false)
            }
        }, null)
        if (!dispatched && cont.isActive) cont.resume(false)
    }

    suspend fun performSwipeGesture(startX: Float, startY: Float, endX: Float, endY: Float, durationMs: Long = 320): Boolean =
        suspendCancellableCoroutine { cont ->
            val path = Path().apply {
                moveTo(startX, startY)
                lineTo(endX, endY)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0, durationMs)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(false)
                }
            }, null)
            if (!dispatched && cont.isActive) cont.resume(false)
        }

    fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)
    fun openNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    fun openQuickSettings(): Boolean = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)

    companion object {
        @Volatile
        var instance: DoraAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _activePackage = MutableStateFlow("")
        val activePackage: StateFlow<String> = _activePackage.asStateFlow()
    }
}
