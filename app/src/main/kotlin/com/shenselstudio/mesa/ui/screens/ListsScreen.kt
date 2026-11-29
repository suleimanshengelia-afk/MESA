package com.shenselstudio.mesa.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.ui.theme.*

@Composable
fun ListsContent() {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ListIconBubble(Icons.Default.Favorite)
                Spacer(modifier = Modifier.width((-12).dp))
                ListIconBubble(Icons.Default.Work)
                Spacer(modifier = Modifier.width((-12).dp))
                ListIconBubble(Icons.Default.Add)
            }
        }

        item {
            Text(
                text = stringResource(id = R.string.lists_empty_desc),
                color = LightText.copy(alpha = 0.7f),
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp)
            )
            Spacer(modifier = Modifier.height(24.dp))
        }

        item {
            Button(
                onClick = { },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MintGreen.copy(alpha = 0.2f),
                    contentColor = MintGreen
                ),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(56.dp)
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(id = R.string.lists_add_to), fontSize = 16.sp)
            }
            Spacer(modifier = Modifier.height(24.dp))
        }

        item { SectionHeader("Ваши списки") }

        item {
            SimpleRow("Непрочитанное", "Предустановка") {}
            SimpleDivider()
        }
        item {
            SimpleRow("Избранное", "Добавить людей или группы") {}
            SimpleDivider()
        }
        item {
            SimpleRow("Группы", "Предустановка") {}
            SimpleDivider()
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
        item { SectionHeader("Доступные предустановки") }

        item {
            Text(
                text = "Если вы удалите один из предустановленных списков, например \"Непрочитанное\" или \"Группы\", он будет доступен здесь.",
                color = LightText.copy(alpha = 0.5f),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
            )
        }
    }
}

@Composable
private fun ListIconBubble(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(MintGreen.copy(alpha = 0.3f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MintGreen,
            modifier = Modifier.size(32.dp)
        )
    }
}