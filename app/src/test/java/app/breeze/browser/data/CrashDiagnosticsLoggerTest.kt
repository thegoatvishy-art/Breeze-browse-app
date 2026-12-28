package app.breeze.browser.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashDiagnosticsLoggerTest {

    @Test
    fun redact_masksSensitiveQueryParamsAndHeaders() {
        val raw = "GET https://example.com/login?user=alex&password=MySecret123&token=abcXYZ&q=hello " +
            "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig cookie=sid_999"
        val redacted = DiagnosticLogFormatter.redact(raw)

        assertFalse(redacted.contains("MySecret123"))
        assertFalse(redacted.contains("abcXYZ"))
        assertFalse(redacted.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(redacted.contains("sid_999"))
        assertTrue(redacted.contains("user=alex"))
        assertTrue(redacted.contains("q=hello"))
        assertTrue(redacted.contains("[REDACTED]"))
    }

    @Test
    fun formatEvent_includesBreadcrumbsDeviceAndStackTrace() {
        val crumbs = listOf(
            DiagnosticLogFormatter.formatBreadcrumb("12:00:00", "Startup", "MainActivity onCreate started"),
            DiagnosticLogFormatter.formatBreadcrumb("12:00:01", "Navigation", "Navigating to https://example.com?token=secret123")
        )
        val report = DiagnosticLogFormatter.formatEvent(
            kind = "CRASH",
            timestamp = "12:00:02",
            module = "UncaughtException",
            message = "NullPointerException: requestHeaders was null",
            threadName = "main",
            deviceSummary = "Breeze 1.0 | Pixel | API 35",
            breadcrumbs = crumbs,
            stackTrace = "java.lang.NullPointerException\n\tat app.breeze.browser.Test(Test.kt:10)"
        )

        assertTrue(report.contains("=== BREEZE CRASH ==="))
        assertTrue(report.contains("MainActivity onCreate started"))
        assertTrue(report.contains("NullPointerException"))
        assertTrue(report.contains("Test.kt:10"))
        assertFalse(report.contains("secret123"))
        assertEquals(1, DiagnosticLogFormatter.countEvents(report))
    }

    @Test
    fun capToMaxBytes_trimsOldEntriesAndKeepsLatest() {
        val maxBytes = 1500
        val oldEvent = DiagnosticLogFormatter.formatEvent(
            kind = "ERROR",
            timestamp = "12:00:00",
            module = "OldModule",
            message = "OLD_" + "x".repeat(1600),
            threadName = "main",
            deviceSummary = "Test",
            breadcrumbs = emptyList()
        )
        val newEvent = DiagnosticLogFormatter.formatEvent(
            kind = "CRASH",
            timestamp = "12:05:00",
            module = "NewModule",
            message = "LATEST_FAILURE",
            threadName = "main",
            deviceSummary = "Test",
            breadcrumbs = emptyList()
        )

        val capped = DiagnosticLogFormatter.capToMaxBytes(oldEvent, newEvent, maxBytes = maxBytes)
        assertTrue(capped.toByteArray(Charsets.UTF_8).size <= maxBytes + 64)
        assertTrue(capped.contains("LATEST_FAILURE"))
        assertTrue(capped.contains("trimmed"))
    }

    @Test
    fun countEvents_countsCrashAndErrorBlocksOnly() {
        val text = """
            === BREEZE ERROR ===
            Summary: one
            === END ERROR ===
            === BREEZE CRASH ===
            Summary: two
            === END CRASH ===
            === BREEZE DIAGNOSTIC REPORT ===
        """.trimIndent()
        assertEquals(2, DiagnosticLogFormatter.countEvents(text))
        assertEquals(0, DiagnosticLogFormatter.countEvents(""))
    }

    @Test
    fun formatBreadcrumb_includesSeverityAndRedactsSecrets() {
        val crumb = DiagnosticLogFormatter.formatBreadcrumb(
            timestamp = "12:00:00",
            module = "Download",
            message = "GET https://cdn.example.com/file?token=supersecret",
            severity = LogSeverity.WARN
        )
        assertTrue(crumb.contains("[WARN]"))
        assertTrue(crumb.contains("[Download]"))
        assertFalse(crumb.contains("supersecret"))
        assertTrue(crumb.contains("[REDACTED]"))
    }
}
