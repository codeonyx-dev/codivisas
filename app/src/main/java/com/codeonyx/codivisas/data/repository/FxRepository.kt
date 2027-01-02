package com.codeonyx.codivisas.data.repository

import com.codeonyx.codivisas.data.ApiConfig
import com.codeonyx.codivisas.data.api.NetworkModule
import com.codeonyx.codivisas.data.api.NetworkPolicy
import com.codeonyx.codivisas.domain.MarketRateSource
import com.codeonyx.codivisas.data.local.HistoryDiskCache
import com.codeonyx.codivisas.data.local.PreferencesRepository
import com.codeonyx.codivisas.data.local.UserPreferences
import com.codeonyx.codivisas.data.model.BcvRateResponse
import com.codeonyx.codivisas.data.model.BinanceSearchRequest
import com.codeonyx.codivisas.data.model.CurrencyRate
import com.codeonyx.codivisas.data.model.FxDashboard
import com.codeonyx.codivisas.data.model.WhereDestination
import com.codeonyx.codivisas.domain.DayPoint
import com.codeonyx.codivisas.domain.MoneyMath
import com.codeonyx.codivisas.domain.MarketMath
import com.codeonyx.codivisas.domain.NextRate
import com.codeonyx.codivisas.domain.UsdtQuote
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first

class FxRepository(
    private val preferencesRepository: PreferencesRepository,
    private val historyDisk: HistoryDiskCache? = preferencesRepository.historyDiskCache()
) {
    val preferences = preferencesRepository.preferences
    private var historyCache: List<BcvRateResponse> = emptyList()
    private var historyCacheAtMs: Long = 0L

    suspend fun refreshDashboard(
        forceNetwork: Boolean = true,
        forceFreshHttp: Boolean = false,
        forceBcvHistory: Boolean = false,
    ): Result<FxDashboard> {
        val prefs = preferences.first()
        val cachedRates = preferencesRepository.decodeCachedRates(prefs.lastKnownRatesJson)

        if (!forceNetwork) {
            return Result.success(buildDashboardFromCache(prefs, cachedRates))
        }

        return try {
            if (forceFreshHttp) NetworkPolicy.beginForceFresh()
            val dashboard = try {
                loadDashboardNetwork(prefs, cachedRates, forceBcvHistory)
            } finally {
                if (forceFreshHttp) NetworkPolicy.endForceFresh()
            }
            Result.success(dashboard)
        } catch (e: CancellationException) {
            throw e
        } catch (error: Throwable) {
            preferencesRepository.setRefreshFailed(true)
            if (cachedRates.isNotEmpty() || com.codeonyx.codivisas.domain.OfflineRates.decode(prefs.ratesSnapshotJson) != null) {
                Result.success(buildDashboardFromCache(prefs, cachedRates, error.message))
            } else {
                Result.failure(error)
            }
        }
    }

    private suspend fun loadDashboardNetwork(
        prefs: UserPreferences,
        cachedRates: Map<String, CurrencyRate>,
        forceBcvHistory: Boolean,
    ): FxDashboard = coroutineScope {
        val previousSnap = com.codeonyx.codivisas.domain.OfflineRates.decode(prefs.ratesSnapshotJson)
        val bcvDeferred = async { fetchBcvRatesWithRetry(forceBcvHistory) }
        val worldDeferred = async { fetchWorldRatesSafe(previousSnap) }
        val buyDeferred = async { fetchUsdtSide("BUY") }
        val sellDeferred = async { fetchUsdtSide("SELL") }
        val nextDeferred = async { fetchNextRateSafe() }

        val bcvResult = bcvDeferred.await()
        val world = worldDeferred.await()
        val buy = buyDeferred.await()
        val sell = sellDeferred.await()
        val next = nextDeferred.await()
        val bcvRates = bcvResult.rates
        val bcvUpdatedAt = bcvResult.updatedAt
        val nextFromBcv = bcvResult.next

        val now = System.currentTimeMillis()
        val freshSnap = com.codeonyx.codivisas.domain.RatesSnapshot(
            bcvRates = bcvRates.values.toList(),
            bcvUpdatedAt = bcvUpdatedAt,
            worldRatesUsd = world.rates,
            worldUpdatedAt = world.updatedAt,
            worldFetchedAtMs = world.fetchedAtMs,
            usdtBuy = buy.rate,
            usdtSell = sell.rate,
            usdtBuySource = buy.source?.name,
            usdtSellSource = sell.source?.name,
            usdtBuyValueAt = buy.valueAt,
            usdtSellValueAt = sell.valueAt,
            usdtBuyFetchedAtMs = buy.fetchedAtMs,
            usdtSellFetchedAtMs = sell.fetchedAtMs,
            loadedAtMs = now
        )
        val merged = com.codeonyx.codivisas.domain.OfflineRates.merge(previousSnap, freshSnap)
        preferencesRepository.saveRatesSnapshot(com.codeonyx.codivisas.domain.OfflineRates.encode(merged))
        preferencesRepository.setRefreshFailed(false)
        preferencesRepository.cacheRates(
            rates = bcvRates,
            updatedAt = bcvUpdatedAt,
            usdRate = bcvRates["USD"]?.rateToVes,
            selectedCurrency = prefs.selectedCurrency,
            binanceUsdtVes = buy.rate ?: merged.usdtBuy
        )
        val usdtBuy = buy.rate ?: merged.usdtBuy
        if (usdtBuy != null && usdtBuy > 0.0) {
            preferencesRepository.usdtHistoryDiskCache().record(
                com.codeonyx.codivisas.domain.BcvCalendar.today().toString(),
                usdtBuy
            )
        }

        val quote = com.codeonyx.codivisas.domain.OfflineRates.usdtQuoteFrom(merged)
        FxDashboard(
            bcvRates = bcvRates,
            bcvUpdatedAt = bcvUpdatedAt,
            worldRatesUsd = merged.worldRatesUsd,
            worldRatesUpdatedAt = merged.worldUpdatedAt,
            binanceUsdtVes = buy.rate ?: merged.usdtBuy,
            binanceError = marketError(buy, sell),
            isFromCache = false,
            nextBcvUsd = nextFromBcv ?: next,
            bcvValueDate = bcvResult.valueDate,
            nextBcvRates = bcvResult.nextRates,
            usdtQuote = quote,
            loadedAtMs = now
        )
    }

    private fun marketError(buy: UsdtSideFetch, sell: UsdtSideFetch): String? =
        when {
            buy.rate != null || sell.rate != null -> null
            else -> buy.error ?: sell.error
        }

    private suspend fun fetchNextRateSafe(): NextRate? = runCatching {
        val today = com.codeonyx.codivisas.domain.BcvCalendar.today().toString()
        MarketMath.nextRate(officialSeries(force = true), today)
    }.getOrNull()

    private var officialCache: List<DayPoint> = emptyList()
    private var parallelCache: List<DayPoint> = emptyList()

    private suspend fun officialSeries(force: Boolean = false): List<DayPoint> {
        if (!force && officialCache.isNotEmpty()) return officialCache
        return runCatching {
            NetworkModule.dolarApi.getOfficialHistory().toPoints().also { officialCache = it }
        }.getOrDefault(officialCache)
    }

    private fun List<com.codeonyx.codivisas.data.model.DolarApiHistoryEntry>.toPoints(): List<DayPoint> =
        mapNotNull { e ->
            val d = e.fecha?.take(10) ?: return@mapNotNull null
            val v = e.promedio ?: return@mapNotNull null
            DayPoint(d, v)
        }.sortedBy { it.date }

    /**
     * Series para gráficos: BCV (histórico en disco + ve.dolarapi.com como relleno) y paralelo/USDT.
     * Las fechas futuras (tasa ya publicada del próximo día) se excluyen.
     */
    suspend fun fetchMarketSeries(ensureFreshHistory: Boolean = false): MarketSeries = coroutineScope {
        if (ensureFreshHistory) {
            val stale = historyCache.isEmpty() ||
                System.currentTimeMillis() - historyCacheAtMs >= ApiConfig.BCV_HISTORY_CACHE_MS
            if (stale) loadHistoryEntries(forceNetwork = true)
        }
        val today = com.codeonyx.codivisas.domain.BcvCalendar.today()
        val localDeferred = async {
            com.codeonyx.codivisas.domain.BcvCalendar.publishedOnOrBefore(
                runCatching { loadHistoryEntries(forceNetwork = false) }.getOrDefault(emptyList()),
                today
            ).mapNotNull { r ->
                val d = r.effectiveDate ?: return@mapNotNull null
                r.USD?.let { DayPoint(d, it) }
            }
        }
        val officialDeferred = async { officialSeries() }
        val parallelDeferred = async {
            if (parallelCache.isNotEmpty()) parallelCache else runCatching {
                NetworkModule.dolarApi.getParallelHistory().toPoints().also { parallelCache = it }
            }.getOrDefault(emptyList())
        }
        val todayIso = today.toString()
        val local = localDeferred.await()
        val official = officialDeferred.await()
        val publicationDates = local.map { it.date }.toSet()
        val bcv = MarketMath.merge(local, official)
            .filter { it.date <= todayIso }
            .let { merged ->
                if (publicationDates.isEmpty()) merged else merged.filter { it.date in publicationDates }
            }
        val usdt = parallelDeferred.await().filter { it.date <= todayIso }
        MarketSeries(bcv = bcv, usdt = usdt, gap = MarketMath.gapSeries(bcv, usdt))
    }

    /** Gráfico de historial: publicaciones BCV reales + USDT BUY diario. */
    suspend fun fetchHistoryChart(days: Int): com.codeonyx.codivisas.domain.HistoryChartSeries {
        val today = com.codeonyx.codivisas.domain.BcvCalendar.today()
        val history = runCatching { loadHistoryEntries(forceNetwork = historyCache.isEmpty()) }
            .getOrDefault(historyDisk?.read().orEmpty())
        val usdt = preferencesRepository.usdtHistoryDiskCache().read().associate { it.date to it.buy }
        return com.codeonyx.codivisas.domain.HistoryChartData.select(history, usdt, days, today)
    }

    /** Últimos [days] días del histórico BCV (más reciente al final). */
    suspend fun fetchHistory(days: Int = 30): Result<List<BcvRateResponse>> {
        return runCatching {
            val today = com.codeonyx.codivisas.domain.BcvCalendar.today()
            val window = days.coerceIn(7, 365)
            val from = today.minusDays((window - 1).toLong()).toString()
            com.codeonyx.codivisas.domain.BcvCalendar.publishedOnOrBefore(
                loadHistoryEntries(forceNetwork = historyCache.isEmpty()),
                today
            ).filter { (it.effectiveDate ?: "") >= from }
        }
    }

    private suspend fun fetchBcvRatesWithRetry(forceBcvHistory: Boolean, maxAttempts: Int = 3): BcvParsedResult {
        var lastError: Throwable? = null
        repeat(maxAttempts) { attempt ->
            runCatching {
                return coroutineScope {
                    val rateDeferred = async { NetworkModule.bcvTodayApi.getRates() }
                    val historyDeferred = async { fetchLatestHistoryEntry(forceNetwork = forceBcvHistory) }
                    val history = loadHistoryEntries(forceNetwork = forceBcvHistory)
                    val resolved = com.codeonyx.codivisas.domain.BcvCalendar.resolve(
                        rateDeferred.await(),
                        history.ifEmpty { listOfNotNull(historyDeferred.await()) },
                        com.codeonyx.codivisas.domain.BcvCalendar.today()
                    )
                    val current = resolved.current ?: error("BCV sin tasa vigente")
                    parseBcvResponse(current, resolved)
                }
            }.onFailure { lastError = it }
            if (attempt < maxAttempts - 1) {
                kotlinx.coroutines.delay(1_000L * (attempt + 1))
            }
        }
        // Respaldo: ve.dolarapi.com (tasa oficial USD/EUR).
        runCatching {
            coroutineScope {
                val usd = async { NetworkModule.dolarApi.getUsdOfficial() }
                val eur = async { runCatching { NetworkModule.dolarApi.getEurOfficial() }.getOrNull() }
                BcvFallback.toBcvResponse(usd.await(), eur.await())
            }
        }.getOrNull()?.let { fallback ->
            val resolved = com.codeonyx.codivisas.domain.BcvCalendar.resolve(
                fallback,
                historyCache,
                com.codeonyx.codivisas.domain.BcvCalendar.today()
            )
            return parseBcvResponse(resolved.current ?: fallback, resolved)
        }
        throw lastError ?: IllegalStateException("Failed to fetch BCV rates")
    }

    private suspend fun loadHistoryEntries(forceNetwork: Boolean): List<BcvRateResponse> {
        val cacheIsFresh = !forceNetwork &&
            historyCache.isNotEmpty() &&
            System.currentTimeMillis() - historyCacheAtMs < ApiConfig.BCV_HISTORY_CACHE_MS
        if (cacheIsFresh) return historyCache

        return runCatching {
            NetworkModule.bcvTodayApi.getHistory().also {
                historyCache = it
                historyCacheAtMs = System.currentTimeMillis()
                historyDisk?.write(it)
            }
        }.getOrElse {
            if (historyCache.isEmpty()) historyCache = historyDisk?.read().orEmpty()
            historyCache
        }
    }

    /** bcv.today/rate.json a veces queda atrasado; el histórico suele tener la tasa del día. */
    private suspend fun fetchLatestHistoryEntry(forceNetwork: Boolean): BcvRateResponse? =
        com.codeonyx.codivisas.domain.BcvCalendar.publishedOnOrBefore(
            loadHistoryEntries(forceNetwork),
            com.codeonyx.codivisas.domain.BcvCalendar.today()
        ).lastOrNull()

    private suspend fun fetchWorldRatesSafe(previous: com.codeonyx.codivisas.domain.RatesSnapshot?): WorldParsedResult {
        val now = System.currentTimeMillis()
        if (previous != null &&
            previous.worldRatesUsd.isNotEmpty() &&
            previous.worldFetchedAtMs > 0L &&
            now - previous.worldFetchedAtMs < ApiConfig.WORLD_FX_CACHE_MS
        ) {
            return WorldParsedResult(previous.worldRatesUsd, previous.worldUpdatedAt, previous.worldFetchedAtMs)
        }
        return runCatching {
            val response = NetworkModule.openErApi.getUsdRates()
            val wanted = WhereDestination.ALL.map { it.code }.toSet() + setOf("USD")
            val filtered = response.rates.orEmpty()
                .filterKeys { it in wanted }
                .mapValues { it.value }
            WorldParsedResult(filtered, response.updatedAt, now)
        }.getOrElse {
            WorldParsedResult(previous?.worldRatesUsd.orEmpty(), previous?.worldUpdatedAt, previous?.worldFetchedAtMs ?: 0L)
        }
    }

    private suspend fun fetchDolarApiParalelo(): ParaleloFetchResult = runCatching {
        val list = NetworkModule.dolarApi.getDolares()
        val quote = list.firstOrNull { it.fuente.equals("paralelo", ignoreCase = true) }
            ?: list.firstOrNull {
                it.moneda.equals("USD", ignoreCase = true) &&
                    it.fuente?.contains("paralelo", ignoreCase = true) == true
            }
        val rate = quote?.promedio?.takeIf { it > 0 } ?: error("Sin entrada paralelo")
        ParaleloFetchResult(
            rate = rate,
            valueAt = quote?.fechaActualizacion,
            error = null
        )
    }.getOrElse {
        ParaleloFetchResult(null, null, it.message?.take(80) ?: "Paralelo no disponible")
    }

    private suspend fun fetchUsdtSide(tradeType: String): UsdtSideFetch {
        val binance = fetchBinanceSide(tradeType)
        val fetchedAt = System.currentTimeMillis()
        if (binance.rate != null) {
            return UsdtSideFetch(binance.rate, MarketRateSource.BINANCE_P2P, null, fetchedAt, null)
        }
        val parallel = fetchDolarApiParalelo()
        if (parallel.rate != null) {
            return UsdtSideFetch(
                parallel.rate,
                MarketRateSource.DOLARAPI_PARALELO,
                parallel.valueAt,
                fetchedAt,
                null
            )
        }
        return UsdtSideFetch(null, null, null, 0L, binance.error ?: parallel.error)
    }

    private suspend fun fetchBinanceSide(tradeType: String): BinanceFetchResult {
        return runCatching {
            val response = NetworkModule.binanceP2pApi.searchAds(
                BinanceSearchRequest(
                    asset = "USDT",
                    fiat = "VES",
                    tradeType = tradeType,
                    page = 1,
                    rows = 10,
                    payTypes = emptyList()
                )
            )
            if (response.code != null && response.code != "000000") {
                return BinanceFetchResult(
                    rate = null,
                    error = response.message?.takeIf { it.isNotBlank() } ?: "Binance no disponible"
                )
            }
            val prices = response.data.orEmpty()
                .mapNotNull { row -> row.adv?.price?.toDoubleOrNull() }
                .filter { it > 0 }
                .sorted()
            if (prices.isEmpty()) {
                BinanceFetchResult(null, "Sin anuncios P2P ahora")
            } else {
                val mid = prices[prices.size / 2]
                BinanceFetchResult(mid, null)
            }
        }.getOrElse { error ->
            BinanceFetchResult(
                rate = null,
                error = error.message?.take(80) ?: "Error al consultar Binance"
            )
        }
    }

    private fun parseBcvResponse(
        response: BcvRateResponse,
        resolved: com.codeonyx.codivisas.domain.ResolvedBcv? = null
    ): BcvParsedResult {
        val rates = ratesOf(response)
        if (rates.isEmpty()) throw IllegalStateException("BCV API returned no rates")
        val valueDate = (resolved?.valueDate ?: com.codeonyx.codivisas.domain.BcvCalendar.valueDateOf(response))?.toString()
        val next = resolved?.next
        val nextUsd = next?.USD?.takeIf { it > 0 }
        val nextDate = next?.let { com.codeonyx.codivisas.domain.BcvCalendar.valueDateOf(it) }?.toString()
        return BcvParsedResult(
            rates = rates,
            updatedAt = valueDate,
            valueDate = valueDate,
            next = if (nextUsd != null && nextDate != null) NextRate(nextDate, nextUsd) else null,
            nextRates = next?.let { ratesOf(it) }.orEmpty()
        )
    }

    private fun ratesOf(response: BcvRateResponse): Map<String, CurrencyRate> {
        val stamp = com.codeonyx.codivisas.domain.BcvCalendar.valueDateOf(response)?.toString()
        return buildMap {
            fun rate(code: String, value: Double) = CurrencyRate(
                code, value, stamp,
                response.exactOf(code)?.takeIf { it.toBigDecimalOrNull() != null }
                    ?: MoneyMath.of(value).stripTrailingZeros().toPlainString()
            )
            response.USD?.let { put("USD", rate("USD", it)) }
            response.EUR?.let { put("EUR", rate("EUR", it)) }
            response.CNY?.let { put("CNY", rate("CNY", it)) }
            response.TRY?.let { put("TRY", rate("TRY", it)) }
            response.RUB?.let { put("RUB", rate("RUB", it)) }
        }
    }

    private suspend fun buildDashboardFromCache(
        prefs: UserPreferences,
        cachedRates: Map<String, CurrencyRate>,
        errorMessage: String? = null
    ): FxDashboard {
        val snap = com.codeonyx.codivisas.domain.OfflineRates.decode(prefs.ratesSnapshotJson)
        val today = com.codeonyx.codivisas.domain.BcvCalendar.today()
        val history = historyCache.ifEmpty { historyDisk?.read().orEmpty() }
        val resolved = com.codeonyx.codivisas.domain.BcvCalendar.resolve(null, history, today)
        val resolvedRates = resolved.current?.let { ratesOf(it) }.orEmpty()
        val rates = resolvedRates.ifEmpty { cachedRates.ifEmpty { com.codeonyx.codivisas.domain.OfflineRates.ratesMap(snap) } }
        val valueDate = resolved.valueDate?.toString()
            ?: com.codeonyx.codivisas.domain.BcvCalendar.valueDate(prefs.lastKnownUpdatedAt ?: snap?.bcvUpdatedAt)?.toString()
        val next = resolved.next
        val nextDate = next?.let { com.codeonyx.codivisas.domain.BcvCalendar.valueDateOf(it) }?.toString()
        val buy = prefs.lastKnownBinanceUsdtVes ?: snap?.usdtBuy
        val quote = com.codeonyx.codivisas.domain.OfflineRates.usdtQuoteFrom(snap)
        return FxDashboard(
            bcvRates = rates,
            bcvUpdatedAt = valueDate ?: prefs.lastKnownUpdatedAt ?: snap?.bcvUpdatedAt,
            worldRatesUsd = snap?.worldRatesUsd.orEmpty(),
            worldRatesUpdatedAt = snap?.worldUpdatedAt,
            binanceUsdtVes = buy,
            isFromCache = true,
            errorMessage = errorMessage ?: "Sin conexión — mostrando última tasa guardada",
            usdtQuote = quote,
            loadedAtMs = (snap?.loadedAtMs ?: prefs.lastFetchEpochMs).takeIf { it > 0L },
            nextBcvUsd = if (next?.USD != null && nextDate != null) NextRate(nextDate, next.USD!!) else null,
            bcvValueDate = valueDate,
            nextBcvRates = next?.let { ratesOf(it) }.orEmpty()
        )
    }

    private data class BcvParsedResult(
        val rates: Map<String, CurrencyRate>,
        val updatedAt: String?,
        val valueDate: String? = null,
        val next: NextRate? = null,
        val nextRates: Map<String, CurrencyRate> = emptyMap()
    )

    private data class WorldParsedResult(
        val rates: Map<String, Double>,
        val updatedAt: String?,
        val fetchedAtMs: Long = 0L
    )

    private data class BinanceFetchResult(
        val rate: Double?,
        val error: String?
    )

    private data class ParaleloFetchResult(
        val rate: Double?,
        val valueAt: String?,
        val error: String?
    )

    private data class UsdtSideFetch(
        val rate: Double?,
        val source: MarketRateSource?,
        val valueAt: String?,
        val fetchedAtMs: Long,
        val error: String?
    )
}

data class MarketSeries(
    val bcv: List<DayPoint>,
    val usdt: List<DayPoint>,
    val gap: List<DayPoint>
)
