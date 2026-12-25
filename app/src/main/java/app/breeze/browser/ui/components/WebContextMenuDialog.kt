package app.breeze.browser.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.breeze.browser.browser.UrlUtils
import app.breeze.browser.data.ContextMenuOption
import app.breeze.browser.data.WebContextHitTarget

/**
 * Webpage long-press context menu honoring all 12 ContextMenuOption visibility toggles.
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

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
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
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 6.dp)
                ) {
                    visibleOptions.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onDismiss()
                                    onSelectOption(option)
                                }
                                .padding(horizontal = 20.dp, vertical = 13.dp)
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
