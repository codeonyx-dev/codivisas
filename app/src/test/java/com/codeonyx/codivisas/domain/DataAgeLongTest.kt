package com.codeonyx.codivisas.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DataAgeLongTest {
    private val now = 1_800_000_000_000L

    @Test
    fun minutesAndHours() {
        assertEquals("hace instantes", DataAge.describeLong(now - 10_000L, now))
        assertEquals("hace 1 minuto", DataAge.describeLong(now - 60_000L, now))
        assertEquals("hace 5 minutos", DataAge.describeLong(now - 5 * 60_000L, now))
        assertEquals("hace 1 hora", DataAge.describeLong(now - 60 * 60_000L, now))
        assertEquals("hace 3 horas", DataAge.describeLong(now - 3 * 3_600_000L, now))
        assertNull(DataAge.describeLong(0L, now))
    }
}
