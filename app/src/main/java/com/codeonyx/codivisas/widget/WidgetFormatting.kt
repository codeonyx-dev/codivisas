package com.codeonyx.codivisas.widget

import android.content.Context
import com.codeonyx.codivisas.R
import com.codeonyx.codivisas.domain.FxCalculator
import com.codeonyx.codivisas.domain.MarketMath
import kotlin.math.abs

object WidgetFormatting {

    fun variationChipShort(pct: Double?): String = when {
        pct == null -> "• Sin cambios"
        abs(pct) < 0.01 -> "• Sin cambios"
        else -> {
            val sign = if (pct > 0) "+" else ""
            "${MarketMath.trendArrow(pct)} $sign${FxCalculator.format2(pct)}%"
        }
    }

    fun variationChipLong(pct: Double?): String = when {
        pct == null -> "• Sin cambios"
        abs(pct) < 0.01 -> "• Sin cambios"
        else -> {
            val sign = if (pct > 0) "+" else ""
            "${MarketMath.trendArrow(pct)} $sign${FxCalculator.format2(pct)}% hoy"
        }
    }

    fun trendColor(context: Context, pct: Double?): Int = when {
        pct == null -> context.getColor(R.color.widget_rate_text_mut)
        abs(pct) < 0.01 -> context.getColor(R.color.widget_rate_text)
        pct > 0 -> context.getColor(R.color.widget_positive)
        else -> context.getColor(R.color.widget_negative)
    }

    fun spreadColor(context: Context, pct: Double?): Int = when {
        pct == null -> context.getColor(R.color.widget_spread_text)
        pct >= 0 -> context.getColor(R.color.widget_positive)
        else -> context.getColor(R.color.widget_negative)
    }
}