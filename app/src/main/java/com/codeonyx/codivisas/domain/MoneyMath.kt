package com.codeonyx.codivisas.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Precisión de montos en pantalla, al copiar y al compartir. */
enum class PrecisionMode(val id: String, val amountDecimals: Int) {
    TWO_DECIMALS("2", 2),
    EXACT("exact", 4);

    companion object {
        fun from(id: String?): PrecisionMode =
            entries.firstOrNull { it.id == id } ?: TWO_DECIMALS
    }
}

/**
 * Aritmética de dinero con BigDecimal. El redondeo HALF_UP solo se aplica al mostrar o compartir.
 */
object MoneyMath {
    val MC: MathContext = MathContext.DECIMAL128
    private val HUNDRED = BigDecimal("100")
    private val IVA = BigDecimal("0.16")
    private val IGTF = BigDecimal("0.03")

    private val veSymbols = DecimalFormatSymbols(Locale.US).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }

    fun of(raw: String): BigDecimal =
        raw.trim().replace(',', '.').toBigDecimalOrNull() ?: BigDecimal.ZERO

    /** Convierte un Double de tasa/caché usando su texto canónico, no el binario. */
    fun of(value: Double): BigDecimal =
        if (!value.isFinite()) BigDecimal.ZERO else BigDecimal.valueOf(value)

    fun of(value: BigDecimal?): BigDecimal = value ?: BigDecimal.ZERO

    fun parseInput(raw: String): BigDecimal {
        val canonical = VeNumber.sanitize(raw)
        if (canonical.isEmpty()) return BigDecimal.ZERO
        return canonical.replace(',', '.').toBigDecimalOrNull() ?: BigDecimal.ZERO
    }

    fun convertToVes(amount: BigDecimal, rateToVes: BigDecimal): BigDecimal {
        if (rateToVes <= BigDecimal.ZERO) return BigDecimal.ZERO
        return amount.multiply(rateToVes, MC)
    }

    fun convertFromVes(amountVes: BigDecimal, rateToVes: BigDecimal): BigDecimal {
        if (rateToVes <= BigDecimal.ZERO) return BigDecimal.ZERO
        return amountVes.divide(rateToVes, MC)
    }

    fun convert(
        amount: BigDecimal,
        fromRateToVes: BigDecimal,
        toRateToVes: BigDecimal
    ): BigDecimal {
        if (fromRateToVes <= BigDecimal.ZERO || toRateToVes <= BigDecimal.ZERO) return BigDecimal.ZERO
        return amount.multiply(fromRateToVes, MC).divide(toRateToVes, MC)
    }

    data class TaxBreakdown(
        val base: BigDecimal,
        val iva: BigDecimal,
        val igtf: BigDecimal,
        val total: BigDecimal
    )

    fun taxes(
        amount: BigDecimal,
        amountIncludesIva: Boolean,
        applyIgtf: Boolean,
        applyIva: Boolean = true
    ): TaxBreakdown {
        if (amount <= BigDecimal.ZERO) {
            return TaxBreakdown(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO)
        }
        val ivaRate = if (applyIva) IVA else BigDecimal.ZERO
        val base = if (amountIncludesIva) amount.divide(BigDecimal.ONE + ivaRate, MC) else amount
        val iva = base.multiply(ivaRate, MC)
        val withIva = base.add(iva)
        val igtf = if (applyIgtf) withIva.multiply(IGTF, MC) else BigDecimal.ZERO
        return TaxBreakdown(base, iva, igtf, withIva.add(igtf))
    }

    fun split(total: BigDecimal, people: Int): BigDecimal {
        if (people <= 0) return BigDecimal.ZERO
        return total.divide(BigDecimal(people), MC)
    }

    fun percentOf(amount: BigDecimal, percent: BigDecimal): BigDecimal =
        amount.multiply(percent, MC).divide(HUNDRED, MC)

    fun formatAmount(value: BigDecimal, mode: PrecisionMode): String =
        formatFixed(value, mode.amountDecimals)

    fun formatAmount(value: Double, mode: PrecisionMode): String =
        formatAmount(of(value), mode)

    /** Tasa: 2 decimales, o todos los decimales publicados por la fuente. */
    fun formatRate(value: BigDecimal, mode: PrecisionMode): String =
        if (mode == PrecisionMode.TWO_DECIMALS) formatFixed(value, 2) else formatSource(value)

    fun formatRate(value: Double, mode: PrecisionMode): String =
        formatRate(of(value), mode)

    fun formatPercent(value: BigDecimal, mode: PrecisionMode): String =
        formatFixed(value, if (mode == PrecisionMode.EXACT) 4 else 2)

    /**
     * Número venezolano compacto: miles con punto, decimal con coma y sin ceros de más.
     * 0.3 -> "0,3"; 4667 -> "4.667".
     */
    fun formatVeCompact(value: BigDecimal): String {
        val normalized = value.stripTrailingZeros().let { if (it.scale() < 0) it.setScale(0) else it }
        val decimals = normalized.scale().coerceAtLeast(0)
        val pattern = if (decimals == 0) "#,##0" else "#,##0." + "0".repeat(decimals)
        val df = DecimalFormat(pattern, veSymbols)
        df.roundingMode = RoundingMode.HALF_UP
        return df.format(normalized)
    }

    fun roundForDisplay(value: BigDecimal, mode: PrecisionMode): BigDecimal =
        value.setScale(mode.amountDecimals, RoundingMode.HALF_UP)

    private fun formatFixed(value: BigDecimal, decimals: Int): String {
        val pattern = "#,##0." + "0".repeat(decimals.coerceAtLeast(1))
        val df = DecimalFormat(pattern, veSymbols)
        df.roundingMode = RoundingMode.HALF_UP
        return df.format(value)
    }

    /** Muestra la tasa con los decimales de la fuente, sin ceros de más y nunca menos de 2. */
    private fun formatSource(value: BigDecimal): String {
        val stripped = value.stripTrailingZeros()
        val scale = stripped.scale().coerceAtLeast(2)
        return formatFixed(value, scale)
    }
}
