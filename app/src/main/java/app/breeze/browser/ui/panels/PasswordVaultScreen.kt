package app.breeze.browser.ui.panels

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.breeze.browser.R
import app.breeze.browser.browser.security.PasswordSecurityHelper
import app.breeze.browser.browser.security.PasswordStrength
import app.breeze.browser.browser.security.PasswordUnlockMethod
import app.breeze.browser.browser.security.VaultStatus
import app.breeze.browser.data.ExtraSettingsState
import app.breeze.browser.data.PasswordSubSection
import app.breeze.browser.data.SavedCredential
import app.breeze.browser.ui.components.BreezeIcons
import java.util.Locale
import kotlin.math.abs

enum class PasswordFilterMode(val label: String) {
    ALL("All"),
    WEAK("Weak"),
    REUSED("Reused")
}

private val DomainAvatarPalette = listOf(
    Color(0xFF3B82F6),
    Color(0xFF8B5CF6),
    Color(0xFFEC4899),
    Color(0xFFF59E0B),
    Color(0xFF10B981),
    Color(0xFF06B6D4),
    Color(0xFF6366F1),
    Color(0xFFEF4444)
)

private val StrongGreen = Color(0xFF22C55E)
private val FairAmber = Color(0xFFF59E0B)

fun LazyListScope.passwordVaultLockedItems(
    unlockMethod: PasswordUnlockMethod,
    isDeviceSecure: Boolean,
    vaultStatus: VaultStatus,
    vaultErrorMessage: String?,
    reuseCount: Int,
    unlockError: String?,
    onUnlockClick: () -> Unit,
    onChooseCustomPin: () -> Unit,
    onChooseDeviceAuth: () -> Unit,
    onOpenSecuritySettings: () -> Unit,
    onSwitchUnlockMethodClick: () -> Unit,
    onResetInvalidatedVault: () -> Unit
) {
    item(key = "pw_locked_hero") {
        val colors = MaterialTheme.colorScheme
        val infiniteTransition = rememberInfiniteTransition(label = "pw_lock_pulse")
        val pulseScale by infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pw_pulse_scale"
        )
        val glowAlpha by infiniteTransition.animateFloat(
            initialValue = 0.14f,
            targetValue = 0.30f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pw_glow_alpha"
        )

        val isChoosingMethod = unlockMethod == PasswordUnlockMethod.NONE
        val isPhoneAuthUnavailable = unlockMethod == PasswordUnlockMethod.DEVICE_AUTH && !isDeviceSecure

        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colors.surfaceContainer,
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = colors.outlineVariant.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(28.dp)
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    colors.primary.copy(alpha = glowAlpha),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.5f, size.height * 0.24f),
                                radius = size.width * 0.62f
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.24f),
                            radius = size.width * 0.62f
                        )
                    }
                    .padding(horizontal = 24.dp, vertical = 28.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(82.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(colors.primaryContainer.copy(alpha = 0.6f))
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(colors.primary, colors.tertiary)
                                    )
                                )
                        ) {
                            Icon(
                                imageVector = if (isChoosingMethod) BreezeIcons.Shield else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = colors.onPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    Text(
                        text = when {
                            isChoosingMethod -> "Protect Your Passwords"
                            isPhoneAuthUnavailable -> "Phone Lock Not Set Up"
                            else -> "Password Vault Locked"
                        },
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = when {
                            isChoosingMethod -> "Choose how you want to unlock your saved passwords. You can change this anytime in Password Settings."
                            isPhoneAuthUnavailable -> "No phone PIN, pattern, or fingerprint is active on this device. Create a custom browser PIN or turn on a device lock to continue."
                            unlockMethod == PasswordUnlockMethod.CUSTOM_PIN -> "Enter your custom Breeze Browser PIN to unlock saved passwords and autofill controls."
                            else -> "Verify with your device fingerprint, face, PIN, or pattern to unlock saved passwords and autofill controls."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPillBadge(
                            icon = BreezeIcons.Shield,
                            text = vaultStatus.label,
                            containerColor = colors.secondaryContainer.copy(alpha = 0.8f),
                            contentColor = colors.onSecondaryContainer
                        )
                        if (reuseCount > 0) {
                            StatusPillBadge(
                                icon = Icons.Rounded.Warning,
                                text = "$reuseCount reused",
                                containerColor = FairAmber.copy(alpha = 0.16f),
                                contentColor = FairAmber
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = unlockError != null,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.errorContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = unlockError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onErrorContainer,
                                    textAlign = TextAlign.Center
                                )
                                if (!isDeviceSecure) {
                                    TextButton(onClick = onOpenSecuritySettings) {
                                        Text("Open phone security settings")
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    if (isChoosingMethod) {
                        UnlockMethodOptionCard(
                            icon = Icons.Rounded.Lock,
                            accent = colors.primary,
                            title = "Create a custom browser PIN",
                            subtitle = "Set a 4–8 digit PIN inside Breeze. Works even without a phone screen lock.",
                            badgeText = if (!isDeviceSecure) "Recommended" else "In-app",
                            badgeColor = if (!isDeviceSecure) StrongGreen else colors.primary,
                            onClick = onChooseCustomPin,
                            modifier = Modifier.testTag("password_choose_custom_pin")
                        )

                        UnlockMethodOptionCard(
                            icon = BreezeIcons.Shield,
                            accent = if (isDeviceSecure) Color(0xFF10B981) else FairAmber,
                            title = "Use phone authentication",
                            subtitle = if (isDeviceSecure) {
                                "Unlock with your phone's fingerprint, face, PIN, or pattern."
                            } else {
                                "No phone lock detected. Tap to open security settings or choose a browser PIN above."
                            },
                            badgeText = if (isDeviceSecure) "Available" else "Not set up",
                            badgeColor = if (isDeviceSecure) StrongGreen else FairAmber,
                            onClick = onChooseDeviceAuth,
                            modifier = Modifier.testTag("password_choose_device_auth")
                        )
                    } else if (isPhoneAuthUnavailable) {
                        Button(
                            onClick = onChooseCustomPin,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("password_setup_pin_fallback")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Create a custom browser PIN",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }

                        OutlinedButton(
                            onClick = onOpenSecuritySettings,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("password_open_security_settings")
                        ) {
                            Text(
                                text = "Open phone security settings",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                            )
                        }
                    } else {
                        val unlockInteraction = remember { MutableInteractionSource() }
                        val isUnlockPressed by unlockInteraction.collectIsPressedAsState()
                        val unlockScale by animateFloatAsState(
                            targetValue = if (isUnlockPressed) 0.96f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "pw_unlock_scale"
                        )

                        Button(
                            onClick = onUnlockClick,
                            interactionSource = unlockInteraction,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .scale(unlockScale)
                                .testTag("password_unlock_button")
                        ) {
                            Icon(
                                imageVector = BreezeIcons.LockOpen,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (unlockMethod == PasswordUnlockMethod.CUSTOM_PIN) {
                                    "Unlock with Browser PIN"
                                } else {
                                    "Unlock with Phone Lock"
                                },
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }

                        TextButton(
                            onClick = onSwitchUnlockMethodClick,
                            modifier = Modifier.testTag("password_switch_unlock_method")
                        ) {
                            Text(
                                text = if (unlockMethod == PasswordUnlockMethod.CUSTOM_PIN) {
                                    "Switch to phone authentication"
                                } else {
                                    "Switch to custom browser PIN"
                                },
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }
    }

    if (vaultStatus == VaultStatus.KEY_INVALIDATED || vaultStatus == VaultStatus.MIGRATION_FAILED) {
        item(key = "pw_locked_recovery") {
            VaultRecoveryCard(
                vaultStatus = vaultStatus,
                vaultErrorMessage = vaultErrorMessage,
                onResetInvalidatedVault = onResetInvalidatedVault
            )
        }
    }
}

@Composable
private fun UnlockMethodOptionCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    badgeText: String,
    badgeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "pw_method_card_scale"
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(20.dp))
            .border(
                width = 1.dp,
                color = colors.outlineVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(20.dp)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(accent.copy(alpha = 0.16f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeColor.copy(alpha = 0.16f))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = badgeColor,
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

fun LazyListScope.passwordVaultHubItems(
    credentials: List<SavedCredential>,
    vaultStatus: VaultStatus,
    vaultErrorMessage: String?,
    reusedMap: Map<String, Int>,
    extraSettings: ExtraSettingsState,
    isAutofillServiceActive: Boolean,
    onOpenAllPasswords: () -> Unit,
    onOpenPasswordSettings: () -> Unit,
    onAddPasswordClick: () -> Unit,
    onResetInvalidatedVault: () -> Unit
) {
    val strongCount = credentials.count {
        PasswordSecurityHelper.assessPasswordStrength(it.password) == PasswordStrength.STRONG
    }
    val weakCount = credentials.count {
        PasswordSecurityHelper.assessPasswordStrength(it.password) == PasswordStrength.WEAK
    }
    val fairCount = (credentials.size - strongCount - weakCount).coerceAtLeast(0)
    val reusedCount = reusedMap.size

    item(key = "pw_hub_hero") {
        val colors = MaterialTheme.colorScheme
        val animatedTotal by animateIntAsState(
            targetValue = credentials.size,
            animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
            label = "pw_total_anim"
        )

        Surface(
            shape = RoundedCornerShape(26.dp),
            color = colors.surfaceContainer,
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = colors.outlineVariant.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(26.dp)
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    colors.primaryContainer.copy(alpha = 0.36f),
                                    colors.tertiaryContainer.copy(alpha = 0.14f),
                                    Color.Transparent
                                ),
                                start = Offset.Zero,
                                end = Offset(size.width, size.height)
                            )
                        )
                    }
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = BreezeIcons.LockOpen,
                                    contentDescription = null,
                                    tint = StrongGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Vault Unlocked · ${vaultStatus.label}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "$animatedTotal ${if (credentials.size == 1) "Saved Login" else "Saved Logins"}",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.onSurface
                            )
                        }

                        FilledTonalButton(
                            onClick = onAddPasswordClick,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("password_hub_add_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Add",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }

                    // Multi-segment visual vault strength bar
                    if (credentials.isNotEmpty()) {
                        val total = credentials.size.toFloat()
                        val strongFrac by animateFloatAsState(
                            targetValue = strongCount / total,
                            animationSpec = tween(550, easing = FastOutSlowInEasing),
                            label = "pw_strong_bar"
                        )
                        val fairFrac by animateFloatAsState(
                            targetValue = fairCount / total,
                            animationSpec = tween(550, easing = FastOutSlowInEasing),
                            label = "pw_fair_bar"
                        )
                        val weakFrac by animateFloatAsState(
                            targetValue = weakCount / total,
                            animationSpec = tween(550, easing = FastOutSlowInEasing),
                            label = "pw_weak_bar"
                        )

                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceContainerHighest)
                        ) {
                            val w = size.width
                            var x = 0f
                            if (strongFrac > 0f) {
                                val seg = w * strongFrac
                                drawRect(color = StrongGreen, topLeft = Offset(x, 0f), size = size.copy(width = seg))
                                x += seg
                            }
                            if (fairFrac > 0f) {
                                val seg = w * fairFrac
                                drawRect(color = FairAmber, topLeft = Offset(x, 0f), size = size.copy(width = seg))
                                x += seg
                            }
                            if (weakFrac > 0f) {
                                val seg = (w - x).coerceAtLeast(0f)
                                drawRect(color = colors.error, topLeft = Offset(x, 0f), size = size.copy(width = seg))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VaultStatChip(
                                label = "Strong",
                                value = strongCount,
                                accent = StrongGreen,
                                modifier = Modifier.weight(1f)
                            )
                            VaultStatChip(
                                label = "Weak",
                                value = weakCount,
                                accent = colors.error,
                                modifier = Modifier.weight(1f)
                            )
                            VaultStatChip(
                                label = "Reused",
                                value = reusedCount,
                                accent = FairAmber,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        Text(
                            text = "Save logins as you browse or import a CSV file from Password Settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (vaultStatus == VaultStatus.KEY_INVALIDATED || vaultStatus == VaultStatus.MIGRATION_FAILED) {
        item(key = "pw_hub_recovery") {
            VaultRecoveryCard(
                vaultStatus = vaultStatus,
                vaultErrorMessage = vaultErrorMessage,
                onResetInvalidatedVault = onResetInvalidatedVault
            )
        }
    }

    item(key = "pw_hub_destinations") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Password Manager",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp)
            )

            PasswordDestinationCard(
                icon = Icons.Rounded.Lock,
                iconAccent = Color(0xFF3B82F6),
                title = PasswordSubSection.ALL_PASSWORDS.title,
                subtitle = if (credentials.isEmpty()) {
                    "No passwords saved yet · tap to add"
                } else {
                    "Browse, search, reveal, copy, edit & delete"
                },
                badgeText = "${credentials.size}",
                onClick = onOpenAllPasswords,
                modifier = Modifier.testTag("password_all_passwords_card")
            )

            val settingsStatus = when {
                !extraSettings.autofillEnabled -> "Autofill off"
                isAutofillServiceActive -> "Service active"
                else -> "Configured"
            }
            PasswordDestinationCard(
                iconPainter = painterResource(R.drawable.ic_tune),
                iconAccent = Color(0xFFF59E0B),
                title = PasswordSubSection.PASSWORD_SETTINGS.title,
                subtitle = "Biometrics, autofill, Android service, CSV & cleanup",
                badgeText = settingsStatus,
                onClick = onOpenPasswordSettings,
                modifier = Modifier.testTag("password_settings_card")
            )
        }
    }
}

fun LazyListScope.allPasswordsSubItems(
    credentials: List<SavedCredential>,
    reusedMap: Map<String, Int>,
    searchQuery: String,
    filterMode: PasswordFilterMode,
    revealedCredIds: Set<String>,
    onSearchQueryChange: (String) -> Unit,
    onFilterModeChange: (PasswordFilterMode) -> Unit,
    onToggleReveal: (String) -> Unit,
    onAddClick: () -> Unit,
    onEditClick: (SavedCredential) -> Unit,
    onDeleteClick: (SavedCredential) -> Unit
) {
    val query = searchQuery.trim().lowercase(Locale.ROOT)
    val weakCount = credentials.count {
        PasswordSecurityHelper.assessPasswordStrength(it.password) == PasswordStrength.WEAK
    }
    val reusedCount = reusedMap.size

    val filteredCredentials = credentials
        .filter { cred ->
            val matchesFilter = when (filterMode) {
                PasswordFilterMode.ALL -> true
                PasswordFilterMode.WEAK -> PasswordSecurityHelper.assessPasswordStrength(cred.password) == PasswordStrength.WEAK
                PasswordFilterMode.REUSED -> (reusedMap[cred.id] ?: 0) > 1
            }
            if (!matchesFilter) return@filter false
            if (query.isEmpty()) return@filter true
            cred.host.lowercase(Locale.ROOT).contains(query) ||
                cred.username.lowercase(Locale.ROOT).contains(query)
        }
        .sortedBy { it.host.lowercase(Locale.ROOT) }

    // Search bar + Add button
    item(key = "all_pw_search") {
        val colors = MaterialTheme.colorScheme
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.surfaceContainerHigh,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .border(
                            width = 1.dp,
                            color = colors.outlineVariant.copy(alpha = 0.45f),
                            shape = CircleShape
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search sites or usernames…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = colors.onSurface
                                ),
                                cursorBrush = SolidColor(colors.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("password_search_input")
                            )
                        }
                        AnimatedVisibility(
                            visible = searchQuery.isNotEmpty(),
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier.testTag("password_search_clear")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = colors.primary,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onAddClick)
                        .testTag("all_passwords_add_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add password",
                            tint = colors.onPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            if (credentials.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "filter_all") {
                        FilterChip(
                            selected = filterMode == PasswordFilterMode.ALL,
                            onClick = { onFilterModeChange(PasswordFilterMode.ALL) },
                            label = { Text("All (${credentials.size})") },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.primaryContainer,
                                selectedLabelColor = colors.onPrimaryContainer
                            )
                        )
                    }
                    item(key = "filter_weak") {
                        FilterChip(
                            selected = filterMode == PasswordFilterMode.WEAK,
                            onClick = { onFilterModeChange(PasswordFilterMode.WEAK) },
                            label = { Text("Weak ($weakCount)") },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.errorContainer,
                                selectedLabelColor = colors.onErrorContainer
                            )
                        )
                    }
                    item(key = "filter_reused") {
                        FilterChip(
                            selected = filterMode == PasswordFilterMode.REUSED,
                            onClick = { onFilterModeChange(PasswordFilterMode.REUSED) },
                            label = { Text("Reused ($reusedCount)") },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FairAmber.copy(alpha = 0.22f),
                                selectedLabelColor = FairAmber
                            )
                        )
                    }
                }
            }
        }
    }

    if (filteredCredentials.isEmpty()) {
        item(key = "all_pw_empty") {
            val colors = MaterialTheme.colorScheme
            val isFiltered = credentials.isNotEmpty()
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = colors.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(colors.primaryContainer.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            imageVector = if (isFiltered) Icons.Rounded.Search else Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Text(
                        text = if (isFiltered) "No matching passwords" else "No saved passwords yet",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = if (isFiltered) {
                            "Try a different website name or clear your active filter."
                        } else {
                            "Add a login manually, sign in on any HTTPS website, or import a CSV file."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (isFiltered) {
                        TextButton(onClick = {
                            onSearchQueryChange("")
                            onFilterModeChange(PasswordFilterMode.ALL)
                        }) {
                            Text("Clear search & filter")
                        }
                    } else {
                        Button(
                            onClick = onAddClick,
                            shape = CircleShape
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add first password")
                        }
                    }
                }
            }
        }
    } else {
        item(key = "all_pw_count_label") {
            Text(
                text = "${filteredCredentials.size} ${if (filteredCredentials.size == 1) "login" else "logins"}",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
        itemsIndexed(
            items = filteredCredentials,
            key = { _, cred -> "pw_item_${cred.id}" }
        ) { _, cred ->
            val isRevealed = cred.id in revealedCredIds
            val reuseCount = reusedMap[cred.id] ?: 0
            val strength = PasswordSecurityHelper.assessPasswordStrength(cred.password)

            PasswordCredentialCard(
                credential = cred,
                strength = strength,
                reuseCount = reuseCount,
                isRevealed = isRevealed,
                onToggleReveal = { onToggleReveal(cred.id) },
                onEditClick = { onEditClick(cred) },
                onDeleteClick = { onDeleteClick(cred) },
                modifier = Modifier.animateItem(
                    fadeInSpec = tween(220),
                    placementSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    fadeOutSpec = tween(180)
                )
            )
        }
    }
}

fun LazyListScope.passwordSettingsSubItems(
    extraSettings: ExtraSettingsState,
    credentialsCount: Int,
    unlockMethod: PasswordUnlockMethod,
    isDeviceSecure: Boolean,
    isAutofillServiceActive: Boolean,
    onSelectCustomPinMethod: () -> Unit,
    onSelectDeviceAuthMethod: () -> Unit,
    onChangeCustomPinClick: () -> Unit,
    onUpdateExtraSettings: (ExtraSettingsState) -> Unit,
    onConfigureAndroidAutofill: () -> Unit,
    onImportCsvClick: () -> Unit,
    onExportCsvClick: () -> Unit,
    onDeleteAllClick: () -> Unit
) {
    item(key = "pw_set_unlock_method_group") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Vault Unlock Method",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp)
            )
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val isCustomPinActive = unlockMethod == PasswordUnlockMethod.CUSTOM_PIN
                    val isDeviceAuthActive = unlockMethod == PasswordUnlockMethod.DEVICE_AUTH

                    PasswordSettingActionRow(
                        icon = Icons.Rounded.Lock,
                        iconAccent = MaterialTheme.colorScheme.primary,
                        title = "Custom Browser PIN",
                        subtitle = if (isCustomPinActive) {
                            "Active · dedicated 4–8 digit PIN saved inside Breeze"
                        } else {
                            "Set a dedicated 4–8 digit PIN inside the browser"
                        },
                        badgeText = if (isCustomPinActive) "Active" else "Choose",
                        badgeAccent = if (isCustomPinActive) StrongGreen else MaterialTheme.colorScheme.primary,
                        showDivider = true,
                        onClick = onSelectCustomPinMethod,
                        modifier = Modifier.testTag("pw_setting_method_custom_pin")
                    )

                    AnimatedVisibility(
                        visible = isCustomPinActive,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        PasswordSettingActionRow(
                            icon = Icons.Rounded.Edit,
                            iconAccent = Color(0xFF6366F1),
                            title = "Change Browser PIN",
                            subtitle = "Verify your current PIN and choose a new one",
                            showDivider = true,
                            onClick = onChangeCustomPinClick,
                            modifier = Modifier.testTag("pw_setting_change_pin")
                        )
                    }

                    PasswordSettingActionRow(
                        icon = BreezeIcons.Shield,
                        iconAccent = Color(0xFF10B981),
                        title = "Phone Authentication",
                        subtitle = if (isDeviceSecure) {
                            if (isDeviceAuthActive) {
                                "Active · uses phone fingerprint, face, or screen lock"
                            } else {
                                "Use your phone's fingerprint, face, PIN, or pattern"
                            }
                        } else {
                            "No phone lock is set up on this device right now"
                        },
                        badgeText = when {
                            isDeviceAuthActive && isDeviceSecure -> "Active"
                            !isDeviceSecure -> "Not set up"
                            else -> "Choose"
                        },
                        badgeAccent = when {
                            isDeviceAuthActive && isDeviceSecure -> StrongGreen
                            !isDeviceSecure -> FairAmber
                            else -> MaterialTheme.colorScheme.primary
                        },
                        showDivider = false,
                        onClick = onSelectDeviceAuthMethod,
                        modifier = Modifier.testTag("pw_setting_method_device_auth")
                    )
                }
            }
        }
    }

    item(key = "pw_set_autofill_group") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Autofill & Authentication",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp)
            )
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    PasswordSettingSwitchRow(
                        icon = BreezeIcons.Shield,
                        iconAccent = Color(0xFF8B5CF6),
                        title = "Require Verification Before Autofill",
                        subtitle = "Ask for your browser PIN or phone lock before filling saved logins",
                        checked = extraSettings.autofillRequireBiometric,
                        onCheckedChange = { enabled ->
                            onUpdateExtraSettings(extraSettings.copy(autofillRequireBiometric = enabled))
                        },
                        showDivider = true,
                        modifier = Modifier.testTag("pw_setting_biometric_autofill")
                    )
                    PasswordSettingSwitchRow(
                        icon = Icons.Rounded.Lock,
                        iconAccent = Color(0xFF3B82F6),
                        title = "Offer to Autofill Passwords",
                        subtitle = "Enable saving and filling passwords on verified HTTPS websites",
                        checked = extraSettings.autofillEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateExtraSettings(extraSettings.copy(autofillEnabled = enabled))
                        },
                        showDivider = true,
                        modifier = Modifier.testTag("pw_setting_offer_autofill")
                    )
                    PasswordSettingSwitchRow(
                        icon = Icons.Rounded.Star,
                        iconAccent = Color(0xFF10B981),
                        title = "Autofill Suggestions",
                        subtitle = "Show quick login suggestions when tapping username or password fields",
                        checked = extraSettings.autofillSuggestionsEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateExtraSettings(extraSettings.copy(autofillSuggestionsEnabled = enabled))
                        },
                        showDivider = false,
                        modifier = Modifier.testTag("pw_setting_autofill_suggestions")
                    )
                }
            }
        }
    }

    item(key = "pw_set_android_service_group") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "System Integration",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp)
            )
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                PasswordSettingActionRow(
                    icon = Icons.Rounded.Settings,
                    iconAccent = Color(0xFF06B6D4),
                    title = "Configure Android Autofill Service",
                    subtitle = if (isAutofillServiceActive) {
                        "Breeze is configured as an Android autofill provider"
                    } else {
                        "Set Breeze Browser as your device autofill service in Android Settings"
                    },
                    badgeText = if (isAutofillServiceActive) "Active" else "Set up",
                    badgeAccent = if (isAutofillServiceActive) StrongGreen else MaterialTheme.colorScheme.primary,
                    showDivider = false,
                    onClick = onConfigureAndroidAutofill,
                    modifier = Modifier.testTag("pw_setting_android_autofill")
                )
            }
        }
    }

    item(key = "pw_set_data_group") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Import, Export & Cleanup",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp)
            )
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    PasswordSettingActionRow(
                        icon = BreezeIcons.DocFile,
                        iconAccent = Color(0xFF6366F1),
                        title = "Import Passwords (.CSV)",
                        subtitle = "Import logins from Chrome, Firefox, Edge, or Breeze CSV files",
                        showDivider = true,
                        onClick = onImportCsvClick,
                        modifier = Modifier.testTag("pw_setting_import_csv")
                    )
                    PasswordSettingActionRow(
                        iconPainter = painterResource(R.drawable.ic_download),
                        iconAccent = Color(0xFFF59E0B),
                        title = "Export Passwords (.CSV)",
                        subtitle = if (credentialsCount > 0) {
                            "Requires verification · saves $credentialsCount logins as a readable CSV file"
                        } else {
                            "No saved passwords available to export yet"
                        },
                        enabled = credentialsCount > 0,
                        showDivider = true,
                        onClick = onExportCsvClick,
                        modifier = Modifier.testTag("pw_setting_export_csv")
                    )
                    PasswordSettingActionRow(
                        icon = Icons.Rounded.Delete,
                        iconAccent = MaterialTheme.colorScheme.error,
                        title = "Delete All Passwords",
                        subtitle = if (credentialsCount > 0) {
                            "Permanently remove all $credentialsCount saved logins from this profile"
                        } else {
                            "Your password vault is already empty"
                        },
                        destructive = true,
                        enabled = credentialsCount > 0,
                        showDivider = false,
                        onClick = onDeleteAllClick,
                        modifier = Modifier.testTag("pw_setting_delete_all")
                    )
                }
            }
        }
    }
}

@Composable
private fun PasswordCredentialCard(
    credential: SavedCredential,
    strength: PasswordStrength,
    reuseCount: Int,
    isRevealed: Boolean,
    onToggleReveal: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val avatarColor = remember(credential.host) {
        DomainAvatarPalette[abs(credential.host.hashCode()) % DomainAvatarPalette.size]
    }
    val initial = remember(credential.host) {
        credential.host.removePrefix("www.").firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    }
    val strengthColor = when (strength) {
        PasswordStrength.STRONG -> StrongGreen
        PasswordStrength.FAIR -> FairAmber
        PasswordStrength.WEAK -> colors.error
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 0.5.dp,
                color = colors.outlineVariant.copy(alpha = 0.3f),
                shape = RoundedCornerShape(20.dp)
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleReveal)
                    .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(avatarColor.copy(alpha = 0.16f))
                ) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = avatarColor
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = credential.host,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = credential.username.ifBlank { "No username" },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(strengthColor.copy(alpha = 0.15f))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = strength.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = strengthColor
                            )
                        }
                        if (reuseCount > 1) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(FairAmber.copy(alpha = 0.16f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Reused ($reuseCount)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = FairAmber
                                )
                            }
                        }
                    }
                }

                IconButton(onClick = onToggleReveal) {
                    Icon(
                        imageVector = if (isRevealed) BreezeIcons.VisibilityOff else BreezeIcons.Visibility,
                        contentDescription = if (isRevealed) "Hide password" else "Reveal password",
                        tint = if (isRevealed) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = {
                        copySensitivePassword(context, credential.password)
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_copy),
                        contentDescription = "Copy password",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = isRevealed,
                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = colors.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surfaceContainerHigh.copy(alpha = 0.55f))
                            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "PASSWORD",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant
                            )
                            AnimatedContent(
                                targetState = credential.password,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "pw_reveal_text"
                            ) { pwd ->
                                Text(
                                    text = pwd,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = colors.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = onEditClick) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit login",
                                tint = colors.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(onClick = onDeleteClick) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Delete login",
                                tint = colors.error,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordDestinationCard(
    icon: ImageVector? = null,
    iconPainter: Painter? = null,
    iconAccent: Color,
    title: String,
    subtitle: String,
    badgeText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.98f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "pw_dest_scale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (isPressed) colors.surfaceContainerHigh else colors.surfaceContainer,
        animationSpec = tween(140),
        label = "pw_dest_bg"
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = bgColor,
        modifier = modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(22.dp))
            .border(
                width = 0.5.dp,
                color = colors.outlineVariant.copy(alpha = 0.35f),
                shape = RoundedCornerShape(22.dp)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconAccent.copy(alpha = 0.16f))
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconAccent,
                        modifier = Modifier.size(23.dp)
                    )
                } else if (iconPainter != null) {
                    Icon(
                        painter = iconPainter,
                        contentDescription = null,
                        tint = iconAccent,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.secondaryContainer.copy(alpha = 0.85f))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSecondaryContainer,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun PasswordSettingSwitchRow(
    icon: ImageVector,
    iconAccent: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    showDivider: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconAccent.copy(alpha = 0.14f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconAccent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = colors.primary,
                    checkedThumbColor = colors.onPrimary
                )
            )
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = colors.outlineVariant.copy(alpha = 0.45f),
                modifier = Modifier.padding(start = 68.dp, end = 16.dp)
            )
        }
    }
}

@Composable
private fun PasswordSettingActionRow(
    icon: ImageVector? = null,
    iconPainter: Painter? = null,
    iconAccent: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    showDivider: Boolean,
    enabled: Boolean = true,
    destructive: Boolean = false,
    badgeText: String? = null,
    badgeAccent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val contentAlpha = if (enabled) 1f else 0.48f
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(iconAccent.copy(alpha = if (enabled) 0.14f else 0.08f))
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconAccent.copy(alpha = contentAlpha),
                        modifier = Modifier.size(20.dp)
                    )
                } else if (iconPainter != null) {
                    Icon(
                        painter = iconPainter,
                        contentDescription = null,
                        tint = iconAccent.copy(alpha = contentAlpha),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = (if (destructive) colors.error else colors.onSurface).copy(alpha = contentAlpha)
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant.copy(alpha = contentAlpha)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (badgeText != null) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(badgeAccent.copy(alpha = 0.15f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = badgeAccent
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = (if (destructive) colors.error else colors.onSurfaceVariant).copy(alpha = 0.55f * contentAlpha),
                modifier = Modifier.size(20.dp)
            )
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = colors.outlineVariant.copy(alpha = 0.45f),
                modifier = Modifier.padding(start = 68.dp, end = 16.dp)
            )
        }
    }
}

@Composable
private fun VaultStatChip(
    label: String,
    value: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.11f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = "$value",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StatusPillBadge(
    icon: ImageVector,
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
private fun VaultRecoveryCard(
    vaultStatus: VaultStatus,
    vaultErrorMessage: String?,
    onResetInvalidatedVault: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.errorContainer.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(enabled = vaultStatus == VaultStatus.KEY_INVALIDATED, onClick = onResetInvalidatedVault)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = colors.error,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = vaultErrorMessage ?: "Vault key requires attention",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onErrorContainer
                )
                Text(
                    text = if (vaultStatus == VaultStatus.KEY_INVALIDATED) {
                        "Tap to recreate the vault key without silent wipes"
                    } else {
                        "Original entries kept safe; inspect before retrying"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onErrorContainer.copy(alpha = 0.85f)
                )
            }
        }
    }
}

private fun copySensitivePassword(context: Context, password: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    val clip = ClipData.newPlainText("Password", password)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    cm?.setPrimaryClip(clip)
    if (cm != null) {
        Toast.makeText(
            context,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                "Password copied (marked sensitive)"
            } else {
                "Password copied"
            },
            Toast.LENGTH_SHORT
        ).show()
    }
}
