package com.codeonyx.codivisas.domain

/**
 * Texto de vigencia en Inicio. Nunca devuelve el guión "—":
 * si aún no hay fecha, muestra carga o se oculta.
 */
object HomeRateStatus {
    const val LOADING = "Cargando tasa…"

    fun vigenteLine(dateRaw: String?, loading: Boolean): String? {
        val dated = BcvCalendar.vigenteDesde(dateRaw)
        if (dated != null) return dated
        return if (loading) LOADING else null
    }
}
