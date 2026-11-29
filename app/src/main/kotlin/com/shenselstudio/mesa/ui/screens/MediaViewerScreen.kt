package com.shenselstudio.mesa.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.MediaController
import android.widget.VideoView
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.ChatMessage
import com.shenselstudio.mesa.data.MessageType
import com.shenselstudio.mesa.ui.components.MediaCache
import com.shenselstudio.mesa.ui.theme.*
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaViewerScreen(
    mediaItems: List<ChatMessage>,
    startIndex: Int,
    onBackClick: () -> Unit
) {
    BackHandler { onBackClick() }
    if (mediaItems.isEmpty()) return

    val safeStart = startIndex.coerceIn(0, mediaItems.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeStart) { mediaItems.size }
    val currentIndex = pagerState.currentPage
    val current = mediaItems[currentIndex]

    Column(modifier = Modifier.fillMaxSize().background(PurpleBackground)) {
        Surface(
            color = PurpleBackground,
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(SurfaceGray),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(onClick = onBackClick, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            "Back",
                            tint = MintGreen,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = current.fileName?.takeIf { it.isNotBlank() } ?: stringResource(id = R.string.media_title),
                        color = LightText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = "${currentIndex + 1} / ${mediaItems.size}  ·  " + when (current.type) {
                            MessageType.IMAGE -> stringResource(id = R.string.media_image)
                            MessageType.VIDEO -> stringResource(id = R.string.media_video)
                            else -> stringResource(id = R.string.media_file)
                        },
                        color = LightText.copy(alpha = 0.5f),
                        fontSize = 12.sp
                    )
                }
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            MediaPage(mediaItems[page])
        }
    }
}

@Composable
private fun MediaPage(msg: ChatMessage) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val url = msg.mediaUrl ?: return
    var localFile by remember(url) { mutableStateOf<File?>(null) }
    var isLoading by remember(url) { mutableStateOf(true) }

    LaunchedEffect(url) {
        localFile = MediaCache.ensureDownloaded(context, url)
        isLoading = false
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            isLoading -> CircularProgressIndicator(color = MintGreen)
            localFile == null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(id = R.string.media_error), color = LightText)
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = {
                    scope.launch {
                        isLoading = true
                        localFile = MediaCache.ensureDownloaded(context, url)
                        isLoading = false
                    }
                }) { Text(stringResource(id = R.string.media_retry), color = MintGreen) }
            }
            else -> {
                val file = localFile!!
                when (msg.type) {
                    MessageType.IMAGE -> {
                        val bmp = remember(file) {
                            try { decodeSampledBitmap(file, 2048) } catch (_: Exception) { null }
                        }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = msg.fileName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(8.dp)
                            )
                        } else {
                            Text(stringResource(id = R.string.media_open_error), color = LightText)
                        }
                    }
                    MessageType.VIDEO -> {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    setVideoURI(Uri.fromFile(file))
                                    val controller = MediaController(ctx)
                                    controller.setAnchorView(this)
                                    setMediaController(controller)
                                    setOnPreparedListener { it.isLooping = false; start() }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    else -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${stringResource(id = R.string.media_file)}: ${msg.fileName ?: ""}", color = LightText)
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(onClick = {
                                try {
                                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                                        setDataAndType(Uri.fromFile(file), "*/*")
                                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(intent)
                                } catch (_: Exception) {}
                            }) {
                                Icon(Icons.Default.OpenInNew, null, tint = MintGreen)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(id = R.string.media_open), color = MintGreen)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MediaViewerScreen(
    url: String,
    mediaType: String,
    fileName: String,
    onBackClick: () -> Unit
) {
    val fake = ChatMessage(
        chatId = 0,
        type = if (mediaType == "video") MessageType.VIDEO else MessageType.IMAGE,
        mediaUrl = url,
        fileName = fileName
    )
    MediaViewerScreen(listOf(fake), 0, onBackClick)
}

private fun decodeSampledBitmap(file: File, maxSide: Int): android.graphics.Bitmap? {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, opts)
    if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
    var sample = 1
    while (opts.outWidth / sample > maxSide || opts.outHeight / sample > maxSide) {
        sample *= 2
    }
    val opts2 = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeFile(file.absolutePath, opts2)
}