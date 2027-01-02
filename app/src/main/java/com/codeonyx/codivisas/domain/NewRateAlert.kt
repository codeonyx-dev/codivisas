package com.codeonyx.codivisas.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/** Publicación BCV con fecha valor futura (la tasa del próximo día hábil). */
data class UpcomingBcvRate(
    val valueDate: LocalDate,
    val usd: BigDecimal?,
    val eur: BigDecimal?
)

data class NewRateNotice(
    val currency: String,
    val valueDate: LocalDate,
    val rate: BigDecimal,
    val previous: BigDecimal?,
    val changePercent: BigDecimal?
) {
    val title: String
        get() = if (currency == "EUR") "Nuevo euro BCV" else "Nueva tasa BCV"

    /** "Nueva tasa BCV desde lun 04/01: 950,77 Bs (+0,4 %)" */
    val body: String
        get() {
            val label = if (currency == "EUR") "Nuevo euro BCV" else "Nueva tasa BCV"
            val pct = changePercent?.let { p ->
                val sign = if (p > BigDecimal.ZERO) "+" else ""
                " ($sign${MoneyMath.formatAmount(p, PrecisionMode.TWO_DECIMALS)} %)"
            }.orEmpty()
            return "$label desde ${BcvCalendar.formatShort(valueDate)}: ${MoneyMath.formatRate(rate, PrecisionMode.TWO_DECIMALS)} Bs$pct"
        }
}

data class NewRateAlertDecision(
    val notices: List<NewRateNotice>,
    val notifiedUsdDate: String?,
    val notifiedEurDate: String?
)

/**
 * Avisa una sola vez por fecha valor cuando el BCV publica la tasa del próximo día hábil.
 * No reutiliza el aviso de "subió/bajó": esa tasa todavía no está vigente.
 */
object NewRateAlert {
    fun decide(
        upcoming: UpcomingBcvRate?,
        currentUsd: BigDecimal?,
        currentEur: BigDecimal?,
        lastNotifiedUsdDate: String?,
        lastNotifiedEurDate: String?,
        notifyUsd: Boolean,
        notifyEur: Boolean
    ): NewRateAlertDecision {
        if (upcoming == null) {
            return NewRateAlertDecision(emptyList(), lastNotifiedUsdDate, lastNotifiedEurDate)
        }
        val dateKey = upcoming.valueDate.toString()
        val notices = mutableListOf<NewRateNotice>()
        var usdDate = lastNotifiedUsdDate
        var eurDate = lastNotifiedEurDate

        val usd = upcoming.usd?.takeIf { it > BigDecimal.ZERO }
        if (notifyUsd && usd != null && lastNotifiedUsdDate != dateKey) {
            notices += notice("USD", upcoming.valueDate, usd, currentUsd)
            usdDate = dateKey
        }
        val eur = upcoming.eur?.takeIf { it > BigDecimal.ZERO }
        if (notifyEur && eur != null && lastNotifiedEurDate != dateKey) {
            notices += notice("EUR", upcoming.valueDate, eur, currentEur)
            eurDate = dateKey
        }
        return NewRateAlertDecision(notices, usdDate, eurDate)
    }

    fun upcomingFrom(
        nextDate: String?,
        nextUsd: Double?,
        nextEur: Double?,
        today: LocalDate
    ): UpcomingBcvRate? {
        val date = BcvCalendar.valueDate(nextDate) ?: return null
        if (!date.isAfter(today)) return null
        val usd = nextUsd?.takeIf { it > 0 }?.let(MoneyMath::of)
        val eur = nextEur?.takeIf { it > 0 }?.let(MoneyMath::of)
        if (usd == null && eur == null) return null
        return UpcomingBcvRate(date, usd, eur)
    }

    private fun notice(
        currency: String,
        date: LocalDate,
        rate: BigDecimal,
        previous: BigDecimal?
    ): NewRateNotice {
        val prev = previous?.takeIf { it > BigDecimal.ZERO }
        val pct = if (prev != null) {
            rate.subtract(prev).multiply(BigDecimal("100"), MoneyMath.MC)
                .divide(prev, 4, RoundingMode.HALF_UP)
        } else null
        return NewRateNotice(currency, date, rate, prev, pct)
    }
}
