package com.shenselstudio.mesa.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.data.LinkPreviewStore
import com.shenselstudio.mesa.utils.UrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

@Composable
fun LinkPreviewCard(url: String, isMine: Boolean) {
    val context = LocalContext.current
    val normalizedUrl = remember(url) { UrlUtils.normalize(url) }
    var preview by remember(normalizedUrl) { mutableStateOf(LinkPreviewStore.get(normalizedUrl)) }
    var imageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var triedFetch by remember(normalizedUrl) { mutableStateOf(false) }

    LaunchedEffect(normalizedUrl) {
        if (preview == null && !triedFetch) {
            triedFetch = true
            preview = LinkPreviewStore.fetch(context, normalizedUrl)
        }
    }

    val p = preview ?: return

    LaunchedEffect(p.imageUrl) {
        if (!p.imageUrl.isNullOrEmpty() && imageBitmap == null) {
            imageBitmap = withContext(Dispatchers.IO) {
                try {
                    val conn = URL(p.imageUrl).openConnection() as HttpURLConnection
                    conn.connectTimeout = 10000
                    conn.readTimeout = 10000
                    conn.doInput = true
                    val input = conn.inputStream
                    val bmp = BitmapFactory.decodeStream(input)
                    input.close()
                    bmp
                } catch (_: Exception) { null }
            }
        }
    }

    val containerColor = if (isMine)
        androidx.compose.ui.graphics.Color.White.copy(alpha = 0.35f)
    else
        androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.18f)

    val textColor = if (isMine)
        androidx.compose.ui.graphics.Color(0xFF1E1E24)
    else
        androidx.compose.ui.graphics.Color(0xFFF0F0F5)

    val subTextColor = if (isMine)
        androidx.compose.ui.graphics.Color(0xFF1E1E24).copy(alpha = 0.7f)
    else
        androidx.compose.ui.graphics.Color(0xFFF0F0F5).copy(alpha = 0.7f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
            .clickable {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalizedUrl)))
                } catch (_: Exception) {}
            }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap!!.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Spacer(modifier = Modifier.width(10.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            if (!p.siteName.isNullOrEmpty()) {
                Text(
                    p.siteName,
                    color = subTextColor,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
            }
            if (p.title.isNotEmpty()) {
                Text(
                    p.title,
                    color = textColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (p.description.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    p.description,
                    color = subTextColor,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}