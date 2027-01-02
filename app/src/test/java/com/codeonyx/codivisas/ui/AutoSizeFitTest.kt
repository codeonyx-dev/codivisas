package com.codeonyx.codivisas.ui

import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoSizeFitTest {
    @Test
    fun shrinksUntilTextFitsOnOneLine() {
        val fitted = fitSingleLineFontSize(
            measureWidth = { size -> (size.value * 18).toInt() },
            maxWidthPx = 400,
            maxFontSize = 38.sp,
            minFontSize = 14.sp
        )
        assertTrue(fitted.value < 38f)
        assertTrue(fitted.value >= 14f)
        assertTrue((fitted.value * 18).toInt() <= 400)
    }

    @Test
    fun keepsMaxSizeWhenItAlreadyFits() {
        val fitted = fitSingleLineFontSize(
            measureWidth = { 120 },
            maxWidthPx = 400,
            maxFontSize = 38.sp,
            minFontSize = 14.sp
        )
        assertEquals(38.sp, fitted)
    }

    @Test
    fun neverGoesBelowMinimum() {
        val fitted = fitSingleLineFontSize(
            measureWidth = { 9_999 },
            maxWidthPx = 200,
            maxFontSize = 38.sp,
            minFontSize = 14.sp
        )
        assertEquals(14.sp, fitted)
    }
}
