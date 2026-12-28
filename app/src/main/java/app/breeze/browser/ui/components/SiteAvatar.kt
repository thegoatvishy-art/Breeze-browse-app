package app.breeze.browser.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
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
    width: Dp = size,
    height: Dp = size,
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
    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val neutralBase = if (isDarkSurface) Color(0xFF282B34) else Color(0xFFEEF1F6)

    // Keep tint subtle so full theme tint intensity doesn't wash out Favorites icons
    val bgColor = if (colored) {
        lerp(neutralBase, accent, 0.22f)
    } else {
        lerp(neutralBase, MaterialTheme.colorScheme.primary, 0.06f)
    }
    val textColor = if (colored) accent else MaterialTheme.colorScheme.onSurface

    val bmp = faviconBitmap
    val hasTransparentBorder = remember(bmp) {
        bmp?.let { FaviconLoader.hasTransparentBorder(it) } ?: false
    }
    val darkLogoOnTransparent = remember(bmp, hasTransparentBorder) {
        if (bmp != null && hasTransparentBorder) FaviconLoader.isMostlyDarkForeground(bmp) else false
    }
    val faviconBg = when {
        bmp == null || !showFavicon -> bgColor
        !hasTransparentBorder -> Color.Transparent
        darkLogoOnTransparent -> Color(0xFFF3F5F8)
        else -> Color(0xFF22252D)
    }

    Box(
        modifier = modifier
            .width(width)
            .height(height)
            .clip(shape)
            .background(faviconBg),
        contentAlignment = Alignment.Center
    ) {
        if (showFavicon && bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = title.ifBlank { UrlUtils.displayHost(url) },
                contentScale = if (hasTransparentBorder) ContentScale.Fit else ContentScale.Crop,
                modifier = if (hasTransparentBorder) {
                    Modifier.fillMaxSize().padding(6.dp)
                } else {
                    Modifier.fillMaxSize()
                }
            )
        } else {
            Text(
                text = label,
                color = textColor,
                fontSize = (minOf(width.value, height.value) * 0.42f).sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
