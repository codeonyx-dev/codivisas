package com.codeonyx.codivisas.widget

import android.content.Context
import com.codeonyx.codivisas.data.local.HistoryDiskCache
import com.codeonyx.codivisas.data.model.BcvRateResponse
import kotlinx.coroutines.runBlocking

object WidgetHistory {

    fun recentUsdRates(context: Context, maxPoints: Int = 14): List<Double> = runBlocking {
        HistoryDiskCache(java.io.File(context.filesDir, "bcv_history.json"))
            .read()
            .let { rows ->
                com.codeonyx.codivisas.domain.BcvCalendar.publishedOnOrBefore(
                    rows,
                    com.codeonyx.codivisas.domain.BcvCalendar.today()
                )
            }
            .mapNotNull { it.usdOrNull() }
            .takeLast(maxPoints)
    }

    private fun BcvRateResponse.usdOrNull(): Double? =
        USD?.takeIf { it > 0 }
}