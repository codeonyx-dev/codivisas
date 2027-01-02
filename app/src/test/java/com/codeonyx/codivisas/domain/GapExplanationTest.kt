package com.codeonyx.codivisas.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.math.BigDecimal

class GapExplanationTest {
    @Test
    fun manualNameAndWordsInsteadOfShare() {
        val text = PriceTools.gapExplanation(
            BigDecimal("950.77"),
            BigDecimal("1200"),
            "BCV",
            "dólar efectivo"
        )
        assertEquals(
            "El dólar efectivo está 26,21 % por encima del BCV. El BCV está 20,77 % por debajo del dólar efectivo.",
            text
        )
        assertFalse(text.contains("equivale"))
        assertFalse(text.contains("USDT"))
    }

    @Test
    fun marketBelowOfficial() {
        val text = PriceTools.gapExplanation(
            BigDecimal("100"),
            BigDecimal("80"),
            "BCV",
            "USDT"
        )
        assertEquals(
            "El USDT está 20,00 % por debajo del BCV. El BCV está 25,00 % por encima del USDT.",
            text
        )
    }
}
