package com.codeonyx.codivisas.widget

import android.content.Context
import com.codeonyx.codivisas.domain.ConverterWidgetLogic

/** Estado independiente por [appWidgetId]. */
object ConverterWidgetStore {
    private const val PREFS = "codivisas_converter_widgets"

    private const val KEY_AMOUNT = "amount"
    private const val KEY_DIRECTION = "direction"
    private const val KEY_SOURCE = "source"
    private const val KEY_PRESET_IDX = "preset_idx"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun keys(id: Int) = id.toString()

    fun read(context: Context, appWidgetId: Int): ConverterWidgetLogic.WidgetState {
        val p = prefs(context).getString(keys(appWidgetId), null) ?: return ConverterWidgetLogic.WidgetState()
        return runCatching {
            val parts = p.split("|")
            ConverterWidgetLogic.WidgetState(
                amount = parts.getOrNull(0)?.toDoubleOrNull() ?: 20.0,
                direction = parts.getOrNull(1)?.let { ConverterWidgetLogic.Direction.valueOf(it) }
                    ?: ConverterWidgetLogic.Direction.USD_TO_BS,
                rateSource = parts.getOrNull(2)?.let { ConverterWidgetLogic.RateSource.valueOf(it) }
                    ?: ConverterWidgetLogic.RateSource.BCV,
                presetIndex = parts.getOrNull(3)?.toIntOrNull() ?: 3
            )
        }.getOrDefault(ConverterWidgetLogic.WidgetState())
    }

    fun write(context: Context, appWidgetId: Int, state: ConverterWidgetLogic.WidgetState) {
        val serialized = listOf(
            state.amount.toString(),
            state.direction.name,
            state.rateSource.name,
            state.presetIndex.toString()
        ).joinToString("|")
        prefs(context).edit().putString(keys(appWidgetId), serialized).apply()
    }

    fun clear(context: Context, appWidgetId: Int) {
        prefs(context).edit().remove(keys(appWidgetId)).apply()
    }
}