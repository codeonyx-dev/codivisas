package com.codeonyx.codivisas.domain

import com.codeonyx.codivisas.data.model.BcvRateResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HistoryChartDataTest {
    private val today = LocalDate.of(2027, 1, 10)

    private fun row(date: String, usd: Double, effective: String = date) = BcvRateResponse(
        USD = usd, effectiveDate = effective, date = date
    )

    @Test
    fun usesRealPublicationsOnlyAndWindow() {
        val history = listOf(
            row("2026-12-01", 900.0),
            row("2027-01-05", 940.0),
            row("2027-01-06", 940.0, effective = "2027-01-05"),
            row("2027-01-08", 950.77),
            row("2027-01-12", 960.0)
        )
        val series = HistoryChartData.select(history, emptyMap(), 7, today)
        assertEquals(listOf("2027-01-05", "2027-01-08"), series.points.map { it.date })
        assertFalse(series.hasUsdt)
    }

    @Test
    fun attachesUsdtAndGapWhenPresent() {
        val history = listOf(row("2027-01-08", 100.0), row("2027-01-09", 100.0))
        val series = HistoryChartData.select(
            history,
            mapOf("2027-01-08" to 120.0, "2027-01-09" to 130.0),
            7,
            today
        )
        assertTrue(series.hasUsdt)
        assertEquals(20.0, series.points[0].gapPercent!!, 0.001)
        assertEquals(30.0, series.points[1].gapPercent!!, 0.001)
    }

    @Test
    fun nearestIndexFromTap() {
        val points = listOf(
            HistoryChartPoint("2027-01-08", 1.0, null, null),
            HistoryChartPoint("2027-01-09", 2.0, null, null),
            HistoryChartPoint("2027-01-10", 3.0, null, null)
        )
        assertEquals(0, HistoryChartData.nearestIndex(points, 0f))
        assertEquals(2, HistoryChartData.nearestIndex(points, 1f))
        assertEquals(1, HistoryChartData.nearestIndex(points, 0.5f))
    }

    @Test
    fun yTicksCoverMinAndMax() {
        val ticks = HistoryChartData.yTicks(920.0, 1200.0)
        assertEquals(4, ticks.size)
        assertEquals(1200.0, ticks.first(), 0.001)
        assertEquals(920.0, ticks.last(), 0.001)
        assertTrue(ticks[1] < ticks[0] && ticks[2] < ticks[1])
    }

    @Test
    fun chartDatesUseWeekdayOfFechaValor() {
        assertEquals("sáb 02/01/2027", BcvCalendar.formatLong(BcvCalendar.valueDate("2027-01-02")!!))
        assertEquals("lun 04/01/2027", BcvCalendar.formatLong(BcvCalendar.valueDate("2027-01-04")!!))
    }
}
