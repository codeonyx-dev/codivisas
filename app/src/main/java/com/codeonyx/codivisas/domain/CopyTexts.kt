package com.codeonyx.codivisas.domain

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Textos de los botones de copiar en Inicio. */
object CopyTexts {
    private val dateFmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    /** "Tasa BCV 27/10/2026: 888,12 Bs." — la fecha sale de updatedAt (ISO) o de [today]. */
    fun rateOfDay(
        rateLabel: String,
        rate: Double,
        updatedAt: String?,
        today: LocalDate = LocalDate.now(),
        precision: PrecisionMode = PrecisionMode.TWO_DECIMALS,
        rateExact: java.math.BigDecimal? = null
    ): String {
        val date = updatedAt?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: today
        val shown = MoneyMath.formatRate(rateExact ?: MoneyMath.of(rate), precision)
        return "Tasa $rateLabel ${date.format(dateFmt)}: $shown Bs."
    }

    /** "5,00 $ = 4.440,60 Bs." o "4.440,60 Bs. = 5,00 $" según la dirección. */
    fun conversion(
        input: Double,
        result: Double,
        symbol: String,
        toVes: Boolean,
        precision: PrecisionMode = PrecisionMode.TWO_DECIMALS
    ): String = conversion(MoneyMath.of(input), MoneyMath.of(result), symbol, toVes, precision)

    fun conversion(
        input: java.math.BigDecimal,
        result: java.math.BigDecimal,
        symbol: String,
        toVes: Boolean,
        precision: PrecisionMode
    ): String {
        val a = MoneyMath.formatAmount(input, precision)
        val b = MoneyMath.formatAmount(result, precision)
        return if (toVes) "$a $symbol = $b Bs." else "$a Bs. = $b $symbol"
    }

    fun amountOnly(result: Double, precision: PrecisionMode = PrecisionMode.TWO_DECIMALS): String =
        MoneyMath.formatAmount(result, precision)

    fun amountOnly(result: java.math.BigDecimal, precision: PrecisionMode): String =
        MoneyMath.formatAmount(result, precision)
}
