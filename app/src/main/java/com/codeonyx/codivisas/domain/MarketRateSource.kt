package com.codeonyx.codivisas.domain

/** Fuente de una tasa de mercado (USDT / paralelo). */
enum class MarketRateSource(val label: String) {
    BINANCE_P2P("Binance P2P"),
    DOLARAPI_PARALELO("DolarApi · paralelo"),
    ;

    companion object {
        fun fromName(raw: String?): MarketRateSource? =
            entries.firstOrNull { it.name == raw }
    }
}