package com.codeonyx.codivisas.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import com.codeonyx.codivisas.R
import com.codeonyx.codivisas.domain.DataAge
import com.codeonyx.codivisas.domain.FxCalculator
import com.codeonyx.codivisas.domain.MarketRateSource
import com.codeonyx.codivisas.domain.OfflineRates
import com.codeonyx.codivisas.worker.WorkScheduler

class SpreadWidgetProvider : AppWidgetProvider() {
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
            appWidgetIds.forEach { updateWidget(context, appWidgetManager, it, snapshot) }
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
        fun updateAllWidgets(context: Context, snapshot: WidgetSnapshot) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, SpreadWidgetProvider::class.java))
            ids.forEach { updateWidget(context, manager, it, snapshot) }
        }

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            snap: WidgetSnapshot
        ) {
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            val views = WidgetResponsive.spreadRemoteViews(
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
            val prefs = snap.prefs
            val bcv = snap.bcvUsd ?: prefs.lastKnownUsdRate ?: snap.rate.takeIf { snap.currency == "USD" }
            val p2p = prefs.lastKnownBinanceUsdtVes
            val spreadPct = if (bcv != null && p2p != null && bcv > 0) {
                FxCalculator.round2((p2p - bcv) / bcv * 100.0)
            } else null
            val pctText = spreadPct?.let {
                val sign = if (it > 0) "+" else ""
                "$sign${FxCalculator.format2(it)}%"
            } ?: "—"

            val views = RemoteViews(context.packageName, layout)
            val theme = WidgetTheme.colors(context, snap.prefs)
            Widgets.applyBrandAndAlert(context, views, R.id.widget_spread_root, snap)
            val explanation = if (bcv != null && p2p != null && bcv > 0 && p2p > 0) {
                com.codeonyx.codivisas.domain.PriceTools.gapExplanation(
                    com.codeonyx.codivisas.domain.MoneyMath.of(bcv),
                    com.codeonyx.codivisas.domain.MoneyMath.of(p2p),
                    "BCV",
                    "USDT"
                )
            } else null

            when (tier) {
                WidgetTier.SMALL -> {
                    views.setTextViewText(R.id.widget_spread_pct, pctText)
                    views.setTextViewText(
                        R.id.widget_spread_compact_row,
                        explanation ?: "BCV ${bcv?.let { FxCalculator.format2(it) } ?: "—"} · P2P ${p2p?.let { FxCalculator.format2(it) } ?: "—"}"
                    )
                }
                WidgetTier.MEDIUM -> {
                    views.setTextViewText(R.id.widget_spread_bcv, bcv?.let { FxCalculator.format2(it) } ?: "—")
                    views.setTextViewText(R.id.widget_spread_p2p, p2p?.let { FxCalculator.format2(it) } ?: "—")
                    views.setTextViewText(R.id.widget_spread_pct, pctText)
                    explanation?.let { views.setTextViewText(R.id.widget_spread_title, it) }
                }
                WidgetTier.LARGE -> {
                    views.setTextViewText(R.id.widget_spread_pct, pctText)
                }
            }

            if (tier == WidgetTier.LARGE) {
                views.setTextViewText(
                    R.id.widget_spread_bcv,
                    "BCV ${bcv?.let { FxCalculator.format2(it) } ?: "—"}"
                )
                views.setTextViewText(
                    R.id.widget_spread_p2p,
                    "P2P ${p2p?.let { FxCalculator.format2(it) } ?: "—"}"
                )
                if (bcv != null && p2p != null && bcv > 0 && p2p > 0) {
                    WidgetBitmaps.spreadComparisonBar(
                        bcv,
                        p2p,
                        720,
                        56,
                        theme.muted,
                        theme.text,
                        theme.positive,
                    )?.let { views.setImageViewBitmap(R.id.widget_spread_bar, it) }
                }
                val diffBs = if (bcv != null && p2p != null) FxCalculator.round2(p2p - bcv) else null
                views.setTextViewText(
                    R.id.widget_spread_diff_chip,
                    diffBs?.let { "Diferencia ${FxCalculator.format2(it)} Bs." } ?: "Diferencia — Bs."
                )
                val source = p2pSourceLabel(snap)
                views.setTextViewText(
                    R.id.widget_spread_footer,
                    listOfNotNull(explanation, "P2P: $source · ${updatedLine(snap)}").joinToString("\n")
                )
            }

            val gapColor = when {
                spreadPct == null -> theme.text
                spreadPct >= 0 -> theme.positive
                else -> theme.negative
            }
            views.setTextColor(R.id.widget_spread_pct, gapColor)

            views.setOnClickPendingIntent(
                R.id.widget_spread_root,
                Widgets.openAppPending(context, 3000 + appWidgetId)
            )
            return views
        }

        private fun p2pSourceLabel(snap: WidgetSnapshot): String {
            val offline = OfflineRates.decode(snap.prefs.ratesSnapshotJson)
            val source = MarketRateSource.fromName(offline?.usdtSellSource)
            return source?.label ?: MarketRateSource.BINANCE_P2P.label
        }

        private fun updatedLine(snap: WidgetSnapshot): String {
            Widgets.offlineMarker(snap)?.let { return it }
            val offline = OfflineRates.decode(snap.prefs.ratesSnapshotJson)
            val ms = offline?.usdtSellFetchedAtMs?.takeIf { it > 0 }
                ?: offline?.loadedAtMs?.takeIf { it > 0 }
                ?: snap.prefs.lastFetchEpochMs
            return DataAge.describe(ms)?.let { "Actualizado $it" } ?: "Actualizado recientemente"
        }
    }
}