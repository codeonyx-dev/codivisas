package com.codeonyx.codivisas.widget

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.widget.RemoteViews
import com.codeonyx.codivisas.MainActivity
import com.codeonyx.codivisas.R
import com.codeonyx.codivisas.data.local.HistoryDiskCache
import com.codeonyx.codivisas.data.local.PreferencesRepository
import com.codeonyx.codivisas.data.local.UserPreferences
import com.codeonyx.codivisas.data.model.BcvRateResponse
import com.codeonyx.codivisas.data.model.CurrencyRate
import com.codeonyx.codivisas.domain.BcvCalendar
import com.codeonyx.codivisas.domain.FxCalculator
import com.codeonyx.codivisas.domain.RateSources
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class WidgetSnapshot(
    val prefs: UserPreferences,
    val currency: String,
    val rate: Double?,
    val dayChangePct: Double?,
    val alertActive: Boolean,
    val alertUp: Boolean,
    val bcvUsd: Double? = null,
    val bcvEur: Double? = null,
    val valueDate: String? = null
)

object Widgets {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun loadSnapshot(context: Context): WidgetSnapshot {
        val repo = PreferencesRepository(context)
        val prefs = repo.preferences.first()
        refreshNight(context)
        val cached = repo.decodeCachedRates(prefs.lastKnownRatesJson)
        val currency = prefs.selectedCurrency
        val today = BcvCalendar.today()
        val history = HistoryDiskCache(java.io.File(context.filesDir, "bcv_history.json")).read()
        val resolved = BcvCalendar.resolve(null, history, today)
        val published = BcvCalendar.publishedOnOrBefore(history, today)
        val currentRates = resolved.current?.let(::ratesOf).orEmpty()
        val bcvRates = currentRates.ifEmpty { cached }
        val rate = RateSources.effectiveRate(
            currency = currency,
            bcvRates = bcvRates,
            binanceUsdtVes = prefs.lastKnownBinanceUsdtVes
        ) ?: prefs.variationTodayRate
            ?: prefs.lastKnownSelectedCurrencyRate
            ?: if (currency == "USD") prefs.lastKnownUsdRate else null

        val previousPublication = previousPublishedRate(currency, published, prefs)
        val previous = previousPublication ?: prefs.previousDaySelectedRate
        val dayChangePct = if (rate != null && previous != null && previous > 0) {
            FxCalculator.round2((rate - previous) / previous * 100.0)
        } else null

        val threshold = prefs.alertThresholdPercent
        val alertActive = threshold > 0 && dayChangePct != null && kotlin.math.abs(dayChangePct) >= threshold
        val alertUp = (dayChangePct ?: 0.0) >= 0

        return WidgetSnapshot(
            prefs = prefs,
            currency = currency,
            rate = rate,
            dayChangePct = dayChangePct,
            alertActive = alertActive,
            alertUp = alertUp,
            bcvUsd = bcvRates["USD"]?.rateToVes ?: prefs.lastKnownUsdRate,
            bcvEur = bcvRates["EUR"]?.rateToVes,
            valueDate = resolved.valueDate?.toString()
                ?: BcvCalendar.valueDate(prefs.lastKnownUpdatedAt)?.toString()
        )
    }

    private fun previousPublishedRate(
        currency: String,
        published: List<BcvRateResponse>,
        prefs: UserPreferences
    ): Double? {
        if (currency == RateSources.BINANCE_USDT) return prefs.previousDaySelectedRate
        val previous = published.dropLast(1).lastOrNull() ?: return null
        return rateOf(previous, currency)
    }

    private fun ratesOf(entry: BcvRateResponse): Map<String, CurrencyRate> {
        val stamp = BcvCalendar.valueDateOf(entry)?.toString()
        return buildMap {
            fun putRate(code: String, value: Double?) {
                if (value != null && value > 0) put(code, CurrencyRate(code, value, stamp))
            }
            putRate("USD", entry.USD)
            putRate("EUR", entry.EUR)
            putRate("CNY", entry.CNY)
            putRate("TRY", entry.TRY)
            putRate("RUB", entry.RUB)
        }
    }

    private fun rateOf(entry: BcvRateResponse, currency: String): Double? = when (currency) {
        "EUR" -> entry.EUR
        "CNY" -> entry.CNY
        "TRY" -> entry.TRY
        "RUB" -> entry.RUB
        else -> entry.USD
    }?.takeIf { it > 0 }

    /** Marca de sin conexión para widgets, o null si la última actualización fue exitosa. */
    fun offlineMarker(snapshot: WidgetSnapshot): String? {
        val snap = com.codeonyx.codivisas.domain.OfflineRates.decode(snapshot.prefs.ratesSnapshotJson)
        if (!com.codeonyx.codivisas.domain.OfflineRates.isOffline(snapshot.prefs.lastRefreshFailed, snap)) return null
        return com.codeonyx.codivisas.domain.OfflineRates.widgetMarker(snap?.loadedAtMs)
    }

    fun alertBackground(snapshot: WidgetSnapshot): Int = when {
        !snapshot.alertActive -> R.drawable.widget_background
        snapshot.alertUp -> R.drawable.widget_background_alert_up
        else -> R.drawable.widget_background_alert_down
    }

    fun openAppPending(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun applyBrandAndAlert(context: Context, views: RemoteViews, rootId: Int, snapshot: WidgetSnapshot) {
        if (snapshot.alertActive) {
            views.setInt(rootId, "setBackgroundResource", alertBackground(snapshot))
        } else {
            val colors = WidgetTheme.colors(context, snapshot.prefs)
            views.setInt(rootId, "setBackgroundResource", colors.backgroundRes)
        }
        val colors = WidgetTheme.colors(context, snapshot.prefs)
        runCatching { views.setImageViewResource(R.id.widget_logo, colors.logo) }
        val textIds = intArrayOf(
            R.id.widget_currency_label,
            R.id.widget_rate_text,
            R.id.widget_rate_suffix,
            R.id.widget_updated_text,
            R.id.widget_usdt_text,
            R.id.widget_eur_text,
            R.id.widget_spread_title,
            R.id.widget_spread_bcv,
            R.id.widget_spread_p2p,
            R.id.widget_spread_footer,
            R.id.widget_spread_compact_row,
            R.id.widget_spread_diff_chip,
            R.id.widget_usdt_label,
            R.id.widget_gap_label,
            R.id.widget_eur_label,
            R.id.widget_spread_bcv_label,
            R.id.widget_spread_p2p_label
        )
        textIds.forEach { id -> runCatching { views.setTextColor(id, colors.text) } }
        runCatching { views.setTextColor(R.id.widget_currency_label, colors.muted) }
        runCatching { views.setTextColor(R.id.widget_rate_suffix, colors.muted) }
        runCatching { views.setTextColor(R.id.widget_updated_text, colors.muted) }
        runCatching { views.setTextColor(R.id.widget_spread_title, colors.muted) }
        runCatching { views.setTextColor(R.id.widget_spread_footer, colors.muted) }
        runCatching { views.setTextColor(R.id.widget_spread_compact_row, colors.muted) }
        runCatching { views.setTextColor(R.id.widget_usdt_label, colors.muted) }
        runCatching { views.setTextColor(R.id.widget_gap_label, colors.muted) }
        runCatching { views.setTextColor(R.id.widget_eur_label, colors.muted) }
        runCatching { views.setTextColor(R.id.widget_spread_bcv_label, colors.muted) }
        runCatching { views.setTextColor(R.id.widget_spread_p2p_label, colors.muted) }
    }

    fun bindRateRefreshButton(context: Context, views: RemoteViews) {
        val prefs = kotlinx.coroutines.runBlocking {
            PreferencesRepository(context).preferences.first()
        }
        val dark = WidgetTheme.isDark(context, prefs.themeMode)
        val icon = if (dark) {
            R.drawable.ic_widget_refresh_rate_night
        } else {
            R.drawable.ic_widget_refresh_white
        }
        views.setImageViewResource(R.id.widget_refresh, icon)
    }

    fun isNightMode(context: Context): Boolean {
        refreshNight(context)
        return nightCache
    }

    /**
     * Contexto cuyo `values` / `values-night` sigue el modo oscuro **del sistema** (no el tema in-app).
     * Usar para `getColor` en RemoteViews y mantener coherencia con los `@color` del layout.
     */
    fun widgetColorContext(context: Context): Context {
        refreshNight(context)
        val app = context.applicationContext
        val config = android.content.res.Configuration(app.resources.configuration)
        config.uiMode = (config.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or
            if (nightCache) {
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            } else {
                android.content.res.Configuration.UI_MODE_NIGHT_NO
            }
        return app.createConfigurationContext(config)
    }

    /** Fondo del widget según la paleta (claro: blanco con tinte; oscuro: color de la paleta). */
    fun paletteBackground(p: com.codeonyx.codivisas.domain.AppPalette): Int = when (p) {
        com.codeonyx.codivisas.domain.AppPalette.AZUL -> R.drawable.widget_background
        com.codeonyx.codivisas.domain.AppPalette.ONIX -> R.drawable.widget_background_onix
        com.codeonyx.codivisas.domain.AppPalette.MORADO -> R.drawable.widget_background_morado
        com.codeonyx.codivisas.domain.AppPalette.ESMERALDA -> R.drawable.widget_background_esmeralda
    }

    private var nightCache: Boolean = false

    fun refreshNight(context: Context) {
        val app = context.applicationContext
        val uiModeManager = app.getSystemService(Context.UI_MODE_SERVICE) as? android.app.UiModeManager
        nightCache = when (uiModeManager?.nightMode) {
            android.app.UiModeManager.MODE_NIGHT_YES -> true
            android.app.UiModeManager.MODE_NIGHT_NO -> false
            else -> (app.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        }
    }

    private val providers = listOf(
        RateWidgetProvider::class.java,
        SpreadWidgetProvider::class.java,
    )

    /** true si el usuario tiene al menos un widget de Codivisas en la pantalla de inicio. */
    fun hasAnyWidget(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context) ?: return false
        return providers.any { cls ->
            runCatching { manager.getAppWidgetIds(ComponentName(context, cls)).isNotEmpty() }
                .getOrDefault(false)
        }
    }

    /** Actualiza los widgets colocados; si no hay ninguno no lee nada. */
    fun updateAll(context: Context) {
        val appContext = context.applicationContext
        if (!hasAnyWidget(appContext)) return
        runAsync {
            val snapshot = loadSnapshot(appContext)
            RateWidgetProvider.updateAllWidgets(appContext, snapshot)
            SpreadWidgetProvider.updateAllWidgets(appContext, snapshot)
        }
    }

    fun runAsync(
        pendingResult: BroadcastReceiver.PendingResult? = null,
        block: suspend () -> Unit
    ) {
        scope.launch {
            try {
                block()
            } catch (_: Exception) {
                // Un fallo al pintar el widget no debe tumbar el host del sistema.
            } finally {
                pendingResult?.finish()
            }
        }
    }
}
