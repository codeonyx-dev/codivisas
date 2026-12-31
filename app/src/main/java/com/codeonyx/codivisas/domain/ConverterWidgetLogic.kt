package com.codeonyx.codivisas.domain

/**
 * Lógica pura del widget convertidor (sin Android). Tasas siempre desde caché.
 */
object ConverterWidgetLogic {

    enum class Direction { USD_TO_BS, BS_TO_USD }

    enum class RateSource { BCV, P2P }

    data class WidgetState(
        val amount: Double = 20.0,
        val direction: Direction = Direction.USD_TO_BS,
        val rateSource: RateSource = RateSource.BCV,
        val presetIndex: Int = 3
    )

    data class CachedRates(
        val bcvUsdPerUsd: Double?,
        val p2pVesPerUsd: Double?,
        val bcvFetchedAtMs: Long = 0L,
        val p2pFetchedAtMs: Long = 0L
    )

    data class ConversionResult(
        val summaryLine: String,
        val rateLine: String,
        val copyText: String,
        val resultAmount: Double?,
        val hasRate: Boolean
    )

    val presetsUsd: List<Double> = listOf(1.0, 5.0, 10.0, 20.0, 50.0, 100.0)
    val presetsBs: List<Double> = listOf(100.0, 500.0, 1_000.0, 5_000.0, 10_000.0, 50_000.0)

    fun presets(direction: Direction): List<Double> =
        when (direction) {
            Direction.USD_TO_BS -> presetsUsd
            Direction.BS_TO_USD -> presetsBs
        }

    fun presetIndexForAmount(direction: Direction, amount: Double): Int {
        val list = presets(direction)
        val exact = list.indexOfFirst { kotlin.math.abs(it - amount) < 0.01 }
        if (exact >= 0) return exact
        return list.withIndex().minByOrNull { kotlin.math.abs(it.value - amount) }?.index ?: 0
    }

    fun stepPreset(state: WidgetState, delta: Int): WidgetState {
        val list = presets(state.direction)
        val idx = presetIndexForAmount(state.direction, state.amount).coerceIn(0, list.lastIndex)
        val newIdx = (idx + delta).coerceIn(0, list.lastIndex)
        return state.copy(presetIndex = newIdx, amount = list[newIdx])
    }

    fun applyPreset(state: WidgetState, preset: Double): WidgetState {
        val list = presets(state.direction)
        val idx = list.indexOfFirst { kotlin.math.abs(it - preset) < 0.01 }.coerceAtLeast(0)
        return state.copy(presetIndex = idx, amount = list[idx])
    }

    fun withAmount(state: WidgetState, amount: Double): WidgetState {
        val safe = FxCalculator.round2(amount.coerceAtLeast(0.0))
        return state.copy(
            amount = safe,
            presetIndex = presetIndexForAmount(state.direction, safe)
        )
    }

    fun toggleDirection(state: WidgetState): WidgetState {
        val newDir = when (state.direction) {
            Direction.USD_TO_BS -> Direction.BS_TO_USD
            Direction.BS_TO_USD -> Direction.USD_TO_BS
        }
        val list = presets(newDir)
        val idx = presetIndexForAmount(newDir, state.amount).coerceIn(0, list.lastIndex)
        return state.copy(direction = newDir, presetIndex = idx, amount = list[idx])
    }

    fun canToggleSource(rates: CachedRates): Boolean =
        rates.bcvUsdPerUsd != null && rates.bcvUsdPerUsd > 0 &&
            rates.p2pVesPerUsd != null && rates.p2pVesPerUsd > 0

    fun toggleRateSource(state: WidgetState, rates: CachedRates): WidgetState? {
        if (!canToggleSource(rates)) return null
        val next = when (state.rateSource) {
            RateSource.BCV -> RateSource.P2P
            RateSource.P2P -> RateSource.BCV
        }
        return state.copy(rateSource = next)
    }

    fun effectiveRate(state: WidgetState, rates: CachedRates): Double? = when (state.rateSource) {
        RateSource.BCV -> rates.bcvUsdPerUsd?.takeIf { it > 0 }
        RateSource.P2P -> rates.p2pVesPerUsd?.takeIf { it > 0 }
    }

    fun rateEpochMs(state: WidgetState, rates: CachedRates): Long = when (state.rateSource) {
        RateSource.BCV -> rates.bcvFetchedAtMs
        RateSource.P2P -> rates.p2pFetchedAtMs
    }

    fun convert(state: WidgetState, rates: CachedRates, nowMs: Long = System.currentTimeMillis()): ConversionResult {
        val rate = effectiveRate(state, rates)
        if (rate == null || rate <= 0.0 || state.amount <= 0.0) {
            return ConversionResult(
                summaryLine = "—",
                rateLine = "Sin tasa en caché · abre la app para actualizar",
                copyText = "",
                resultAmount = null,
                hasRate = false
            )
        }
        val result = when (state.direction) {
            Direction.USD_TO_BS -> FxCalculator.round2(state.amount * rate)
            Direction.BS_TO_USD -> FxCalculator.round2(state.amount / rate)
        }
        val summary = when (state.direction) {
            Direction.USD_TO_BS -> "${formatUsd(state.amount)} = ${formatBs(result)}"
            Direction.BS_TO_USD -> "${formatBs(state.amount)} = ${formatUsd(result)}"
        }
        val sourceLabel = when (state.rateSource) {
            RateSource.BCV -> "BCV"
            RateSource.P2P -> "P2P"
        }
        val unit = when (state.direction) {
            Direction.USD_TO_BS -> "Bs./\$"
            Direction.BS_TO_USD -> "Bs./\$"
        }
        val age = DataAge.describe(rateEpochMs(state, rates), nowMs)?.let { " · $it" } ?: ""
        val rateLine = "$sourceLabel · ${FxCalculator.format2(rate)} $unit$age"
        return ConversionResult(
            summaryLine = summary,
            rateLine = rateLine,
            copyText = summary,
            resultAmount = result,
            hasRate = true
        )
    }

    fun formatUsd(amount: Double): String = "${FxCalculator.formatAmount(amount)} \$"

    fun formatBs(amount: Double): String = "${FxCalculator.formatAmount(amount)} Bs."

    fun directionLabel(direction: Direction): String = when (direction) {
        Direction.USD_TO_BS -> "\$ → Bs."
        Direction.BS_TO_USD -> "Bs. → \$"
    }
}