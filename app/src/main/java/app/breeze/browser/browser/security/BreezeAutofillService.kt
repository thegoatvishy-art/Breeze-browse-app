package app.breeze.browser.browser.security

import android.app.assist.AssistStructure
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.CancellationSignal
import android.provider.Settings
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveRequest
import android.text.InputType
import android.view.View
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import app.breeze.browser.data.BrowserStore
import app.breeze.browser.ui.components.ProfileAuthHelper

/**
 * Android Autofill Service backed by Breeze's encrypted credential vault.
 * Only serves credentials for strict HTTPS webDomain matches when autofill and suggestions are enabled.
 * Never logs usernames, passwords, or domains.
 */
class BreezeAutofillService : AutofillService() {

    override fun onFillRequest(
        request: FillRequest,
        cancellationSignal: CancellationSignal,
        callback: FillCallback
    ) {
        if (cancellationSignal.isCanceled) {
            callback.onSuccess(null)
            return
        }
        val store = BrowserStore(applicationContext)
        val extra = store.loadExtraSettings()
        if (!extra.autofillEnabled || !extra.autofillSuggestionsEnabled) {
            callback.onSuccess(null)
            return
        }
        // Respect verification requirement by avoiding silent plaintext system fills when device lock or browser PIN is configured.
        if (extra.autofillRequireBiometric &&
            (ProfileAuthHelper.isDeviceSecure(applicationContext) || store.hasCustomPasswordPin())
        ) {
            callback.onSuccess(null)
            return
        }

        val structure = request.fillContexts.lastOrNull()?.structure ?: run {
            callback.onSuccess(null)
            return
        }
        val parsed = extractLoginFields(structure) ?: run {
            callback.onSuccess(null)
            return
        }
        val vault = store.loadCredentialsWithStatus()
        if (vault.status == VaultStatus.KEY_INVALIDATED ||
            vault.status == VaultStatus.MIGRATION_FAILED ||
            vault.credentials.isEmpty()
        ) {
            callback.onSuccess(null)
            return
        }

        val matches = PasswordSecurityHelper.findMatchingCredentials(
            credentials = vault.credentials,
            activePageUrl = "https://${parsed.webDomain}"
        )
        if (matches.isEmpty()) {
            callback.onSuccess(null)
            return
        }

        val responseBuilder = FillResponse.Builder()
        var added = 0
        for (cred in matches.take(5)) {
            val presentation = RemoteViews(packageName, android.R.layout.simple_list_item_1).apply {
                setTextViewText(android.R.id.text1, cred.username.ifBlank { cred.host })
            }
            val datasetBuilder = Dataset.Builder(presentation)
            var hasField = false
            parsed.usernameId?.let { id ->
                datasetBuilder.setValue(id, AutofillValue.forText(cred.username))
                hasField = true
            }
            parsed.passwordId?.let { id ->
                datasetBuilder.setValue(id, AutofillValue.forText(cred.password))
                hasField = true
            }
            if (hasField) {
                responseBuilder.addDataset(datasetBuilder.build())
                added++
            }
        }
        callback.onSuccess(if (added > 0) responseBuilder.build() else null)
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        callback.onSuccess()
    }

    private data class ParsedLoginFields(
        val webDomain: String,
        val usernameId: AutofillId?,
        val passwordId: AutofillId?
    )

    private fun extractLoginFields(structure: AssistStructure): ParsedLoginFields? {
        var webDomain: String? = null
        var usernameId: AutofillId? = null
        var passwordId: AutofillId? = null

        fun visit(node: AssistStructure.ViewNode) {
            val nodeDomain = node.webDomain?.trim().orEmpty()
            if (webDomain.isNullOrEmpty() && nodeDomain.isNotEmpty()) {
                webDomain = nodeDomain
            }
            val hints = node.autofillHints.orEmpty()
            val inputType = node.inputType
            val variation = inputType and InputType.TYPE_MASK_VARIATION
            val isPasswordType =
                (inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT && (
                    variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                        variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                        variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    )
            val id = node.autofillId
            if (id != null) {
                if (passwordId == null && (isPasswordType || hints.any { it.equals(View.AUTOFILL_HINT_PASSWORD, ignoreCase = true) })) {
                    passwordId = id
                } else if (usernameId == null && hints.any {
                        it.equals(View.AUTOFILL_HINT_USERNAME, ignoreCase = true) ||
                            it.equals(View.AUTOFILL_HINT_EMAIL_ADDRESS, ignoreCase = true)
                    }
                ) {
                    usernameId = id
                }
            }
            for (i in 0 until node.childCount) {
                visit(node.getChildAt(i))
            }
        }

        for (i in 0 until structure.windowNodeCount) {
            visit(structure.getWindowNodeAt(i).rootViewNode)
        }
        val cleanDomain = webDomain.orEmpty().trim()
        if (cleanDomain.isEmpty() || (usernameId == null && passwordId == null)) {
            return null
        }
        return ParsedLoginFields(cleanDomain, usernameId, passwordId)
    }

    companion object {
        fun isDefaultAutofillService(context: Context): Boolean {
            return try {
                val manager = context.getSystemService(AutofillManager::class.java)
                manager?.hasEnabledAutofillServices() == true
            } catch (_: Exception) {
                false
            }
        }

        fun openSystemAutofillSettings(context: Context): Boolean {
            val candidates = listOf(
                Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
                    data = Uri.parse("package:${context.packageName}")
                },
                Intent("android.settings.AUTOFILL_SETTINGS"),
                Intent(Settings.ACTION_SETTINGS)
            )
            for (intent in candidates) {
                try {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    return true
                } catch (_: Exception) {
                    // Fall through to next settings screen candidate.
                }
            }
            return false
        }
    }
}
