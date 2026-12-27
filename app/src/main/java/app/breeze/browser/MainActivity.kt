package app.breeze.browser

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.breeze.browser.browser.DownloadNotificationManager
import app.breeze.browser.data.CrashDiagnosticsLogger
import app.breeze.browser.ui.BreezeBrowserApp

class MainActivity : ComponentActivity() {

    private var externalUrl by mutableStateOf<String?>(null)
    private var openDownloadsToken by mutableStateOf(0)
    private var volumeScrollToken by mutableIntStateOf(0)
    private var volumeScrollDirection by mutableIntStateOf(0)
    private var volumeKeysScrollActive = false

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        CrashDiagnosticsLogger.install(this)
        CrashDiagnosticsLogger.logBreadcrumb("Startup", "MainActivity onCreate started")
        super.onCreate(savedInstanceState)
        try {
            enableEdgeToEdge()
        } catch (err: Throwable) {
            CrashDiagnosticsLogger.logError("Startup", "enableEdgeToEdge failed", err)
        }
        externalUrl = extractUrl(intent)
        if (runCatching { intent?.getBooleanExtra(DownloadNotificationManager.EXTRA_OPEN_DOWNLOADS, false) == true }.getOrDefault(false)) {
            openDownloadsToken++
        }

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            BreezeBrowserApp(
                windowSizeClass = windowSizeClass,
                initialExternalUrl = externalUrl,
                openDownloadsToken = openDownloadsToken,
                volumeScrollToken = volumeScrollToken,
                volumeScrollDirection = volumeScrollDirection,
                onVolumeKeysScrollActiveChanged = { active -> volumeKeysScrollActive = active }
            )
        }
        CrashDiagnosticsLogger.logBreadcrumb("Startup", "MainActivity setContent completed")
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (volumeKeysScrollActive) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    if (event.action == KeyEvent.ACTION_DOWN) {
                        volumeScrollDirection = -1
                        volumeScrollToken++
                    }
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    if (event.action == KeyEvent.ACTION_DOWN) {
                        volumeScrollDirection = 1
                        volumeScrollToken++
                    }
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        externalUrl = extractUrl(intent)
        if (runCatching { intent.getBooleanExtra(DownloadNotificationManager.EXTRA_OPEN_DOWNLOADS, false) }.getOrDefault(false)) {
            openDownloadsToken++
        }
    }

    private fun extractUrl(intent: Intent?): String? {
        return try {
            if (intent?.action != Intent.ACTION_VIEW) return null
            intent.dataString?.takeIf {
                it.startsWith("http://", ignoreCase = true) ||
                    it.startsWith("https://", ignoreCase = true)
            }
        } catch (err: Throwable) {
            CrashDiagnosticsLogger.logError("Startup", "Failed reading intent URL", err)
            null
        }
    }
}
