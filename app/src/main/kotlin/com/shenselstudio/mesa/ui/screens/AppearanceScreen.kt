package com.shenselstudio.mesa.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceScreenHost(onBackClick: () -> Unit) {
    var subScreen by remember { mutableStateOf<String?>(null) }

    BackHandler {
        if (subScreen != null) subScreen = null
        else onBackClick()
    }

    val title = if (subScreen == "wallpaper") stringResource(id = R.string.appearance_wallpaper) else stringResource(id = R.string.appearance_title)

    Column(modifier = Modifier.fillMaxSize().background(PurpleBackground)) {
        TopAppBar(
            title = { Text(title, color = LightText) },
            navigationIcon = {
                IconButton(onClick = {
                    if (subScreen != null) subScreen = null
                    else onBackClick()
                }) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        "Back",
                        tint = MintGreen
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = PurpleBackground)
        )

        when (subScreen) {
            null -> AppearanceMainContent(onOpenWallpaper = { subScreen = "wallpaper" })
            "wallpaper" -> ChatWallpaperContent()
        }
    }
}

@Composable
private fun AppearanceMainContent(onOpenWallpaper: () -> Unit) {
    val context = LocalContext.current

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            SimpleRow(
                title = stringResource(id = R.string.appearance_wallpaper),
                subtitle = stringResource(id = R.string.appearance_wallpaper_desc),
                icon = Icons.Default.Image
            ) { onOpenWallpaper() }
            SimpleDivider()
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
        item { SectionHeader(stringResource(id = R.string.appearance_theme)) }

        item {
            ThemeColorGrid(
                colors = themeColors,
                selected = ThemeState.selectedTheme,
                onSelect = { themeColor ->
                    ThemeState.selectTheme(context, themeColor)
                }
            )
        }

        item {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(id = R.string.appearance_selected_theme, ThemeState.selectedTheme.name),
                color = LightText.copy(alpha = 0.6f),
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
fun ThemeColorGrid(
    colors: List<ThemeColor>,
    selected: ThemeColor,
    onSelect: (ThemeColor) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        colors.chunked(4).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                rowItems.forEach { themeColor ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                    ) {
                        ColorCircleItem(
                            themeColor = themeColor,
                            isSelected = themeColor.color == selected.color,
                            onClick = { onSelect(themeColor) }
                        )
                    }
                }
                repeat(4 - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun ColorCircleItem(themeColor: ThemeColor, isSelected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .background(themeColor.color)
            .then(
                if (isSelected) Modifier.border(3.dp, LightText, CircleShape)
                else Modifier
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = LightText,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}