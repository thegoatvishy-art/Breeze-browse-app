package app.breeze.browser.browser.security

import app.breeze.browser.data.SavedCredential
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class PasswordVaultSecurityTest {

    private class JvmAesGcmVaultCrypto(
        var failEncrypt: Boolean = false,
        var invalidated: Boolean = false
    ) : VaultCrypto {
        private var key: SecretKey = generateKey()
        private val rng = SecureRandom()

        private fun generateKey(): SecretKey {
            val kg = KeyGenerator.getInstance("AES")
            kg.init(256)
            return kg.generateKey()
        }

        override fun encrypt(plaintext: String): String {
            if (invalidated) throw VaultInvalidatedException("Key invalidated")
            if (failEncrypt) throw IllegalStateException("Simulated encryption failure")
            val iv = ByteArray(12).also { rng.nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
            val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val enc = Base64.getEncoder()
            return "v2:${enc.encodeToString(iv)}:${enc.encodeToString(ct)}"
        }

        override fun decrypt(payload: String): String {
            if (invalidated) throw VaultInvalidatedException("Key invalidated")
            val body = payload.removePrefix("v2:")
            val sep = body.indexOf(':')
            require(sep > 0) { "Malformed payload" }
            val dec = Base64.getDecoder()
            val iv = dec.decode(body.substring(0, sep))
            val ct = dec.decode(body.substring(sep + 1))
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            return String(cipher.doFinal(ct), Charsets.UTF_8)
        }

        override fun recreateKey(): Boolean {
            key = generateKey()
            invalidated = false
            return true
        }

        override fun deleteKey(): Boolean = true
    }

    @Test
    fun encryptedVaultRoundTripHidesPlaintextAndDetectsTampering() {
        val crypto = JvmAesGcmVaultCrypto()
        val creds = listOf(
            SavedCredential("c1", "accounts.example.com", "alice@example.com", "S3cur3#Pass99", 1000L),
            SavedCredential("c2", "bank.example.org", "alice_bank", "An0th3r!Secret", 2000L)
        )

        var storedCipher: String? = null
        val status = CredentialVaultCodec.saveEncrypted(
            items = creds,
            crypto = crypto,
            writeEncrypted = { storedCipher = it; true },
            readBackEncrypted = { storedCipher }
        )
        assertEquals(VaultStatus.ENCRYPTED, status)
        assertNotNull(storedCipher)

        // Ensure ciphertext contains no plaintext credentials
        val cipherText = storedCipher!!
        assertTrue(cipherText.startsWith("v2:"))
        assertFalse(cipherText.contains("S3cur3#Pass99"))
        assertFalse(cipherText.contains("alice@example.com"))
        assertFalse(cipherText.contains("accounts.example.com"))

        // Second encryption produces different IV/ciphertext
        var secondCipher: String? = null
        CredentialVaultCodec.saveEncrypted(creds, crypto, { secondCipher = it; true }, { secondCipher })
        assertNotEquals(cipherText, secondCipher)

        // Load decrypts back identically
        val loaded = CredentialVaultCodec.loadAndMigrate(
            encryptedRaw = cipherText,
            legacyPlaintextRaw = null,
            crypto = crypto,
            writeEncrypted = { true },
            readBackEncrypted = { cipherText },
            removeLegacy = { true }
        )
        assertEquals(VaultStatus.ENCRYPTED, loaded.status)
        assertEquals(creds, loaded.credentials)

        // Tampered payload fails AEAD authentication cleanly without wiping data
        val tampered = cipherText.dropLast(4) + "AAAA"
        val failedLoad = CredentialVaultCodec.loadAndMigrate(
            encryptedRaw = tampered,
            legacyPlaintextRaw = null,
            crypto = crypto,
            writeEncrypted = { true },
            readBackEncrypted = { tampered },
            removeLegacy = { true }
        )
        assertEquals(VaultStatus.MIGRATION_FAILED, failedLoad.status)
        assertTrue(failedLoad.credentials.isEmpty())
    }

    @Test
    fun safeMigrationEncryptsVerifiesAndRemovesLegacyOnlyAfterSuccess() {
        val crypto = JvmAesGcmVaultCrypto()
        val legacyCreds = listOf(
            SavedCredential("c1", "portal.example.com", "user1", "OldPlainPass!1", 1234L)
        )
        val legacyJson = CredentialVaultCodec.encodeJson(legacyCreds)

        var encryptedSlot: String? = null
        var legacySlot: String? = legacyJson
        var legacyRemoved = false

        val res = CredentialVaultCodec.loadAndMigrate(
            encryptedRaw = encryptedSlot,
            legacyPlaintextRaw = legacySlot,
            crypto = crypto,
            writeEncrypted = { encryptedSlot = it; true },
            readBackEncrypted = { encryptedSlot },
            removeLegacy = { legacySlot = null; legacyRemoved = true; true }
        )

        assertEquals(VaultStatus.ENCRYPTED, res.status)
        assertEquals(legacyCreds, res.credentials)
        assertTrue(legacyRemoved)
        assertNull(legacySlot)
        assertNotNull(encryptedSlot)
        assertFalse(encryptedSlot!!.contains("OldPlainPass!1"))
    }

    @Test
    fun safeMigrationPreservesLegacyWhenWriteOrVerifyOrEncryptionFails() {
        val legacyCreds = listOf(
            SavedCredential("c1", "portal.example.com", "user1", "PreserveMe#42", 1234L)
        )
        val legacyJson = CredentialVaultCodec.encodeJson(legacyCreds)

        // Case 1: Write fails
        var legacyRemovedOnWriteFail = false
        val crypto1 = JvmAesGcmVaultCrypto()
        val resWriteFail = CredentialVaultCodec.loadAndMigrate(
            encryptedRaw = null,
            legacyPlaintextRaw = legacyJson,
            crypto = crypto1,
            writeEncrypted = { false },
            readBackEncrypted = { null },
            removeLegacy = { legacyRemovedOnWriteFail = true; true }
        )
        assertEquals(VaultStatus.MIGRATION_FAILED, resWriteFail.status)
        assertTrue(resWriteFail.legacyPreserved)
        assertFalse(legacyRemovedOnWriteFail)
        assertEquals(legacyCreds, resWriteFail.credentials)

        // Case 2: Encryption fails
        var legacyRemovedOnEncryptFail = false
        val crypto2 = JvmAesGcmVaultCrypto(failEncrypt = true)
        val resEncryptFail = CredentialVaultCodec.loadAndMigrate(
            encryptedRaw = null,
            legacyPlaintextRaw = legacyJson,
            crypto = crypto2,
            writeEncrypted = { true },
            readBackEncrypted = { null },
            removeLegacy = { legacyRemovedOnEncryptFail = true; true }
        )
        assertEquals(VaultStatus.MIGRATION_FAILED, resEncryptFail.status)
        assertTrue(resEncryptFail.legacyPreserved)
        assertFalse(legacyRemovedOnEncryptFail)
        assertEquals(legacyCreds, resEncryptFail.credentials)
    }

    @Test
    fun keystoreInvalidationSurfacesStatusAndRecoversCleanly() {
        val crypto = JvmAesGcmVaultCrypto()
        val creds = listOf(SavedCredential("c1", "app.example.com", "me", "Pass#123456", 55L))
        var encryptedSlot: String? = null
        CredentialVaultCodec.saveEncrypted(creds, crypto, { encryptedSlot = it; true }, { encryptedSlot })

        // Simulate OS lock-screen reset invalidating Keystore key
        crypto.invalidated = true
        val invLoad = CredentialVaultCodec.loadAndMigrate(
            encryptedRaw = encryptedSlot,
            legacyPlaintextRaw = null,
            crypto = crypto,
            writeEncrypted = { true },
            readBackEncrypted = { encryptedSlot },
            removeLegacy = { true }
        )
        assertEquals(VaultStatus.KEY_INVALIDATED, invLoad.status)
        assertTrue(invLoad.credentials.isEmpty())
        assertNotNull(invLoad.errorMessage)

        // Recreating key restores ability to encrypt new logins
        assertTrue(crypto.recreateKey())
        val saveAfterReset = CredentialVaultCodec.saveEncrypted(creds, crypto, { encryptedSlot = it; true }, { encryptedSlot })
        assertEquals(VaultStatus.ENCRYPTED, saveAfterReset)
    }

    @Test
    fun strictOriginMatchingEnforcesHttpsAndExactNormalizedHost() {
        // Exact HTTPS matches (with www. canonicalization)
        assertTrue(PasswordSecurityHelper.isStrictOriginMatch("accounts.example.com", "https://accounts.example.com/login"))
        assertTrue(PasswordSecurityHelper.isStrictOriginMatch("www.example.com", "https://example.com/signin"))
        assertTrue(PasswordSecurityHelper.isStrictOriginMatch("https://example.com:8443", "https://example.com:8443/auth"))

        // Reject HTTP, unsafe schemes, unrelated domains, suffix tricks, subdomains, wrong port
        assertFalse(PasswordSecurityHelper.isStrictOriginMatch("accounts.example.com", "http://accounts.example.com/login"))
        assertFalse(PasswordSecurityHelper.isStrictOriginMatch("example.com", "https://evil.com/login"))
        assertFalse(PasswordSecurityHelper.isStrictOriginMatch("example.com", "https://notexample.com/login"))
        assertFalse(PasswordSecurityHelper.isStrictOriginMatch("example.com", "https://evil.example.com/login"))
        assertFalse(PasswordSecurityHelper.isStrictOriginMatch("accounts.example.com", "https://example.com/login"))
        assertFalse(PasswordSecurityHelper.isStrictOriginMatch("example.com:8443", "https://example.com/login"))
        assertFalse(PasswordSecurityHelper.isStrictOriginMatch("example.com", "javascript:alert(1)"))
        assertFalse(PasswordSecurityHelper.isStrictOriginMatch("", "https://example.com/login"))
        assertFalse(PasswordSecurityHelper.isStrictOriginMatch("example.com", ""))
    }

    @Test
    fun passwordGeneratorReuseDetectionAndExportWorkAccurately() {
        val generated = PasswordSecurityHelper.generateStrongPassword(length = 18, includeSymbols = true)
        assertEquals(18, generated.length)
        assertTrue(generated.any { it.isUpperCase() })
        assertTrue(generated.any { it.isLowerCase() })
        assertTrue(generated.any { it.isDigit() })
        assertTrue(generated.any { !it.isLetterOrDigit() })
        assertEquals(PasswordStrength.STRONG, PasswordSecurityHelper.assessPasswordStrength(generated))
        assertEquals(PasswordStrength.WEAK, PasswordSecurityHelper.assessPasswordStrength("12345"))

        val list = listOf(
            SavedCredential("1", "a.example", "u1", "Shared#Pass123", 1L),
            SavedCredential("2", "b.example", "u2", "Shared#Pass123", 2L),
            SavedCredential("3", "c.example", "u3", generated, 3L)
        )
        val reused = PasswordSecurityHelper.findReusedCredentialIds(list)
        assertEquals(2, reused["1"])
        assertEquals(2, reused["2"])
        assertFalse(reused.containsKey("3"))

        val exportJson = PasswordSecurityHelper.buildCredentialExportJson(list, 9999L)
        assertTrue(exportJson.contains("breeze_passwords_export_v1"))
        assertTrue(exportJson.contains("Unencrypted export"))
        assertTrue(exportJson.contains("a.example"))
    }

    @Test
    fun upsertOrDetectDuplicate_preventsDuplicatesUpdatesChangedAndFlagsAlreadySaved() {
        val genIds = sequenceOf("c1", "c2", "c3").iterator()
        val first = PasswordSecurityHelper.upsertOrDetectDuplicate(
            credentials = emptyList(),
            hostOrUrl = "https://www.github.com/login",
            rawUsername = " octocat ",
            password = "Initial#Password1",
            idGenerator = { genIds.next() },
            nowMs = 100L
        )
        assertEquals(CredentialUpsertOutcome.ADDED, first.outcome)
        assertEquals("github.com", first.host)
        assertEquals("octocat", first.username)
        assertEquals(1, first.updatedList.size)

        // Exact same credential with www/uppercase host & whitespace around username -> ALREADY_SAVED, no duplicate
        val duplicate = PasswordSecurityHelper.upsertOrDetectDuplicate(
            credentials = first.updatedList,
            hostOrUrl = "HTTPS://WWW.GITHUB.COM",
            rawUsername = "octocat",
            password = "Initial#Password1",
            idGenerator = { genIds.next() },
            nowMs = 200L
        )
        assertEquals(CredentialUpsertOutcome.ALREADY_SAVED, duplicate.outcome)
        assertEquals(1, duplicate.updatedList.size)

        // Same host & username with changed password -> UPDATED in place, count remains 1
        val updated = PasswordSecurityHelper.upsertOrDetectDuplicate(
            credentials = first.updatedList,
            hostOrUrl = "github.com",
            rawUsername = "octocat",
            password = "New#Password2",
            idGenerator = { genIds.next() },
            nowMs = 300L
        )
        assertEquals(CredentialUpsertOutcome.UPDATED, updated.outcome)
        assertEquals(1, updated.updatedList.size)
        assertEquals("New#Password2", updated.updatedList.first().password)
        assertEquals(300L, updated.updatedList.first().updatedAtMs)
    }

    @Test
    fun findMatchingCredentials_deduplicatesAndEnforcesHttpsOrigin() {
        val creds = listOf(
            SavedCredential("1", "github.com", "alice", "p1", 10L),
            SavedCredential("2", "www.github.com", "alice", "p1", 20L),
            SavedCredential("3", "github.com", "bob", "p2", 30L),
            SavedCredential("4", "evil.com", "mallory", "p3", 40L)
        )
        val httpsMatches = PasswordSecurityHelper.findMatchingCredentials(creds, "https://github.com/login")
        assertEquals(2, httpsMatches.size)
        assertEquals(listOf("alice", "bob"), httpsMatches.map { it.username })

        val httpMatches = PasswordSecurityHelper.findMatchingCredentials(creds, "http://github.com/login")
        assertTrue(httpMatches.isEmpty())
    }

    @Test
    fun computeAutofillPlacement_flipsAboveNearBottomAndClampsWithinBounds() {
        val belowResult = PasswordSecurityHelper.computeAutofillPlacement(
            containerWidthPx = 1080,
            containerHeightPx = 1600,
            popupWidthPx = 420,
            popupHeightPx = 180,
            anchor = AutofillAnchorRect(leftRatio = 0.1f, topRatio = 0.2f, rightRatio = 0.9f, bottomRatio = 0.24f),
            topClearancePx = 16,
            bottomClearancePx = 16,
            edgeMarginPx = 20,
            gapPx = 12
        )
        assertFalse(belowResult.placedAboveField)
        assertEquals(108, belowResult.xPx)
        assertEquals((0.24f * 1600).toInt() + 12, belowResult.yPx)

        // Field near bottom above IME should flip popup neatly above field
        val aboveResult = PasswordSecurityHelper.computeAutofillPlacement(
            containerWidthPx = 1080,
            containerHeightPx = 1200,
            popupWidthPx = 420,
            popupHeightPx = 200,
            anchor = AutofillAnchorRect(leftRatio = 0.85f, topRatio = 0.86f, rightRatio = 0.98f, bottomRatio = 0.92f),
            topClearancePx = 16,
            bottomClearancePx = 20,
            edgeMarginPx = 20,
            gapPx = 12
        )
        assertTrue(aboveResult.placedAboveField)
        assertTrue(aboveResult.xPx <= 1080 - 420 - 20)
        assertTrue(aboveResult.yPx < (0.86f * 1200).toInt())
    }

    @Test
    fun shouldReappearAfterEdit_requiresPreviouslyAutofilledAndSafeContext() {
        assertTrue(
            PasswordSecurityHelper.shouldReappearAfterEdit(
                hasPreviouslyAutofilledInTab = true,
                isHttpsActivePage = true,
                isIncognito = false,
                autofillEnabled = true,
                hasMatchingCredentials = true
            )
        )
        assertFalse(
            PasswordSecurityHelper.shouldReappearAfterEdit(
                hasPreviouslyAutofilledInTab = false,
                isHttpsActivePage = true,
                isIncognito = false,
                autofillEnabled = true,
                hasMatchingCredentials = true
            )
        )
        assertFalse(
            PasswordSecurityHelper.shouldReappearAfterEdit(
                hasPreviouslyAutofilledInTab = true,
                isHttpsActivePage = true,
                isIncognito = true,
                autofillEnabled = true,
                hasMatchingCredentials = true
            )
        )
        assertFalse(
            PasswordSecurityHelper.shouldReappearAfterEdit(
                hasPreviouslyAutofilledInTab = true,
                isHttpsActivePage = false,
                isIncognito = false,
                autofillEnabled = true,
                hasMatchingCredentials = true
            )
        )
    }
}

