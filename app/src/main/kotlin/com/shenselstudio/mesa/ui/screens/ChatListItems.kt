package com.shenselstudio.mesa.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.ChatMessage
import com.shenselstudio.mesa.ui.theme.LightText
import com.shenselstudio.mesa.ui.theme.SurfaceGray
import java.text.SimpleDateFormat
import java.util.*

sealed class ChatListItem {
    data class MsgItem(val msg: ChatMessage) : ChatListItem()
    data class DateHeader(val label: String, val key: String) : ChatListItem()
}

fun buildListItemsWithDates(context: Context, messages: List<ChatMessage>): List<ChatListItem> {
    val result = ArrayList<ChatListItem>(messages.size + 8)
    var lastDay: String? = null
    val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    
    // Сортируем сообщения по времени, чтобы даты не дублировались при сбоях сети
    val sortedMessages = messages.sortedBy { it.timestamp }

    for (msg in sortedMessages) {
        val d = dayFmt.format(Date(msg.timestamp))
        if (d != lastDay) {
            result.add(ChatListItem.DateHeader(formatDateLabel(context, msg.timestamp), d))
            lastDay = d
        }
        result.add(ChatListItem.MsgItem(msg))
    }
    return result
}

fun formatDateLabel(context: Context, timestamp: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val now = Calendar.getInstance()
    val isSameYear = now.get(Calendar.YEAR) == cal.get(Calendar.YEAR)
    val isToday = isSameYear && now.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR)
    val y = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    val isYesterday = y.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
            y.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR)
            
    return when {
        isToday -> context.getString(R.string.common_today)
        isYesterday -> context.getString(R.string.common_yesterday)
        isSameYear -> SimpleDateFormat("d MMMM", Locale.getDefault()).format(Date(timestamp))
        else -> SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(Date(timestamp))
    }
}

@Composable
fun DateHeaderRow(label: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .background(SurfaceGray.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Text(
                label,
                color = LightText.copy(alpha = 0.75f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}