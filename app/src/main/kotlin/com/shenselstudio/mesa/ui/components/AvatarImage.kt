package com.shenselstudio.mesa.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.data.AvatarCache
import com.shenselstudio.mesa.ui.theme.DarkText
import com.shenselstudio.mesa.ui.theme.MintGreen

@Composable
fun AvatarImage(
    url: String?,
    name: String,
    size: Dp = 56.dp,
    modifier: Modifier = Modifier,
    showPlusBadge: Boolean = false,
    onPlusClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var bitmap by remember(url) {
        mutableStateOf(url?.let { AvatarCache.getFromMemory(it) })
    }

    LaunchedEffect(url) {
        if (!url.isNullOrEmpty() && bitmap == null) {
            bitmap = AvatarCache.load(context, url)
        }
    }

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MintGreen.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(size)
                        .clip(CircleShape)
                )
            } else {
                val initial = name.trim().firstOrNull()?.uppercase() ?: "?"
                Text(
                    text = initial,
                    color = MintGreen,
                    fontWeight = FontWeight.Bold,
                    fontSize = (size.value * 0.4f).sp
                )
            }
        }

        if (showPlusBadge && onPlusClick != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
                    .size(size / 3)
                    .clip(CircleShape)
                    .background(MintGreen)
                    .clickable { onPlusClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Добавить фото",
                    tint = DarkText,
                    modifier = Modifier.size(size / 5)
                )
            }
        }
    }
}