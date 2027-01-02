package com.codeonyx.codivisas.domain

import java.math.BigDecimal

/** Cálculos de precios con impuestos venezolanos y brecha cambiaria. */
object PriceTools {
    const val IVA_PERCENT = 16.0
    const val IGTF_PERCENT = 3.0
    /** Si una tasa es más de 10 veces la otra, la comparación no es razonable. */
    val MAX_RATE_RATIO: BigDecimal = BigDecimal("10")

    data class TaxBreakdown(
        val base: BigDecimal,
        val iva: BigDecimal,
        val igtf: BigDecimal,
        val total: BigDecimal
    ) {
        fun baseDouble() = base.toDouble()
        fun ivaDouble() = iva.toDouble()
        fun igtfDouble() = igtf.toDouble()
        fun totalDouble() = total.toDouble()
    }

    data class GapResult(
        val percent: BigDecimal,
        val difference: BigDecimal,
        val officialShareOfMarket: BigDecimal
    )

    sealed class GapCheck {
        data class Ok(val result: GapResult) : GapCheck()
        data class Invalid(val message: String) : GapCheck()
    }

    /**
     * @param amount monto escrito por el usuario.
     * @param amountIncludesIva true si el monto ya trae IVA (se desglosa).
     * @param applyIgtf true si se paga en divisas (IGTF 3 % sobre el total con IVA).
     */
    fun taxes(
        amount: Double,
        amountIncludesIva: Boolean,
        applyIva: Boolean = true,
        applyIgtf: Boolean,
        ivaPercent: Double = IVA_PERCENT,
        igtfPercent: Double = IGTF_PERCENT
    ): TaxBreakdown = taxes(MoneyMath.of(amount), amountIncludesIva, applyIgtf, applyIva)

    fun taxes(
        amount: BigDecimal,
        amountIncludesIva: Boolean,
        applyIgtf: Boolean,
        applyIva: Boolean = true
    ): TaxBreakdown {
        val r = MoneyMath.taxes(amount, amountIncludesIva, applyIgtf, applyIva)
        return TaxBreakdown(r.base, r.iva, r.igtf, r.total)
    }

    /**
     * Explica la brecha en palabras, con los nombres que eligió el usuario.
     * Ejemplo: "El dólar efectivo está 26,21 % por encima del BCV".
     */
    fun gapExplanation(
        official: BigDecimal,
        market: BigDecimal,
        officialName: String,
        marketName: String,
        precision: PrecisionMode = PrecisionMode.TWO_DECIMALS
    ): String {
        val check = evaluateGap(official, market)
        if (check !is GapCheck.Ok) return (check as GapCheck.Invalid).message
        val marketPct = check.result.percent.abs()
        val officialPct = market.subtract(official).abs()
            .multiply(BigDecimal("100"), MoneyMath.MC)
            .divide(market, MoneyMath.MC)
        val marketShown = MoneyMath.formatPercent(marketPct, precision)
        val officialShown = MoneyMath.formatPercent(officialPct, precision)
        val marketLabel = marketName.trim().ifBlank { "la otra tasa" }
        val officialLabel = officialName.trim().ifBlank { "BCV" }
        return if (market.compareTo(official) == 0) {
            "El $marketLabel y el $officialLabel están iguales."
        } else if (market > official) {
            "El $marketLabel está $marketShown % por encima del $officialLabel. " +
                "El $officialLabel está $officialShown % por debajo del $marketLabel."
        } else {
            "El $marketLabel está $marketShown % por debajo del $officialLabel. " +
                "El $officialLabel está $officialShown % por encima del $marketLabel."
        }
    }

    /** Brecha % del mercado sobre la tasa oficial. null si falta alguna o no es válida. */
    fun gapPercent(official: Double?, market: Double?): Double? {
        val check = evaluateGap(official?.let(MoneyMath::of), market?.let(MoneyMath::of))
        return (check as? GapCheck.Ok)?.result?.percent?.toDouble()
    }

    fun evaluateGap(official: BigDecimal?, market: BigDecimal?): GapCheck {
        if (official == null || market == null) {
            return GapCheck.Invalid("Escribe ambas tasas para calcular la brecha.")
        }
        if (official <= BigDecimal.ZERO || market <= BigDecimal.ZERO) {
            return GapCheck.Invalid("Ambas tasas deben ser mayores que 0.")
        }
        val hi = official.max(market)
        val lo = official.min(market)
        if (hi.divide(lo, MoneyMath.MC) > MAX_RATE_RATIO) {
            return GapCheck.Invalid("Las tasas no parecen comparables: una es más de 10 veces la otra. Revisa los valores.")
        }
        val percent = market.subtract(official).multiply(BigDecimal("100"), MoneyMath.MC)
            .divide(official, MoneyMath.MC)
        val share = official.multiply(BigDecimal("100"), MoneyMath.MC).divide(market, MoneyMath.MC)
        return GapCheck.Ok(GapResult(percent, market.subtract(official), share))
    }
}
