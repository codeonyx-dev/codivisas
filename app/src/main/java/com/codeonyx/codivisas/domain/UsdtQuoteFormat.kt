package com.codeonyx.codivisas.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object UsdtQuoteFormat {
    private val caracasFmt = SimpleDateFormat("dd/MM/yyyy h:mm a", Locale("es", "VE")).apply {
        timeZone = OfflineRates.CARACAS
    }

    fun consultedLine(
        quote: UsdtQuote?,
        isOffline: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): String? {
        quote ?: return null
        val source = quote.buySource ?: quote.sellSource
        val fetched = quote.buyFetchedAtMs ?: quote.sellFetchedAtMs
        val valueAt = quote.buyValueAt ?: quote.sellValueAt
        val prefix = when {
            isOffline -> "Dato guardado"
            fetched != null && nowMs - fetched > 90 * 60_000L -> "Dato anterior"
            else -> "Consultado"
        }
        val time = when {
            valueAt != null -> FxCalculator.formatUpdatedAt(valueAt)
            fetched != null && fetched > 0 -> caracasFmt.format(Date(fetched))
            else -> null
        }
        val src = source?.label ?: "Mercado"
        return if (time != null) "$prefix · $src · $time" else "$prefix · $src"
    }
}