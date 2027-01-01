package app.breeze.browser

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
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
import app.breeze.browser.data.BreezeSoundEffects
import app.breeze.browser.data.BreezeSoundEvent
import app.breeze.browser.data.CrashDiagnosticsLogger
import app.breeze.browser.ui.BreezeBrowserApp
import app.breeze.browser.webapp.WebAppAndroidManager
import app.breeze.browser.webapp.WebAppRules
import kotlin.math.hypot

class MainActivity : ComponentActivity() {

    private var externalUrl by mutableStateOf<String?>(null)
    private var launchWebAppId by mutableStateOf<String?>(null)
    private var launchWebAppToken by mutableIntStateOf(0)
    private var openDownloadsToken by mutableStateOf(0)
    private var volumeScrollToken by mutableIntStateOf(0)
    private var volumeScrollDirection by mutableIntStateOf(0)
    private var volumeKeysScrollActive = false
    private var tapDownX = 0f
    private var tapDownY = 0f
    private var tapDownTimeMs = 0L
    private var tapMoved = false
    private var tapEdgeCandidate = false

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        CrashDiagnosticsLogger.install(this, deferDiskWork = true)
        super.onCreate(savedInstanceState)
        installFastSplashExit(this, instant = true)
        try {
            enableEdgeToEdge()
        } catch (err: Throwable) {
            CrashDiagnosticsLogger.logError("Startup", "enableEdgeToEdge failed", err)
        }
        externalUrl = extractUrl(intent)
        extractWebAppId(intent)?.let { id ->
            launchWebAppId = id
            launchWebAppToken++
        }
        if (runCatching { intent?.getBooleanExtra(DownloadNotificationManager.EXTRA_OPEN_DOWNLOADS, false) == true }.getOrDefault(false)) {
            openDownloadsToken++
        }

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            BreezeBrowserApp(
                windowSizeClass = windowSizeClass,
                initialExternalUrl = externalUrl,
                launchWebAppId = launchWebAppId,
                launchWebAppToken = launchWebAppToken,
                openDownloadsToken = openDownloadsToken,
                volumeScrollToken = volumeScrollToken,
                volumeScrollDirection = volumeScrollDirection,
                onVolumeKeysScrollActiveChanged = { active -> volumeKeysScrollActive = active }
            )
        }
        window.decorView.post { BreezeSoundEffects.warmUp(this) }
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

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop.toFloat()
        val edgeMarginPx = 28f * resources.displayMetrics.density
        val screenWidth = resources.displayMetrics.widthPixels.toFloat()
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                tapDownX = ev.rawX
                tapDownY = ev.rawY
                tapDownTimeMs = ev.eventTime
                tapMoved = false
                tapEdgeCandidate = screenWidth > 0f && (ev.rawX <= edgeMarginPx || ev.rawX >= screenWidth - edgeMarginPx)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                tapMoved = true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!tapMoved && hypot(ev.rawX - tapDownX, ev.rawY - tapDownY) > touchSlop) {
                    tapMoved = true
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                tapMoved = true
                tapEdgeCandidate = true
            }
            MotionEvent.ACTION_UP -> {
                val durationMs = ev.eventTime - tapDownTimeMs
                if (!tapMoved && !tapEdgeCandidate && durationMs in 0L..340L) {
                    BreezeSoundEffects.play(this, BreezeSoundEvent.TAP)
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val appId = extractWebAppId(intent)
        if (appId != null) {
            launchWebAppId = appId
            launchWebAppToken++
        } else {
            externalUrl = extractUrl(intent)
        }
        if (runCatching { intent.getBooleanExtra(DownloadNotificationManager.EXTRA_OPEN_DOWNLOADS, false) }.getOrDefault(false)) {
            openDownloadsToken++
        }
    }

    private fun extractWebAppId(intent: Intent?): String? {
        if (intent == null) return null
        val isWebAppAction = intent.action == WebAppAndroidManager.ACTION_LAUNCH_WEBAPP
        val extraId = intent.getStringExtra(WebAppAndroidManager.EXTRA_WEBAPP_ID)?.trim()
        if (isWebAppAction && WebAppRules.isValidAppId(extraId)) return extraId
        return WebAppRules.extractAppIdFromDataUri(intent.dataString)?.takeIf(WebAppRules::isValidAppId)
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

/**
 * Transitions out of the Android 12+ system splash screen immediately once the first app frame is
 * ready. Pass [instant] = true when the Activity immediately renders [BreezeLaunchSplashOverlay]
 * on the matching background so the icon animation starts without any overlapping exit fade delay.
 */
internal fun installFastSplashExit(activity: ComponentActivity, instant: Boolean = false) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    try {
        activity.splashScreen.setOnExitAnimationListener { splashScreenView ->
            if (instant) {
                runCatching { splashScreenView.remove() }
                return@setOnExitAnimationListener
            }
            try {
                val interpolator = DecelerateInterpolator(1.4f)
                splashScreenView.iconView?.animate()
                    ?.scaleX(1.04f)
                    ?.scaleY(1.04f)
                    ?.setDuration(150L)
                    ?.setInterpolator(interpolator)
                    ?.start()
                splashScreenView.animate()
                    .alpha(0f)
                    .setDuration(150L)
                    .setInterpolator(interpolator)
                    .withEndAction {
                        runCatching { splashScreenView.remove() }
                    }
                    .start()
            } catch (_: Throwable) {
                runCatching { splashScreenView.remove() }
            }
        }
    } catch (_: Throwable) {
        // Ignore on custom OEM builds where SplashScreen hook throws.
    }
}
