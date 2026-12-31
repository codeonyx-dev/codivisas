package com.codeonyx.codivisas.widget

import android.appwidget.AppWidgetManager
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import com.codeonyx.codivisas.R

/** Cortes de tamaño para widgets (dp aproximados en opciones del host). */
enum class WidgetTier { SMALL, MEDIUM, LARGE }

object WidgetResponsive {

    fun tier(minWidthDp: Int, minHeightDp: Int): WidgetTier = when {
        minWidthDp < 150 || minHeightDp < 72 -> WidgetTier.SMALL
        minWidthDp >= 280 && minHeightDp >= 150 -> WidgetTier.LARGE
        else -> WidgetTier.MEDIUM
    }

    fun tierFromOptions(options: Bundle?): WidgetTier {
        val w = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 220) ?: 220
        val h = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 120) ?: 120
        return tier(w, h)
    }

    fun rateLayout(tier: WidgetTier): Int = when (tier) {
        WidgetTier.SMALL -> R.layout.widget_rate_small
        WidgetTier.MEDIUM -> R.layout.widget_rate
        WidgetTier.LARGE -> R.layout.widget_rate_large
    }

    fun spreadLayout(tier: WidgetTier): Int = when (tier) {
        WidgetTier.SMALL -> R.layout.widget_spread_small
        WidgetTier.MEDIUM -> R.layout.widget_spread
        WidgetTier.LARGE -> R.layout.widget_spread_large
    }

    fun rateRemoteViews(
        build: (layoutId: Int, tier: WidgetTier) -> RemoteViews,
        options: Bundle?
    ): RemoteViews {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return RemoteViews(
                mapOf(
                    SizeF(120f, 48f) to build(R.layout.widget_rate_small, WidgetTier.SMALL),
                    SizeF(250f, 120f) to build(R.layout.widget_rate, WidgetTier.MEDIUM),
                    SizeF(330f, 200f) to build(R.layout.widget_rate_large, WidgetTier.LARGE),
                )
            )
        }
        val t = tierFromOptions(options)
        return build(rateLayout(t), t)
    }

    fun spreadRemoteViews(
        build: (layoutId: Int, tier: WidgetTier) -> RemoteViews,
        options: Bundle?
    ): RemoteViews {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return RemoteViews(
                mapOf(
                    SizeF(130f, 60f) to build(R.layout.widget_spread_small, WidgetTier.SMALL),
                    SizeF(270f, 110f) to build(R.layout.widget_spread, WidgetTier.MEDIUM),
                    SizeF(320f, 170f) to build(R.layout.widget_spread_large, WidgetTier.LARGE),
                )
            )
        }
        val t = tierFromOptions(options)
        return build(spreadLayout(t), t)
    }
}