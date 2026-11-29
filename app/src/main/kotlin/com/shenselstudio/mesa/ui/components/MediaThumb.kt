package com.shenselstudio.mesa.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.shenselstudio.mesa.data.AvatarCache
import com.shenselstudio.mesa.ui.theme.MintGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MediaThumb(
    url: String,
    mediaType: String,
    isMine: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(url) { mutableStateOf(true) }

    LaunchedEffect(url) {
        bitmap = withContext(Dispatchers.IO) {
            try {
                // 1) Если это видео — сначала пробуем взять кадр из сетевого стрима
                if (mediaType == "video") {
                    val fromNet = tryLoadVideoFrameFromUrl(url)
                    if (fromNet != null) return@withContext fromNet
                }

                // 2) Обычная логика: из памяти / диска / сети
                val cached = AvatarCache.getFromMemory(url)
                if (cached != null) return@withContext cached

                val file = MediaCache.ensureDownloaded(context, url) ?: return@withContext null

                // 3) Если это видео и файл скачан — берём кадр из файла
                if (mediaType == "video") {
                    val fromFile = tryLoadVideoFrameFromFile(file.absolutePath)
                    if (fromFile != null) return@withContext fromFile
                }

                // 4) Обычная картинка — БЕЗОПАСНОЕ ДЕКОДИРОВАНИЕ
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, opts)
                if (opts.outWidth <= 0 || opts.outHeight <= 0) return@withContext null
                
                var sample = 1
                val reqSize = 800
                while (opts.outWidth / sample > reqSize || opts.outHeight / sample > reqSize) {
                    sample *= 2
                }
                val opts2 = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeFile(file.absolutePath, opts2)
            } catch (_: Exception) { null }
        }
        loading = false
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.3f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        when {
            loading -> CircularProgressIndicator(
                color = MintGreen,
                modifier = Modifier.size(28.dp),
                strokeWidth = 2.dp
            )
            bitmap != null -> {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (mediaType == "video") {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.PlayArrow,
                            "Воспроизвести",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
            else -> {
                Icon(
                    Icons.Default.Warning,
                    null,
                    tint = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(32.dp)
                )
            }
        }
    }
}

private fun tryLoadVideoFrameFromUrl(url: String): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(url, HashMap())
        val bmp = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        if (bmp != null) {
            val maxSide = 800
            val scale = maxOf(bmp.width, bmp.height).toFloat() / maxSide
            if (scale > 1f) Bitmap.createScaledBitmap(bmp, (bmp.width / scale).toInt(), (bmp.height / scale).toInt(), true) else bmp
        } else null
    } catch (_: Exception) { null } finally {
        try { retriever.release() } catch (_: Exception) {}
    }
}

private fun tryLoadVideoFrameFromFile(path: String): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(path)
        val bmp = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        if (bmp != null) {
            val maxSide = 800
            val scale = maxOf(bmp.width, bmp.height).toFloat() / maxSide
            if (scale > 1f) Bitmap.createScaledBitmap(bmp, (bmp.width / scale).toInt(), (bmp.height / scale).toInt(), true) else bmp
        } else null
    } catch (_: Exception) { null } finally {
        try { retriever.release() } catch (_: Exception) {}
    }
}