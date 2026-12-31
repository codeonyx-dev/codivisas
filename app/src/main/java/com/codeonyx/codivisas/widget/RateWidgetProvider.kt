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
import com.codeonyx.codivisas.domain.MarketMath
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
            Widgets.applyBrandAndAlert(views, R.id.widget_root, snap)

            val label = if (snap.currency == "USD") "Dólar BCV" else "${FxCalculator.currencyLabel(snap.currency)} BCV"
            if (layout != R.layout.widget_rate_large) {
                views.setTextViewText(R.id.widget_currency_label, label)
            } else {
                views.setTextViewText(R.id.widget_currency_label, label)
            }

            views.setTextViewText(R.id.widget_rate_text, snap.rate?.let { FxCalculator.format2(it) } ?: "—")

            val pct = snap.dayChangePct
            val trend = "${MarketMath.trendArrow(pct)} " + (pct?.let {
                (if (it > 0) "+" else "") + FxCalculator.format2(it) + "%"
            } ?: "sin cambio") + if (tier == WidgetTier.SMALL) "" else " vs ayer"
            if (layout != R.layout.widget_rate_small) {
                views.setTextViewText(R.id.widget_trend_text, trend)
                val trendColor = when {
                    pct == null -> context.getColor(R.color.widget_accent)
                    pct >= 0 -> context.getColor(R.color.positive_green)
                    else -> context.getColor(R.color.negative_red)
                }
                views.setTextColor(R.id.widget_trend_text, trendColor)
            }

            val updatedLine = updatedLine(context, snap)

            when (tier) {
                WidgetTier.SMALL -> Unit
                WidgetTier.MEDIUM -> {
                    views.setTextViewText(
                        R.id.widget_rate_suffix,
                        if (snap.rate != null) "Bs. por 1 ${snap.currency}" else "Sin datos en caché"
                    )
                    views.setTextViewText(R.id.widget_updated_text, updatedLine)
                    bindRefresh(context, views, appWidgetId)
                }
                WidgetTier.LARGE -> {
                    views.setTextViewText(
                        R.id.widget_rate_suffix,
                        if (snap.rate != null) "Bs. por 1 ${snap.currency}" else "Sin datos en caché"
                    )
                    views.setTextViewText(R.id.widget_updated_text, updatedLine)
                    bindRefresh(context, views, appWidgetId)
                    val usdt = snap.prefs.lastKnownBinanceUsdtVes
                    val usd = snap.prefs.lastKnownUsdRate ?: snap.rate
                    views.setTextViewText(
                        R.id.widget_usdt_text,
                        "USDT P2P ${usdt?.let { FxCalculator.format2(it) } ?: "—"} Bs."
                    )
                    val gap = if (usdt != null && usd != null && usd > 0) {
                        FxCalculator.round2((usdt - usd) / usd * 100)
                    } else null
                    views.setTextViewText(
                        R.id.widget_gap_text,
                        "Brecha ${gap?.let { (if (it > 0) "+" else "") + FxCalculator.format2(it) + "%" } ?: "—"}"
                    )
                    val eur = PreferencesRepository(context)
                        .decodeCachedRates(snap.prefs.lastKnownRatesJson)["EUR"]?.rateToVes
                    views.setTextViewText(
                        R.id.widget_eur_text,
                        "EUR BCV ${eur?.let { FxCalculator.format2(it) } ?: "—"} Bs."
                    )
                }
            }

            views.setOnClickPendingIntent(R.id.widget_root, Widgets.openAppPending(context, appWidgetId))
            return views
        }

        private fun updatedLine(context: Context, snap: WidgetSnapshot): String {
            Widgets.offlineMarker(snap)?.let { return it }
            val offline = OfflineRates.decode(snap.prefs.ratesSnapshotJson)
            val ms = offline?.loadedAtMs?.takeIf { it > 0 } ?: snap.prefs.lastFetchEpochMs
            val age = DataAge.describe(ms)?.let { "Actualizado $it" }
            return age ?: "Actualizado: ${FxCalculator.formatUpdatedAt(snap.prefs.lastKnownUpdatedAt)}"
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