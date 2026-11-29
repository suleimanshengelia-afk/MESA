package com.shenselstudio.mesa.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.data.CallLogEntry
import com.shenselstudio.mesa.data.CallLogStore
import com.shenselstudio.mesa.data.ContactLookup
import com.shenselstudio.mesa.ui.components.AvatarImage
import com.shenselstudio.mesa.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun CallsScreen(
    searchQuery: String,
    onCallClick: (entry: CallLogEntry) -> Unit
) {
    val context = LocalContext.current
    val calls = CallLogStore.calls

    val filtered = remember(calls, searchQuery) {
        if (searchQuery.isBlank()) calls
        else calls.filter {
            it.peerName.contains(searchQuery, ignoreCase = true) ||
                    it.peerPhone.contains(searchQuery)
        }
    }

    if (filtered.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Default.Phone,
                    contentDescription = null,
                    tint = MintGreen.copy(alpha = 0.4f),
                    modifier = Modifier.size(72.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = if (searchQuery.isBlank()) stringResource(id = R.string.calls_empty_title)
                    else stringResource(id = R.string.calls_nothing_found),
                    color = MintGreen.copy(alpha = 0.7f),
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )
            }
        }
        return
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(filtered, key = { it.id }) { entry ->
            CallRow(context = context, entry = entry, onClick = { onCallClick(entry) })
        }
        item { Spacer(modifier = Modifier.height(80.dp)) }
    }
}

@Composable
private fun CallRow(context: Context, entry: CallLogEntry, onClick: () -> Unit) {
    val displayName = ContactLookup.getName(entry.peerPhone) ?: entry.peerName.ifBlank { entry.peerPhone }

    val status = entry.status.lowercase(Locale.ROOT)
    val isOutgoing = entry.direction == "outgoing"
    val isMissed = status == "missed"
    val isFailedOutgoing = isOutgoing && (
            status == "failed" ||
            status == "canceled" ||
            status == "cancelled" ||
            status == "declined" ||
            status == "no_answer" ||
            status == "unanswered"
    )
    val isFailedIncoming = !isOutgoing && (status == "declined" || status == "failed")

    val dirTint: Color = when {
        isMissed -> Color(0xFFE57373)
        isFailedOutgoing -> Color(0xFF9E9E9E)
        isFailedIncoming -> Color(0xFF9E9E9E)
        isOutgoing -> MintGreen
        else -> Color(0xFF81C784)
    }

    val dirIcon = when {
        isMissed -> Icons.Default.CallMissed
        isOutgoing -> Icons.Default.CallMade
        else -> Icons.Default.CallReceived
    }

    val nameColor = if (isMissed) Color(0xFFE57373) else LightText

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AvatarImage(
            url = entry.peerAvatar,
            name = displayName,
            size = 52.dp
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                displayName,
                color = nameColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(dirIcon, null, tint = dirTint, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(6.dp))

                Text(
                    text = formatCallSubtitle(context, entry),
                    color = LightText.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    maxLines = 1
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatCallTime(entry.startedAt),
                color = LightText.copy(alpha = 0.5f),
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Icon(
                imageVector = if (entry.callType == "video") Icons.Default.Videocam else Icons.Default.Call,
                contentDescription = stringResource(id = R.string.call_back),
                tint = MintGreen,
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable { onClick() }
            )
        }
    }
}

private fun formatCallSubtitle(context: Context, entry: CallLogEntry): String {
    val prefix = when (entry.callType) {
        "video" -> context.getString(R.string.call_video_prefix)
        else -> context.getString(R.string.call_audio_prefix)
    }
    val status = entry.status.lowercase(Locale.ROOT)
    val isOutgoing = entry.direction == "outgoing"

    val statusText: String = when {
        status == "missed" -> context.getString(R.string.call_missed)
        status == "declined" && isOutgoing -> context.getString(R.string.call_failed)
        status == "declined" -> context.getString(R.string.call_declined)
        status == "canceled" || status == "cancelled" -> context.getString(R.string.call_failed)
        status == "failed" || status == "no_answer" || status == "unanswered" -> context.getString(R.string.call_failed)
        entry.durationSec > 0 -> formatDuration(entry.durationSec)
        else -> context.getString(R.string.call_answered)
    }
    return "$prefix · $statusText"
}

private fun formatDuration(sec: Int): String {
    val m = sec / 60
    val s = sec % 60
    return "%d:%02d".format(m, s)
}

private fun formatCallTime(iso: String): String {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        val date = sdf.parse(iso) ?: return ""

        val now = Calendar.getInstance()
        val call = Calendar.getInstance().apply { time = date }
        val sameDay = now.get(Calendar.YEAR) == call.get(Calendar.YEAR) &&
                now.get(Calendar.DAY_OF_YEAR) == call.get(Calendar.DAY_OF_YEAR)
        when {
            sameDay -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
            now.get(Calendar.YEAR) == call.get(Calendar.YEAR) ->
                SimpleDateFormat("dd.MM", Locale.getDefault()).format(date)
            else -> SimpleDateFormat("dd.MM.yy", Locale.getDefault()).format(date)
        }
    } catch (_: Exception) { "" }
}