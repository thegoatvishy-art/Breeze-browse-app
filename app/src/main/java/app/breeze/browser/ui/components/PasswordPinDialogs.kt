package app.breeze.browser.ui.components

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.breeze.browser.browser.security.PasswordPinManager
import app.breeze.browser.browser.security.PinVerificationResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Opens Android's screen lock / security settings so users without a device lock can enable one.
 */
fun openSystemScreenLockSettings(context: Context): Boolean {
    val candidates = listOf(
        Intent(DevicePolicyManager.ACTION_SET_NEW_PASSWORD),
        Intent(Settings.ACTION_SECURITY_SETTINGS),
        Intent(Settings.ACTION_SETTINGS)
    )
    for (intent in candidates) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return true
        } catch (_: Exception) {
            // Try next system settings fallback.
        }
    }
    return false
}

/**
 * Material 3 dialog for unlocking the password vault or confirming sensitive actions
 * (export CSV, autofill, switch unlock method) using the user's custom browser PIN.
 */
@Composable
fun PasswordPinUnlockDialog(
    title: String,
    subtitle: String,
    expectedLength: Int,
    initialLockoutMs: Long = 0L,
    onVerifyPin: (String) -> PinVerificationResult,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    val safeLength = expectedLength.coerceIn(
        PasswordPinManager.MIN_PIN_LENGTH,
        PasswordPinManager.MAX_PIN_LENGTH
    )
    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lockoutRemainingMs by remember { mutableLongStateOf(initialLockoutMs.coerceAtLeast(0L)) }
    val shakeOffset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme

    LaunchedEffect(lockoutRemainingMs > 0L) {
        while (lockoutRemainingMs > 0L) {
            delay(1000L)
            lockoutRemainingMs = (lockoutRemainingMs - 1000L).coerceAtLeast(0L)
            if (lockoutRemainingMs == 0L) {
                errorMessage = null
            }
        }
    }

    fun triggerErrorShake() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            shakeOffset.snapTo(0f)
            shakeOffset.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 320
                    0f at 0
                    -18f at 55
                    18f at 115
                    -12f at 180
                    12f at 240
                    0f at 320
                }
            )
        }
    }

    fun submitPin(pinToCheck: String) {
        if (lockoutRemainingMs > 0L || pinToCheck.length < PasswordPinManager.MIN_PIN_LENGTH) return
        val result = onVerifyPin(pinToCheck)
        if (result.success) {
            enteredPin = ""
            errorMessage = null
            onSuccess()
        } else {
            enteredPin = ""
            lockoutRemainingMs = result.lockoutRemainingMs.coerceAtLeast(0L)
            errorMessage = result.errorMessage ?: "Incorrect PIN. Try again."
            triggerErrorShake()
        }
    }

    val isLockedOut = lockoutRemainingMs > 0L

    Dialog(
        onDismissRequest = {
            enteredPin = ""
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .border(
                    width = 0.8.dp,
                    color = colors.outlineVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(28.dp)
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Spacer(modifier = Modifier.size(48.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(colors.primary, colors.tertiary)
                                )
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = colors.onPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            enteredPin = ""
                            onDismiss()
                        },
                        modifier = Modifier.testTag("pin_unlock_close")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cancel",
                            tint = colors.onSurfaceVariant
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                PinDotsRow(
                    totalSlots = safeLength,
                    filledCount = enteredPin.length,
                    isError = errorMessage != null,
                    modifier = Modifier
                        .padding(vertical = 4.dp)
                        .offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
                        .testTag("pin_unlock_dots")
                )

                AnimatedVisibility(
                    visible = isLockedOut || errorMessage != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    val displayText = if (isLockedOut) {
                        "Too many attempts · wait ${PasswordPinManager.formatLockoutCountdown(lockoutRemainingMs)}"
                    } else {
                        errorMessage.orEmpty()
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.errorContainer.copy(alpha = 0.72f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = displayText,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = colors.onErrorContainer,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                PinKeypad(
                    enabled = !isLockedOut,
                    onDigit = { digit ->
                        if (isLockedOut || enteredPin.length >= safeLength) return@PinKeypad
                        errorMessage = null
                        val next = enteredPin + digit
                        enteredPin = next
                        if (next.length == safeLength) {
                            submitPin(next)
                        }
                    },
                    onBackspace = {
                        if (enteredPin.isNotEmpty()) {
                            enteredPin = enteredPin.dropLast(1)
                        }
                    },
                    onClearOrConfirm = {
                        enteredPin = ""
                    },
                    showConfirmInsteadOfClear = false
                )

                TextButton(
                    onClick = {
                        enteredPin = ""
                        onDismiss()
                    },
                    modifier = Modifier.testTag("pin_unlock_cancel")
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

private enum class PinSetupStep {
    CREATE,
    CONFIRM
}

/**
 * Two-step Material 3 dialog to create or change a custom 4–8 digit browser PIN.
 */
@Composable
fun PasswordPinSetupDialog(
    isChangeFlow: Boolean,
    onPinConfirmed: (String) -> Boolean,
    onDismiss: () -> Unit
) {
    var step by remember { mutableStateOf(PinSetupStep.CREATE) }
    var firstPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val shakeOffset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme

    val activePin = if (step == PinSetupStep.CREATE) firstPin else confirmPin
    val weakHint = step == PinSetupStep.CREATE &&
        firstPin.length >= PasswordPinManager.MIN_PIN_LENGTH &&
        PasswordPinManager.isWeakCommonPin(firstPin)

    fun triggerErrorShake() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            shakeOffset.snapTo(0f)
            shakeOffset.animateTo(
                targetValue = 0f,
                animationSpec = keyframes {
                    durationMillis = 320
                    0f at 0
                    -18f at 55
                    18f at 115
                    -12f at 180
                    12f at 240
                    0f at 320
                }
            )
        }
    }

    fun tryFinalize(candidate: String) {
        if (candidate != firstPin) {
            confirmPin = ""
            errorMessage = "PINs don't match. Please try again."
            triggerErrorShake()
            return
        }
        val saved = onPinConfirmed(candidate)
        if (saved) {
            firstPin = ""
            confirmPin = ""
            errorMessage = null
        } else {
            confirmPin = ""
            errorMessage = "Could not save PIN. Please choose a 4–8 digit PIN."
            triggerErrorShake()
        }
    }

    Dialog(
        onDismissRequest = {
            firstPin = ""
            confirmPin = ""
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .border(
                    width = 0.8.dp,
                    color = colors.outlineVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(28.dp)
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.primaryContainer.copy(alpha = 0.7f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (step == PinSetupStep.CREATE) "Step 1 of 2" else "Step 2 of 2",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onPrimaryContainer
                        )
                    }
                    IconButton(
                        onClick = {
                            firstPin = ""
                            confirmPin = ""
                            onDismiss()
                        },
                        modifier = Modifier.testTag("pin_setup_close")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cancel",
                            tint = colors.onSurfaceVariant
                        )
                    }
                }

                AnimatedContent(
                    targetState = step,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "pin_setup_header"
                ) { currentStep ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = when {
                                currentStep == PinSetupStep.CONFIRM -> "Confirm Browser PIN"
                                isChangeFlow -> "Create New Browser PIN"
                                else -> "Create Browser PIN"
                            },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = colors.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (currentStep == PinSetupStep.CREATE) {
                                "Choose a 4 to 8 digit PIN used only inside Breeze Browser."
                            } else {
                                "Re-enter your ${firstPin.length}-digit PIN to confirm."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                PinDotsRow(
                    totalSlots = if (step == PinSetupStep.CREATE) {
                        maxOf(PasswordPinManager.MIN_PIN_LENGTH, activePin.length.coerceAtMost(PasswordPinManager.MAX_PIN_LENGTH))
                    } else {
                        firstPin.length
                    },
                    filledCount = activePin.length,
                    isError = errorMessage != null,
                    modifier = Modifier
                        .padding(vertical = 4.dp)
                        .offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
                        .testTag("pin_setup_dots")
                )

                Text(
                    text = when {
                        errorMessage != null -> errorMessage.orEmpty()
                        weakHint -> "Tip: avoid simple repeated or sequential digits"
                        step == PinSetupStep.CREATE -> "${firstPin.length} / ${PasswordPinManager.MAX_PIN_LENGTH} digits entered"
                        else -> "${confirmPin.length} / ${firstPin.length} digits entered"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (errorMessage != null || weakHint) FontWeight.Medium else FontWeight.Normal
                    ),
                    color = when {
                        errorMessage != null -> colors.error
                        weakHint -> Color(0xFFF59E0B)
                        else -> colors.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center
                )

                PinKeypad(
                    enabled = true,
                    onDigit = { digit ->
                        errorMessage = null
                        if (step == PinSetupStep.CREATE) {
                            if (firstPin.length < PasswordPinManager.MAX_PIN_LENGTH) {
                                firstPin += digit
                            }
                        } else {
                            if (confirmPin.length < firstPin.length) {
                                val next = confirmPin + digit
                                confirmPin = next
                                if (next.length == firstPin.length) {
                                    tryFinalize(next)
                                }
                            }
                        }
                    },
                    onBackspace = {
                        errorMessage = null
                        if (step == PinSetupStep.CREATE) {
                            if (firstPin.isNotEmpty()) firstPin = firstPin.dropLast(1)
                        } else {
                            if (confirmPin.isNotEmpty()) confirmPin = confirmPin.dropLast(1)
                        }
                    },
                    onClearOrConfirm = {
                        if (step == PinSetupStep.CREATE && firstPin.length >= PasswordPinManager.MIN_PIN_LENGTH) {
                            errorMessage = null
                            confirmPin = ""
                            step = PinSetupStep.CONFIRM
                        } else if (step == PinSetupStep.CONFIRM && confirmPin.length == firstPin.length) {
                            tryFinalize(confirmPin)
                        }
                    },
                    showConfirmInsteadOfClear = true,
                    confirmEnabled = if (step == PinSetupStep.CREATE) {
                        firstPin.length >= PasswordPinManager.MIN_PIN_LENGTH
                    } else {
                        confirmPin.length == firstPin.length
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            if (step == PinSetupStep.CONFIRM) {
                                confirmPin = ""
                                errorMessage = null
                                step = PinSetupStep.CREATE
                            } else {
                                firstPin = ""
                                confirmPin = ""
                                onDismiss()
                            }
                        }
                    ) {
                        Text(if (step == PinSetupStep.CONFIRM) "Back" else "Cancel")
                    }

                    Button(
                        enabled = if (step == PinSetupStep.CREATE) {
                            firstPin.length >= PasswordPinManager.MIN_PIN_LENGTH
                        } else {
                            confirmPin.length == firstPin.length
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
                        onClick = {
                            if (step == PinSetupStep.CREATE) {
                                errorMessage = null
                                confirmPin = ""
                                step = PinSetupStep.CONFIRM
                            } else {
                                tryFinalize(confirmPin)
                            }
                        },
                        modifier = Modifier.testTag("pin_setup_continue_button")
                    ) {
                        Text(if (step == PinSetupStep.CREATE) "Continue" else "Save PIN")
                    }
                }
            }
        }
    }
}

@Composable
private fun PinDotsRow(
    totalSlots: Int,
    filledCount: Int,
    isError: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(totalSlots) { idx ->
            val filled = idx < filledCount
            val dotScale by animateFloatAsState(
                targetValue = if (filled) 1.2f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "pin_dot_scale_$idx"
            )
            val dotColor by animateColorAsState(
                targetValue = when {
                    isError && filled -> colors.error
                    isError -> colors.error.copy(alpha = 0.35f)
                    filled -> colors.primary
                    else -> colors.outlineVariant.copy(alpha = 0.7f)
                },
                animationSpec = tween(140),
                label = "pin_dot_color_$idx"
            )
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .scale(dotScale)
                    .clip(CircleShape)
                    .background(if (filled) dotColor else Color.Transparent)
                    .border(
                        width = if (filled) 0.dp else 1.8.dp,
                        color = dotColor,
                        shape = CircleShape
                    )
            )
        }
    }
}

@Composable
private fun PinKeypad(
    enabled: Boolean,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClearOrConfirm: () -> Unit,
    showConfirmInsteadOfClear: Boolean,
    confirmEnabled: Boolean = true
) {
    val rows = remember {
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9")
        )
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        rows.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                row.forEach { digit ->
                    PinKeyButton(
                        enabled = enabled,
                        contentDescription = "Digit $digit",
                        onClick = { onDigit(digit) },
                        modifier = Modifier.testTag("pin_key_$digit")
                    ) {
                        Text(
                            text = digit,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.4f)
                        )
                    }
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showConfirmInsteadOfClear) {
                PinKeyButton(
                    enabled = enabled && confirmEnabled,
                    accentFill = confirmEnabled && enabled,
                    contentDescription = "Confirm",
                    onClick = onClearOrConfirm,
                    modifier = Modifier.testTag("pin_key_confirm")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = if (confirmEnabled && enabled) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        },
                        modifier = Modifier.size(24.dp)
                    )
                }
            } else {
                PinKeyButton(
                    enabled = enabled,
                    subtle = true,
                    contentDescription = "Clear PIN",
                    onClick = onClearOrConfirm,
                    modifier = Modifier.testTag("pin_key_clear")
                ) {
                    Text(
                        text = "Clear",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.4f)
                    )
                }
            }

            PinKeyButton(
                enabled = enabled,
                contentDescription = "Digit 0",
                onClick = { onDigit("0") },
                modifier = Modifier.testTag("pin_key_0")
            ) {
                Text(
                    text = "0",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.4f)
                )
            }

            PinKeyButton(
                enabled = enabled,
                subtle = true,
                contentDescription = "Backspace",
                onClick = onBackspace,
                modifier = Modifier.testTag("pin_key_backspace")
            ) {
                BackspaceGlyph(
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.4f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun PinKeyButton(
    enabled: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtle: Boolean = false,
    accentFill: Boolean = false,
    content: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.90f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "pin_key_scale"
    )
    val bgColor = when {
        accentFill -> colors.primary
        subtle -> colors.surfaceContainer.copy(alpha = 0.45f)
        else -> colors.surfaceContainerHighest.copy(alpha = if (enabled) 0.85f else 0.4f)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(64.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(bgColor)
            .semantics { this.contentDescription = contentDescription }
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    ) {
        content()
    }
}

@Composable
private fun BackspaceGlyph(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val outline = Path().apply {
            moveTo(w * 0.34f, h * 0.22f)
            lineTo(w * 0.92f, h * 0.22f)
            lineTo(w * 0.92f, h * 0.78f)
            lineTo(w * 0.34f, h * 0.78f)
            lineTo(w * 0.08f, h * 0.50f)
            close()
        }
        drawPath(outline, color = color, style = stroke)
        drawLine(
            color = color,
            start = androidx.compose.ui.geometry.Offset(w * 0.50f, h * 0.38f),
            end = androidx.compose.ui.geometry.Offset(w * 0.74f, h * 0.62f),
            strokeWidth = w * 0.09f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = androidx.compose.ui.geometry.Offset(w * 0.74f, h * 0.38f),
            end = androidx.compose.ui.geometry.Offset(w * 0.50f, h * 0.62f),
            strokeWidth = w * 0.09f,
            cap = StrokeCap.Round
        )
    }
}
