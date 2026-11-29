package com.shenselstudio.mesa.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.shenselstudio.mesa.ui.theme.LightText

@Composable
fun SheetDragHandle(
    onDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }

    val handleWidth by animateDpAsState(
        targetValue = if (isPressed) 56.dp else 40.dp,
        label = "handleWidth"
    )
    val handleAlpha by animateFloatAsState(
        targetValue = if (isPressed) 0.85f else 0.4f,
        label = "handleAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = {
                        isPressed = true
                    },
                    onDragEnd = {
                        isPressed = false
                        onDragEnd()
                    },
                    onDragCancel = {
                        isPressed = false
                        onDragEnd()
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        onDragDelta(dragAmount)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(handleWidth)
                .height(5.dp)
                .background(LightText.copy(alpha = handleAlpha), RoundedCornerShape(3.dp))
        )
    }
}