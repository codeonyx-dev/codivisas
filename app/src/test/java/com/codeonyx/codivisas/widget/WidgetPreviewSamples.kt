package com.codeonyx.codivisas.widget

import android.content.Context
import android.widget.RemoteViews
import com.codeonyx.codivisas.R

/** Datos de muestra para vistas previas y capturas en pruebas. */
object WidgetPreviewSamples {

    fun decorate(context: Context, layoutId: Int): RemoteViews {
        val views = RemoteViews(context.packageName, layoutId)
        when (layoutId) {
            R.layout.widget_rate_small -> {
                views.setTextViewText(R.id.widget_currency_label, "Dólar BCV")
                views.setTextViewText(R.id.widget_variation_chip, "▲ +0,52%")
                views.setTextViewText(R.id.widget_rate_text, "950,77")
            }
            R.layout.widget_rate -> {
                views.setTextViewText(R.id.widget_currency_label, "Dólar BCV")
                views.setTextViewText(R.id.widget_rate_text, "950,77")
                views.setTextViewText(R.id.widget_rate_suffix, "Bs. por 1 USD")
                views.setTextViewText(R.id.widget_variation_chip, "▲ +0,52% hoy")
                views.setTextViewText(R.id.widget_updated_text, "Actualizado hace 12 min")
            }
            R.layout.widget_rate_large -> {
                views.setTextViewText(R.id.widget_currency_label, "Dólar BCV · Codivisas")
                views.setTextViewText(R.id.widget_rate_text, "950,77")
                views.setTextViewText(R.id.widget_rate_suffix, "Bs. por 1 USD")
                views.setTextViewText(R.id.widget_variation_chip, "▲ +0,52%")
                views.setTextViewText(R.id.widget_usdt_text, "1.115,45 Bs.")
                views.setTextViewText(R.id.widget_gap_text, "+17,32%")
                views.setTextViewText(R.id.widget_eur_text, "1.032,10 Bs.")
                views.setTextViewText(R.id.widget_updated_text, "Actualizado hace 12 min")
            }
            R.layout.widget_spread_small -> {
                views.setTextViewText(R.id.widget_spread_pct, "+17,32%")
                views.setTextViewText(R.id.widget_spread_compact_row, "BCV 950,77 · P2P 1.115,45")
            }
            R.layout.widget_spread -> {
                views.setTextViewText(R.id.widget_spread_bcv, "950,77")
                views.setTextViewText(R.id.widget_spread_p2p, "1.115,45")
                views.setTextViewText(R.id.widget_spread_pct, "+17,32%")
            }
            R.layout.widget_spread_large -> {
                views.setTextViewText(R.id.widget_spread_bcv, "950,77")
                views.setTextViewText(R.id.widget_spread_p2p, "1.115,45")
                views.setTextViewText(R.id.widget_spread_pct, "+17,32%")
                views.setTextViewText(R.id.widget_spread_diff_chip, "Diferencia 164,68 Bs.")
                views.setTextViewText(R.id.widget_spread_footer, "P2P: Binance P2P · Actualizado hace 12 min")
            }
        }
        return views
    }
}