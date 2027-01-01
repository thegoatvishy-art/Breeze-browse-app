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
 * Uses Android's built-in BiometricPrompt (API 29+) with PIN/pattern/password/fingerprint
 * and falls back to KeyguardManager.createConfirmDeviceCredentialIntent on API 26-28.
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

    private fun resolveKeyguardManager(context: Context): KeyguardManager? {
        val candidates = listOfNotNull(
            findActivity(context),
            context,
            context.applicationContext
        )
        for (c in candidates) {
            val km = try {
                c.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            } catch (_: Throwable) {
                null
            }
            if (km != null) return km
        }
        return null
    }

    fun isDeviceSecure(context: Context): Boolean {
        val km = resolveKeyguardManager(context)
        if (km != null) {
            try {
                if (km.isDeviceSecure) return true
            } catch (_: Throwable) {
            }
            try {
                if (km.isKeyguardSecure) return true
            } catch (_: Throwable) {
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val bm = try {
                (findActivity(context) ?: context.applicationContext ?: context)
                    .getSystemService(Context.BIOMETRIC_SERVICE) as? BiometricManager
            } catch (_: Throwable) {
                null
            }
            if (bm != null) {
                try {
                    val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        bm.canAuthenticate(
                            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                                BiometricManager.Authenticators.DEVICE_CREDENTIAL
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        bm.canAuthenticate()
                    }
                    if (result == BiometricManager.BIOMETRIC_SUCCESS) return true
                } catch (_: Throwable) {
                }
            }
        }
        return false
    }

    fun authenticate(
        context: Context,
        title: String,
        subtitle: String,
        onLaunchLegacyIntent: (Intent) -> Unit,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val secureDetected = isDeviceSecure(context)
        if (!secureDetected) {
            // Double-check whether a Keyguard confirmation intent is actually available on quirky OEM ROMs
            val km = resolveKeyguardManager(context)
            @Suppress("DEPRECATION")
            val probeIntent = try {
                km?.createConfirmDeviceCredentialIntent(title, subtitle)
            } catch (_: Throwable) {
                null
            }
            if (probeIntent != null) {
                onLaunchLegacyIntent(probeIntent)
                return
            }
            onError("No phone PIN, pattern, or fingerprint is set up on this device.")
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val activity = findActivity(context)
            if (activity == null) {
                launchKeyguardConfirm(context, title, subtitle, onLaunchLegacyIntent, onError)
                return
            }
            try {
                val builder = BiometricPrompt.Builder(activity)
                    .setTitle(title)
                    .setSubtitle(subtitle)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    builder.setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_WEAK or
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
                            if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS ||
                                errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT ||
                                errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_UNAVAILABLE
                            ) {
                                launchKeyguardConfirm(context, title, subtitle, onLaunchLegacyIntent, onError)
                                return
                            }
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
            } catch (_: Throwable) {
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
        val km = resolveKeyguardManager(context)
        val intent = try {
            km?.createConfirmDeviceCredentialIntent(title, subtitle)
        } catch (_: Throwable) {
            null
        }
        if (intent != null) {
            onLaunchLegacyIntent(intent)
        } else {
            onError("Device credential prompt is unavailable.")
        }
    }
}
