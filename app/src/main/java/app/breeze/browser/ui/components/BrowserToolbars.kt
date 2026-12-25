package app.breeze.browser.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.breeze.browser.R
import app.breeze.browser.browser.UrlUtils
import app.breeze.browser.data.BrowserTab
import app.breeze.browser.data.SearchBarDisplayMode
import app.breeze.browser.data.SearchEngine
import app.breeze.browser.data.ToolbarCustomizationState

/**
 * Full single-row browser bar used in BOTH:
 * - Top Bar Style:    [Engine] -> [Search bar] -> [Media grabber] -> [Home] -> [Tab count] -> [3-dot]
 * - Bottom Bar Style: [Engine] -> [Search bar] -> [Media grabber] -> [Home] -> [Tab count] -> [3-dot]
 */
@Composable
fun BreezeCombinedToolbar(
    currentUrl: String,
    currentTitle: String = "",
    isHome: Boolean,
    isLoading: Boolean,
    progress: Float,
    isIncognito: Boolean,
    tabCount: Int,
    selectedEngine: SearchEngine,
    customSearchName: String = "",
    searchBarDisplayMode: SearchBarDisplayMode = SearchBarDisplayMode.WEBSITE_LINK,
    enableTabSwipe: Boolean = true,
    focusRequestToken: Int,
    isAtBottom: Boolean,
    detectedMediaCount: Int = 0,
    onSelectEngine: (SearchEngine) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onMediaGrabberClick: () -> Unit,
    onHomeClick: () -> Unit,
    onTabCountClick: () -> Unit,
    overflowMenuContent: @Composable (expanded: Boolean, onDismiss: () -> Unit) -> Unit,
    onMenuClick: () -> Unit,
    menuExpanded: Boolean,
    onMenuDismiss: () -> Unit,
    onSwipePrevTab: () -> Unit = {},
    onSwipeNextTab: () -> Unit = {},
    onToolbarLongPress: () -> Unit = {},
    toolbarCustomization: ToolbarCustomizationState = ToolbarCustomizationState(),
    canGoBack: Boolean = false,
    canGoForward: Boolean = false,
    onBackClick: () -> Unit = {},
    onForwardClick: () -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    onSavePageClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (isAtBottom && isLoading) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            } else if (isAtBottom) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                // 1. Search engine selector icon
                SearchEngineSelectorButton(
                    selectedEngine = selectedEngine,
                    customSearchName = customSearchName,
                    onSelectEngine = onSelectEngine
                )

                // Optional Back & Forward desktop-style icons
                if (toolbarCustomization.showBackForwardIcons) {
                    IconButton(
                        onClick = onBackClick,
                        enabled = !isHome && canGoBack,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = if (!isHome && canGoBack) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onForwardClick,
                        enabled = !isHome && canGoForward,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Forward",
                            tint = if (!isHome && canGoForward) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // 2. Search bar (pill)
                AddressSearchPill(
                    currentUrl = currentUrl,
                    currentTitle = currentTitle,
                    isHome = isHome,
                    isIncognito = isIncognito,
                    searchBarDisplayMode = searchBarDisplayMode,
                    enableTabSwipe = enableTabSwipe,
                    focusRequestToken = focusRequestToken,
                    onSubmitQuery = onSubmitQuery,
                    onSwipePrevTab = onSwipePrevTab,
                    onSwipeNextTab = onSwipeNextTab,
                    onLongPress = onToolbarLongPress,
                    modifier = Modifier.weight(1f)
                )

                // Optional custom search bar icons
                if (toolbarCustomization.showDownloadIcon) {
                    IconButton(
                        onClick = onDownloadsClick,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_download),
                            contentDescription = "Downloads",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (toolbarCustomization.showSaveIcon) {
                    IconButton(
                        onClick = onSavePageClick,
                        enabled = !isHome,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = BreezeIcons.SaveOffline,
                            contentDescription = "Save page",
                            tint = if (!isHome) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (toolbarCustomization.showHistoryIcon) {
                    IconButton(
                        onClick = onHistoryClick,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_history),
                            contentDescription = "History",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // 3. Media grabber icon with optional live badge count
                Box(contentAlignment = Alignment.Center) {
                    IconButton(
                        onClick = onMediaGrabberClick,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_media_grabber),
                            contentDescription = "Media grabber",
                            tint = if (detectedMediaCount > 0) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (detectedMediaCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 2.dp, end = 2.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (detectedMediaCount > 99) "99+" else "$detectedMediaCount",
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 9.sp
                            )
                        }
                    }
                }

                // 4. Home icon
                IconButton(
                    onClick = onHomeClick,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = "Home",
                        tint = if (isHome) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(21.dp)
                    )
                }

                // 5. Tab count icon
                TabCountButton(
                    count = tabCount,
                    isIncognito = isIncognito,
                    onClick = onTabCountClick
                )

                // 6. 3-dot menu icon
                Box {
                    IconButton(
                        onClick = onMenuClick,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    overflowMenuContent(menuExpanded, onMenuDismiss)
                }
            }

            if (!isAtBottom && isLoading) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            } else if (!isAtBottom) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
    }
}

/**
 * Top bar for "Both (Top + Bottom Split)" style:
 * [Search engine selector icon] -> [Search bar] -> [Media grabber icon]
 */
@Composable
fun BreezeSplitTopToolbar(
    currentUrl: String,
    currentTitle: String = "",
    isHome: Boolean,
    isLoading: Boolean,
    progress: Float,
    isIncognito: Boolean,
    selectedEngine: SearchEngine,
    customSearchName: String = "",
    searchBarDisplayMode: SearchBarDisplayMode = SearchBarDisplayMode.WEBSITE_LINK,
    enableTabSwipe: Boolean = true,
    focusRequestToken: Int,
    detectedMediaCount: Int = 0,
    onSelectEngine: (SearchEngine) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onMediaGrabberClick: () -> Unit,
    onSwipePrevTab: () -> Unit = {},
    onSwipeNextTab: () -> Unit = {},
    onToolbarLongPress: () -> Unit = {},
    toolbarCustomization: ToolbarCustomizationState = ToolbarCustomizationState(),
    canGoBack: Boolean = false,
    canGoForward: Boolean = false,
    onBackClick: () -> Unit = {},
    onForwardClick: () -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    onSavePageClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // 1. Search engine selector icon
                SearchEngineSelectorButton(
                    selectedEngine = selectedEngine,
                    customSearchName = customSearchName,
                    onSelectEngine = onSelectEngine
                )

                // Optional Back & Forward icons
                if (toolbarCustomization.showBackForwardIcons) {
                    IconButton(
                        onClick = onBackClick,
                        enabled = !isHome && canGoBack,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = if (!isHome && canGoBack) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onForwardClick,
                        enabled = !isHome && canGoForward,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Forward",
                            tint = if (!isHome && canGoForward) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // 2. Search bar
                AddressSearchPill(
                    currentUrl = currentUrl,
                    currentTitle = currentTitle,
                    isHome = isHome,
                    isIncognito = isIncognito,
                    searchBarDisplayMode = searchBarDisplayMode,
                    enableTabSwipe = enableTabSwipe,
                    focusRequestToken = focusRequestToken,
                    onSubmitQuery = onSubmitQuery,
                    onSwipePrevTab = onSwipePrevTab,
                    onSwipeNextTab = onSwipeNextTab,
                    onLongPress = onToolbarLongPress,
                    modifier = Modifier.weight(1f)
                )

                // Optional custom search bar icons
                if (toolbarCustomization.showDownloadIcon) {
                    IconButton(
                        onClick = onDownloadsClick,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_download),
                            contentDescription = "Downloads",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                if (toolbarCustomization.showSaveIcon) {
                    IconButton(
                        onClick = onSavePageClick,
                        enabled = !isHome,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = BreezeIcons.SaveOffline,
                            contentDescription = "Save page",
                            tint = if (!isHome) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                if (toolbarCustomization.showHistoryIcon) {
                    IconButton(
                        onClick = onHistoryClick,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_history),
                            contentDescription = "History",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // 3. Media grabber icon with optional live badge count
                Box(contentAlignment = Alignment.Center) {
                    IconButton(
                        onClick = onMediaGrabberClick,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_media_grabber),
                            contentDescription = "Media grabber",
                            tint = if (detectedMediaCount > 0) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    if (detectedMediaCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 3.dp, end = 3.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (detectedMediaCount > 99) "99+" else "$detectedMediaCount",
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 9.sp
                            )
                        }
                    }
                }
            }

            if (isLoading) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            } else {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
    }
}

/**
 * Bottom bar for "Both (Top + Bottom Split)" style:
 * [Previous page ←] [Next page →] [Home] [Tab count] [3-dot menu]
 */
@Composable
fun BreezeSplitBottomToolbar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    isHome: Boolean,
    isIncognito: Boolean,
    tabCount: Int,
    onBackClick: () -> Unit,
    onForwardClick: () -> Unit,
    onHomeClick: () -> Unit,
    onTabCountClick: () -> Unit,
    menuExpanded: Boolean,
    onMenuClick: () -> Unit,
    onMenuDismiss: () -> Unit,
    overflowMenuContent: @Composable (expanded: Boolean, onDismiss: () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // 1. Previous page ←
                IconButton(
                    onClick = onBackClick,
                    enabled = canGoBack
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Previous page",
                        tint = if (canGoBack) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        }
                    )
                }

                // 2. Next page →
                IconButton(
                    onClick = onForwardClick,
                    enabled = canGoForward
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Next page",
                        tint = if (canGoForward) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        }
                    )
                }

                // 3. Home
                IconButton(onClick = onHomeClick) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = "Home",
                        tint = if (isHome) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }

                // 4. Tab count
                TabCountButton(
                    count = tabCount,
                    isIncognito = isIncognito,
                    onClick = onTabCountClick
                )

                // 5. 3-dot menu
                Box {
                    IconButton(onClick = onMenuClick) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More options",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    overflowMenuContent(menuExpanded, onMenuDismiss)
                }
            }
        }
    }
}

@Composable
fun SearchEngineIcon(
    engine: SearchEngine,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    val iconRes = when (engine) {
        SearchEngine.GOOGLE -> R.drawable.ic_se_google
        SearchEngine.BING -> R.drawable.ic_se_bing
        SearchEngine.BRAVE, SearchEngine.BRAVE_SEARCH -> R.drawable.ic_se_brave
        SearchEngine.STARTPAGE -> R.drawable.ic_se_startpage
        SearchEngine.DUCKDUCKGO -> R.drawable.ic_se_duckduckgo
        SearchEngine.SEARXNG -> R.drawable.ic_se_searxng
        SearchEngine.MOJEEK -> R.drawable.ic_se_mojeek
        SearchEngine.YACY -> R.drawable.ic_se_yacy
        SearchEngine.METAGER -> R.drawable.ic_se_metager
        SearchEngine.QWANT -> R.drawable.ic_se_qwant
        SearchEngine.KAGI -> R.drawable.ic_se_kagi
        SearchEngine.SWISSCOWS -> R.drawable.ic_se_swisscows
        SearchEngine.ECOSIA -> R.drawable.ic_se_ecosia
        SearchEngine.CUSTOM -> null
    }
    if (iconRes != null) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = engine.label,
            contentScale = ContentScale.Fit,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
        )
    } else {
        Icon(
            painter = painterResource(R.drawable.ic_globe),
            contentDescription = engine.label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = modifier.size(size)
        )
    }
}

@Composable
fun SearchEngineSelectorButton(
    selectedEngine: SearchEngine,
    customSearchName: String = "",
    onSelectEngine: (SearchEngine) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable { expanded = true },
            contentAlignment = Alignment.Center
        ) {
            SearchEngineIcon(engine = selectedEngine, size = 22.dp)
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.heightIn(max = 360.dp)
        ) {
            Text(
                text = "Search engine",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            SearchEngine.entries.forEach { engine ->
                val isSelected = engine == selectedEngine
                val displayLabel = if (engine == SearchEngine.CUSTOM && customSearchName.isNotBlank()) {
                    customSearchName
                } else {
                    engine.label
                }
                DropdownMenuItem(
                    text = {
                        Text(
                            text = displayLabel,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            SearchEngineIcon(engine = engine, size = 20.dp)
                        }
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else null,
                    onClick = {
                        onSelectEngine(engine)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AddressSearchPill(
    currentUrl: String,
    currentTitle: String = "",
    isHome: Boolean,
    isIncognito: Boolean,
    searchBarDisplayMode: SearchBarDisplayMode = SearchBarDisplayMode.WEBSITE_LINK,
    enableTabSwipe: Boolean = true,
    focusRequestToken: Int,
    onSubmitQuery: (String) -> Unit,
    onSwipePrevTab: () -> Unit = {},
    onSwipeNextTab: () -> Unit = {},
    onLongPress: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    var isFocused by remember { mutableStateOf(false) }
    var fieldValue by remember(currentUrl, isHome) {
        mutableStateOf(TextFieldValue(if (isHome) "" else currentUrl))
    }
    var dragAccumulated by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(focusRequestToken) {
        if (focusRequestToken > 0) {
            val full = if (isHome) "" else currentUrl
            fieldValue = TextFieldValue(
                text = full,
                selection = TextRange(0, full.length)
            )
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    val displayText = if (isHome) {
        if (isIncognito) "Search privately" else "Search or type URL"
    } else if (searchBarDisplayMode == SearchBarDisplayMode.WEBSITE_NAME) {
        currentTitle.ifBlank { UrlUtils.displayHost(currentUrl) }
    } else {
        currentUrl.ifBlank { UrlUtils.displayHost(currentUrl) }
    }

    Surface(
        modifier = modifier
            .height(40.dp)
            .clip(CircleShape)
            .pointerInput(isFocused, enableTabSwipe) {
                if (!isFocused && enableTabSwipe) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccumulated = 0f },
                        onDragEnd = {
                            if (dragAccumulated > 72f) {
                                onSwipePrevTab()
                            } else if (dragAccumulated < -72f) {
                                onSwipeNextTab()
                            }
                            dragAccumulated = 0f
                        },
                        onDragCancel = { dragAccumulated = 0f },
                        onHorizontalDrag = { _, dragAmount ->
                            dragAccumulated += dragAmount
                        }
                    )
                }
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    focusRequester.requestFocus()
                    keyboardController?.show()
                },
                onLongClick = onLongPress
            ),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!isFocused && isHome) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                // Single persistent BasicTextField prevents losing focus on tap.
                BasicTextField(
                    value = if (isFocused) fieldValue else TextFieldValue(""),
                    onValueChange = { if (isFocused) fieldValue = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            val query = fieldValue.text.trim()
                            if (query.isNotEmpty()) {
                                onSubmitQuery(query)
                                keyboardController?.hide()
                            }
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { state ->
                            val nowFocused = state.isFocused
                            if (nowFocused && !isFocused) {
                                val full = if (isHome) "" else currentUrl
                                fieldValue = TextFieldValue(
                                    text = full,
                                    selection = TextRange(0, full.length)
                                )
                            }
                            isFocused = nowFocused
                        },
                    decorationBox = { inner ->
                        if (!isFocused) {
                            Text(
                                text = displayText,
                                color = if (isHome) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else if (fieldValue.text.isEmpty()) {
                            Text(
                                text = if (isIncognito) "Search privately" else "Search or type URL",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isFocused) inner()
                    }
                )
            }

            if (isFocused && fieldValue.text.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .clickable { fieldValue = TextFieldValue("") }
                )
            }
        }
    }
}

@Composable
fun BrowserTabBar(
    tabs: List<BrowserTab>,
    activeTabId: Long,
    onSelectTab: (Long) -> Unit,
    onCloseTab: (Long) -> Unit,
    onNewTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(tabs, key = { it.id }) { tab ->
                    val isActive = tab.id == activeTabId
                    Surface(
                        shape = CircleShape,
                        color = if (isActive) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = if (isActive) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                        } else null,
                        modifier = Modifier
                            .height(30.dp)
                            .widthIn(min = 84.dp, max = 160.dp)
                            .clip(CircleShape)
                            .clickable { onSelectTab(tab.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = tab.title.ifBlank {
                                    if (tab.isHome) "Home" else UrlUtils.displayHost(tab.url)
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            IconButton(
                                onClick = { onCloseTab(tab.id) },
                                modifier = Modifier.size(20.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close tab",
                                    tint = if (isActive) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }
                item {
                    IconButton(
                        onClick = onNewTab,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "New tab",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}

@Composable
fun TabCountButton(
    count: Int,
    isIncognito: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = if (count > 99) ":D" else count.toString()
    val strokeColor = if (isIncognito) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    IconButton(
        onClick = onClick,
        modifier = modifier.size(36.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .border(
                    width = 1.8.dp,
                    color = strokeColor,
                    shape = RoundedCornerShape(6.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = if (count >= 10) 10.sp else 11.sp
                ),
                color = strokeColor,
                maxLines = 1
            )
        }
    }
}
