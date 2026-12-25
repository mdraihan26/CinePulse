package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.UrlSecurity
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurfaceHigh

/**
 * Reliable cinema poster loader used everywhere in the app.
 * Automatically attaches the source site's Referer header to prevent hotlink 403s
 * and displays crisp category-specific fallback artwork whenever an image is missing or fails.
 */
@Composable
fun CinemaPosterImage(
    posterUrl: String,
    sourcePageUrl: String = "",
    category: String = "Movie",
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alpha: Float = 1f,
) {
    val context = LocalContext.current
    val fallbackRes = if (category.contains("Anime", ignoreCase = true)) {
        R.drawable.img_anime_accent_1798180700234
    } else {
        R.drawable.img_hero_cinema_1798180699659
    }
    val isPreview = LocalInspectionMode.current
    val fallbackPainter = painterResource(fallbackRes)

    val safePoster = remember(posterUrl) { UrlSecurity.normalizeAndValidateHttpUrl(posterUrl) }
    val refererOrigin = remember(sourcePageUrl, safePoster) {
        val fromPage = if (sourcePageUrl.isNotBlank()) UrlSecurity.extractOrigin(sourcePageUrl) else ""
        fromPage.ifBlank { safePoster?.let { UrlSecurity.extractOrigin(it) }.orEmpty() }
    }

    Box(modifier = modifier.background(ObsidianSurfaceHigh)) {
        if (safePoster != null && !isPreview) {
            val request = remember(safePoster, refererOrigin) {
                ImageRequest.Builder(context)
                    .data(safePoster)
                    .apply {
                        if (refererOrigin.isNotBlank()) {
                            addHeader("Referer", "$refererOrigin/")
                        }
                    }
                    .crossfade(true)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                placeholder = fallbackPainter,
                error = fallbackPainter,
                fallback = fallbackPainter,
                contentScale = contentScale,
                alpha = alpha,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            AsyncImage(
                model = fallbackRes,
                contentDescription = contentDescription,
                placeholder = if (isPreview) fallbackPainter else null,
                error = if (isPreview) fallbackPainter else null,
                contentScale = contentScale,
                alpha = alpha * 0.85f,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, ObsidianBg.copy(alpha = 0.35f)),
                        ),
                    ),
            )
        }
    }
}
