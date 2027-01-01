package app.breeze.browser.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.breeze.browser.browser.security.PasswordPinManager
import app.breeze.browser.browser.security.PasswordUnlockMethod
import app.breeze.browser.data.BrowserProfile
import app.breeze.browser.data.BrowserStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PasswordPinManagerAndStoreTest {

    @Test
    fun pinFormatValidation_enforcesFourToEightDigits() {
        assertFalse(PasswordPinManager.isValidPinFormat(""))
        assertFalse(PasswordPinManager.isValidPinFormat("123"))
        assertFalse(PasswordPinManager.isValidPinFormat("123456789"))
        assertFalse(PasswordPinManager.isValidPinFormat("12a4"))
        assertFalse(PasswordPinManager.isValidPinFormat("12 4"))
        assertTrue(PasswordPinManager.isValidPinFormat("1234"))
        assertTrue(PasswordPinManager.isValidPinFormat("908172"))
        assertTrue(PasswordPinManager.isValidPinFormat("10293847"))
    }

    @Test
    fun pinHashing_usesRandomSaltAndVerifiesCorrectly() {
        val hashA = PasswordPinManager.hashPin("4829", iterations = 2_000)
        val hashB = PasswordPinManager.hashPin("4829", iterations = 2_000)
        assertNotEquals("Salted hashes must differ for the same PIN", hashA, hashB)
        assertTrue(PasswordPinManager.verifyPinHash("4829", hashA))
        assertTrue(PasswordPinManager.verifyPinHash("4829", hashB))
        assertFalse(PasswordPinManager.verifyPinHash("4828", hashA))
        assertFalse(PasswordPinManager.verifyPinHash("4829", "invalid-record"))
        assertFalse(PasswordPinManager.verifyPinHash("4829", "v1:999:AAAA:BBBB"))
    }

    @Test
    fun weakPinHint_detectsRepeatedAndSequentialDigits() {
        assertTrue(PasswordPinManager.isWeakCommonPin("0000"))
        assertTrue(PasswordPinManager.isWeakCommonPin("1234"))
        assertTrue(PasswordPinManager.isWeakCommonPin("987654"))
        assertFalse(PasswordPinManager.isWeakCommonPin("4829"))
        assertFalse(PasswordPinManager.isWeakCommonPin("739205"))
    }

    @Test
    fun store_customPinPersistsPerProfileAndExcludesFromBackup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = BrowserStore(context)
        store.switchProfile(BrowserProfile.PERSONAL)

        assertEquals(PasswordUnlockMethod.NONE, store.loadPasswordUnlockMethod())
        assertFalse(store.hasCustomPasswordPin())

        // Cannot select CUSTOM_PIN without creating a PIN first.
        store.savePasswordUnlockMethod(PasswordUnlockMethod.CUSTOM_PIN)
        assertEquals(PasswordUnlockMethod.NONE, store.loadPasswordUnlockMethod())

        assertTrue(store.setCustomPasswordPin("572941", iterations = 2_000))
        assertEquals(PasswordUnlockMethod.CUSTOM_PIN, store.loadPasswordUnlockMethod())
        assertTrue(store.hasCustomPasswordPin())
        assertEquals(6, store.loadCustomPasswordPinLength())
        assertTrue(store.verifyCustomPasswordPin("572941", nowMs = 1_000L).success)

        // Backup JSON must never include the custom PIN hash or raw digits.
        val backupJson = store.exportBackupJson(app.breeze.browser.data.BackupCategory.entries.toSet())
        assertFalse(backupJson.contains("572941"))
        assertFalse(backupJson.contains("password_vault_pin_hash"))

        // Switching to another profile must keep unlock method and PIN isolated.
        store.switchProfile(BrowserProfile.WORK)
        assertEquals(PasswordUnlockMethod.NONE, store.loadPasswordUnlockMethod())
        assertFalse(store.hasCustomPasswordPin())

        store.savePasswordUnlockMethod(PasswordUnlockMethod.DEVICE_AUTH)
        assertEquals(PasswordUnlockMethod.DEVICE_AUTH, store.loadPasswordUnlockMethod())

        // Personal still keeps its custom PIN.
        store.switchProfile(BrowserProfile.PERSONAL)
        assertEquals(PasswordUnlockMethod.CUSTOM_PIN, store.loadPasswordUnlockMethod())
        assertTrue(store.hasCustomPasswordPin())
    }

    @Test
    fun store_lockoutTriggersAfterFiveWrongAttemptsAndResetsOnSuccess() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = BrowserStore(context)
        store.switchProfile(BrowserProfile.STUDY)
        assertTrue(store.setCustomPasswordPin("8314", iterations = 2_000))

        val baseTime = 1_000_000L
        repeat(4) { idx ->
            val res = store.verifyCustomPasswordPin("0000", nowMs = baseTime + idx * 100L)
            assertFalse(res.success)
            assertEquals(0L, res.lockoutRemainingMs)
            assertEquals(4 - idx, res.remainingAttemptsBeforeLockout)
        }

        // 5th failure activates 30-second cooldown.
        val fifth = store.verifyCustomPasswordPin("0000", nowMs = baseTime + 500L)
        assertFalse(fifth.success)
        assertEquals(30_000L, fifth.lockoutRemainingMs)

        // Even the correct PIN is blocked during cooldown.
        val blocked = store.verifyCustomPasswordPin("8314", nowMs = baseTime + 5_000L)
        assertFalse(blocked.success)
        assertTrue(blocked.lockoutRemainingMs > 0L)

        // After cooldown expires, correct PIN unlocks and clears failure counters.
        val unlocked = store.verifyCustomPasswordPin("8314", nowMs = baseTime + 31_000L)
        assertTrue(unlocked.success)
        assertEquals(0L, store.getPasswordPinLockoutRemainingMs(baseTime + 31_000L))
    }
}
