package app.breeze.browser.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.breeze.browser.browser.UrlUtils
import app.breeze.browser.data.FaviconLoader
import kotlin.math.abs

private val FAVORITE_ACCENT_COLORS = listOf(
    Color(0xFF4285F4),
    Color(0xFFEA4335),
    Color(0xFF34A853),
    Color(0xFFFBBC05),
    Color(0xFF8E24AA),
    Color(0xFF00897B),
    Color(0xFFF4511E),
    Color(0xFF3949AB),
    Color(0xFFD81B60),
    Color(0xFF039BE5)
)

fun favoriteAccentColor(title: String, url: String): Color {
    val key = UrlUtils.canonicalHost(url).ifBlank { title.lowercase() }
    val idx = abs(key.hashCode()) % FAVORITE_ACCENT_COLORS.size
    return FAVORITE_ACCENT_COLORS[idx]
}

@Composable
fun SiteAvatar(
    title: String,
    url: String,
    size: Dp = 44.dp,
    shape: Shape = CircleShape,
    colored: Boolean = false,
    showFavicon: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val faviconBitmap by produceState<Bitmap?>(
        initialValue = if (showFavicon) FaviconLoader.getCached(url) else null,
        url,
        showFavicon
    ) {
        if (!showFavicon) {
            value = null
            return@produceState
        }
        val cached = FaviconLoader.getCached(url)
        if (cached != null) {
            value = cached
            return@produceState
        }
        value = FaviconLoader.loadFavicon(context, url)
    }

    val label = UrlUtils.monogram(title, url)
    val accent = favoriteAccentColor(title, url)
    val bgColor = if (colored) {
        lerp(MaterialTheme.colorScheme.surfaceContainerHigh, accent, 0.20f)
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val textColor = if (colored) accent else MaterialTheme.colorScheme.onSecondaryContainer

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                if (faviconBitmap != null && showFavicon) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    bgColor
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        val bmp = faviconBitmap
        if (showFavicon && bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = title.ifBlank { UrlUtils.displayHost(url) },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp)
            )
        } else {
            Text(
                text = label,
                color = textColor,
                fontSize = (size.value * 0.42f).sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
