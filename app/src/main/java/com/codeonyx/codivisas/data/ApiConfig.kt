package com.codeonyx.codivisas.data

/**
 * Central configuration for API endpoints and refresh intervals.
 */
object ApiConfig {
    const val BCV_RATE_URL = "https://bcv.today/api/v1/"
    /** Respaldo de la tasa oficial BCV si bcv.today falla. */
    const val DOLAR_API_URL = "https://ve.dolarapi.com/"
    const val WORLD_FX_URL = "https://open.er-api.com/"
    const val BINANCE_P2P_URL = "https://p2p.binance.com/"
    /** Política de privacidad pública (Google Play y acerca de). */
    const val PRIVACY_POLICY_URL = "https://codeonyx.online/codivisas/privacidad/"
    const val WIDGET_UPDATE_INTERVAL_MINUTES = 30L
    const val DEFAULT_BACKGROUND_INTERVAL_HOURS = 4L
    const val HTTP_TIMEOUT_SECONDS = 30L
    /** open.er-api.com se actualiza ~1 vez al día; no hace falta pedirla en cada refresh. */
    const val WORLD_FX_CACHE_MS = 6L * 60 * 60 * 1000
    /** Histórico BCV en disco/red: no descargar en cada sincronización de tasas. */
    const val BCV_HISTORY_CACHE_MS = 4L * 60 * 60 * 1000
    const val HTTP_DISK_CACHE_BYTES = 8L * 1024 * 1024
    /** Montos rápidos del widget convertidor (USD/EUR → Bs.). */
    val WIDGET_CONVERT_PRESETS = listOf(50.0, 100.0, 200.0, 500.0)
}
