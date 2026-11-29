package com.shenselstudio.mesa.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.ui.theme.*

data class EmojiCategory(val name: String, val icon: String, val emojis: List<String>)

val emojiCategories: List<EmojiCategory> = listOf(
    EmojiCategory("Смайлы", "😀", listOf(
        "😀","😃","😄","😁","😆","😅","🤣","😂","🙂","🙃","😉","😊","😇","🥰","😍","🤩",
        "😘","😗","☺️","😚","😙","🥲","😋","😛","😜","🤪","😝","🤑","🤗","🤭","🤫","🤔",
        "🤐","🤨","😐","😑","😶","😏","😒","🙄","😬","🤥","😌","😔","😪","🤤","😴","😷",
        "🤒","🤕","🤢","🤮","🥵","🥶","😵","🤯","🤠","🥳","😎","🤓","🧐","😕","😟","🙁",
        "😮","😯","😲","😳","🥺","😦","😧","😨","😰","😥","😢","😭","😱","😖","😣","😞",
        "😓","😩","😫","🥱","😤","😡","😠","🤬","😈","👿","💀","💩","🤡","👻","👽","🤖"
    )),
    EmojiCategory("Жесты", "👍", listOf(
        "👍","👎","👌","🤌","🤏","✌️","🤞","🤟","🤘","🤙","👈","👉","👆","👇","☝️","✋",
        "🤚","🖐","🖖","👋","🤝","🙏","✍️","💅","🤳","💪","🦾","🦿","🦵","🦶","👂","🦻",
        "👃","🧠","🫀","🫁","🦷","🦴","👀","👁","👅","👄","💋","🩸","👶","🧒","👦","👧"
    )),
    EmojiCategory("Сердца", "❤️", listOf(
        "❤️","🧡","💛","💚","💙","💜","🖤","🤍","🤎","💔","❣️","💕","💞","💓","💗","💖",
        "💘","💝","💟","♥️","💌","💐","🌹","🌷","🌸","🌺","🌻","🌼","🌞","🌝","🌚","🌙",
        "⭐","🌟","✨","⚡","🔥","💥","💫","🌈","☀️","⛅","☁️","🌧","⛈","🌩","❄️","☃️"
    )),
    EmojiCategory("Животные", "🐶", listOf(
        "🐶","🐱","🐭","🐹","🐰","🦊","🐻","🐼","🐨","🐯","🦁","🐮","🐷","🐸","🐵","🐔",
        "🐧","🐦","🐤","🐣","🦆","🦅","🦉","🦇","🐺","🐗","🐴","🦄","🐝","🐛","🦋","🐌",
        "🐞","🐜","🦗","🕷","🦂","🐢","🐍","🦎","🦖","🦕","🐙","🦑","🦐","🦞","🦀","🐡"
    )),
    EmojiCategory("Еда", "🍕", listOf(
        "🍏","🍎","🍐","🍊","🍋","🍌","🍉","🍇","🍓","🫐","🍈","🍒","🍑","🥭","🍍","🥥",
        "🥝","🍅","🍆","🥑","🥦","🥬","🥒","🌶","🌽","🥕","🧄","🧅","🍄","🥔","🍠","🥐",
        "🍞","🥖","🥨","🧀","🥚","🍳","🧈","🥞","🧇","🥓","🥩","🍗","🍖","🌭","🍔","🍟",
        "🍕","🥪","🥙","🧆","🌮","🌯","🥗","🥘","🍝","🍜","🍲","🍛","🍣","🍱","🥟","🍤"
    )),
    EmojiCategory("Активности", "⚽", listOf(
        "⚽","🏀","🏈","⚾","🥎","🎾","🏐","🏉","🥏","🎱","🪀","🏓","🏸","🏒","🏑","🥍",
        "🏏","🥅","⛳","🪁","🏹","🎣","🤿","🥊","🥋","🎽","🛹","🛼","🛷","⛸","🥌","🎿",
        "🏂","🪂","🏋️","🤼","🤸","⛹️","🤺","🤾","🏌️","🏇","🧘","🏄","🏊","🤽","🚴","🚵"
    )),
    EmojiCategory("Объекты", "💡", listOf(
        "⌚","📱","💻","⌨️","🖥","🖨","🖱","🕹","💽","💾","💿","📀","📼","📷","📸","📹",
        "🎥","📽","🎞","📞","☎️","📟","📠","📺","📻","🎙","🎚","🎛","🧭","⏱","⏲","⏰",
        "🕰","⌛","⏳","📡","🔋","🔌","💡","🔦","🕯","🪔","🧯","🛢","💰","💴","💵","💶"
    ))
)

@Composable
fun EmojiPickerSheet(
    onEmojiSelected: (String) -> Unit,
    onBackspace: () -> Unit,
    onDragDelta: (Float) -> Unit = {},
    onDragEnd: () -> Unit = {}
) {
    var selectedCategory by remember { mutableStateOf(0) }
    val currentCategory = emojiCategories[selectedCategory]

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceGray)
    ) {
        SheetDragHandle(
            onDragDelta = onDragDelta,
            onDragEnd = onDragEnd
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            emojiCategories.forEachIndexed { idx, cat ->
                val isSelected = idx == selectedCategory
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) MintGreen.copy(alpha = 0.25f)
                            else Color.Transparent
                        )
                        .clickable { selectedCategory = idx },
                    contentAlignment = Alignment.Center
                ) {
                    Text(cat.icon, fontSize = 24.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(8),
            modifier = Modifier.fillMaxWidth().height(280.dp),
            contentPadding = PaddingValues(horizontal = 8.dp)
        ) {
            items(currentCategory.emojis) { emoji ->
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clickable { onEmojiSelected(emoji) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(emoji, fontSize = 26.sp)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                currentCategory.name,
                color = LightText.copy(alpha = 0.7f),
                fontSize = 13.sp,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onBackspace) {
                Icon(
                    Icons.AutoMirrored.Filled.Backspace,
                    "Удалить",
                    tint = MintGreen
                )
            }
        }
    }
}