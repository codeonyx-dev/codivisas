package com.codeonyx.codivisas.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class NewRateAlertTest {
    private val monday = LocalDate.of(2027, 1, 4)
    private val upcoming = UpcomingBcvRate(monday, BigDecimal("950.77"), BigDecimal("1010.10"))

    @Test
    fun notifiesOncePerValueDate() {
        val first = NewRateAlert.decide(
            upcoming, BigDecimal("946.98"), BigDecimal("1000"),
            lastNotifiedUsdDate = null, lastNotifiedEurDate = null,
            notifyUsd = true, notifyEur = false
        )
        assertEquals(1, first.notices.size)
        assertEquals("2027-01-04", first.notifiedUsdDate)
        assertTrue(first.notices.single().body.startsWith("Nueva tasa BCV desde lun 04/01: 950,77 Bs"))
        assertTrue(first.notices.single().body.contains("+0,40 %") || first.notices.single().body.contains("+0,4 %"))

        val second = NewRateAlert.decide(
            upcoming, BigDecimal("946.98"), BigDecimal("1000"),
            lastNotifiedUsdDate = first.notifiedUsdDate, lastNotifiedEurDate = first.notifiedEurDate,
            notifyUsd = true, notifyEur = false
        )
        assertTrue(second.notices.isEmpty())
    }

    @Test
    fun euroOnlyWhenEnabled() {
        val off = NewRateAlert.decide(
            upcoming, BigDecimal("946.98"), BigDecimal("1000"),
            null, null, notifyUsd = false, notifyEur = false
        )
        assertTrue(off.notices.isEmpty())
        val on = NewRateAlert.decide(
            upcoming, BigDecimal("946.98"), BigDecimal("1000"),
            null, null, notifyUsd = false, notifyEur = true
        )
        assertEquals("EUR", on.notices.single().currency)
        assertEquals("2027-01-04", on.notifiedEurDate)
    }

    @Test
    fun ignoresTodayOrPastDates() {
        val today = LocalDate.of(2027, 1, 2)
        assertEquals(null, NewRateAlert.upcomingFrom("2027-01-02", 950.77, null, today))
        val next = NewRateAlert.upcomingFrom("2027-01-04", 950.77, 1010.1, today)
        assertEquals(monday, next?.valueDate)
    }
}
