package com.trialfetch.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.ImageRequest

/**
 * Cover yang tidak boleh menjadi lubang kosong. URL gagal / kosong ditampilkan
 * sebagai kertas pastel (hash judul) dengan huruf pertama judul.
 */
@Composable
fun CoverImage(
    url: String?,
    title: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    contentDescription: String? = title
) {
    val extra = LocalExtraColors.current
    val pastels = listOf(extra.pink, extra.blue, extra.yellow, extra.green, extra.purple)
    val shade = pastels[(title.hashCode() and Int.MAX_VALUE) % pastels.size]
    val shape = RoundedCornerShape(8.dp)

    Box(
        modifier
            .background(shade, shape)
            .border(1.5.dp, extra.ink, shape),
        contentAlignment = Alignment.Center
    ) {
        val fallback: @Composable () -> Unit = {
            Icon(
                Icons.Default.Image,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(0.45f),
                tint = extra.ink
            )
        }
        if (url.isNullOrBlank()) {
            fallback()
        } else {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(url).build(),
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale
            ) {
                if (painter.state is AsyncImagePainter.State.Success) {
                    SubcomposeAsyncImageContent()
                } else {
                    fallback()
                }
            }
        }
    }
}
