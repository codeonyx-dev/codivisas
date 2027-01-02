package com.codeonyx.codivisas.domain

import com.codeonyx.codivisas.data.model.BcvRateResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

class BcvCalendarTest {

    private fun row(
        date: String,
        effective: String,
        usd: Double,
        eur: Double = usd + 60
    ) = BcvRateResponse(
        USD = usd,
        EUR = eur,
        date = date,
        effectiveDate = effective,
        usdExact = usd.toString(),
        eurExact = eur.toString()
    )

    /** Histórico real: feriado rellenado y tasa del lunes ya publicada. */
    private val yearChangeHistory = listOf(
        row("2026-12-29", "2026-12-29", 950.0484),
        row("2026-12-30", "2026-12-30", 950.6469),
        row("2026-12-31", "2026-12-30", 950.6469),
        row("2027-01-01", "2026-12-30", 950.6469),
        row("2027-01-02", "2026-12-30", 950.6469),
        row("2027-01-04", "2027-01-04", 950.7704)
    )

    @Test
    fun weekday_usesCalendarDayNotUtcInstant() {
        val previous = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val saturday = BcvCalendar.valueDate("2027-01-02")!!
            val monday = BcvCalendar.valueDate("2027-01-04T00:00:00-04:00")!!
            assertEquals(java.time.DayOfWeek.SATURDAY, saturday.dayOfWeek)
            assertEquals(java.time.DayOfWeek.MONDAY, monday.dayOfWeek)
            assertEquals("sáb", BcvCalendar.weekdayLabel(saturday))
            assertEquals("lun", BcvCalendar.weekdayLabel(monday))
            assertEquals("sáb 02/01/2027", BcvCalendar.formatLong(saturday))
            assertEquals("lun 04/01/2027", BcvCalendar.formatLong(monday))
            assertEquals("sáb 02/01", BcvCalendar.formatShort(saturday))
            assertEquals("lun 04/01", BcvCalendar.formatShort(monday))

            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
            assertEquals("sáb 02/01/2027", BcvCalendar.formatLong(BcvCalendar.valueDate("2027-01-02")!!))
            assertEquals("lun 04/01/2027", BcvCalendar.formatLong(BcvCalendar.valueDate("2027-01-04")!!))
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test
    fun valueDate_keepsCalendarDayWithoutTimezoneShift() {
        val previous = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
            val raw = "2027-01-04T00:00:00-04:00"
            assertEquals(LocalDate.of(2027, 1, 4), BcvCalendar.valueDate(raw))
            assertEquals("Vigente desde: lun 04/01/2027", BcvCalendar.vigenteDesde(raw))
            assertEquals(
                "Tasa BCV 04/01/2027: 950,77 Bs.",
                CopyTexts.rateOfDay("BCV", 950.77, raw)
            )
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            assertEquals("Vigente desde: lun 04/01/2027", BcvCalendar.vigenteDesde("2027-01-04"))
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test
    fun fridayAfternoon_keepsTodayRateAndShowsMondayNext() {
        val friday = LocalDate.of(2027, 1, 8)
        val history = listOf(
            row("2027-01-07", "2027-01-07", 940.10),
            row("2027-01-08", "2027-01-08", 941.20),
            row("2027-01-11", "2027-01-11", 942.50)
        )
        val mondayFeed = row("2027-01-08", "2027-01-11T00:00:00-04:00", 942.50)
        val resolved = BcvCalendar.resolve(mondayFeed, history, friday)

        assertEquals(941.20, resolved.current!!.USD!!, 0.0)
        assertEquals(LocalDate.of(2027, 1, 8), resolved.valueDate)
        assertEquals(942.50, resolved.next!!.USD!!, 0.0)
        assertEquals(LocalDate.of(2027, 1, 11), BcvCalendar.valueDateOf(resolved.next!!))
        assertEquals(
            "Próxima tasa: Bs. 942,50 · vigente desde el lun 11/01",
            BcvCalendar.proximaTasa("942,50", LocalDate.of(2027, 1, 11))
        )

        val published = BcvCalendar.publishedOnOrBefore(history, friday)
        assertEquals(listOf("2027-01-07", "2027-01-08"), published.map { it.effectiveDate })
        assertFalse(published.any { it.effectiveDate == "2027-01-11" })
    }

    @Test
    fun holiday_doesNotInventPublicationOrZeroVariation() {
        val today = LocalDate.of(2026, 12, 31)
        val published = BcvCalendar.publishedOnOrBefore(yearChangeHistory, today)
        assertEquals(listOf("2026-12-29", "2026-12-30"), published.map { it.effectiveDate })
        assertTrue(published.none { it.date == "2026-12-31" })

        val previous = published[published.lastIndex - 1].USD!!
        val current = published.last().USD!!
        val pct = FxCalculator.round2((current - previous) / previous * 100.0)
        assertTrue(pct != 0.0)
        assertEquals(950.6469, current, 0.0)
    }

    @Test
    fun yearChange_weekendKeepsDecemberRateUntilMonday() {
        val saturday = LocalDate.of(2027, 1, 2)
        val feed = row("2027-01-02", "2026-12-30", 950.6469)
        val resolved = BcvCalendar.resolve(feed, yearChangeHistory, saturday)

        assertEquals(950.6469, resolved.current!!.USD!!, 0.0)
        assertEquals(LocalDate.of(2026, 12, 30), resolved.valueDate)
        assertEquals("Vigente desde: mié 30/12/2026", BcvCalendar.vigenteDesde(resolved.valueDate!!))
        assertEquals(950.7704, resolved.next!!.USD!!, 0.0)
        assertEquals(
            "Próxima tasa: Bs. 950,77 · vigente desde el lun 04/01",
            BcvCalendar.proximaTasa("950,77", BcvCalendar.valueDateOf(resolved.next!!)!!)
        )

        val history = BcvCalendar.publishedOnOrBefore(yearChangeHistory, saturday)
        assertEquals(listOf("2026-12-29", "2026-12-30"), history.map { it.effectiveDate })
        assertFalse(history.any { (it.effectiveDate ?: "") >= "2027-01-01" })
    }

    @Test
    fun today_usesCaracasWhenPhoneZoneIsDifferent() {
        // 02:30 UTC del 2 de enero = 22:30 del 1 de enero en Caracas y 11:30 del 2 en Tokio.
        val instant = Instant.parse("2027-01-02T02:30:00Z")
        val caracas = Clock.fixed(instant, BcvCalendar.CARACAS)
        val tokyo = Clock.fixed(instant, ZoneId.of("Asia/Tokyo"))

        assertEquals(LocalDate.of(2027, 1, 1), BcvCalendar.today(caracas))
        assertEquals(LocalDate.of(2027, 1, 2), LocalDate.now(tokyo))

        val resolved = BcvCalendar.resolve(
            row("2027-01-02", "2027-01-04", 950.7704),
            yearChangeHistory,
            BcvCalendar.today(caracas)
        )
        assertEquals(LocalDate.of(2026, 12, 30), resolved.valueDate)
        assertEquals(950.6469, resolved.current!!.USD!!, 0.0)
        assertEquals(950.7704, resolved.next!!.USD!!, 0.0)
    }

    @Test
    fun futureFeedWithoutHistory_isNotTreatedAsCurrent() {
        val resolved = BcvCalendar.resolve(
            row("2027-01-08", "2027-01-11", 942.50),
            emptyList(),
            LocalDate.of(2027, 1, 8)
        )
        assertNull(resolved.current)
        assertEquals(942.50, resolved.next!!.USD!!, 0.0)
    }
}
