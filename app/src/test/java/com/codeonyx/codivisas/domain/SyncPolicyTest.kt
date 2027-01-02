package com.codeonyx.codivisas.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class SyncPolicyTest {
    private fun at(s: String) = ZonedDateTime.parse(s)
    private val hour = 3_600_000L

    @Test fun noWorkWhenNothingNeedsIt() {
        assertNull(SyncPolicy.periodicIntervalMinutes(hasWidgets = false, notificationHours = 0))
    }

    @Test fun widgetsUseHourlyInterval() {
        assertEquals(60L, SyncPolicy.periodicIntervalMinutes(true, 0))
        assertEquals(60L, SyncPolicy.periodicIntervalMinutes(true, 4))
    }

    @Test fun notificationsOnlyUseUserInterval() {
        assertEquals(240L, SyncPolicy.periodicIntervalMinutes(false, 4))
    }

    @Test fun publishLaterToday() {
        // martes 10:30 Caracas -> 7 h
        assertEquals(7 * hour, SyncPolicy.delayToNextBcvPublishMs(at("2026-10-27T10:30-04:00[America/Caracas]")))
    }

    @Test fun publishAfterTimeGoesToNextDay() {
        assertEquals(24 * hour, SyncPolicy.delayToNextBcvPublishMs(at("2026-10-27T17:30-04:00[America/Caracas]")))
    }

    @Test fun skipsWeekend() {
        // viernes 18:30 -> lunes 17:30 = 71 h
        assertEquals(71 * hour, SyncPolicy.delayToNextBcvPublishMs(at("2026-10-30T18:30-04:00[America/Caracas]")))
    }

    @Test fun convertsFromUtc() {
        // 14:30Z = 10:30 Caracas
        assertEquals(7 * hour, SyncPolicy.delayToNextBcvPublishMs(at("2026-10-27T14:30Z")))
    }

    @Test fun newRateCheckFasterInPublishWindow() {
        assertEquals(15 * 60_000L, SyncPolicy.delayToNextNewRateCheckMs(at("2027-01-04T16:00-04:00[America/Caracas]")))
        assertTrue(SyncPolicy.inBcvPublishWindow(at("2027-01-04T15:00-04:00[America/Caracas]")))
        assertFalse(SyncPolicy.inBcvPublishWindow(at("2027-01-04T20:00-04:00[America/Caracas]")))
        assertFalse(SyncPolicy.inBcvPublishWindow(at("2027-01-02T16:00-04:00[America/Caracas]")))
    }

    @Test fun newRateCheckWaitsForWindowWhenClose() {
        // lunes 13:00 -> faltan 2 h para las 15:00, menos que las 3 h lentas
        assertEquals(2 * hour, SyncPolicy.delayToNextNewRateCheckMs(at("2027-01-04T13:00-04:00[America/Caracas]")))
    }
}
