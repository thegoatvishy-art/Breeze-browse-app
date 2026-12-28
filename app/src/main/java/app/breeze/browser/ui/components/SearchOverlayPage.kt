package app.breeze.browser.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
 * Full-screen Chrome-style search page displaying live Search Suggestions,
 * Favorite Suggestions, History matches, and Trending Searches.
 * Pressing Back cleanly hides the keyboard and dismisses the overlay so the
 * toolbar never retains a lingering cursor or hidden side icons.
 */
@Composable
fun SearchOverlayPage(
    visible: Boolean,
    initialQuery: String,
    isIncognito: Boolean,
    selectedEngine: SearchEngine,
    customSearchName: String = "",
    favorites: List<FavoriteSite>,
    history: List<HistoryItem>,
    onSelectEngine: (SearchEngine) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 16 },
        exit = fadeOut() + slideOutVertically { it / 16 },
        modifier = modifier
    ) {
        val keyboardController = LocalSoftwareKeyboardController.current
        val focusRequester = remember { FocusRequester() }
        var fieldValue by remember(initialQuery) {
            mutableStateOf(
                TextFieldValue(
                    text = initialQuery,
                    selection = TextRange(0, initialQuery.length)
                )
            )
        }
        var liveSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }

        BackHandler(enabled = visible) {
            keyboardController?.hide()
            onDismiss()
        }

        LaunchedEffect(visible) {
            if (visible) {
                delay(60)
                runCatching { focusRequester.requestFocus() }
                keyboardController?.show()
            }
        }

        val queryText = fieldValue.text.trim()

        // Debounced live search suggestions over HTTPS (fails silently offline)
        LaunchedEffect(queryText, selectedEngine, isIncognito) {
            if (queryText.length < 2 || queryText.contains("://") || queryText.contains(" ")) {
                if (queryText.length < 2) {
                    liveSuggestions = emptyList()
                    return@LaunchedEffect
                }
            }
            delay(180)
            val fetched = fetchSearchSuggestions(queryText, selectedEngine)
            liveSuggestions = fetched
        }

        val filteredFavorites = remember(favorites, queryText) {
            if (queryText.isBlank()) favorites.take(8)
            else favorites.filter {
                it.title.contains(queryText, ignoreCase = true) ||
                    it.url.contains(queryText, ignoreCase = true)
            }.take(6)
        }

        val filteredHistory = remember(history, queryText) {
            val base = if (queryText.isBlank()) history
            else history.filter {
                it.title.contains(queryText, ignoreCase = true) ||
                    it.url.contains(queryText, ignoreCase = true)
            }
            base.distinctBy { it.url }.take(if (queryText.isBlank()) 8 else 6)
        }

        val showDirectUrlRow = remember(queryText) {
            queryText.isNotBlank() && (queryText.contains(".") || queryText.startsWith("http://") || queryText.startsWith("https://"))
        }

        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top elevated search input pill
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shadowElevation = 4.dp,
                    border = BorderStroke(
                        0.75.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .height(50.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                keyboardController?.hide()
                                onDismiss()
                            },
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Close search",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        SearchEngineSelectorButton(
                            selectedEngine = selectedEngine,
                            customSearchName = customSearchName,
                            onSelectEngine = onSelectEngine,
                            compactInPill = true
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            BasicTextField(
                                value = fieldValue,
                                onValueChange = { fieldValue = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.5.sp
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Search
                                ),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        val q = fieldValue.text.trim()
                                        if (q.isNotEmpty()) {
                                            keyboardController?.hide()
                                            onSubmitQuery(q)
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester),
                                decorationBox = { inner ->
                                    if (fieldValue.text.isEmpty()) {
                                        Text(
                                            text = if (isIncognito) {
                                                "Search privately with ${selectedEngine.label}"
                                            } else {
                                                "Search or type URL"
                                            },
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 15.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    inner()
                                }
                            )
                        }

                        if (fieldValue.text.isNotEmpty()) {
                            IconButton(
                                onClick = { fieldValue = TextFieldValue("") },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    val q = fieldValue.text.trim()
                                    if (q.isNotEmpty()) {
                                        keyboardController?.hide()
                                        onSubmitQuery(q)
                                    }
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Direct search / navigate row for current query
                    if (queryText.isNotBlank()) {
                        item(key = "direct_query") {
                            SearchSuggestionRow(
                                icon = {
                                    Icon(
                                        imageVector = if (showDirectUrlRow) Icons.AutoMirrored.Rounded.KeyboardArrowRight else Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                title = queryText,
                                subtitle = if (showDirectUrlRow) "Open website or search" else "Search with ${selectedEngine.label}",
                                onClick = {
                                    keyboardController?.hide()
                                    onSubmitQuery(queryText)
                                },
                                onFill = null
                            )
                        }
                    }

                    // Live Search Suggestions
                    if (liveSuggestions.isNotEmpty()) {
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
                                onFill = {
                                    fieldValue = TextFieldValue(suggestion, TextRange(suggestion.length))
                                }
                            )
                        }
                    }

                    // Favorite Suggestions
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

                    // History
                    if (filteredHistory.isNotEmpty() && !isIncognito) {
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
                                onFill = {
                                    fieldValue = TextFieldValue(item.url, TextRange(item.url.length))
                                }
                            )
                        }
                    }

                    // Trending Searches (shown when query is blank or few suggestions)
                    if (queryText.isBlank() || liveSuggestions.isEmpty()) {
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
                                onFill = {
                                    fieldValue = TextFieldValue(trend, TextRange(trend.length))
                                }
                            )
                        }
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

