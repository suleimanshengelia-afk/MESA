package com.shenselstudio.mesa.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.text.ClickableText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import com.shenselstudio.mesa.utils.UrlUtils

@Composable
fun LinkText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    urlColor: Color = Color(0xFF4FC3F7)
) {
    val context = LocalContext.current
    val annotated = remember(text) {
        buildAnnotatedString {
            var last = 0
            UrlUtils.URL_REGEX.findAll(text).forEach { match ->
                if (match.range.first > last) {
                    append(text.substring(last, match.range.first))
                }
                val raw = match.value
                val normalized = UrlUtils.normalize(raw)
                pushStringAnnotation(tag = "URL", annotation = normalized)
                withStyle(SpanStyle(color = urlColor, textDecoration = TextDecoration.Underline)) {
                    append(raw)
                }
                pop()
                last = match.range.last + 1
            }
            if (last < text.length) {
                append(text.substring(last))
            }
        }
    }

    ClickableText(
        text = annotated,
        style = TextStyle(color = color, fontSize = fontSize),
        onClick = { offset ->
            annotated.getStringAnnotations(tag = "URL", start = offset, end = offset)
                .firstOrNull()
                ?.let { annotation ->
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(annotation.item)))
                    } catch (_: Exception) {}
                }
        }
    )
}