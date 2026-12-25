package app.breeze.browser.ui.components

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat

/**
 * Dependency-free native device credential / biometric unlock helper.
 * Uses Android's built-in BiometricPrompt (API 28+) with PIN/pattern/password/fingerprint
 * and falls back to KeyguardManager.createConfirmDeviceCredentialIntent on API 26-27.
 */
object ProfileAuthHelper {

    fun findActivity(context: Context): Activity? {
        var cur: Context? = context
        while (cur is ContextWrapper) {
            if (cur is Activity) return cur
            cur = cur.baseContext
        }
        return null
    }

    fun isDeviceSecure(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return km.isDeviceSecure
    }

    fun authenticate(
        context: Context,
        title: String,
        subtitle: String,
        onLaunchLegacyIntent: (Intent) -> Unit,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isDeviceSecure(context)) {
            onError("No phone PIN, pattern, or fingerprint is set up on this device.")
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val activity = findActivity(context)
            if (activity == null) {
                onError("Unable to show unlock prompt.")
                return
            }
            try {
                val builder = BiometricPrompt.Builder(activity)
                    .setTitle(title)
                    .setSubtitle(subtitle)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    builder.setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                } else {
                    @Suppress("DEPRECATION")
                    builder.setDeviceCredentialAllowed(true)
                }

                val prompt = builder.build()
                val cancellation = CancellationSignal()
                val executor = ContextCompat.getMainExecutor(activity)
                prompt.authenticate(
                    cancellation,
                    executor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                            onSuccess()
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                            val msg = errString?.toString().orEmpty()
                            if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED &&
                                errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                            ) {
                                onError(msg.ifBlank { "Authentication failed" })
                            }
                        }

                        override fun onAuthenticationFailed() {
                            // System prompt stays open and lets user retry.
                        }
                    }
                )
            } catch (e: Exception) {
                // Fallback to Keyguard intent if BiometricPrompt fails on a specific OEM build
                launchKeyguardConfirm(context, title, subtitle, onLaunchLegacyIntent, onError)
            }
        } else {
            launchKeyguardConfirm(context, title, subtitle, onLaunchLegacyIntent, onError)
        }
    }

    @Suppress("DEPRECATION")
    private fun launchKeyguardConfirm(
        context: Context,
        title: String,
        subtitle: String,
        onLaunchLegacyIntent: (Intent) -> Unit,
        onError: (String) -> Unit
    ) {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val intent = km?.createConfirmDeviceCredentialIntent(title, subtitle)
        if (intent != null) {
            onLaunchLegacyIntent(intent)
        } else {
            onError("Device credential prompt is unavailable.")
        }
    }
}
