package com.codeonyx.codivisas.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.codeonyx.codivisas.R
import com.codeonyx.codivisas.data.local.PreferencesRepository
import com.codeonyx.codivisas.domain.DataAge
import com.codeonyx.codivisas.domain.FxCalculator
import com.codeonyx.codivisas.domain.OfflineRates
import com.codeonyx.codivisas.worker.WorkScheduler

class RateWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        WorkScheduler.onWidgetAdded(context)
    }

    override fun onDisabled(context: Context) {
        WorkScheduler.onWidgetRemoved(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        Widgets.runAsync(pendingResult) {
            val snapshot = Widgets.loadSnapshot(context)
            appWidgetIds.forEach { id ->
                updateWidget(context, appWidgetManager, id, snapshot)
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            WorkScheduler.enqueueImmediateRefresh(context)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle
    ) {
        val pendingResult = goAsync()
        Widgets.runAsync(pendingResult) {
            updateWidget(context, appWidgetManager, appWidgetId, Widgets.loadSnapshot(context))
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.codeonyx.codivisas.widget.ACTION_REFRESH"

        fun updateAllWidgets(context: Context, snapshot: WidgetSnapshot) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, RateWidgetProvider::class.java))
            ids.forEach { id ->
                updateWidget(context, manager, id, snapshot)
            }
        }

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            snap: WidgetSnapshot
        ) {
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            val views = WidgetResponsive.rateRemoteViews(
                { layout, tier -> buildViews(context, layout, tier, snap, appWidgetId) },
                options
            )
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun buildViews(
            context: Context,
            layout: Int,
            tier: WidgetTier,
            snap: WidgetSnapshot,
            appWidgetId: Int
        ): RemoteViews {
            val views = RemoteViews(context.packageName, layout)
            sparkContext = context.applicationContext
            val theme = WidgetTheme.colors(context, snap.prefs)
            Widgets.applyBrandAndAlert(context, views, R.id.widget_root, snap)

            val labelBase = if (snap.currency == "USD") "Dólar BCV" else "${FxCalculator.currencyLabel(snap.currency)} BCV"
            views.setTextViewText(R.id.widget_currency_label, labelBase)

            views.setTextViewText(R.id.widget_rate_text, snap.rate?.let { FxCalculator.format2(it) } ?: "—")

            val pct = snap.dayChangePct
            val updatedLine = updatedLine(context, snap)
            val suffix = if (snap.rate != null) "Bs. por 1 ${snap.currency}" else "Sin datos en caché"

            when (tier) {
                WidgetTier.SMALL -> {
                    views.setTextViewText(R.id.widget_variation_chip, WidgetFormatting.variationChipShort(pct))
                    views.setTextColor(
                        R.id.widget_variation_chip,
                        when {
                            pct == null || kotlin.math.abs(pct) < 0.01 -> theme.text
                            pct > 0 -> theme.positive
                            else -> theme.negative
                        }
                    )
                }
                WidgetTier.MEDIUM -> {
                    views.setTextViewText(R.id.widget_variation_chip, WidgetFormatting.variationChipLong(pct))
                    views.setTextColor(
                        R.id.widget_variation_chip,
                        when {
                            pct == null || kotlin.math.abs(pct) < 0.01 -> theme.text
                            pct > 0 -> theme.positive
                            else -> theme.negative
                        }
                    )
                    views.setTextViewText(R.id.widget_rate_suffix, suffix)
                    views.setTextViewText(R.id.widget_updated_text, updatedLine)
                    Widgets.bindRateRefreshButton(context, views)
                    bindRefresh(context, views, appWidgetId)
                }
                WidgetTier.LARGE -> {
                    views.setTextViewText(R.id.widget_variation_chip, WidgetFormatting.variationChipShort(pct))
                    views.setTextColor(
                        R.id.widget_variation_chip,
                        when {
                            pct == null || kotlin.math.abs(pct) < 0.01 -> theme.text
                            pct > 0 -> theme.positive
                            else -> theme.negative
                        }
                    )
                    views.setTextViewText(R.id.widget_rate_suffix, suffix)
                    views.setTextViewText(R.id.widget_updated_text, updatedLine)
                    Widgets.bindRateRefreshButton(context, views)
                    bindRefresh(context, views, appWidgetId)
                    val usdt = snap.prefs.lastKnownBinanceUsdtVes
                    val usd = snap.bcvUsd ?: snap.prefs.lastKnownUsdRate ?: snap.rate
                    views.setTextViewText(
                        R.id.widget_usdt_text,
                        usdt?.let { "${FxCalculator.format2(it)} Bs." } ?: "—"
                    )
                    val gap = if (usdt != null && usd != null && usd > 0) {
                        FxCalculator.round2((usdt - usd) / usd * 100)
                    } else null
                    views.setTextViewText(
                        R.id.widget_gap_text,
                        gap?.let {
                            val sign = if (it > 0) "+" else ""
                            "$sign${FxCalculator.format2(it)}%"
                        } ?: "—"
                    )
                    views.setTextColor(
                        R.id.widget_gap_text,
                        if (gap == null) theme.text else if (gap >= 0) theme.positive else theme.negative
                    )
                    val eur = snap.bcvEur ?: PreferencesRepository(context)
                        .decodeCachedRates(snap.prefs.lastKnownRatesJson)["EUR"]?.rateToVes
                    views.setTextViewText(
                        R.id.widget_eur_text,
                        eur?.let { "${FxCalculator.format2(it)} Bs." } ?: "—"
                    )
                }
            }

            bindSparkline(theme, views, layout)

            views.setOnClickPendingIntent(R.id.widget_root, Widgets.openAppPending(context, appWidgetId))
            return views
        }

        private fun bindSparkline(theme: WidgetColors, views: RemoteViews, layout: Int) {
            if (layout != R.layout.widget_rate && layout != R.layout.widget_rate_large) return
            // El historial se lee con el contexto de la app; el color sigue la paleta.
            val rates = WidgetHistory.recentUsdRates(sparkContext ?: return)
            if (rates.size < 2) return
            val width = if (layout == R.layout.widget_rate_large) 640 else 400
            val height = if (layout == R.layout.widget_rate_large) 240 else 220
            val fill = (theme.text and 0x00FFFFFF) or 0x66000000
            val bmp = WidgetBitmaps.sparkline(
                rates,
                width,
                height,
                theme.text,
                fill,
                theme.text and 0x00FFFFFF,
            ) ?: return
            views.setImageViewBitmap(R.id.widget_sparkline, bmp)
        }

        private var sparkContext: Context? = null

        private fun updatedLine(context: Context, snap: WidgetSnapshot): String {
            Widgets.offlineMarker(snap)?.let { return it }
            val offline = OfflineRates.decode(snap.prefs.ratesSnapshotJson)
            val ms = offline?.loadedAtMs?.takeIf { it > 0 } ?: snap.prefs.lastFetchEpochMs
            val age = DataAge.describe(ms)?.let { "Actualizado $it" }
            return age ?: "Actualizado recientemente"
        }

        private fun bindRefresh(context: Context, views: RemoteViews, appWidgetId: Int) {
            val refreshIntent = Intent(context, RateWidgetProvider::class.java).apply { action = ACTION_REFRESH }
            views.setOnClickPendingIntent(
                R.id.widget_refresh,
                PendingIntent.getBroadcast(
                    context, appWidgetId + 1000, refreshIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        }
    }
}