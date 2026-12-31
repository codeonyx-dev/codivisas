package com.codeonyx.codivisas.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.Toast
import com.codeonyx.codivisas.R
import com.codeonyx.codivisas.data.local.PreferencesRepository
import com.codeonyx.codivisas.domain.ConverterWidgetLogic
import com.codeonyx.codivisas.domain.FxCalculator
import com.codeonyx.codivisas.domain.OfflineRates
import com.codeonyx.codivisas.worker.WorkScheduler

class ConverterWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        WorkScheduler.onWidgetAdded(context)
    }

    override fun onDisabled(context: Context) {
        WorkScheduler.onWidgetRemoved(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { ConverterWidgetStore.clear(context, it) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle
    ) {
        val pendingResult = goAsync()
        Widgets.runAsync(pendingResult) {
            val snapshot = Widgets.loadSnapshot(context)
            updateWidget(context, appWidgetManager, appWidgetId, snapshot)
        }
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

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_CMD -> {
                val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
                val cmd = intent.getStringExtra(EXTRA_CMD) ?: return
                val pendingResult = goAsync()
                Widgets.runAsync(pendingResult) {
                    handleCommand(context, widgetId, cmd, intent)
                }
                return
            }
            ACTION_COPY -> {
                val text = intent.getStringExtra(EXTRA_COPY_TEXT).orEmpty()
                if (text.isNotBlank()) {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("conversion", text))
                    Toast.makeText(context, R.string.toast_copied, Toast.LENGTH_SHORT).show()
                }
                return
            }
        }
        super.onReceive(context, intent)
    }

    private suspend fun handleCommand(context: Context, widgetId: Int, cmd: String, intent: Intent) {
        var state = ConverterWidgetStore.read(context, widgetId)
        val snapshot = Widgets.loadSnapshot(context)
        val rates = loadCachedRates(context, snapshot)

        state = normalizeRateSource(state, rates)

        state = when (cmd) {
            CMD_STEP_DOWN -> ConverterWidgetLogic.stepPreset(state, -1)
            CMD_STEP_UP -> ConverterWidgetLogic.stepPreset(state, 1)
            CMD_TOGGLE_DIR -> ConverterWidgetLogic.toggleDirection(state)
            CMD_SOURCE_BCV -> state.copy(rateSource = ConverterWidgetLogic.RateSource.BCV)
            CMD_SOURCE_P2P -> state.copy(rateSource = ConverterWidgetLogic.RateSource.P2P)
            CMD_PRESET -> {
                val preset = intent.getDoubleExtra(EXTRA_PRESET, 0.0)
                ConverterWidgetLogic.applyPreset(state, preset)
            }
            else -> state
        }
        ConverterWidgetStore.write(context, widgetId, state)

        val manager = AppWidgetManager.getInstance(context)
        ConverterWidgetProvider.updateWidget(context, manager, widgetId, snapshot)
    }

    companion object {
        const val ACTION_CMD = "com.codeonyx.codivisas.widget.ACTION_CONVERTER_CMD"
        const val ACTION_COPY = "com.codeonyx.codivisas.widget.ACTION_CONVERTER_COPY"
        const val EXTRA_CMD = "cmd"
        const val EXTRA_PRESET = "preset"
        const val EXTRA_COPY_TEXT = "copy_text"

        private const val CMD_STEP_DOWN = "step_down"
        private const val CMD_STEP_UP = "step_up"
        private const val CMD_TOGGLE_DIR = "toggle_dir"
        private const val CMD_SOURCE_BCV = "source_bcv"
        private const val CMD_SOURCE_P2P = "source_p2p"
        private const val CMD_PRESET = "preset"

        private val chipIds = intArrayOf(
            R.id.widget_converter_chip_0,
            R.id.widget_converter_chip_1,
            R.id.widget_converter_chip_2,
            R.id.widget_converter_chip_3,
            R.id.widget_converter_chip_4,
            R.id.widget_converter_chip_5
        )

        suspend fun updateAllWidgets(context: Context, snapshot: WidgetSnapshot) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ConverterWidgetProvider::class.java))
            ids.forEach { updateWidget(context, manager, it, snapshot) }
        }

        suspend fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            snap: WidgetSnapshot
        ) {
            val rates = loadCachedRates(context, snap)
            var state = normalizeRateSource(ConverterWidgetStore.read(context, appWidgetId), rates)
            ConverterWidgetStore.write(context, appWidgetId, state)

            val conversion = ConverterWidgetLogic.convert(state, rates)
            val offline = Widgets.offlineMarker(snap)
            val rateLine = offline?.let { "${conversion.rateLine}\n$it" } ?: conversion.rateLine

            val expanded = isExpandedLayout(appWidgetManager, appWidgetId)
            val layout = if (expanded) R.layout.widget_converter_expanded else R.layout.widget_converter
            val views = RemoteViews(context.packageName, layout)

            Widgets.applyBrandAndAlert(views, R.id.widget_converter_root, snap)
            views.setTextViewText(R.id.widget_converter_summary, conversion.summaryLine)
            views.setTextViewText(R.id.widget_converter_rate, rateLine)

            attachCommonIntents(context, views, appWidgetId, state, conversion.copyText)

            if (expanded) {
                bindExpandedControls(context, views, appWidgetId, state, rates)
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun isExpandedLayout(manager: AppWidgetManager, appWidgetId: Int): Boolean {
            val options = manager.getAppWidgetOptions(appWidgetId)
            val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180)
            val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
            return w >= 280 && h >= 130
        }

        private fun attachCommonIntents(
            context: Context,
            views: RemoteViews,
            appWidgetId: Int,
            state: ConverterWidgetLogic.WidgetState,
            copyText: String
        ) {
            views.setOnClickPendingIntent(
                R.id.widget_converter_minus,
                cmdPending(context, appWidgetId, CMD_STEP_DOWN, 1)
            )
            views.setOnClickPendingIntent(
                R.id.widget_converter_plus,
                cmdPending(context, appWidgetId, CMD_STEP_UP, 2)
            )
            views.setOnClickPendingIntent(
                R.id.widget_converter_amount_btn,
                amountActivityPending(context, appWidgetId)
            )
            if (copyText.isNotBlank()) {
                views.setOnClickPendingIntent(
                    R.id.widget_converter_summary,
                    copyPending(context, appWidgetId, copyText)
                )
            }
        }

        private fun bindExpandedControls(
            context: Context,
            views: RemoteViews,
            appWidgetId: Int,
            state: ConverterWidgetLogic.WidgetState,
            rates: ConverterWidgetLogic.CachedRates
        ) {
            val presets = ConverterWidgetLogic.presets(state.direction)
            chipIds.forEachIndexed { index, viewId ->
                if (index < presets.size) {
                    val value = presets[index]
                    views.setViewVisibility(viewId, android.view.View.VISIBLE)
                    views.setTextViewText(viewId, chipLabel(state.direction, value))
                    views.setOnClickPendingIntent(
                        viewId,
                        presetPending(context, appWidgetId, value, 10 + index)
                    )
                    val selected = kotlin.math.abs(state.amount - value) < 0.01
                    views.setInt(
                        viewId,
                        "setBackgroundResource",
                        if (selected) R.drawable.widget_share_button_bg else R.drawable.widget_refresh_bg
                    )
                } else {
                    views.setViewVisibility(viewId, android.view.View.GONE)
                }
            }

            views.setTextViewText(
                R.id.widget_converter_toggle_dir,
                ConverterWidgetLogic.directionLabel(state.direction)
            )
            views.setOnClickPendingIntent(
                R.id.widget_converter_toggle_dir,
                cmdPending(context, appWidgetId, CMD_TOGGLE_DIR, 20)
            )

            val canPickSource = ConverterWidgetLogic.canToggleSource(rates)
            val bcvVisible = rates.bcvUsdPerUsd != null && rates.bcvUsdPerUsd > 0
            val p2pVisible = rates.p2pVesPerUsd != null && rates.p2pVesPerUsd > 0
            views.setViewVisibility(
                R.id.widget_converter_toggle_bcv,
                if (bcvVisible && canPickSource) android.view.View.VISIBLE else android.view.View.GONE
            )
            views.setViewVisibility(
                R.id.widget_converter_toggle_p2p,
                if (p2pVisible && canPickSource) android.view.View.VISIBLE else android.view.View.GONE
            )
            if (canPickSource) {
                views.setOnClickPendingIntent(
                    R.id.widget_converter_toggle_bcv,
                    cmdPending(context, appWidgetId, CMD_SOURCE_BCV, 30)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_converter_toggle_p2p,
                    cmdPending(context, appWidgetId, CMD_SOURCE_P2P, 31)
                )
                views.setInt(
                    R.id.widget_converter_toggle_bcv,
                    "setBackgroundResource",
                    if (state.rateSource == ConverterWidgetLogic.RateSource.BCV) {
                        R.drawable.widget_share_button_bg
                    } else {
                        R.drawable.widget_refresh_bg
                    }
                )
                views.setInt(
                    R.id.widget_converter_toggle_p2p,
                    "setBackgroundResource",
                    if (state.rateSource == ConverterWidgetLogic.RateSource.P2P) {
                        R.drawable.widget_share_button_bg
                    } else {
                        R.drawable.widget_refresh_bg
                    }
                )
            }
        }

        private fun chipLabel(direction: ConverterWidgetLogic.Direction, value: Double): String =
            when (direction) {
                ConverterWidgetLogic.Direction.USD_TO_BS -> FxCalculator.formatAmount(value)
                ConverterWidgetLogic.Direction.BS_TO_USD -> FxCalculator.formatAmount(value)
            }

        private fun normalizeRateSource(
            state: ConverterWidgetLogic.WidgetState,
            rates: ConverterWidgetLogic.CachedRates
        ): ConverterWidgetLogic.WidgetState {
            val hasBcv = rates.bcvUsdPerUsd != null && rates.bcvUsdPerUsd > 0
            val hasP2p = rates.p2pVesPerUsd != null && rates.p2pVesPerUsd > 0
            return when {
                state.rateSource == ConverterWidgetLogic.RateSource.BCV && !hasBcv && hasP2p ->
                    state.copy(rateSource = ConverterWidgetLogic.RateSource.P2P)
                state.rateSource == ConverterWidgetLogic.RateSource.P2P && !hasP2p && hasBcv ->
                    state.copy(rateSource = ConverterWidgetLogic.RateSource.BCV)
                else -> state
            }
        }

        private suspend fun loadCachedRates(context: Context, snap: WidgetSnapshot): ConverterWidgetLogic.CachedRates {
            val repo = PreferencesRepository(context)
            val cached = repo.decodeCachedRates(snap.prefs.lastKnownRatesJson)
            val offline = OfflineRates.decode(snap.prefs.ratesSnapshotJson)
            val bcv = cached["USD"]?.rateToVes ?: snap.prefs.lastKnownUsdRate
            val p2p = snap.prefs.lastKnownBinanceUsdtVes
                ?: offline?.usdtSell
                ?: offline?.usdtBuy
            val bcvMs = offline?.loadedAtMs?.takeIf { it > 0L } ?: snap.prefs.lastFetchEpochMs
            val p2pMs = offline?.usdtSellFetchedAtMs?.takeIf { it > 0L }
                ?: offline?.usdtBuyFetchedAtMs?.takeIf { it > 0L }
                ?: bcvMs
            return ConverterWidgetLogic.CachedRates(bcv, p2p, bcvMs, p2pMs)
        }

        private fun cmdPending(context: Context, widgetId: Int, cmd: String, offset: Int): PendingIntent {
            val intent = Intent(context, ConverterWidgetProvider::class.java).apply {
                action = ACTION_CMD
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                putExtra(EXTRA_CMD, cmd)
            }
            return PendingIntent.getBroadcast(
                context,
                widgetId * 20 + offset,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun presetPending(context: Context, widgetId: Int, preset: Double, offset: Int): PendingIntent {
            val intent = Intent(context, ConverterWidgetProvider::class.java).apply {
                action = ACTION_CMD
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                putExtra(EXTRA_CMD, CMD_PRESET)
                putExtra(EXTRA_PRESET, preset)
            }
            return PendingIntent.getBroadcast(
                context,
                widgetId * 20 + offset,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun copyPending(context: Context, widgetId: Int, text: String): PendingIntent {
            val intent = Intent(context, ConverterWidgetProvider::class.java).apply {
                action = ACTION_COPY
                putExtra(EXTRA_COPY_TEXT, text)
            }
            return PendingIntent.getBroadcast(
                context,
                widgetId * 20 + 99,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun amountActivityPending(context: Context, widgetId: Int): PendingIntent {
            val intent = Intent(context, ConverterAmountActivity::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                context,
                widgetId * 20 + 50,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}