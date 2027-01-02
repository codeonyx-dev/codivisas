package com.codeonyx.codivisas.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Texto de una sola línea que baja el tamaño hasta [minFontSize] para caber en el ancho.
 * Mide con [rememberTextMeasurer]; no parte el número en dos renglones.
 */
@Composable
fun AutoSizeSingleLineText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    fontSize: TextUnit = 32.sp,
    minFontSize: TextUnit = 12.sp,
    textAlign: TextAlign? = null,
    style: TextStyle = LocalTextStyle.current,
    lineHeight: TextUnit = TextUnit.Unspecified
) {
    val alignment = when (textAlign) {
        TextAlign.Center -> Alignment.Center
        TextAlign.End, TextAlign.Right -> Alignment.CenterEnd
        else -> Alignment.CenterStart
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth(), contentAlignment = alignment) {
        val measurer = rememberTextMeasurer()
        val maxWidthPx = constraints.maxWidth
        val merged = style.merge(
            TextStyle(
                color = color,
                fontWeight = fontWeight ?: style.fontWeight,
                textAlign = textAlign ?: TextAlign.Unspecified
            )
        )
        val fitted = remember(text, maxWidthPx, fontSize, minFontSize, merged, lineHeight) {
            fitSingleLineFontSize(
                measureWidth = { size ->
                    measurer.measure(
                        text = text,
                        style = merged.copy(
                            fontSize = size,
                            lineHeight = if (lineHeight != TextUnit.Unspecified) lineHeight else size
                        ),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip
                    ).size.width
                },
                maxWidthPx = maxWidthPx,
                maxFontSize = fontSize,
                minFontSize = minFontSize
            )
        }
        Text(
            text = text,
            modifier = Modifier.fillMaxWidth(),
            color = color,
            fontWeight = fontWeight,
            fontSize = fitted,
            style = style,
            textAlign = textAlign,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            lineHeight = if (lineHeight != TextUnit.Unspecified) lineHeight else fitted
        )
    }
}

/** Baja [maxFontSize] de a 0,5 sp hasta que el texto quepa o se alcance [minFontSize]. */
fun fitSingleLineFontSize(
    measureWidth: (TextUnit) -> Int,
    maxWidthPx: Int,
    maxFontSize: TextUnit,
    minFontSize: TextUnit
): TextUnit {
    if (maxWidthPx <= 0 || maxWidthPx == Constraints.Infinity) return maxFontSize
    var size = maxFontSize.value
    val min = minFontSize.value.coerceAtMost(size)
    while (size > min) {
        if (measureWidth(size.sp) <= maxWidthPx) return size.sp
        size -= 0.5f
    }
    return min.sp
}
