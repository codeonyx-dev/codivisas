package com.codeonyx.codivisas.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class PagoMovilFeeTest {
    private val rule = PagoMovilBankFee(id = "0134", name = "Banesco")

    @Test
    fun fixedBelowThreshold() {
        val q = PagoMovilFee.quoteSend(BigDecimal("1000"), rule)
        assertEquals(0, q.fee.compareTo(BigDecimal("14")))
        assertEquals(0, q.totalDebit.compareTo(BigDecimal("1014")))
        assertTrue(q.usedFixed)
    }

    @Test
    fun percentAtAndAboveThreshold() {
        val at = PagoMovilFee.quoteSend(BigDecimal("4667"), rule)
        assertFalse(at.usedFixed)
        assertEquals(0, at.fee.compareTo(BigDecimal("14.001")))
        val above = PagoMovilFee.quoteSend(BigDecimal("10000"), rule)
        assertEquals(0, above.fee.compareTo(BigDecimal("30")))
        assertEquals(0, above.totalDebit.compareTo(BigDecimal("10030")))
    }

    @Test
    fun inverseSendsTheAmountThatMustArrive() {
        val q = PagoMovilFee.quoteArrive(BigDecimal("5000"), rule)
        assertEquals(0, q.sendAmount.compareTo(BigDecimal("5000")))
        assertEquals(0, q.arrives.compareTo(BigDecimal("5000")))
        assertEquals(0, q.fee.compareTo(BigDecimal("15")))
    }

    @Test
    fun customBankRule() {
        val custom = rule.copy(fixedFee = "20", threshold = "1000", percent = "1")
        val low = PagoMovilFee.quoteSend(BigDecimal("999"), custom)
        assertEquals(0, low.fee.compareTo(BigDecimal("20")))
        val high = PagoMovilFee.quoteSend(BigDecimal("1000"), custom)
        assertEquals(0, high.fee.compareTo(BigDecimal("10")))
    }

    @Test
    fun defaultPercentAndThresholdUseVenezuelanComma() {
        assertEquals("0,3", PagoMovilFee.displayPercent(rule))
        assertEquals("4.667", PagoMovilFee.displayThreshold(rule))
        assertEquals("0,3", PagoMovilFee.toEditorInput(PagoMovilBankFee.DEFAULT_PERCENT))
        assertEquals("4667", PagoMovilFee.toEditorInput(PagoMovilBankFee.DEFAULT_THRESHOLD))
        assertFalse(PagoMovilFee.displayPercent(rule).contains('.'))
    }

    @Test
    fun sanitizeAcceptsVenezuelanEditorInput() {
        val saved = PagoMovilFee.sanitize(rule.copy(fixedFee = "14", threshold = "4.667", percent = "0,3"))
        assertEquals("14", saved.fixedFee)
        assertEquals("4667", saved.threshold)
        assertEquals("0.3", saved.percent)
        assertEquals("0,3", PagoMovilFee.displayPercent(saved))
    }
}
