package com.shenselstudio.mesa.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shenselstudio.mesa.R
import com.shenselstudio.mesa.ui.theme.*

private data class AttachmentOption(
    val title: String,
    val icon: ImageVector,
    val iconColor: Color,
    val action: () -> Unit
)

@Composable
fun AttachmentSheet(
    onGallery: () -> Unit,
    onCamera: () -> Unit,
    onVideo: () -> Unit,
    onDocument: () -> Unit,
    onLocation: () -> Unit,
    onContact: () -> Unit,
    onDragDelta: (Float) -> Unit = {},
    onDragEnd: () -> Unit = {}
) {
    val options = listOf(
        AttachmentOption(stringResource(id = R.string.attach_sheet_gallery), Icons.Default.Image, Color(0xFF8E7CC3), onGallery),
        AttachmentOption(stringResource(id = R.string.attach_sheet_camera), Icons.Default.CameraAlt, Color(0xFFE57373), onCamera),
        AttachmentOption(stringResource(id = R.string.attach_sheet_video), Icons.Default.Videocam, Color(0xFFF06292), onVideo),
        AttachmentOption(stringResource(id = R.string.attach_sheet_file), Icons.Default.InsertDriveFile, Color(0xFF9575CD), onDocument),
        AttachmentOption(stringResource(id = R.string.attach_sheet_location), Icons.Default.LocationOn, Color(0xFF66BB6A), onLocation),
        AttachmentOption(stringResource(id = R.string.attach_sheet_contact), Icons.Default.Person, Color(0xFF42A5F5), onContact)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceGray)
            .padding(bottom = 16.dp)
    ) {
        SheetDragHandle(
            onDragDelta = onDragDelta,
            onDragEnd = onDragEnd
        )

        options.chunked(3).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                rowItems.forEach { option ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { option.action() }
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .background(option.iconColor.copy(alpha = 0.25f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = option.icon,
                                contentDescription = option.title,
                                tint = option.iconColor,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            option.title,
                            color = LightText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                repeat(3 - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}