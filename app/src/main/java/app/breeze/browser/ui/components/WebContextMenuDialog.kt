package app.breeze.browser.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.breeze.browser.browser.UrlUtils
import app.breeze.browser.data.ContextMenuOption
import app.breeze.browser.data.WebContextHitTarget

/**
 * Webpage long-press context menu honoring all 12 ContextMenuOption visibility toggles.
 * Adapts smoothly across Portrait Phone, Landscape Phone, and Desktop/Tablet windows.
 */
@Composable
fun WebContextMenuDialog(
    target: WebContextHitTarget,
    hiddenOptions: Set<ContextMenuOption>,
    onDismiss: () -> Unit,
    onSelectOption: (ContextMenuOption) -> Unit
) {
    val visibleOptions = ContextMenuOption.entries.filter { option ->
        if (option in hiddenOptions) return@filter false
        when (option) {
            ContextMenuOption.DOWNLOAD_IMAGE,
            ContextMenuOption.SAVE_IMAGE -> target.isImage && target.imageUrl.isNotBlank()
            ContextMenuOption.OPEN_IN_NEW_TAB,
            ContextMenuOption.OPEN_IN_NEW_TAB_GROUP,
            ContextMenuOption.OPEN_IN_BACKGROUND,
            ContextMenuOption.OPEN_IN_INCOGNITO,
            ContextMenuOption.PREVIEW_PAGE,
            ContextMenuOption.SHARE_LINK,
            ContextMenuOption.COPY_LINK_ADDRESS,
            ContextMenuOption.COPY_LINK_TEXT -> target.isLink && target.linkUrl.isNotBlank()
            ContextMenuOption.BLOCK_ELEMENTS,
            ContextMenuOption.SAVE_PAGE -> true
        }
    }

    if (visibleOptions.isEmpty()) {
        onDismiss()
        return
    }

    val headerTitle = when {
        target.linkUrl.isNotBlank() -> UrlUtils.displayHost(target.linkUrl).ifBlank { target.linkUrl }
        target.imageUrl.isNotBlank() -> UrlUtils.displayHost(target.imageUrl).ifBlank { "Image" }
        else -> "Page options"
    }
    val headerSubtitle = target.linkText.ifBlank {
        target.linkUrl.ifBlank { target.imageUrl }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.systemBars
                        .union(WindowInsets.displayCutout)
                        .union(WindowInsets.ime)
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxCardWidth = when {
                maxWidth >= 600.dp && maxHeight >= 500.dp -> 400.dp
                maxWidth > maxHeight -> 360.dp
                else -> 380.dp
            }
            val maxCardHeight = (maxHeight - 16.dp).coerceIn(200.dp, 520.dp)

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .widthIn(max = maxCardWidth)
                    .fillMaxWidth()
                    .heightIn(max = maxCardHeight)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (headerSubtitle.isNotBlank()) {
                            Text(
                                text = headerSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 6.dp)
                    ) {
                        visibleOptions.forEach { option ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onDismiss()
                                        onSelectOption(option)
                                    }
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
