package com.example.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

fun parseMarkdown(text: String): AnnotatedString {
    return buildAnnotatedString {
        var currentIndex = 0
        val length = text.length

        while (currentIndex < length) {
            val boldStart = text.indexOf("**", currentIndex)
            val italicStart = text.indexOf("*", currentIndex)
            val underlineStart = text.indexOf("<u>", currentIndex)

            // Find the closest marker
            val nextMarkerIndex = listOf(
                if (boldStart != -1) boldStart else length,
                if (italicStart != -1) italicStart else length,
                if (underlineStart != -1) underlineStart else length
            ).minOrNull() ?: length

            if (nextMarkerIndex == length) {
                // No more markers, append rest of text
                append(text.substring(currentIndex))
                break
            }

            // Append text up to the marker
            if (nextMarkerIndex > currentIndex) {
                append(text.substring(currentIndex, nextMarkerIndex))
            }

            when (nextMarkerIndex) {
                boldStart -> {
                    val boldEnd = text.indexOf("**", boldStart + 2)
                    if (boldEnd != -1) {
                        pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                        append(text.substring(boldStart + 2, boldEnd))
                        pop()
                        currentIndex = boldEnd + 2
                    } else {
                        append("**")
                        currentIndex = boldStart + 2
                    }
                }
                italicStart -> {
                    val italicEnd = text.indexOf("*", italicStart + 1)
                    if (italicEnd != -1) {
                        pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                        append(text.substring(italicStart + 1, italicEnd))
                        pop()
                        currentIndex = italicEnd + 1
                    } else {
                        append("*")
                        currentIndex = italicStart + 1
                    }
                }
                underlineStart -> {
                    val underlineEnd = text.indexOf("</u>", underlineStart + 3)
                    if (underlineEnd != -1) {
                        pushStyle(SpanStyle(textDecoration = TextDecoration.Underline))
                        append(text.substring(underlineStart + 3, underlineEnd))
                        pop()
                        currentIndex = underlineEnd + 4
                    } else {
                        append("<u>")
                        currentIndex = underlineStart + 3
                    }
                }
                else -> {
                    append(text[nextMarkerIndex].toString())
                    currentIndex = nextMarkerIndex + 1
                }
            }
        }
    }
}
