package com.codeonyx.codivisas.domain

import com.codeonyx.codivisas.data.model.CurrencyRate

object RateSources {
    const val BINANCE_USDT = "USDT"

    fun effectiveRate(
        currency: String,
        bcvRates: Map<String, CurrencyRate>,
        binanceUsdtVes: Double?
    ): Double? = when (currency) {
        BINANCE_USDT -> binanceUsdtVes?.takeIf { it > 0 }
        else -> bcvRates[currency]?.rateToVes
    }

    fun rateSourceLabel(currency: String, usdtSource: MarketRateSource? = null): String = when (currency) {
        BINANCE_USDT -> usdtSource?.label ?: MarketRateSource.BINANCE_P2P.label
        else -> "Tasa BCV"
    }
}
