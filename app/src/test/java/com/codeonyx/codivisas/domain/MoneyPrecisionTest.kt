package com.codeonyx.codivisas.domain

import com.codeonyx.codivisas.data.model.BcvRateResponse
import com.codeonyx.codivisas.ui.share.ReceiptData
import com.codeonyx.codivisas.ui.share.ReceiptShareHelper
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class MoneyPrecisionTest {
    private val two = PrecisionMode.TWO_DECIMALS
    private val exact = PrecisionMode.EXACT

    @Test fun ivaIgtf_exactMathHasNoBinaryTail() {
        val r = PriceTools.taxes(BigDecimal("100"), amountIncludesIva = false, applyIgtf = true)
        assertEquals(0, r.iva.compareTo(BigDecimal("16")))
        assertEquals(0, r.igtf.compareTo(BigDecimal("3.48")))
        assertEquals(0, r.total.compareTo(BigDecimal("119.48")))
        assertEquals("3,48", MoneyMath.formatAmount(r.igtf, two))
        assertEquals("3,4800", MoneyMath.formatAmount(r.igtf, exact))
        assertEquals("119,48", MoneyMath.formatAmount(r.total, two))
        assertEquals("119,4800", MoneyMath.formatAmount(r.total, exact))
    }

    @Test fun ivaExtract_bothModes() {
        val r = PriceTools.taxes(BigDecimal("116"), amountIncludesIva = true, applyIgtf = false)
        assertEquals("100,00", MoneyMath.formatAmount(r.base, two))
        assertEquals("100,0000", MoneyMath.formatAmount(r.base, exact))
        assertEquals("16,00", MoneyMath.formatAmount(r.iva, two))
        assertEquals("16,0000", MoneyMath.formatAmount(r.iva, exact))
    }

    @Test fun conversion_doesNotRoundUntilDisplay() {
        val amount = BigDecimal("1")
        val rate = BigDecimal("36.12345678")
        val ves = MoneyMath.convertToVes(amount, rate)
        assertEquals(0, ves.compareTo(BigDecimal("36.12345678")))
        assertEquals("36,12", MoneyMath.formatAmount(ves, two))
        assertEquals("36,1235", MoneyMath.formatAmount(ves, exact))
        val back = MoneyMath.convertFromVes(ves, rate)
        assertEquals(0, back.compareTo(BigDecimal.ONE))
        assertEquals("36,12345678", MoneyMath.formatRate(rate, exact))
        assertEquals("36,12", MoneyMath.formatRate(rate, two))
    }

    @Test fun conversion_avoidsRepeatingNines() {
        val ves = MoneyMath.convertToVes(BigDecimal("10"), BigDecimal("36.1"))
        assertEquals("361,00", MoneyMath.formatAmount(ves, two))
        assertFalse(MoneyMath.formatAmount(ves, two).contains("599"))
        assertEquals("361,0000", MoneyMath.formatAmount(ves, exact))
    }

    @Test fun gap_bothModesAndInvalidRates() {
        val ok = PriceTools.evaluateGap(BigDecimal("100"), BigDecimal("110")) as PriceTools.GapCheck.Ok
        assertEquals("10,00", MoneyMath.formatPercent(ok.result.percent, two))
        assertEquals("10,0000", MoneyMath.formatPercent(ok.result.percent, exact))
        assertEquals("10,00", MoneyMath.formatAmount(ok.result.difference, two))
        assertEquals("90,91", MoneyMath.formatPercent(ok.result.officialShareOfMarket, two))

        val zero = PriceTools.evaluateGap(BigDecimal("36.5"), BigDecimal.ZERO)
        assertTrue(zero is PriceTools.GapCheck.Invalid)
        val negative = PriceTools.evaluateGap(BigDecimal("-1"), BigDecimal("40"))
        assertTrue(negative is PriceTools.GapCheck.Invalid)
        val wild = PriceTools.evaluateGap(BigDecimal("36.5"), BigDecimal("0.0327"))
        assertTrue(wild is PriceTools.GapCheck.Invalid)
        assertTrue((wild as PriceTools.GapCheck.Invalid).message.contains("10 veces"))
        assertEquals(null, PriceTools.gapPercent(36.5, 0.0327))
    }

    @Test fun split_bothModes() {
        val each = MoneyMath.split(BigDecimal("100"), 3)
        assertEquals("33,33", MoneyMath.formatAmount(each, two))
        assertEquals("33,3333", MoneyMath.formatAmount(each, exact))
        val ves = MoneyMath.convertToVes(each, BigDecimal("36.5"))
        assertEquals("1.216,67", MoneyMath.formatAmount(ves, two))
        assertEquals("1.216,6667", MoneyMath.formatAmount(ves, exact))
    }

    @Test fun sharedText_followsScreenPrecision() {
        val foreign = BigDecimal("5")
        val ves = MoneyMath.convertToVes(foreign, BigDecimal("888.123456"))
        assertEquals(
            "5,00 $ = 4.440,62 Bs.",
            CopyTexts.conversion(foreign, ves, "$", true, two)
        )
        assertEquals(
            "5,0000 $ = 4.440,6173 Bs.",
            CopyTexts.conversion(foreign, ves, "$", true, exact)
        )
        assertEquals("4.440,62", CopyTexts.amountOnly(ves, two))
        assertEquals("4.440,6173", CopyTexts.amountOnly(ves, exact))

        val twoShare = ShareFormatter.build(
            ShareConversion(
                "BCV", "USD", 5.0, ves.toDouble(),
                precision = two, foreignExact = foreign, vesExact = ves
            ),
            emptyList()
        )
        val exactShare = ShareFormatter.build(
            ShareConversion(
                "BCV", "USD", 5.0, ves.toDouble(),
                precision = exact, foreignExact = foreign, vesExact = ves
            ),
            emptyList()
        )
        assertTrue(twoShare.contains("-Monto Bs: 4.440,62"))
        assertTrue(exactShare.contains("-Monto Bs: 4.440,6173"))
        assertTrue(exactShare.contains("-Monto en Dolares: 5,0000"))

        val receiptTwo = ReceiptShareHelper.formatConversionLine(
            ReceiptData("USD", 888.123456, 5.0, ves.toDouble(), null, two, BigDecimal("888.123456"), foreign, ves)
        )
        val receiptExact = ReceiptShareHelper.formatConversionLine(
            ReceiptData("USD", 888.123456, 5.0, ves.toDouble(), null, exact, BigDecimal("888.123456"), foreign, ves)
        )
        assertTrue(receiptTwo.contains("4.440,62"))
        assertTrue(receiptExact.contains("4.440,6173"))
        assertEquals(
            "Tasa BCV 27/10/2026: 888,123456 Bs.",
            CopyTexts.rateOfDay("BCV", 888.123456, "2026-10-27", precision = exact, rateExact = BigDecimal("888.123456"))
        )
    }

    @Test fun bcvJson_keepsPublishedDecimals() {
        val json = Json { ignoreUnknownKeys = true }
        val parsed = json.decodeFromString(
            BcvRateResponse.serializer(),
            """{"USD":36.5,"EUR":39.12345678,"updated_at":"2026-10-27"}"""
        )
        assertEquals("39.12345678", parsed.eurExact)
        assertEquals("36.5", parsed.usdExact)
        val encoded = json.encodeToString(BcvRateResponse.serializer(), parsed)
        val again = json.decodeFromString(BcvRateResponse.serializer(), encoded)
        assertEquals("39.12345678", again.eurExact)
    }

    @Test fun venezuelanFormat() {
        assertEquals("1.234,50", MoneyMath.formatAmount(BigDecimal("1234.5"), two))
        assertEquals("1.234,5000", MoneyMath.formatAmount(BigDecimal("1234.5"), exact))
    }
}
