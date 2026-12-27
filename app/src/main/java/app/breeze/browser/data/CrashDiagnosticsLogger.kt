package app.breeze.browser.data

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure-JVM formatting and redaction helpers for crash & diagnostic logs.
 * Kept free of Android SDK dependencies so it can be unit tested directly.
 */
object DiagnosticLogFormatter {
    const val MAX_LOG_BYTES = 128 * 1024
    const val MAX_BREADCRUMBS = 40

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

    fun formatBreadcrumb(timestamp: String, module: String, message: String): String {
        return "[$timestamp] [OK] [$module] ${redact(message)}"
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
}

/**
 * Lightweight local crash and diagnostic logger stored inside app-private filesDir.
 * Zero external dependencies; never records passwords, cookies, or auth tokens.
 */
object CrashDiagnosticsLogger {
    private const val TAG = "BreezeDiagnostics"
    private const val PREFS_NAME = "breeze_diagnostics"
    private const val KEY_ENABLED = "crash_logs_enabled"
    private const val DIR_NAME = "diagnostics"
    private const val FILE_NAME = "breeze_crash_logs.txt"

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

    fun install(context: Context) {
        val app = context.applicationContext ?: context
        appContext = app
        enabledCache = runCatching {
            app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true)
        }.getOrDefault(true)

        synchronized(lock) {
            if (installed) {
                // Re-wrap if another library replaced our uncaught handler.
                val current = Thread.getDefaultUncaughtExceptionHandler()
                val ours = installedHandler
                if (ours != null && current !== ours) {
                    previousHandler = current
                    Thread.setDefaultUncaughtExceptionHandler(ours)
                }
                return
            }
            installed = true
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
            logBreadcrumb("Diagnostics", "Crash logger installed")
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
            logBreadcrumb("Diagnostics", "Crash and error logging enabled")
        }
    }

    fun logBreadcrumb(module: String, message: String) {
        if (!enabledCache) return
        val entry = DiagnosticLogFormatter.formatBreadcrumb(nowTimestamp(), module, message)
        synchronized(lock) {
            while (breadcrumbs.size >= DiagnosticLogFormatter.MAX_BREADCRUMBS) {
                breadcrumbs.removeFirst()
            }
            breadcrumbs.addLast(entry)
        }
    }

    fun logError(module: String, message: String, throwable: Throwable? = null) {
        Log.e(TAG, "[$module] ${DiagnosticLogFormatter.redact(message)}", throwable)
        val ctx = appContext ?: return
        if (!isEnabled(ctx)) return
        val snapshot = synchronized(lock) { breadcrumbs.toList() }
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

    private fun recordFatalCrash(context: Context, thread: Thread, throwable: Throwable) {
        // Avoid SharedPreferences reads inside a crashing thread; rely on volatile cache.
        if (!enabledCache) return
        val snapshot = synchronized(lock) { breadcrumbs.toList() }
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

    fun ensureShareableLogFile(context: Context): File? {
        val file = getLogFile(context) ?: return null
        val content = readReport(context)
        return runCatching {
            synchronized(lock) {
                file.writeText(
                    if (content.isNotBlank()) content else buildEmptyHeader(context),
                    Charsets.UTF_8
                )
            }
            file
        }.getOrNull()
    }

    fun readReport(context: Context): String {
        val file = getLogFile(context) ?: return ""
        return synchronized(lock) {
            runCatching {
                if (file.exists()) file.readText(Charsets.UTF_8) else ""
            }.getOrDefault("")
        }
    }

    fun entryCount(context: Context): Int {
        return DiagnosticLogFormatter.countEvents(readReport(context))
    }

    fun clear(context: Context) {
        synchronized(lock) {
            breadcrumbs.clear()
            runCatching {
                val file = getLogFile(context)
                if (file != null && file.exists()) {
                    file.writeText("", Charsets.UTF_8)
                }
            }
        }
    }

    private fun appendEntrySync(context: Context, entry: String) {
        val file = getLogFile(context) ?: return
        synchronized(lock) {
            runCatching {
                val existing = if (file.exists()) file.readText(Charsets.UTF_8) else ""
                val updated = DiagnosticLogFormatter.capToMaxBytes(existing, entry)
                val bytes = updated.toByteArray(Charsets.UTF_8)
                FileOutputStream(file, false).use { fos ->
                    fos.write(bytes)
                    fos.flush()
                    runCatching { fos.fd.sync() }
                }
            }.onFailure { err ->
                Log.e(TAG, "Failed writing crash log", err)
            }
        }
    }

    private fun buildEmptyHeader(context: Context): String {
        return buildString {
            appendLine("=== BREEZE DIAGNOSTIC REPORT ===")
            appendLine("Generated: ${nowTimestamp()}")
            appendLine("Device: ${deviceSummary(context)}")
            appendLine("Status: No crashes or errors recorded.")
            val snapshot = synchronized(lock) { breadcrumbs.toList() }
            if (snapshot.isNotEmpty()) {
                appendLine("--- Recent Activity ---")
                snapshot.forEach { appendLine(it) }
            }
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
}
