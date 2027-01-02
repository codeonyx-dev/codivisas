package com.codeonyx.codivisas.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class HomeRateStatusTest {
    @Test
    fun loadingNeverShowsDash() {
        val line = HomeRateStatus.vigenteLine(null, loading = true)
        assertEquals("Cargando tasa…", line)
        assertFalse(line!!.contains("—"))
        assertFalse(line.contains("Vigente desde: —"))
    }

    @Test
    fun missingDateAfterLoadIsHidden() {
        assertNull(HomeRateStatus.vigenteLine(null, loading = false))
        assertNull(HomeRateStatus.vigenteLine("", loading = false))
    }

    @Test
    fun datedRateKeepsVigenteDesde() {
        assertEquals("Vigente desde: lun 04/01/2027", HomeRateStatus.vigenteLine("2027-01-04", loading = true))
        assertEquals("Vigente desde: lun 04/01/2027", HomeRateStatus.vigenteLine("2027-01-04", loading = false))
    }
}
