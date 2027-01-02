package com.codeonyx.codivisas.domain

import com.codeonyx.codivisas.data.model.CurrencyRate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Última carga exitosa de todas las fuentes (BCV, tasas mundiales, USDT P2P) con su hora de carga. */
@Serializable
data class RatesSnapshot(
    val bcvRates: List<CurrencyRate> = emptyList(),
    val bcvUpdatedAt: String? = null,
    val worldRatesUsd: Map<String, Double> = emptyMap(),
    val worldUpdatedAt: String? = null,
    val worldFetchedAtMs: Long = 0L,
    val usdtBuy: Double? = null,
    val usdtSell: Double? = null,
    val usdtBuySource: String? = null,
    val usdtSellSource: String? = null,
    val usdtBuyValueAt: String? = null,
    val usdtSellValueAt: String? = null,
    val usdtBuyFetchedAtMs: Long = 0L,
    val usdtSellFetchedAtMs: Long = 0L,
    val loadedAtMs: Long = 0L
)

/** Lógica pura del modo sin conexión (sin Android, probada en unit tests). */
object OfflineRates {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    val CARACAS: TimeZone = TimeZone.getTimeZone("America/Caracas")

    fun encode(s: RatesSnapshot): String = json.encodeToString(RatesSnapshot.serializer(), s)

    fun decode(raw: String?): RatesSnapshot? {
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString(RatesSnapshot.serializer(), raw) }.getOrNull()
    }

    /**
     * Combina una carga nueva con la anterior: si una fuente falló (vacía/null) se conserva
     * su último valor bueno, así nunca se pierde una tasa ya cargada.
     */
    fun merge(previous: RatesSnapshot?, fresh: RatesSnapshot): RatesSnapshot {
        if (previous == null) return fresh
        return fresh.copy(
            bcvRates = fresh.bcvRates.ifEmpty { previous.bcvRates },
            bcvUpdatedAt = if (fresh.bcvRates.isEmpty()) previous.bcvUpdatedAt else fresh.bcvUpdatedAt ?: previous.bcvUpdatedAt,
            worldRatesUsd = fresh.worldRatesUsd.ifEmpty { previous.worldRatesUsd },
            worldUpdatedAt = if (fresh.worldRatesUsd.isEmpty()) previous.worldUpdatedAt else fresh.worldUpdatedAt,
            worldFetchedAtMs = if (fresh.worldRatesUsd.isEmpty()) previous.worldFetchedAtMs else fresh.worldFetchedAtMs,
            usdtBuy = fresh.usdtBuy ?: previous.usdtBuy,
            usdtSell = fresh.usdtSell ?: previous.usdtSell,
            usdtBuySource = if (fresh.usdtBuy != null) fresh.usdtBuySource else previous.usdtBuySource,
            usdtSellSource = if (fresh.usdtSell != null) fresh.usdtSellSource else previous.usdtSellSource,
            usdtBuyValueAt = if (fresh.usdtBuy != null) fresh.usdtBuyValueAt else previous.usdtBuyValueAt,
            usdtSellValueAt = if (fresh.usdtSell != null) fresh.usdtSellValueAt else previous.usdtSellValueAt,
            usdtBuyFetchedAtMs = if (fresh.usdtBuy != null) fresh.usdtBuyFetchedAtMs else previous.usdtBuyFetchedAtMs,
            usdtSellFetchedAtMs = if (fresh.usdtSell != null) fresh.usdtSellFetchedAtMs else previous.usdtSellFetchedAtMs,
        )
    }

    /** dd/MM/yyyy hh:mm a en hora de Caracas. */
    fun formatLoadedAt(epochMs: Long?): String {
        if (epochMs == null || epochMs <= 0L) return "—"
        return SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { timeZone = CARACAS }.format(Date(epochMs))
    }

    const val BANNER_TITLE = "Sin conexión"

    fun bannerText(epochMs: Long?, nowMs: Long = System.currentTimeMillis()): String {
        val age = epochMs?.let { DataAge.describeLong(it, nowMs) }
        val date = formatLoadedAt(epochMs)
        return if (age != null) "$BANNER_TITLE · actualizada $age · $date"
        else "$BANNER_TITLE · última tasa guardada"
    }

    fun lastLoadedLine(epochMs: Long?, nowMs: Long = System.currentTimeMillis()): String =
        bannerText(epochMs, nowMs)

    /** Marca corta para widgets. */
    fun widgetMarker(epochMs: Long?, nowMs: Long = System.currentTimeMillis()): String {
        val age = epochMs?.let { DataAge.describeLong(it, nowMs) }
        return if (age != null) "Sin conexión · actualizada $age"
        else "Sin conexión · última tasa guardada"
    }

    /** Sin conexión = la última actualización falló pero hay datos guardados que mostrar. */
    fun isOffline(lastRefreshFailed: Boolean, snapshot: RatesSnapshot?): Boolean =
        lastRefreshFailed && snapshot != null && snapshot.loadedAtMs > 0L

    fun ratesMap(s: RatesSnapshot?): Map<String, CurrencyRate> = s?.bcvRates.orEmpty().associateBy { it.code }

    fun usdtQuoteFrom(s: RatesSnapshot?): UsdtQuote? {
        s ?: return null
        if (s.usdtBuy == null && s.usdtSell == null) return null
        return UsdtQuote(
            buy = s.usdtBuy,
            sell = s.usdtSell,
            buySource = MarketRateSource.fromName(s.usdtBuySource),
            sellSource = MarketRateSource.fromName(s.usdtSellSource),
            buyValueAt = s.usdtBuyValueAt,
            sellValueAt = s.usdtSellValueAt,
            buyFetchedAtMs = s.usdtBuyFetchedAtMs.takeIf { it > 0L },
            sellFetchedAtMs = s.usdtSellFetchedAtMs.takeIf { it > 0L },
        )
    }
}
