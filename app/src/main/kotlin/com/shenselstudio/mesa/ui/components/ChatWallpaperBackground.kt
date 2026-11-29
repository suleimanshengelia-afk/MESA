package com.shenselstudio.mesa.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.shenselstudio.mesa.data.ChatWallpaperStore
import com.shenselstudio.mesa.ui.theme.PurpleBackground

/**
 * Фон для области сообщений. Если фон включён — рисует картинку,
 * иначе — прозрачный слой (родитель даёт цвет темы).
 */
@Composable
fun ChatWallpaperBackground(
    fallbackColor: Color = PurpleBackground
) {
    val context = LocalContext.current
    // подписка на изменения
    val v = ChatWallpaperStore.version
    val enabled = ChatWallpaperStore.enabled
    val source = ChatWallpaperStore.source

    Box(modifier = Modifier.fillMaxSize().background(fallbackColor)) {
        if (!enabled) return@Box

        if (source == "custom") {
            val bmp = remember(v) {
                ChatWallpaperStore.getFile(context)?.let {
                    ChatWallpaperStore.decodeFile(it)
                }
            }
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}