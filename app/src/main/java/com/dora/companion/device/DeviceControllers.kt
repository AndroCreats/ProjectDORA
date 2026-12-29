package com.dora.companion.device

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.AlarmClock
import android.provider.Settings
import com.dora.companion.data.AppPreferenceDao
import com.dora.companion.data.AppPreferenceEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale

data class FoundFile(
    val name: String,
    val absolutePath: String,
    val sizeBytes: Long,
    val modifiedMs: Long
)

data class AppLaunchResult(
    val launched: Boolean,
    val appName: String,
    val packageName: String?,
    val message: String
)

class AppLauncher(
    private val context: Context,
    private val appPrefDao: AppPreferenceDao? = null
) {
    private val pm: PackageManager = context.packageManager

    private val commonAliases = mapOf(
        "youtube" to "com.google.android.youtube",
        "yt" to "com.google.android.youtube",
        "chrome" to "com.android.chrome",
        "browser" to "com.android.chrome",
        "settings" to "com.android.settings",
        "setting" to "com.android.settings",
        "files" to "com.google.android.apps.nbu.files",
        "file manager" to "com.android.documentsui",
        "camera" to "com.android.camera",
        "whatsapp" to "com.whatsapp",
        "maps" to "com.google.android.apps.maps",
        "gmail" to "com.google.android.gm",
        "clock" to "com.google.android.deskclock",
        "calculator" to "com.google.android.calculator",
        "play store" to "com.android.vending"
    )

    fun listLaunchableApps(): List<Pair<String, String>> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return resolveInfos.map {
            val label = it.loadLabel(pm).toString()
            val pkg = it.activityInfo.packageName
            label to pkg
        }.distinctBy { it.second }.sortedBy { it.first.lowercase(Locale.ROOT) }
    }

    suspend fun launchApp(rawName: String): AppLaunchResult {
        val query = rawName.trim().lowercase(Locale.ROOT)
        // Special handling for Settings
        if (query == "settings" || query == "setting") {
            return try {
                val intent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                AppLaunchResult(true, "Settings", "com.android.settings", "Opened Android Settings.")
            } catch (e: Exception) {
                AppLaunchResult(false, "Settings", null, "Could not open Settings: ${e.message}")
            }
        }

        // Direct alias check
        val aliasPkg = commonAliases[query]
        if (aliasPkg != null) {
            val intent = pm.getLaunchIntentForPackage(aliasPkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                recordLaunch(aliasPkg, rawName)
                return AppLaunchResult(true, rawName, aliasPkg, "Opened $rawName.")
            }
        }

        // Fuzzy search installed launchable apps
        val installed = listLaunchableApps()
        val exact = installed.firstOrNull { it.first.equals(rawName.trim(), ignoreCase = true) }
        val partial = installed.firstOrNull { it.first.lowercase(Locale.ROOT).contains(query) || it.second.lowercase(Locale.ROOT).contains(query) }
        val match = exact ?: partial
            ?: return AppLaunchResult(false, rawName, null, "I couldn't find an installed app matching \"$rawName\".")

        val launchIntent = pm.getLaunchIntentForPackage(match.second)
            ?: return AppLaunchResult(false, match.first, match.second, "App \"${match.first}\" has no launchable entry point.")

        return try {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            recordLaunch(match.second, match.first)
            AppLaunchResult(true, match.first, match.second, "Opened ${match.first}.")
        } catch (e: Exception) {
            AppLaunchResult(false, match.first, match.second, "Failed to launch ${match.first}: ${e.message}")
        }
    }

    fun launchYouTubeSearch(query: String): Boolean {
        return try {
            val ytIntent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra("query", query)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            if (ytIntent.resolveActivity(pm) != null) {
                context.startActivity(ytIntent)
                true
            } else {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(query)}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(webIntent)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun openWebsiteExternally(url: String): Boolean {
        return try {
            val clean = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun recordLaunch(pkg: String, displayName: String) {
        val dao = appPrefDao ?: return
        val existing = dao.get(pkg)
        dao.upsert(
            AppPreferenceEntity(
                packageName = pkg,
                displayName = existing?.displayName ?: displayName.replaceFirstChar { it.titlecase(Locale.ROOT) },
                launchCount = (existing?.launchCount ?: 0) + 1,
                lastLaunchedMs = System.currentTimeMillis()
            )
        )
    }
}

class SettingsController(private val context: Context) {

    fun openSettingsSection(section: String): Pair<Boolean, String> {
        val action = when (section.lowercase(Locale.ROOT)) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            "notifications" -> Settings.ACTION_APP_NOTIFICATION_SETTINGS
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return try {
            val intent = Intent(action).apply {
                if (action == Settings.ACTION_APP_NOTIFICATION_SETTINGS) {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true to "Opened $section settings."
        } catch (e: Exception) {
            false to "Could not open $section settings: ${e.message}"
        }
    }

    fun isDarkModeEnabled(): Boolean {
        val mask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mask == Configuration.UI_MODE_NIGHT_YES
    }

    fun adjustVolume(direction: String): String {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return "AudioManager unavailable."
        return when (direction.lowercase(Locale.ROOT)) {
            "mute" -> {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
                "Muted media volume."
            }
            "down" -> {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                "Lowered media volume."
            }
            else -> {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                "Raised media volume."
            }
        }
    }

    fun setTimer(minutes: Int, label: String): Pair<Boolean, String> {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, minutes * 60)
                putExtra(AlarmClock.EXTRA_MESSAGE, label)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true to "Opened Clock timer for $minutes minute(s)."
        } catch (e: Exception) {
            false to "Could not launch timer: ${e.message}"
        }
    }
}

class FileManagerController {

    fun hasAllFilesAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }

    fun findFiles(query: String, extension: String?): List<FoundFile> {
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val docsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        val dirs = listOf(downloadsDir, docsDir).filter { it.exists() && it.canRead() }
        val results = mutableListOf<FoundFile>()
        val qLower = query.trim().lowercase(Locale.ROOT)
        val extLower = extension?.trim()?.lowercase(Locale.ROOT)

        for (dir in dirs) {
            val children = dir.listFiles() ?: continue
            for (f in children) {
                if (!f.isFile) continue
                val nameLower = f.name.lowercase(Locale.ROOT)
                val extMatch = extLower == null || nameLower.endsWith(".$extLower")
                val nameMatch = qLower.isBlank() || qLower == extLower || nameLower.contains(qLower)
                if (extMatch && nameMatch) {
                    results.add(FoundFile(f.name, f.absolutePath, f.length(), f.lastModified()))
                }
            }
        }
        return results.sortedByDescending { it.modifiedMs }.take(20)
    }

    fun moveFile(sourcePath: String, targetFolderName: String): Result<File> {
        val source = File(sourcePath)
        if (!source.exists() || !source.isFile) {
            return Result.failure(IllegalStateException("Source file no longer exists: ${source.name}"))
        }
        val destDir = when (targetFolderName.lowercase(Locale.ROOT)) {
            "documents" -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            "music" -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
            "pictures" -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            "download", "downloads" -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            else -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        }
        if (!destDir.exists() && !destDir.mkdirs()) {
            return Result.failure(IllegalStateException("Could not create destination folder ${destDir.name}."))
        }
        var dest = File(destDir, source.name)
        if (dest.exists()) {
            val base = source.nameWithoutExtension
            val ext = source.extension
            dest = File(destDir, "${base}_${System.currentTimeMillis() % 10000}${if (ext.isNotBlank()) ".$ext" else ""}")
        }
        return try {
            val moved = source.renameTo(dest)
            if (moved && dest.exists() && dest.length() == source.length().coerceAtLeast(0L).let { if (source.exists()) it else dest.length() }) {
                Result.success(dest)
            } else {
                // Safe copy + verify + delete fallback across storage mounts
                val expectedSize = source.length()
                source.inputStream().use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                if (dest.exists() && dest.length() == expectedSize) {
                    source.delete()
                    Result.success(dest)
                } else {
                    dest.delete()
                    Result.failure(IllegalStateException("Copy verification failed (size mismatch). Original file kept safely."))
                }
            }
        } catch (e: SecurityException) {
            Result.failure(IllegalStateException("Storage permission needed to move files. Enable All Files Access in Settings -> Permissions."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

/**
 * Shared state connecting the autonomous agent to DORA's embedded sandboxed WebView preview.
 */
object BrowserAutomationState {
    private val _currentUrl = MutableStateFlow("")
    val currentUrl: StateFlow<String> = _currentUrl.asStateFlow()

    private val _pageTitle = MutableStateFlow("")
    val pageTitle: StateFlow<String> = _pageTitle.asStateFlow()

    fun loadUrl(url: String) {
        val clean = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        _currentUrl.value = clean
    }

    fun updateTitle(title: String) {
        _pageTitle.value = title
    }
}
