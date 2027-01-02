package com.codeonyx.codivisas.domain

import com.codeonyx.codivisas.data.model.BcvRateResponse
import java.time.LocalDate

/** Un día del gráfico: solo publicaciones reales del BCV, con USDT si hay registro. */
data class HistoryChartPoint(
    val date: String,
    val bcvUsd: Double,
    val usdtBuy: Double?,
    val gapPercent: Double?
)

data class HistoryChartSeries(
    val days: Int,
    val points: List<HistoryChartPoint>
) {
    val hasBcv: Boolean get() = points.isNotEmpty()
    val hasUsdt: Boolean get() = points.any { it.usdtBuy != null && it.usdtBuy > 0 }
    val canDraw: Boolean get() = points.size >= 2
}

/**
 * Selección de datos del gráfico de historial.
 * BCV: publicaciones reales de [bcv_history], sin relleno de feriados.
 * USDT: lado BUY guardado por día; no inventa puntos.
 */
object HistoryChartData {
    fun select(
        bcvHistory: List<BcvRateResponse>,
        usdtBuyByDate: Map<String, Double>,
        days: Int,
        today: LocalDate
    ): HistoryChartSeries {
        val window = days.coerceIn(7, 90)
        val from = today.minusDays((window - 1).toLong())
        val usdt = usdtBuyByDate.filterValues { it > 0 }
        val points = BcvCalendar.publishedOnOrBefore(bcvHistory, today).mapNotNull { row ->
            val date = BcvCalendar.valueDateOf(row) ?: return@mapNotNull null
            if (date.isBefore(from) || date.isAfter(today)) return@mapNotNull null
            val usd = row.USD?.takeIf { it > 0 } ?: return@mapNotNull null
            val buy = usdt[date.toString()]
            val gap = if (buy != null) {
                FxCalculator.round2((buy - usd) / usd * 100.0)
            } else null
            HistoryChartPoint(date.toString(), usd, buy, gap)
        }
        return HistoryChartSeries(window, points)
    }

    fun nearestIndex(points: List<HistoryChartPoint>, fraction: Float): Int {
        if (points.isEmpty()) return -1
        if (points.size == 1) return 0
        val clamped = fraction.coerceIn(0f, 1f)
        return (clamped * (points.size - 1)).toInt().coerceIn(0, points.lastIndex)
    }

    /** Cuatro marcas del eje Y, de mayor a menor, en bolívares. */
    fun yTicks(min: Double, max: Double, count: Int = 4): List<Double> {
        val n = count.coerceIn(3, 4)
        val lo = min
        val hi = if (max > min) max else min + 1.0
        return (0 until n).map { i -> hi - (hi - lo) * i / (n - 1) }
    }
}
