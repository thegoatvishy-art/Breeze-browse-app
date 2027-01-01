package app.breeze.browser.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.breeze.browser.browser.security.PasswordSecurityHelper
import app.breeze.browser.data.BrowserStore
import app.breeze.browser.data.ExtraSettingsState
import app.breeze.browser.data.SavedCredential
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PasswordManagerCsvAndSettingsTest {

    @Test
    fun csvExportAndImportRoundTripsSpecialCharactersAndLeadingSymbols() {
        val original = listOf(
            SavedCredential("1", "github.com", "alice@example.com", "P@ss,word\"123", 100L),
            SavedCredential("2", "bank.example.org", "bob", "+=-@SecretPass99!", 200L)
        )

        val csv = PasswordSecurityHelper.buildCredentialExportCsv(original)
        var nextId = 0
        val parsed = PasswordSecurityHelper.parseCredentialImportCsv(
            rawCsv = "\uFEFF$csv",
            idGenerator = { "imp_${nextId++}" },
            nowMs = 500L
        )

        assertNull(parsed.errorMessage)
        assertEquals(0, parsed.skippedRows)
        assertEquals(2, parsed.credentials.size)
        assertEquals("github.com", parsed.credentials[0].host)
        assertEquals("alice@example.com", parsed.credentials[0].username)
        assertEquals("P@ss,word\"123", parsed.credentials[0].password)
        assertEquals("bank.example.org", parsed.credentials[1].host)
        assertEquals("bob", parsed.credentials[1].username)
        assertEquals("+=-@SecretPass99!", parsed.credentials[1].password)
    }

    @Test
    fun csvImportHandlesAlternateHeadersSkipsMalformedAndRejectsMissingColumns() {
        val firefoxLike = """
            "site","login","password"
            "https://mail.example.com/signin","user@example.com","StrongPass#1"
            "","nohost@example.com","ShouldSkip"
            "https://example.net","empty@example.net",""
        """.trimIndent()

        var nextId = 0
        val res = PasswordSecurityHelper.parseCredentialImportCsv(
            rawCsv = firefoxLike,
            idGenerator = { "ff_${nextId++}" }
        )
        assertNull(res.errorMessage)
        assertEquals(1, res.credentials.size)
        assertEquals(2, res.skippedRows)
        assertEquals("mail.example.com", res.credentials[0].host)
        assertEquals("user@example.com", res.credentials[0].username)

        val bad = PasswordSecurityHelper.parseCredentialImportCsv(
            rawCsv = "foo,bar\n1,2",
            idGenerator = { "bad" }
        )
        assertTrue(bad.credentials.isEmpty())
        assertNotNull(bad.errorMessage)
    }

    @Test
    fun browserStorePersistsAutofillBiometricAndSuggestionToggles() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = BrowserStore(context)

        val defaults = store.loadExtraSettings()
        assertTrue(defaults.autofillEnabled)
        assertTrue(defaults.autofillRequireBiometric)
        assertTrue(defaults.autofillSuggestionsEnabled)

        val updated = ExtraSettingsState(
            autofillEnabled = true,
            autofillRequireBiometric = false,
            autofillSuggestionsEnabled = false
        )
        store.saveExtraSettings(updated)

        val reloaded = BrowserStore(context).loadExtraSettings()
        assertTrue(reloaded.autofillEnabled)
        assertFalse(reloaded.autofillRequireBiometric)
        assertFalse(reloaded.autofillSuggestionsEnabled)
    }
}
