package app.breeze.browser.ui.components

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputMethodRequest

/**
 * Provides the user's Incognito Keyboard Privacy preference to all Compose input fields
 * without threading extra parameters through intermediate toolbar/page layouts.
 */
val LocalIncognitoKeyboardPrivacy = compositionLocalOf { true }

/**
 * Requests [EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING] on Android software keyboards
 * (e.g., Gboard, SwiftKey, Samsung Keyboard) for Compose text fields inside [content]
 * when [enabled] is true (Incognito mode with Incognito Keyboard Privacy enabled).
 *
 * Honesty note: keyboards may choose whether to honor this IME flag.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun IncognitoKeyboardPrivacyScope(
    enabled: Boolean,
    content: @Composable () -> Unit
) {
    if (!enabled) {
        content()
        return
    }
    InterceptPlatformTextInput(
        interceptor = { request, nextHandler ->
            val wrapped = object : PlatformTextInputMethodRequest {
                override fun createInputConnection(outAttributes: EditorInfo): InputConnection {
                    val conn = request.createInputConnection(outAttributes)
                    outAttributes.imeOptions =
                        outAttributes.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                    return conn
                }
            }
            nextHandler.startInputMethod(wrapped)
        },
        content = content
    )
}
