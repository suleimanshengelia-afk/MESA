package com.shenselstudio.mesa.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.data.MessageReaction
import com.shenselstudio.mesa.ui.theme.LightText
import com.shenselstudio.mesa.ui.theme.MintGreen
import com.shenselstudio.mesa.ui.theme.SurfaceGray

/**
 * Быстрые эмодзи для панели над сообщением.
 */
val QUICK_REACTIONS = listOf("👍", "❤️", "😂", "😮", "😢", "🔥")

/**
 * Полный набор эмодзи для bottom-sheet.
 */
val ALL_REACTIONS: List<String> = listOf(
    "👍", "❤️", "😂", "😮", "😢", "🔥", "😍", "🎉", "👏", "🙏",
    "😎", "😭", "🤔", "🤯", "😡", "💯", "🥰", "🤗", "😴", "🤮",
    "😱", "🤣", "😇", "🤩", "🥳", "😋", "😜", "🤪", "🤓", "🧐",
    "💪", "👌", "✌️", "🤝", "👋", "🫶", "🫡", "🤷", "🤦", "🤨",
    "⭐", "✨", "💫", "🌟", "☀️", "🌙", "🔥", "💧", "☕", "🍺",
    "⚽", "🏀", "🎮", "🎯", "💡", "📌", "✅", "❌", "❗", "❓",
    "❤️‍🔥", "💔", "💖", "💗", "💘", "💝", "💕", "💞", "😻", "🐶"
)

/**
 * Строка реакций под пузырём. Клик по чипу = toggle.
 */
@Composable
fun ReactionBar(
    reactions: List<MessageReaction>,
    myUserId: Int,
    isMine: Boolean,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (reactions.isEmpty()) return
    val grouped = reactions.groupBy { it.emoji }
    Row(
        modifier = modifier.padding(top = 2.dp, start = 2.dp, end = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        grouped.forEach { (emoji, list) ->
            val mine = list.any { it.userId == myUserId }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (mine) MintGreen.copy(alpha = 0.32f)
                        else SurfaceGray.copy(alpha = 0.9f)
                    )
                    .border(
                        width = if (mine) 1.dp else 0.dp,
                        color = if (mine) MintGreen else Color.Transparent,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable { onToggle(emoji) }
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(emoji, fontSize = 13.sp)
                if (list.size > 1) {
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        list.size.toString(),
                        color = if (mine) MintGreen else LightText,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

/**
 * Быстрая панель реакций (6 эмодзи + «ещё»).
 * Появляется вместо input-строки, когда выделено ровно одно сообщение.
 * Используется и в ChatScreen, и в CommunityChatScreen.
 */
@Composable
fun QuickReactionsBar(
    onPick: (String) -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        QUICK_REACTIONS.forEach { emoji ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onPick(emoji) },
                contentAlignment = Alignment.Center
            ) {
                Text(emoji, fontSize = 24.sp)
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable { onMore() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.MoreHoriz,
                contentDescription = "Все реакции",
                tint = MintGreen,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Bottom-sheet с полным набором эмодзи-реакций.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReactionPickerSheet(
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceGray
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                "Реакция",
                color = LightText,
                fontSize = 16.sp,
                modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(8),
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)
            ) {
                items(ALL_REACTIONS) { emoji ->
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onPick(emoji) }
                            .padding(4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            emoji,
                            fontSize = 22.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}