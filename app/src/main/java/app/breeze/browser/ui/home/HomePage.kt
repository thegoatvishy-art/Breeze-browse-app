package app.breeze.browser.ui.home

import android.content.res.Configuration
import android.graphics.Bitmap
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.breeze.browser.R
import app.breeze.browser.browser.UrlUtils
import app.breeze.browser.data.BreezeSoundEffects
import app.breeze.browser.data.BreezeSoundEvent
import app.breeze.browser.data.FavoriteIconStyle
import app.breeze.browser.data.FavoriteSite
import app.breeze.browser.data.HistoryItem
import app.breeze.browser.data.HomeCustomizationState
import app.breeze.browser.data.HomeShortcutId
import app.breeze.browser.data.PROFILE_WALLPAPER_PRESETS
import app.breeze.browser.data.ProfileMediaHelper
import app.breeze.browser.data.SearchEngine
import app.breeze.browser.data.TileLayoutStyle
import app.breeze.browser.ui.components.BreezeIcons
import app.breeze.browser.ui.components.BreezeLogoMark
import app.breeze.browser.ui.components.SearchEngineSelectorButton
import app.breeze.browser.ui.components.SiteAvatar
import androidx.compose.foundation.BorderStroke

/**
 * Custom Breeze Browser Home Page:
 * - Prominent centered pill Search bar (with optional Mic & Lens icons)
 * - Customizable shortcuts row & layout styles
 * - Customizable Favorites sites grid + "+" button (long-press opens Edit, Delete, Save)
 * - Optional Recent Activity section (rounded grouped list rows)
 * - Swipe-down gesture to focus/open the search bar
 */
@Composable
fun HomePage(
    widthSizeClass: WindowWidthSizeClass,
    isIncognito: Boolean,
    selectedEngine: SearchEngine,
    customSearchName: String = "",
    favorites: List<FavoriteSite>,
    recentActivity: List<HistoryItem>,
    homeCustomization: HomeCustomizationState = HomeCustomizationState(),
    swipeDownToSearchEnabled: Boolean = true,
    focusSearchToken: Int = 0,
    profileKey: String = "",
    wallpaperPath: String = "",
    wallpaperPreset: String = "none",
    isDarkTheme: Boolean = true,
    onToggleTheme: () -> Unit = {},
    onOpenHomeCustomization: () -> Unit = {},
    onSelectEngine: (SearchEngine) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onSwipeDownToSearch: () -> Unit = {},
    onMicClick: () -> Unit = {},
    onLensClick: () -> Unit = {},
    onDownloadsClick: () -> Unit,
    onVideoPlayerClick: () -> Unit = {},
    onSettingsClick: () -> Unit,
    onBookmarksClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onIncognitoClick: () -> Unit,
    onSavedPagesClick: () -> Unit = {},
    onAdBlockerClick: () -> Unit = {},
    onNewTabClick: () -> Unit = {},
    onFavoriteClick: (FavoriteSite) -> Unit,
    onAddFavoriteClick: () -> Unit,
    onEditFavorite: (FavoriteSite) -> Unit,
    onDeleteFavorite: (FavoriteSite) -> Unit,
    onSaveFavorite: (FavoriteSite) -> Unit,
    onRecentItemClick: (HistoryItem) -> Unit,
    onSeeAllHistoryClick: () -> Unit,
    availableUpdateVersion: String? = null,
    onUpdatePillClick: () -> Unit = {},
    onOpenSearchOverlay: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val maxContentWidth = when (widthSizeClass) {
        WindowWidthSizeClass.Expanded -> 760.dp
        WindowWidthSizeClass.Medium -> 620.dp
        else -> 560.dp
    }
    val favoriteColumns = when {
        isLandscape -> 5
        widthSizeClass == WindowWidthSizeClass.Expanded -> 6
        widthSizeClass == WindowWidthSizeClass.Medium -> 5
        else -> 4
    }

    val listState = rememberLazyListState()
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val triggerPx = with(density) { 84.dp.toPx() }
    val maxPullPx = with(density) { 148.dp.toPx() }
    var rawPullDown by remember { mutableFloatStateOf(0f) }
    var thresholdLatched by remember { mutableStateOf(false) }
    val animatedPullOffset by animateFloatAsState(
        targetValue = rawPullDown.coerceIn(0f, maxPullPx),
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "home_pull_down"
    )
    val swipeDownConnection = remember(listState, swipeDownToSearchEnabled, triggerPx, maxPullPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0f && rawPullDown > 0f && source == NestedScrollSource.UserInput) {
                    val consume = minOf(rawPullDown, -available.y)
                    rawPullDown = (rawPullDown - consume).coerceAtLeast(0f)
                    if (rawPullDown < triggerPx) thresholdLatched = false
                    return Offset(0f, -consume)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!swipeDownToSearchEnabled) return Offset.Zero
                val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                if (atTop && available.y > 0f && source == NestedScrollSource.UserInput) {
                    val resistance = 0.56f * (1f - (rawPullDown / maxPullPx).coerceIn(0f, 0.85f))
                    val nextPull = (rawPullDown + available.y * resistance).coerceAtMost(maxPullPx)
                    rawPullDown = nextPull
                    if (nextPull >= triggerPx && !thresholdLatched) {
                        thresholdLatched = true
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    } else if (nextPull < triggerPx && thresholdLatched) {
                        thresholdLatched = false
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (rawPullDown > 0f) {
                    val shouldTrigger = rawPullDown >= triggerPx
                    rawPullDown = 0f
                    thresholdLatched = false
                    if (shouldTrigger) {
                        BreezeSoundEffects.play(context, BreezeSoundEvent.HOME_SWIPE_SEARCH)
                        onSwipeDownToSearch()
                    }
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (rawPullDown > 0f) {
                    val shouldTrigger = rawPullDown >= triggerPx
                    rawPullDown = 0f
                    thresholdLatched = false
                    if (shouldTrigger) {
                        BreezeSoundEffects.play(context, BreezeSoundEvent.HOME_SWIPE_SEARCH)
                        onSwipeDownToSearch()
                    }
                }
                return Velocity.Zero
            }
        }
    }

    val isShortcutsColored = homeCustomization.shortcutsColored || homeCustomization.shortcutsLayout == TileLayoutStyle.COLORED
    val isFavoritesColored = homeCustomization.favoritesColored || homeCustomization.favoritesLayout == TileLayoutStyle.COLORED
    val bgTarget = remember(isIncognito, profileKey, wallpaperPath, wallpaperPreset) {
        listOf(if (isIncognito) "incognito" else profileKey, wallpaperPath, wallpaperPreset)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .nestedScroll(swipeDownConnection),
        contentAlignment = Alignment.TopCenter
    ) {
        Crossfade(
            targetState = bgTarget,
            animationSpec = tween(durationMillis = 220),
            label = "profile_bg_crossfade",
            modifier = Modifier.fillMaxSize()
        ) { target ->
            val key = target[0]
            val path = target[1]
            val preset = target[2]
            val incognitoBg = key == "incognito"
            val darkSurface = isDarkTheme || isIncognito || incognitoBg || MaterialTheme.colorScheme.surface.luminance() < 0.5f
            val decodedBitmap by produceState<Bitmap?>(initialValue = null, path, incognitoBg) {
                value = null
                if (!incognitoBg && path.isNotBlank()) {
                    value = ProfileMediaHelper.decodeBitmap(path, 1440)
                }
            }
            val presetColors = remember(preset, incognitoBg) {
                if (incognitoBg) emptyList()
                else PROFILE_WALLPAPER_PRESETS.firstOrNull { it.id == preset }?.colors.orEmpty()
            }
            val bgColor = MaterialTheme.colorScheme.background
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        when {
                            preset == "monochrome" && decodedBitmap == null && !darkSurface -> {
                                Modifier.background(
                                    Brush.verticalGradient(
                                        0f to Color(0xFFFFFFFF),
                                        0.5f to Color(0xFFF3F4F6),
                                        1f to Color(0xFFE5E7EB)
                                    )
                                )
                            }
                            preset == "monochrome" && decodedBitmap == null && darkSurface -> {
                                Modifier.background(
                                    Brush.verticalGradient(
                                        0f to Color(0xFF0A0A0A),
                                        0.5f to Color(0xFF1C1C1E),
                                        1f to Color(0xFF050505)
                                    )
                                )
                            }
                            presetColors.size >= 2 && decodedBitmap == null && !darkSurface -> {
                                // Light theme: blend smoothly from pure white top through a very airy tint back to pure white bottom
                                val midTint = androidx.compose.ui.graphics.lerp(
                                    Color.White,
                                    Color(presetColors[1]),
                                    0.07f
                                )
                                Modifier.background(
                                    Brush.verticalGradient(
                                        0f to bgColor,
                                        0.28f to androidx.compose.ui.graphics.lerp(bgColor, midTint, 0.7f),
                                        0.55f to midTint,
                                        0.85f to androidx.compose.ui.graphics.lerp(bgColor, midTint, 0.55f),
                                        1f to bgColor
                                    )
                                )
                            }
                            presetColors.size >= 2 && decodedBitmap == null -> {
                                Modifier.background(Brush.verticalGradient(presetColors.map { Color(it) }))
                            }
                            else -> Modifier.background(bgColor)
                        }
                    )
            ) {
                decodedBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Profile background wallpaper",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (decodedBitmap != null) {
                    if (!darkSurface) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to bgColor,
                                        0.2f to bgColor.copy(alpha = 0.72f),
                                        0.55f to bgColor.copy(alpha = 0.58f),
                                        0.85f to bgColor.copy(alpha = 0.78f),
                                        1f to bgColor
                                    )
                                )
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(bgColor.copy(alpha = 0.36f))
                        )
                    }
                } else if (presetColors.size >= 2 && darkSurface) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(bgColor.copy(alpha = 0.18f))
                    )
                }
            }
        }
        // Animated pull-down search pill peeking down from the top edge
        val pullFraction = (animatedPullOffset / triggerPx).coerceIn(0f, 1.25f)
        val clampedPullFraction = pullFraction.coerceIn(0f, 1f)
        val isReadyToSearch = pullFraction >= 1f
        val pullPillContainerColor by animateColorAsState(
            targetValue = if (isReadyToSearch) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            animationSpec = tween(160),
            label = "pull_pill_bg"
        )
        val pullPillContentColor by animateColorAsState(
            targetValue = if (isReadyToSearch) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            animationSpec = tween(160),
            label = "pull_pill_fg"
        )
        val readyScaleBoost by animateFloatAsState(
            targetValue = if (isReadyToSearch) 1.04f else 1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
            label = "pull_pill_pop"
        )
        if (animatedPullOffset > 2f) {
            val topRevealPx = with(density) { 18.dp.toPx() }
            Surface(
                shape = CircleShape,
                color = pullPillContainerColor,
                shadowElevation = if (isReadyToSearch) 8.dp else 3.dp,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .graphicsLayer {
                        translationY = (animatedPullOffset * 0.44f) - topRevealPx
                        alpha = clampedPullFraction
                        val scale = (0.76f + (0.24f * clampedPullFraction)) * readyScaleBoost
                        scaleX = scale
                        scaleY = scale
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = pullPillContentColor,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer {
                                rotationZ = -22f + (22f * clampedPullFraction)
                            }
                    )
                    Text(
                        text = if (isReadyToSearch) "Release to search" else "Pull down to search",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = pullPillContentColor
                    )
                }
            }
        }

        if (isLandscape) {
            if (homeCustomization.showDateTime) {
                HomeDateTimeBlock(
                    isCornerLandscape = true,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 18.dp, top = 14.dp)
                )
            }
            if (homeCustomization.showThemeAndEditPill) {
                HomeTopActionIcons(
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = onToggleTheme,
                    onOpenCustomization = onOpenHomeCustomization,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 14.dp, top = 6.dp)
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = (
                if (isLandscape) {
                    Modifier
                        .widthIn(max = 540.dp)
                        .fillMaxWidth()
                        .fillMaxHeight()
                } else {
                    Modifier
                        .fillMaxSize()
                        .widthIn(max = maxContentWidth)
                }
                ).graphicsLayer {
                    translationY = animatedPullOffset * 0.78f
                    val pageScale = 1f - (clampedPullFraction * 0.014f)
                    scaleX = pageScale
                    scaleY = pageScale
                },
            contentPadding = if (isLandscape) {
                PaddingValues(horizontal = 16.dp, vertical = 6.dp)
            } else {
                PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            },
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 12.dp else 14.dp)
        ) {
            // Portrait top bar row: Date & Time (left) and Theme + Customization icons (right)
            if (!isLandscape && (homeCustomization.showDateTime || homeCustomization.showThemeAndEditPill)) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (homeCustomization.showDateTime) {
                            HomeDateTimeBlock(isCornerLandscape = false)
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }
                        if (homeCustomization.showThemeAndEditPill) {
                            HomeTopActionIcons(
                                isDarkTheme = isDarkTheme,
                                onToggleTheme = onToggleTheme,
                                onOpenCustomization = onOpenHomeCustomization
                            )
                        }
                    }
                }
            }

            // Subtle Brand / Incognito Header + Prominent Centered Search Bar
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            top = when {
                                isLandscape -> 4.dp
                                widthSizeClass == WindowWidthSizeClass.Compact -> 4.dp
                                else -> 12.dp
                            }
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (isIncognito) {
                        BreezeLogoMark(
                            size = 54.dp,
                            isIncognito = true,
                            animated = false,
                            withBadge = false
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    } else if (!homeCustomization.hideAppIcon) {
                        BreezeLogoMark(
                            size = 54.dp,
                            isIncognito = false,
                            animated = false,
                            withBadge = false
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    if (!homeCustomization.hideAppName || isIncognito) {
                        Text(
                            text = if (isIncognito) "Incognito" else "Breeze",
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.5).sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    if (isIncognito) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Pages you view here won't appear in history.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (!homeCustomization.hideSearchBar) {
                        Spacer(modifier = Modifier.height(14.dp))
                        HomeSearchBar(
                            selectedEngine = selectedEngine,
                            customSearchName = customSearchName,
                            isIncognito = isIncognito,
                            isDarkTheme = isDarkTheme,
                            showMicIcon = homeCustomization.showMicIcon,
                            showLensIcon = homeCustomization.showLensIcon,
                            focusToken = focusSearchToken,
                            onSelectEngine = onSelectEngine,
                            onSubmitSearch = onSubmitSearch,
                            onMicClick = onMicClick,
                            onLensClick = onLensClick,
                            onOpenSearchOverlay = onOpenSearchOverlay
                        )
                    }
                }
            }

            // Customizable Shortcuts Row
            if (homeCustomization.shortcutsLayout != TileLayoutStyle.HIDDEN &&
                homeCustomization.enabledShortcuts.isNotEmpty()
            ) {
                item {
                    ShortcutsRow(
                        shortcuts = homeCustomization.enabledShortcuts,
                        layoutStyle = homeCustomization.shortcutsLayout,
                        colored = isShortcutsColored,
                        isIncognito = isIncognito,
                        isDarkTheme = isDarkTheme,
                        onShortcutClick = { id ->
                            when (id) {
                                HomeShortcutId.DOWNLOADS -> onDownloadsClick()
                                HomeShortcutId.VIDEO_PLAYER -> onVideoPlayerClick()
                                HomeShortcutId.SETTINGS -> onSettingsClick()
                                HomeShortcutId.BOOKMARKS -> onBookmarksClick()
                                HomeShortcutId.HISTORY -> onHistoryClick()
                                HomeShortcutId.INCOGNITO -> onIncognitoClick()
                                HomeShortcutId.SAVED_PAGES -> onSavedPagesClick()
                                HomeShortcutId.AD_BLOCKER -> onAdBlockerClick()
                                HomeShortcutId.NEW_TAB -> onNewTabClick()
                            }
                        }
                    )
                }
            }

            // Favorites Sites Grid + "+" Button
            if (homeCustomization.favoritesLayout != TileLayoutStyle.HIDDEN) {
                item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Favorites",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp, start = 4.dp)
                    )
                    FavoritesGrid(
                        favorites = favorites,
                        columns = favoriteColumns,
                        layoutStyle = homeCustomization.favoritesLayout,
                        colored = isFavoritesColored,
                        isDarkTheme = isDarkTheme,
                        showFavicon = homeCustomization.favoriteIconStyle == FavoriteIconStyle.WEBSITE_ICON,
                        onFavoriteClick = onFavoriteClick,
                        onAddClick = onAddFavoriteClick,
                        onEditFavorite = onEditFavorite,
                        onDeleteFavorite = onDeleteFavorite,
                        onSaveFavorite = onSaveFavorite
                    )
                }
            }
            }

            // Recent Activity Section
            if (homeCustomization.showRecentActivity) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recent Activity",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                    if (recentActivity.isNotEmpty()) {
                        TextButton(
                            onClick = onSeeAllHistoryClick,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("See all")
                        }
                    }
                }
            }

            if (recentActivity.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isIncognito) {
                                "Incognito browsing isn't added to recent activity."
                            } else {
                                "Your recently visited pages will appear here."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 20.dp)
                        )
                    }
                }
            } else {
                val visible = recentActivity.take(6)
                itemsIndexed(
                    items = visible,
                    key = { _, item -> item.id }
                ) { index, item ->
                    val shape = groupedRowShape(index = index, total = visible.size)
                    Surface(
                        shape = shape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 1.dp)
                            .clip(shape)
                            .clickable { onRecentItemClick(item) }
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SiteAvatar(
                                    title = item.title,
                                    url = item.url,
                                    size = 36.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title.ifBlank { UrlUtils.displayHost(item.url) },
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = UrlUtils.displayHost(item.url),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = UrlUtils.formatRelativeTime(item.visitedAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (index < visible.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.padding(start = 64.dp, end = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
            }
        }

        if (!availableUpdateVersion.isNullOrBlank()) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onUpdatePillClick)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = BreezeIcons.Update,
                        contentDescription = "Update available",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Update v$availableUpdateVersion",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeSearchBar(
    selectedEngine: SearchEngine,
    customSearchName: String = "",
    isIncognito: Boolean,
    isDarkTheme: Boolean = true,
    showMicIcon: Boolean,
    showLensIcon: Boolean,
    focusToken: Int,
    onSelectEngine: (SearchEngine) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onMicClick: () -> Unit,
    onLensClick: () -> Unit,
    onOpenSearchOverlay: (() -> Unit)? = null
) {
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(focusToken) {
        if (focusToken > 0) {
            if (onOpenSearchOverlay != null) {
                onOpenSearchOverlay()
            } else {
                runCatching { focusRequester.requestFocus() }
                keyboardController?.show()
            }
        }
    }

    val darkBar = isDarkTheme || isIncognito || MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val barColor = if (darkBar) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val barBorder = if (darkBar) {
        BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    }

    Surface(
        shape = CircleShape,
        color = barColor,
        shadowElevation = if (isDarkTheme) 4.dp else 8.dp,
        border = barBorder,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(CircleShape)
            .clickable {
                if (onOpenSearchOverlay != null) {
                    onOpenSearchOverlay()
                } else {
                    runCatching { focusRequester.requestFocus() }
                    keyboardController?.show()
                }
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SearchEngineSelectorButton(
                selectedEngine = selectedEngine,
                customSearchName = customSearchName,
                onSelectEngine = onSelectEngine
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (onOpenSearchOverlay != null) {
                    Text(
                        text = if (isIncognito) {
                            "Search privately with ${selectedEngine.label}"
                        } else {
                            "Search or type URL"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    app.breeze.browser.ui.components.IncognitoKeyboardPrivacyScope(
                        enabled = isIncognito && app.breeze.browser.ui.components.LocalIncognitoKeyboardPrivacy.current
                    ) {
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 16.sp
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    if (query.isNotBlank()) {
                                        onSubmitSearch(query.trim())
                                        query = ""
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                            decorationBox = { inner ->
                                if (query.isEmpty()) {
                                    Text(
                                        text = if (isIncognito) {
                                            "Search privately with ${selectedEngine.label}"
                                        } else {
                                            "Search or type URL"
                                        },
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                }
                                inner()
                            }
                        )
                    }
                }
            }
            if (showMicIcon) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onMicClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = BreezeIcons.Mic,
                        contentDescription = "Voice search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            if (showLensIcon) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onLensClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = BreezeIcons.Lens,
                        contentDescription = "Visual search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        if (query.isNotBlank()) {
                            onSubmitSearch(query.trim())
                            query = ""
                        } else {
                            runCatching { focusRequester.requestFocus() }
                            keyboardController?.show()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

private fun tileShapeForStyle(style: TileLayoutStyle): Shape = when (style) {
    TileLayoutStyle.PILL -> RoundedCornerShape(percent = 50)
    TileLayoutStyle.SQUIRCLE -> RoundedCornerShape(14.dp)
    else -> CircleShape
}

private fun shortcutAccentColor(id: HomeShortcutId): Color = when (id) {
    HomeShortcutId.DOWNLOADS -> Color(0xFF4285F4)
    HomeShortcutId.VIDEO_PLAYER -> Color(0xFFE53935)
    HomeShortcutId.SETTINGS -> Color(0xFF78909C)
    HomeShortcutId.BOOKMARKS -> Color(0xFFF4B400)
    HomeShortcutId.HISTORY -> Color(0xFF0F9D58)
    HomeShortcutId.INCOGNITO -> Color(0xFFAB47BC)
    HomeShortcutId.SAVED_PAGES -> Color(0xFF26A69A)
    HomeShortcutId.AD_BLOCKER -> Color(0xFFEF5350)
    HomeShortcutId.NEW_TAB -> Color(0xFF5C6BC0)
}

@Composable
private fun ShortcutsRow(
    shortcuts: List<HomeShortcutId>,
    layoutStyle: TileLayoutStyle,
    colored: Boolean,
    isIncognito: Boolean,
    isDarkTheme: Boolean = true,
    onShortcutClick: (HomeShortcutId) -> Unit
) {
    val rows = shortcuts.chunked(5)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                rowItems.forEach { id ->
                    ShortcutItem(
                        id = id,
                        layoutStyle = layoutStyle,
                        colored = colored,
                        isIncognito = isIncognito,
                        isDarkTheme = isDarkTheme,
                        onClick = { onShortcutClick(id) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rows.size > 1) {
                    repeat(5 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutItem(
    id: HomeShortcutId,
    layoutStyle: TileLayoutStyle,
    colored: Boolean,
    isIncognito: Boolean,
    isDarkTheme: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isNormalSwitch = id == HomeShortcutId.INCOGNITO && isIncognito
    val displayLabel = if (isNormalSwitch) "Normal" else id.label
    val accent = if (isNormalSwitch) Color(0xFF4285F4) else shortcutAccentColor(id)
    val darkTile = isDarkTheme || isIncognito || MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val containerColor = when {
        layoutStyle == TileLayoutStyle.NONE -> Color.Transparent
        colored && !darkTile -> MaterialTheme.colorScheme.surfaceContainerLowest
        colored -> MaterialTheme.colorScheme.surfaceContainerHigh
        !darkTile -> MaterialTheme.colorScheme.surfaceContainerLowest
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val badgeBorder = when {
        layoutStyle == TileLayoutStyle.NONE -> null
        colored -> BorderStroke(1.dp, accent.copy(alpha = if (darkTile) 0.55f else 0.35f))
        !darkTile -> BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
        else -> BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    }
    val iconTint = when {
        colored -> accent
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    val shape = tileShapeForStyle(layoutStyle)
    val badgeWidth = if (layoutStyle == TileLayoutStyle.PILL) 56.dp else 46.dp

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = shape,
            color = containerColor,
            shadowElevation = if (layoutStyle == TileLayoutStyle.NONE) 0.dp else if (isDarkTheme) 2.dp else 5.dp,
            border = badgeBorder,
            modifier = Modifier
                .width(badgeWidth)
                .height(44.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
            when (id) {
                HomeShortcutId.DOWNLOADS -> Icon(
                    painter = painterResource(R.drawable.ic_download),
                    contentDescription = displayLabel,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
                HomeShortcutId.VIDEO_PLAYER -> Icon(
                    imageVector = BreezeIcons.Video,
                    contentDescription = displayLabel,
                    tint = iconTint,
                    modifier = Modifier.size(21.dp)
                )
                HomeShortcutId.SETTINGS -> Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = displayLabel,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
                HomeShortcutId.BOOKMARKS -> Icon(
                    painter = painterResource(R.drawable.ic_bookmark_border),
                    contentDescription = displayLabel,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
                HomeShortcutId.HISTORY -> Icon(
                    painter = painterResource(R.drawable.ic_history),
                    contentDescription = displayLabel,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
                HomeShortcutId.INCOGNITO -> Icon(
                    painter = painterResource(if (isNormalSwitch) R.drawable.ic_globe else R.drawable.ic_incognito),
                    contentDescription = displayLabel,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
                HomeShortcutId.SAVED_PAGES -> Icon(
                    imageVector = BreezeIcons.SaveOffline,
                    contentDescription = displayLabel,
                    tint = iconTint,
                    modifier = Modifier.size(21.dp)
                )
                HomeShortcutId.AD_BLOCKER -> Icon(
                    imageVector = BreezeIcons.Shield,
                    contentDescription = displayLabel,
                    tint = iconTint,
                    modifier = Modifier.size(21.dp)
                )
                HomeShortcutId.NEW_TAB -> Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = displayLabel,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = displayLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

private sealed interface GridEntry {
    data class Site(val site: FavoriteSite) : GridEntry
    data object AddButton : GridEntry
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoritesGrid(
    favorites: List<FavoriteSite>,
    columns: Int,
    layoutStyle: TileLayoutStyle,
    colored: Boolean,
    isDarkTheme: Boolean = true,
    showFavicon: Boolean,
    onFavoriteClick: (FavoriteSite) -> Unit,
    onAddClick: () -> Unit,
    onEditFavorite: (FavoriteSite) -> Unit,
    onDeleteFavorite: (FavoriteSite) -> Unit,
    onSaveFavorite: (FavoriteSite) -> Unit
) {
    val entries: List<GridEntry> = buildList {
        favorites.forEach { add(GridEntry.Site(it)) }
        add(GridEntry.AddButton)
    }
    val rows = entries.chunked(columns)
    val darkCard = isDarkTheme || MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val cardBg = when {
        layoutStyle == TileLayoutStyle.NONE -> Color.Transparent
        !darkCard -> MaterialTheme.colorScheme.surfaceContainerLowest
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val cardBorder = when {
        layoutStyle == TileLayoutStyle.NONE -> null
        !darkCard -> BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
        else -> BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cardBg,
        shadowElevation = if (layoutStyle == TileLayoutStyle.NONE) 0.dp else if (darkCard) 3.dp else 7.dp,
        border = cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    rowItems.forEach { entry ->
                        when (entry) {
                            is GridEntry.Site -> {
                                FavoriteTile(
                                    site = entry.site,
                                    layoutStyle = layoutStyle,
                                    colored = colored,
                                    showFavicon = showFavicon,
                                    onClick = { onFavoriteClick(entry.site) },
                                    onEdit = { onEditFavorite(entry.site) },
                                    onDelete = { onDeleteFavorite(entry.site) },
                                    onSave = { onSaveFavorite(entry.site) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            GridEntry.AddButton -> {
                                val shape = tileShapeForStyle(layoutStyle)
                                val neutralBtn = if (darkCard) {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                                val bg = when {
                                    layoutStyle == TileLayoutStyle.NONE -> Color.Transparent
                                    colored -> lerp(neutralBtn, MaterialTheme.colorScheme.primary, 0.14f)
                                    else -> lerp(neutralBtn, MaterialTheme.colorScheme.primary, 0.05f)
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable(onClick = onAddClick)
                                        .padding(vertical = 6.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(if (layoutStyle == TileLayoutStyle.PILL) 56.dp else 48.dp)
                                            .height(48.dp)
                                            .clip(shape)
                                            .background(bg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = "Add favorite",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Add",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteTile(
    site: FavoriteSite,
    layoutStyle: TileLayoutStyle,
    colored: Boolean,
    showFavicon: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val shape = tileShapeForStyle(layoutStyle)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { menuExpanded = true }
                )
                .padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val tileWidth = if (layoutStyle == TileLayoutStyle.PILL) 56.dp else 48.dp
            SiteAvatar(
                title = site.title,
                url = site.url,
                width = tileWidth,
                height = 48.dp,
                shape = shape,
                colored = colored,
                showFavicon = showFavicon
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = site.title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        // Exact required long-press menu options: Edit, Delete, Save
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            DropdownMenuItem(
                text = { Text("Edit") },
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                onClick = {
                    menuExpanded = false
                    onEdit()
                }
            )
            DropdownMenuItem(
                text = { Text("Delete") },
                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                onClick = {
                    menuExpanded = false
                    onDelete()
                }
            )
            DropdownMenuItem(
                text = { Text("Save") },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_bookmark_border),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                },
                onClick = {
                    menuExpanded = false
                    onSave()
                }
            )
        }
    }
}

private fun groupedRowShape(index: Int, total: Int): RoundedCornerShape {
    return when {
        total <= 1 -> RoundedCornerShape(20.dp)
        index == 0 -> RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
        index == total - 1 -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
        else -> RoundedCornerShape(6.dp)
    }
}

@Composable
private fun HomeDateTimeBlock(
    isCornerLandscape: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }
    var nowMs by remember { androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            val remaining = 15_000L - (System.currentTimeMillis() % 15_000L)
            delay(remaining.coerceAtLeast(1_000L))
            nowMs = System.currentTimeMillis()
        }
    }

    val timePattern = if (is24Hour) "HH:mm" else "h:mm a"
    val timeText = remember(nowMs / 60_000L, is24Hour) {
        SimpleDateFormat(timePattern, Locale.getDefault()).format(Date(nowMs))
    }
    val dateText = remember(nowMs / 60_000L) {
        SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(nowMs))
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = timeText,
            style = if (isCornerLandscape) {
                MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
            } else {
                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            },
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = dateText,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun HomeTopActionIcons(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onOpenCustomization: () -> Unit,
    modifier: Modifier = Modifier
) {
    val themeInteraction = remember { MutableInteractionSource() }
    val customInteraction = remember { MutableInteractionSource() }
    val themeDescription = if (isDarkTheme) {
        "Change theme mode (currently dark)"
    } else {
        "Change theme mode (currently light)"
    }

    Box(
        modifier = modifier.height(48.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = androidx.compose.foundation.BorderStroke(
                0.75.dp,
                MaterialTheme.colorScheme.outlineVariant
            ),
            shadowElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .height(34.dp)
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 32.dp, height = 34.dp)
                        .clip(CircleShape)
                        .indication(themeInteraction, LocalIndication.current),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = isDarkTheme,
                        transitionSpec = {
                            (fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.72f)) togetherWith
                                (fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 0.72f))
                        },
                        label = "home_theme_icon"
                    ) { dark ->
                        Icon(
                            imageVector = if (dark) BreezeIcons.DarkMode else BreezeIcons.LightMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .width(0.75.dp)
                        .height(14.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                Box(
                    modifier = Modifier
                        .size(width = 32.dp, height = 34.dp)
                        .clip(CircleShape)
                        .indication(customInteraction, LocalIndication.current),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = BreezeIcons.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
        Row(
            modifier = Modifier.height(48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 34.dp, height = 48.dp)
                    .semantics { contentDescription = themeDescription }
                    .clickable(
                        interactionSource = themeInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = onToggleTheme
                    )
            )
            Box(
                modifier = Modifier
                    .size(width = 34.dp, height = 48.dp)
                    .semantics { contentDescription = "Homepage customization" }
                    .clickable(
                        interactionSource = customInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = onOpenCustomization
                    )
            )
        }
    }
}

