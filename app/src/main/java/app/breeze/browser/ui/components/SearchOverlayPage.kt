package app.breeze.browser.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.breeze.browser.R
import app.breeze.browser.browser.UrlUtils
import app.breeze.browser.data.FavoriteSite
import app.breeze.browser.data.HistoryItem
import app.breeze.browser.data.SearchEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private val DEFAULT_TRENDING_SEARCHES = listOf(
    "Today weather",
    "Top news headlines",
    "Live cricket score",
    "Android updates",
    "Movies near me",
    "Tech news today",
    "Currency converter",
    "Translate English to Hindi"
)

/**
 * Search page content ONLY (Search Suggestions, Favorite Suggestions, History, Trending Searches).
 * Rendered inside the Scaffold content area below (or above in BOTTOM toolbar mode) the REAL
 * browser toolbar search bar so the page transition NEVER moves, replaces, or interferes with
 * the search bar's independent horizontal stretch animation.
 */
@Composable
fun SearchOverlayPage(
    visible: Boolean,
    query: String,
    isIncognito: Boolean,
    selectedEngine: SearchEngine,
    favorites: List<FavoriteSite>,
    history: List<HistoryItem>,
    onFillQuery: (String) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    searchSuggestionsEnabled: Boolean = true,
    recentHistorySuggestionsEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(190, easing = FastOutSlowInEasing)) +
            slideInVertically(tween(230, easing = FastOutSlowInEasing)) { it / 18 },
        exit = fadeOut(tween(140, easing = FastOutSlowInEasing)) +
            slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { it / 18 },
        modifier = modifier
    ) {
        val keyboardController = LocalSoftwareKeyboardController.current
        var liveSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
        val queryText = query.trim()

        // Debounced live search suggestions over HTTPS (fails silently offline)
        LaunchedEffect(queryText, selectedEngine, isIncognito, searchSuggestionsEnabled) {
            if (!searchSuggestionsEnabled || queryText.length < 2) {
                liveSuggestions = emptyList()
                return@LaunchedEffect
            }
            delay(180)
            liveSuggestions = fetchSearchSuggestions(queryText, selectedEngine)
        }

        val filteredFavorites = remember(favorites, queryText) {
            if (queryText.isBlank()) favorites.take(8)
            else favorites.filter {
                it.title.contains(queryText, ignoreCase = true) ||
                    it.url.contains(queryText, ignoreCase = true)
            }.take(6)
        }

        val filteredHistory = remember(history, queryText, recentHistorySuggestionsEnabled) {
            if (!recentHistorySuggestionsEnabled) return@remember emptyList()
            val base = if (queryText.isBlank()) history
            else history.filter {
                it.title.contains(queryText, ignoreCase = true) ||
                    it.url.contains(queryText, ignoreCase = true)
            }
            base.distinctBy { it.url }.take(if (queryText.isBlank()) 8 else 6)
        }

        val showDirectUrlRow = remember(queryText) {
            queryText.isNotBlank() && (
                queryText.contains(".") ||
                    queryText.startsWith("http://") ||
                    queryText.startsWith("https://")
                )
        }

        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .testTag("search_results_page")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Direct search / navigate row for current query
                    if (queryText.isNotBlank()) {
                        item(key = "direct_query") {
                            SearchSuggestionRow(
                                icon = {
                                    Icon(
                                        imageVector = if (showDirectUrlRow) {
                                            Icons.AutoMirrored.Rounded.KeyboardArrowRight
                                        } else {
                                            Icons.Rounded.Search
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                title = queryText,
                                subtitle = if (showDirectUrlRow) {
                                    "Open website or search"
                                } else {
                                    "Search with ${selectedEngine.label}"
                                },
                                onClick = {
                                    keyboardController?.hide()
                                    onSubmitQuery(queryText)
                                },
                                onFill = null
                            )
                        }
                    }

                    // 1. Live Search Suggestions
                    if (searchSuggestionsEnabled && liveSuggestions.isNotEmpty()) {
                        item(key = "hdr_suggestions") {
                            SearchSectionHeader("Search Suggestions")
                        }
                        items(liveSuggestions, key = { "sug_$it" }) { suggestion ->
                            SearchSuggestionRow(
                                icon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                title = suggestion,
                                subtitle = null,
                                onClick = {
                                    keyboardController?.hide()
                                    onSubmitQuery(suggestion)
                                },
                                onFill = { onFillQuery(suggestion) }
                            )
                        }
                    }

                    // 2. Favorite Suggestions
                    if (filteredFavorites.isNotEmpty()) {
                        item(key = "hdr_favorites") {
                            SearchSectionHeader("Favorite Suggestions")
                        }
                        item(key = "favorites_row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(filteredFavorites, key = { "fav_${it.id}" }) { fav ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        border = BorderStroke(
                                            0.5.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                        ),
                                        shadowElevation = 2.dp,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable {
                                                keyboardController?.hide()
                                                onOpenUrl(fav.url)
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Star,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = fav.title.ifBlank { UrlUtils.displayHost(fav.url) },
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3. History of Recents (consistent across tap and swipe entry methods)
                    if (filteredHistory.isNotEmpty()) {
                        item(key = "hdr_history") {
                            SearchSectionHeader("History")
                        }
                        items(filteredHistory, key = { "hist_${it.id}_${it.url}" }) { item ->
                            SearchSuggestionRow(
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_history),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
                                },
                                title = item.title.ifBlank { UrlUtils.displayHost(item.url) },
                                subtitle = UrlUtils.displayHost(item.url),
                                onClick = {
                                    keyboardController?.hide()
                                    onOpenUrl(item.url)
                                },
                                onFill = { onFillQuery(item.url) }
                            )
                        }
                    }

                    // 4. Trending Searches (always shown consistently across tap and swipe)
                    item(key = "hdr_trending") {
                        SearchSectionHeader("Trending Searches")
                    }
                    items(DEFAULT_TRENDING_SEARCHES, key = { "trend_$it" }) { trend ->
                        SearchSuggestionRow(
                            icon = {
                                Icon(
                                    imageVector = SearchOverlayIcons.TrendingUp,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            title = trend,
                            subtitle = null,
                            onClick = {
                                keyboardController?.hide()
                                onSubmitQuery(trend)
                            },
                            onFill = { onFillQuery(trend) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 4.dp)
    )
}

@Composable
private fun SearchSuggestionRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    onFill: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (onFill != null) {
            IconButton(
                onClick = onFill,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = SearchOverlayIcons.NorthWest,
                    contentDescription = "Insert into search bar",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private suspend fun fetchSearchSuggestions(
    query: String,
    engine: SearchEngine
): List<String> = withContext(Dispatchers.IO) {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return@withContext emptyList()
    runCatching {
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val suggestUrl = when (engine) {
            SearchEngine.DUCKDUCKGO, SearchEngine.STARTPAGE ->
                "https://duckduckgo.com/ac/?q=$encoded&type=list"
            else ->
                "https://suggestqueries.google.com/complete/search?client=firefox&q=$encoded"
        }
        val conn = (URL(suggestUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 2500
            readTimeout = 2500
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching emptyList()
            val body = conn.inputStream.bufferedReader().use {
                app.breeze.browser.data.BoundedStreamReader.readText(it, 128 * 1024, truncateIfExceeded = false)
            } ?: return@runCatching emptyList()
            val root = JSONArray(body)
            val arr = if (root.length() >= 2) root.optJSONArray(1) else null
            if (arr == null) return@runCatching emptyList()
            buildList {
                for (i in 0 until minOf(arr.length(), 7)) {
                    val s = arr.optString(i).trim()
                    if (s.isNotEmpty() && !s.equals(trimmed, ignoreCase = true)) add(s)
                }
            }
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(emptyList())
}

private object SearchOverlayIcons {
    val TrendingUp: ImageVector by lazy {
        ImageVector.Builder("TrendingUp", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(androidx.compose.ui.graphics.Color.Black)) {
                moveTo(16f, 6f); lineTo(18.29f, 8.29f); lineTo(13.41f, 13.17f)
                lineTo(9.41f, 9.17f); lineTo(2f, 16.59f); lineTo(3.41f, 18f)
                lineTo(9.41f, 12f); lineTo(13.41f, 16f); lineTo(19.71f, 9.71f)
                lineTo(22f, 12f); verticalLineTo(6f); close()
            }
        }.build()
    }

    val NorthWest: ImageVector by lazy {
        ImageVector.Builder("NorthWest", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(androidx.compose.ui.graphics.Color.Black)) {
                moveTo(5f, 15f); horizontalLineTo(7f); verticalLineTo(8.41f)
                lineTo(18.59f, 20f); lineTo(20f, 18.59f); lineTo(8.41f, 7f)
                horizontalLineTo(15f); verticalLineTo(5f); horizontalLineTo(5f); close()
            }
        }.build()
    }
}
