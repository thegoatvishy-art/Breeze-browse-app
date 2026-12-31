package app.breeze.browser.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogSeverity(val tag: String) {
    DEBUG("DEBUG"),
    INFO("INFO"),
    WARN("WARN"),
    ERROR("ERROR"),
    FATAL("FATAL")
}

/**
 * Pure-JVM formatting and redaction helpers for crash & diagnostic logs.
 * Kept free of Android SDK dependencies so it can be unit tested directly.
 */
object DiagnosticLogFormatter {
    const val MAX_LOG_BYTES = 128 * 1024
    const val MAX_BREADCRUMBS = 60

    private val sensitiveKeyValueRegex = Regex(
        pattern = "(?i)\\b(password|passwd|pwd|passcode|token|access_token|refresh_token|id_token|secret|api_key|apikey|authorization|cookie|set-cookie|session|sessionid|sid|csrf)\\s*([=:])\\s*([^&\\s,;\"']+)"
    )
    private val bearerRegex = Regex("(?i)\\bBearer\\s+[A-Za-z0-9._\\-~+/=]+")
    private val querySensitiveRegex = Regex(
        "(?i)([?&](?:password|passwd|pwd|token|access_token|refresh_token|id_token|secret|api_key|apikey|auth|cookie|session|sessionid|sid|code)=)([^&#\\s]+)"
    )

    fun redact(raw: String): String {
        if (raw.isEmpty()) return raw
        var result = querySensitiveRegex.replace(raw) { m -> "${m.groupValues[1]}[REDACTED]" }
        result = bearerRegex.replace(result, "Bearer [REDACTED]")
        result = sensitiveKeyValueRegex.replace(result) { m ->
            "${m.groupValues[1]}${m.groupValues[2]}[REDACTED]"
        }
        return result
    }

    fun formatBreadcrumb(
        timestamp: String,
        module: String,
        message: String,
        severity: LogSeverity = LogSeverity.INFO
    ): String {
        return "[$timestamp] [${severity.tag}] [$module] ${redact(message)}"
    }

    fun formatEvent(
        kind: String,
        timestamp: String,
        module: String,
        message: String,
        threadName: String,
        deviceSummary: String,
        breadcrumbs: List<String>,
        stackTrace: String? = null
    ): String {
        return buildString {
            appendLine("=== BREEZE $kind ===")
            appendLine("Time: $timestamp")
            appendLine("Module: $module")
            appendLine("Thread: $threadName")
            if (deviceSummary.isNotBlank()) {
                appendLine("Device: $deviceSummary")
            }
            appendLine("Summary: ${redact(message)}")
            if (breadcrumbs.isNotEmpty()) {
                appendLine("--- Recent Activity (What Worked Before Event) ---")
                breadcrumbs.takeLast(MAX_BREADCRUMBS).forEach { line ->
                    appendLine(redact(line))
                }
            }
            if (!stackTrace.isNullOrBlank()) {
                appendLine("--- Stack Trace ---")
                appendLine(redact(stackTrace.trimEnd()))
            }
            appendLine("=== END $kind ===")
            appendLine()
        }
    }

    fun capToMaxBytes(existing: String, addition: String, maxBytes: Int = MAX_LOG_BYTES): String {
        val combined = existing + addition
        val bytes = combined.toByteArray(Charsets.UTF_8)
        if (bytes.size <= maxBytes) return combined

        val additionBytes = addition.toByteArray(Charsets.UTF_8)
        if (additionBytes.size >= maxBytes) {
            val truncated = String(additionBytes, additionBytes.size - maxBytes, maxBytes, Charsets.UTF_8)
            val cleanStart = truncated.indexOf('\n').takeIf { it in 0..512 }?.plus(1) ?: 0
            return "[...earlier logs trimmed...]\n" + truncated.substring(cleanStart)
        }

        val marker = "[...earlier logs trimmed...]\n"
        val budget = (maxBytes - marker.toByteArray(Charsets.UTF_8).size).coerceAtLeast(1024)
        val keepStart = (bytes.size - budget).coerceAtLeast(0)
        val tail = String(bytes, keepStart, bytes.size - keepStart, Charsets.UTF_8)
        val boundary = tail.indexOf("=== BREEZE ").takeIf { it >= 0 }
            ?: tail.indexOf('\n').takeIf { it >= 0 }?.plus(1)
            ?: 0
        return marker + tail.substring(boundary)
    }

    fun countEvents(reportText: String): Int {
        if (reportText.isBlank()) return 0
        return Regex("=== BREEZE (?:CRASH|ERROR) ===").findAll(reportText).count()
    }

    fun countActivityLines(activityText: String): Int {
        if (activityText.isBlank()) return 0
        return activityText.lineSequence().count { line -> line.startsWith("[20") || line.startsWith("[19") || (line.startsWith("[") && line.contains("] [")) }
    }
}

data class DiagnosticStorageInfo(
    val storageLabel: String,
    val crashEventCount: Int,
    val activityLineCount: Int,
    val totalBytes: Long,
    val lastUpdatedMs: Long
)

/**
 * Centralized local crash and diagnostic logger stored inside app-private filesDir/diagnostics/.
 * Features:
 * - Zero storage permissions required (uses internal app-private storage + FileProvider for export)
 * - Rotating log files (active + archive, 128 KB each = 256 KB max) with atomic temp-file writes
 * - Safe flushing + fd.sync() on crashes/errors
 * - Captures Android 11+ ApplicationExitInfo (native SIGSEGV/SIGABRT, ANR, OOM) on next launch
 * - Correctly chains the previous Thread.UncaughtExceptionHandler without swallowing exceptions
 * - Redacts passwords, cookies, and auth tokens automatically
 */
object CrashDiagnosticsLogger {
    private const val TAG = "BreezeDiagnostics"
    private const val PREFS_NAME = "breeze_diagnostics"
    private const val KEY_ENABLED = "crash_logs_enabled"
    private const val KEY_LAST_EXIT_TS = "last_recorded_exit_timestamp"
    private const val DIR_NAME = "diagnostics"
    private const val FILE_NAME = "breeze_crash_logs.txt"
    private const val ARCHIVE_FILE_NAME = "breeze_crash_logs.1.txt"
    private const val ACTIVITY_FILE_NAME = "breeze_activity_logs.txt"
    private const val ACTIVITY_ARCHIVE_FILE_NAME = "breeze_activity_logs.1.txt"

    private val lock = Any()
    private val breadcrumbs = ArrayDeque<String>(DiagnosticLogFormatter.MAX_BREADCRUMBS)
    @Volatile
    private var installed = false
    @Volatile
    private var appContext: Context? = null
    @Volatile
    private var enabledCache: Boolean = true
    @Volatile
    private var previousHandler: Thread.UncaughtExceptionHandler? = null
    @Volatile
    private var installedHandler: Thread.UncaughtExceptionHandler? = null

    fun install(context: Context, deferDiskWork: Boolean = false) {
        val app = context.applicationContext ?: context
        appContext = app
        enabledCache = runCatching {
            app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true)
        }.getOrDefault(true)

        val cleanupLegacyLogs = {
            runCatching {
                val dir = File(app.filesDir, DIR_NAME)
                if (!dir.exists()) dir.mkdirs()
                // Remove legacy routine activity logs that previously recorded visited sites/events.
                File(dir, ACTIVITY_FILE_NAME).takeIf { it.exists() }?.delete()
                File(dir, ACTIVITY_ARCHIVE_FILE_NAME).takeIf { it.exists() }?.delete()
            }
            Unit
        }

        var shouldRunDeferredInit = false
        synchronized(lock) {
            if (!deferDiskWork) {
                cleanupLegacyLogs()
            }
            if (installed) {
                val current = Thread.getDefaultUncaughtExceptionHandler()
                val ours = installedHandler
                if (ours != null && current !== ours) {
                    previousHandler = current
                    Thread.setDefaultUncaughtExceptionHandler(ours)
                }
                if (!deferDiskWork) {
                    recordPreviousProcessExitReasons(app)
                }
                return
            }
            installed = true
            shouldRunDeferredInit = deferDiskWork
            previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            val handler = Thread.UncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    recordFatalCrash(app, thread, throwable)
                }
                val prev = previousHandler
                if (prev != null && prev !== installedHandler) {
                    prev.uncaughtException(thread, throwable)
                }
            }
            installedHandler = handler
            Thread.setDefaultUncaughtExceptionHandler(handler)
        }
        if (shouldRunDeferredInit) {
            Thread({
                cleanupLegacyLogs()
                recordPreviousProcessExitReasons(app)
            }, "breeze-diagnostics-init").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
            }.start()
        } else {
            recordPreviousProcessExitReasons(app)
        }
    }

    /**
     * Captures native crashes (e.g. MediaPlayer/SurfaceView SIGSEGV/SIGABRT), ANRs, and OOM kills
     * that bypass JVM Thread.UncaughtExceptionHandler on Android 11+ (API 30+).
     */
    fun recordPreviousProcessExitReasons(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        if (!isEnabled(context)) return
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val lastSeen = prefs.getLong(KEY_LAST_EXIT_TS, 0L)
            val reasons = am.getHistoricalProcessExitReasons(context.packageName, 0, 8)
                .sortedBy { it.timestamp }
            var newest = lastSeen
            for (info in reasons) {
                if (info.timestamp <= lastSeen) continue
                newest = maxOf(newest, info.timestamp)
                val shouldRecord = when (info.reason) {
                    ApplicationExitInfo.REASON_CRASH_NATIVE,
                    ApplicationExitInfo.REASON_ANR,
                    ApplicationExitInfo.REASON_CRASH,
                    ApplicationExitInfo.REASON_LOW_MEMORY,
                    ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> true
                    else -> false
                }
                if (!shouldRecord) continue
                val reasonLabel = when (info.reason) {
                    ApplicationExitInfo.REASON_CRASH_NATIVE -> "NATIVE_CRASH (SIGSEGV/SIGABRT)"
                    ApplicationExitInfo.REASON_ANR -> "ANR"
                    ApplicationExitInfo.REASON_CRASH -> "UNCAUGHT_CRASH"
                    ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY_KILL"
                    ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_KILL"
                    else -> "REASON_${info.reason}"
                }
                val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date(info.timestamp))
                val desc = info.description.orEmpty().ifBlank { "No system description" }
                val traceText = runCatching {
                    info.traceInputStream?.bufferedReader()?.use { it.readText().take(12_000) }
                }.getOrNull()
                val summary = "Process exit [$reasonLabel] status=${info.status} pss=${info.pss}KB rss=${info.rss}KB: $desc"
                val kind = if (info.reason == ApplicationExitInfo.REASON_CRASH_NATIVE || info.reason == ApplicationExitInfo.REASON_CRASH) "CRASH" else "ERROR"
                val entry = DiagnosticLogFormatter.formatEvent(
                    kind = kind,
                    timestamp = ts,
                    module = "ProcessExitInfo",
                    message = summary,
                    threadName = info.processName,
                    deviceSummary = deviceSummary(context),
                    breadcrumbs = emptyList(),
                    stackTrace = traceText
                )
                appendEntrySync(context, entry)
            }
            if (newest > lastSeen) {
                prefs.edit().putLong(KEY_LAST_EXIT_TS, newest).apply()
            }
        }.onFailure { err ->
            safeLogWarn("Failed reading ApplicationExitInfo: ${err.message}")
        }
    }

    fun createCoroutineExceptionHandler(module: String): CoroutineExceptionHandler {
        return CoroutineExceptionHandler { _, throwable ->
            logError("Coroutine:$module", "Unhandled coroutine exception", throwable)
        }
    }

    fun isEnabled(context: Context? = appContext): Boolean {
        val ctx = context ?: appContext ?: return enabledCache
        return runCatching {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true)
        }.getOrDefault(enabledCache).also { enabledCache = it }
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        enabledCache = enabled
        appContext = context.applicationContext ?: context
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
                .apply()
        }
        if (enabled) {
            // Crash-only mode: do not write routine enable events to disk.
        }
    }

    fun isDebugBuild(context: Context): Boolean {
        return runCatching {
            (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        }.getOrDefault(false)
    }

    /**
     * Routine activity breadcrumbs are intentionally NOT persisted to disk or attached to crash
     * reports so browsing activity and visited websites are never logged for normal users.
     */
    fun logBreadcrumb(
        module: String,
        message: String,
        severity: LogSeverity = LogSeverity.INFO
    ) {
        if (!enabledCache) return
        val ctx = appContext ?: return
        if (!isDebugBuild(ctx)) return
        when (severity) {
            LogSeverity.WARN -> safeLogWarn("[$module] ${DiagnosticLogFormatter.redact(message)}")
            LogSeverity.ERROR, LogSeverity.FATAL -> safeLogError("[$module] ${DiagnosticLogFormatter.redact(message)}", null)
            else -> safeLogDebug("[$module] ${DiagnosticLogFormatter.redact(message)}")
        }
    }

    fun logWarn(module: String, message: String, throwable: Throwable? = null) {
        val msg = if (throwable != null) "$message (${throwable.javaClass.simpleName}: ${throwable.message})" else message
        logBreadcrumb(module, msg, LogSeverity.WARN)
    }

    fun logPlayerEvent(event: String, detail: String = "") {
        val full = if (detail.isBlank()) event else "$event | $detail"
        logBreadcrumb("VideoPlayer", full, LogSeverity.INFO)
    }

    fun logDownloadEvent(event: String, detail: String = "", severity: LogSeverity = LogSeverity.INFO) {
        val full = if (detail.isBlank()) event else "$event | $detail"
        logBreadcrumb("Downloader", full, severity)
    }

    fun logError(module: String, message: String, throwable: Throwable? = null) {
        val ctx = appContext ?: return
        if (isDebugBuild(ctx)) {
            safeLogError("[$module] ${DiagnosticLogFormatter.redact(message)}", throwable)
        }
        if (!isEnabled(ctx)) return
        val snapshot = emptyList<String>()
        val stack = throwable?.let(::stackTraceString)
        val fullMessage = buildString {
            append(message)
            if (throwable != null) {
                val root = rootCause(throwable)
                append(" | ")
                append(throwable.javaClass.simpleName)
                if (!throwable.message.isNullOrBlank()) {
                    append(": ").append(throwable.message)
                }
                if (root !== throwable) {
                    append(" (cause: ").append(root.javaClass.simpleName)
                    if (!root.message.isNullOrBlank()) {
                        append(": ").append(root.message)
                    }
                    append(')')
                }
            }
        }
        val entry = DiagnosticLogFormatter.formatEvent(
            kind = "ERROR",
            timestamp = nowTimestamp(),
            module = module,
            message = fullMessage,
            threadName = Thread.currentThread().name,
            deviceSummary = deviceSummary(ctx),
            breadcrumbs = snapshot,
            stackTrace = stack
        )
        appendEntrySync(ctx, entry)
    }

    /**
     * Records a controlled test exception strictly in debuggable builds so diagnostic persistence
     * and export can be verified without terminating the app.
     */
    fun recordControlledTestException(context: Context): Boolean {
        if (!isDebugBuild(context)) return false
        appContext = context.applicationContext ?: context
        val synthetic = IllegalStateException("Controlled diagnostic self-test exception")
        logBreadcrumb("Diagnostics", "Triggering controlled debug test exception", LogSeverity.WARN)
        logError("DiagnosticsSelfTest", "Controlled debug exception check", synthetic)
        return true
    }

    /**
     * Disabled for routine activity logging; only available in debuggable builds via
     * [recordControlledTestException] to keep normal user logs strictly crash/error-only.
     */
    fun recordTestActivityLog(context: Context): Boolean {
        return recordControlledTestException(context)
    }

    private fun recordFatalCrash(context: Context, thread: Thread, throwable: Throwable) {
        // Avoid SharedPreferences reads inside a crashing thread; rely on volatile cache.
        if (!enabledCache) return
        val snapshot = emptyList<String>()
        val root = rootCause(throwable)
        val summary = buildString {
            append(throwable.javaClass.simpleName)
            if (!throwable.message.isNullOrBlank()) {
                append(": ").append(throwable.message)
            }
            if (root !== throwable) {
                append(" | Root cause: ").append(root.javaClass.simpleName)
                if (!root.message.isNullOrBlank()) {
                    append(": ").append(root.message)
                }
            }
        }
        val entry = DiagnosticLogFormatter.formatEvent(
            kind = "CRASH",
            timestamp = nowTimestamp(),
            module = "UncaughtException",
            message = summary,
            threadName = thread.name,
            deviceSummary = deviceSummary(context),
            breadcrumbs = snapshot,
            stackTrace = stackTraceString(throwable)
        )
        appendEntrySync(context, entry)
    }

    fun getLogFile(context: Context): File? {
        return runCatching {
            val dir = File(context.filesDir, DIR_NAME)
            if (!dir.exists()) dir.mkdirs()
            File(dir, FILE_NAME)
        }.getOrNull()
    }

    private fun getArchiveLogFile(context: Context): File? {
        return runCatching {
            val dir = File(context.filesDir, DIR_NAME)
            if (!dir.exists()) dir.mkdirs()
            File(dir, ARCHIVE_FILE_NAME)
        }.getOrNull()
    }

    fun getActivityLogFile(context: Context): File? {
        return runCatching {
            val dir = File(context.filesDir, DIR_NAME)
            if (!dir.exists()) dir.mkdirs()
            File(dir, ACTIVITY_FILE_NAME)
        }.getOrNull()
    }

    private fun getActivityArchiveLogFile(context: Context): File? {
        return runCatching {
            val dir = File(context.filesDir, DIR_NAME)
            if (!dir.exists()) dir.mkdirs()
            File(dir, ACTIVITY_ARCHIVE_FILE_NAME)
        }.getOrNull()
    }

    fun ensureShareableLogFile(context: Context): File? {
        val dir = runCatching {
            File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }
        }.getOrNull() ?: return null
        val exportFile = File(dir, "breeze_diagnostic_export.txt")
        return runCatching {
            val full = readFullReport(context)
            synchronized(lock) {
                val content = if (full.isNotBlank()) full else buildEmptyHeader(context)
                writeFileAtomically(exportFile, content)
            }
            exportFile
        }.getOrNull()
    }

    fun readReport(context: Context): String {
        val active = getLogFile(context) ?: return ""
        val archive = getArchiveLogFile(context)
        return synchronized(lock) {
            runCatching {
                val prev = if (archive != null && archive.exists()) archive.readText(Charsets.UTF_8) else ""
                val cur = if (active.exists()) active.readText(Charsets.UTF_8) else ""
                when {
                    prev.isNotBlank() && cur.isNotBlank() -> "$prev\n$cur"
                    cur.isNotBlank() -> cur
                    prev.isNotBlank() -> prev
                    else -> ""
                }
            }.getOrDefault("")
        }
    }

    fun readActivityLogs(context: Context): String = ""

    fun readFullReport(context: Context): String {
        val crashReport = readReport(context).trimEnd()
        if (crashReport.isBlank()) return ""
        return buildString {
            appendLine("=== BREEZE CRASH & ERROR REPORT ===")
            appendLine("Generated: ${nowTimestamp()}")
            appendLine("Device: ${deviceSummary(context)}")
            appendLine("Scope: Crashes, freezes, and video player errors only (no browsing history)")
            appendLine("Crash/Error events: ${DiagnosticLogFormatter.countEvents(crashReport)}")
            appendLine()
            appendLine(crashReport)
        }.trimEnd()
    }

    fun storageInfo(context: Context): DiagnosticStorageInfo {
        val crashText = readReport(context)
        val files = listOfNotNull(
            getLogFile(context),
            getArchiveLogFile(context)
        )
        var totalBytes = 0L
        var lastModified = 0L
        for (file in files) {
            if (file.exists()) {
                totalBytes += file.length().coerceAtLeast(0L)
                lastModified = maxOf(lastModified, file.lastModified())
            }
        }
        return DiagnosticStorageInfo(
            storageLabel = "Internal app storage (crashes & errors only)",
            crashEventCount = DiagnosticLogFormatter.countEvents(crashText),
            activityLineCount = 0,
            totalBytes = totalBytes,
            lastUpdatedMs = lastModified
        )
    }

    fun entryCount(context: Context): Int {
        return DiagnosticLogFormatter.countEvents(readReport(context))
    }

    fun clear(context: Context) {
        synchronized(lock) {
            breadcrumbs.clear()
            runCatching { getLogFile(context)?.takeIf { it.exists() }?.writeText("", Charsets.UTF_8) }
            runCatching { getArchiveLogFile(context)?.takeIf { it.exists() }?.delete() }
            runCatching { getActivityLogFile(context)?.takeIf { it.exists() }?.writeText("", Charsets.UTF_8) }
            runCatching { getActivityArchiveLogFile(context)?.takeIf { it.exists() }?.delete() }
            runCatching {
                File(File(context.filesDir, DIR_NAME), "breeze_diagnostic_export.txt")
                    .takeIf { it.exists() }?.delete()
            }
        }
    }

    private fun appendActivityLineLocked(context: Context, line: String) {
        val file = getActivityLogFile(context) ?: return
        val archive = getActivityArchiveLogFile(context)
        runCatching {
            val payload = (if (line.endsWith('\n')) line else "$line\n").toByteArray(Charsets.UTF_8)
            val existingSize = if (file.exists()) file.length() else 0L
            if (existingSize > 0L && existingSize + payload.size > DiagnosticLogFormatter.MAX_LOG_BYTES && archive != null) {
                val existing = runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
                writeFileAtomically(archive, existing)
                val fresh = DiagnosticLogFormatter.capToMaxBytes("", String(payload, Charsets.UTF_8))
                writeFileAtomically(file, fresh)
            } else {
                FileOutputStream(file, true).use { fos ->
                    fos.write(payload)
                    fos.flush()
                }
            }
        }.onFailure { err ->
            safeLogWarn("Failed appending activity log: ${err.message}")
        }
    }

    private fun appendEntrySync(context: Context, entry: String) {
        val file = getLogFile(context) ?: return
        val archive = getArchiveLogFile(context)
        synchronized(lock) {
            runCatching {
                val existing = if (file.exists()) file.readText(Charsets.UTF_8) else ""
                val existingBytes = existing.toByteArray(Charsets.UTF_8).size
                val entryBytes = entry.toByteArray(Charsets.UTF_8).size
                // Rotate current active log into .1 archive when adding this entry exceeds MAX_LOG_BYTES.
                if (existingBytes > 0 && existingBytes + entryBytes > DiagnosticLogFormatter.MAX_LOG_BYTES && archive != null) {
                    writeFileAtomically(archive, existing)
                    val fresh = DiagnosticLogFormatter.capToMaxBytes("", entry)
                    writeFileAtomically(file, fresh)
                } else {
                    val updated = DiagnosticLogFormatter.capToMaxBytes(existing, entry)
                    writeFileAtomically(file, updated)
                }
            }.onFailure { err ->
                safeLogError("Failed writing crash log", err)
            }
        }
    }

    private fun writeFileAtomically(target: File, content: String) {
        val bytes = content.toByteArray(Charsets.UTF_8)
        val tmp = File(target.parentFile, "${target.name}.tmp")
        try {
            FileOutputStream(tmp, false).use { fos ->
                fos.write(bytes)
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            if (!tmp.renameTo(target)) {
                FileOutputStream(target, false).use { fos ->
                    fos.write(bytes)
                    fos.flush()
                    runCatching { fos.fd.sync() }
                }
                tmp.delete()
            }
        } catch (_: Throwable) {
            runCatching { tmp.delete() }
            FileOutputStream(target, false).use { fos ->
                fos.write(bytes)
                fos.flush()
                runCatching { fos.fd.sync() }
            }
        }
    }

    private fun buildEmptyHeader(context: Context): String {
        return buildString {
            appendLine("=== BREEZE CRASH & ERROR REPORT ===")
            appendLine("Generated: ${nowTimestamp()}")
            appendLine("Device: ${deviceSummary(context)}")
            appendLine("Status: No crashes or errors recorded.")
        }
    }

    private fun deviceSummary(context: Context): String {
        val pkgInfo = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull()
        val versionName = pkgInfo?.versionName ?: "unknown"
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo?.longVersionCode ?: 0L
        } else {
            @Suppress("DEPRECATION")
            (pkgInfo?.versionCode ?: 0).toLong()
        }
        val abis = Build.SUPPORTED_ABIS?.joinToString(",").orEmpty()
        return "Breeze $versionName ($versionCode) | ${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) | ABI: $abis"
    }

    private fun rootCause(throwable: Throwable): Throwable {
        var current = throwable
        var depth = 0
        while (current.cause != null && current.cause !== current && depth < 12) {
            current = current.cause!!
            depth++
        }
        return current
    }

    private fun stackTraceString(throwable: Throwable): String {
        val sw = StringWriter()
        val pw = PrintWriter(sw)
        throwable.printStackTrace(pw)
        pw.flush()
        return sw.toString()
    }

    private fun nowTimestamp(): String {
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
    }

    private fun safeLogDebug(msg: String) {
        runCatching { Log.d(TAG, msg) }
    }

    private fun safeLogWarn(msg: String) {
        runCatching { Log.w(TAG, msg) }
    }

    private fun safeLogError(msg: String, tr: Throwable?) {
        runCatching { Log.e(TAG, msg, tr) }
    }
}
