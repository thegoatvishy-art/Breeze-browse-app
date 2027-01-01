package app.breeze.browser.browser.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Arrays
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

enum class PasswordUnlockMethod(val label: String) {
    NONE("Not set"),
    CUSTOM_PIN("Custom browser PIN"),
    DEVICE_AUTH("Phone authentication")
}

data class PinVerificationResult(
    val success: Boolean,
    val failedAttempts: Int = 0,
    val remainingAttemptsBeforeLockout: Int = PasswordPinManager.FIRST_LOCKOUT_ATTEMPTS,
    val lockoutRemainingMs: Long = 0L,
    val errorMessage: String? = null
)

/**
 * Pure Kotlin custom browser PIN hashing, constant-time verification, and brute-force
 * lockout policy. Uses PBKDF2WithHmacSHA256 with a random 16-byte salt per PIN.
 * Never stores or logs plaintext PINs.
 */
object PasswordPinManager {
    const val MIN_PIN_LENGTH = 4
    const val MAX_PIN_LENGTH = 8
    const val DEFAULT_ITERATIONS = 120_000
    const val MIN_ALLOWED_ITERATIONS = 1_000
    const val MAX_ALLOWED_ITERATIONS = 1_000_000
    const val FIRST_LOCKOUT_ATTEMPTS = 5
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256
    private const val FORMAT_PREFIX = "v1"
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"

    fun isValidPinFormat(pin: String): Boolean {
        if (pin.length !in MIN_PIN_LENGTH..MAX_PIN_LENGTH) return false
        return pin.all { it in '0'..'9' }
    }

    fun isWeakCommonPin(pin: String): Boolean {
        if (pin.length < MIN_PIN_LENGTH) return true
        if (pin.all { it == pin.first() }) return true
        val ascending = pin.zipWithNext().all { (a, b) -> b - a == 1 }
        val descending = pin.zipWithNext().all { (a, b) -> a - b == 1 }
        return ascending || descending
    }

    fun hashPin(
        pin: String,
        iterations: Int = DEFAULT_ITERATIONS,
        random: SecureRandom = SecureRandom()
    ): String {
        require(isValidPinFormat(pin)) {
            "PIN must be $MIN_PIN_LENGTH to $MAX_PIN_LENGTH digits."
        }
        val safeIterations = iterations.coerceIn(MIN_ALLOWED_ITERATIONS, MAX_ALLOWED_ITERATIONS)
        val salt = ByteArray(SALT_BYTES)
        random.nextBytes(salt)
        val derived = deriveKey(pin, salt, safeIterations)
        val encoder = Base64.getEncoder()
        return try {
            "$FORMAT_PREFIX:$safeIterations:${encoder.encodeToString(salt)}:${encoder.encodeToString(derived)}"
        } finally {
            Arrays.fill(derived, 0.toByte())
        }
    }

    fun verifyPinHash(pin: String, storedRecord: String): Boolean {
        if (!isValidPinFormat(pin) || storedRecord.isBlank()) return false
        val parts = storedRecord.split(':')
        if (parts.size != 4 || parts[0] != FORMAT_PREFIX) return false
        val iterations = parts[1].toIntOrNull() ?: return false
        if (iterations !in MIN_ALLOWED_ITERATIONS..MAX_ALLOWED_ITERATIONS) return false

        val decoder = Base64.getDecoder()
        val salt = try {
            decoder.decode(parts[2])
        } catch (_: IllegalArgumentException) {
            return false
        }
        val expectedHash = try {
            decoder.decode(parts[3])
        } catch (_: IllegalArgumentException) {
            return false
        }
        if (salt.size < 8 || expectedHash.isEmpty()) return false

        val candidate = try {
            deriveKey(pin, salt, iterations, expectedHash.size * 8)
        } catch (_: Exception) {
            return false
        }
        return try {
            MessageDigest.isEqual(candidate, expectedHash)
        } finally {
            Arrays.fill(candidate, 0.toByte())
            Arrays.fill(expectedHash, 0.toByte())
        }
    }

    fun computeLockoutDurationMs(failedAttempts: Int): Long = when {
        failedAttempts >= 10 -> 300_000L // 5 min
        failedAttempts >= 8 -> 120_000L  // 2 min
        failedAttempts >= FIRST_LOCKOUT_ATTEMPTS -> 30_000L // 30 sec
        else -> 0L
    }

    fun remainingAttemptsBeforeLockout(failedAttempts: Int): Int {
        val nextThreshold = when {
            failedAttempts < FIRST_LOCKOUT_ATTEMPTS -> FIRST_LOCKOUT_ATTEMPTS
            failedAttempts < 8 -> 8
            failedAttempts < 10 -> 10
            else -> return 0
        }
        return (nextThreshold - failedAttempts).coerceAtLeast(0)
    }

    fun formatLockoutCountdown(remainingMs: Long): String {
        val totalSec = ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
        val minutes = totalSec / 60L
        val seconds = totalSec % 60L
        return if (minutes > 0L) {
            if (seconds > 0L) "${minutes}m ${seconds}s" else "${minutes}m"
        } else {
            "${seconds}s"
        }
    }

    private fun deriveKey(
        pin: String,
        salt: ByteArray,
        iterations: Int,
        keyBits: Int = KEY_BITS
    ): ByteArray {
        val chars = pin.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, keyBits)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            Arrays.fill(chars, '\u0000')
        }
    }
}
