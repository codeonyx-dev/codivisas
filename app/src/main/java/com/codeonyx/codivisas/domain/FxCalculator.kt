package com.codeonyx.codivisas.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object FxCalculator {
    /** Formato venezolano: miles con punto y decimales con coma (ej. 1.000,93). */
    private val veSymbols = DecimalFormatSymbols(Locale("es", "VE")).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }
    private val displayFormat = DecimalFormat("#,##0.00", veSymbols)

    fun round2(value: Double): Double = roundScale(value, 2)

    fun round4(value: Double): Double = roundScale(value, 4)

    fun format2(value: Double): String = displayFormat.format(round2(finiteOrZero(value)))

    fun formatAmount(value: Double): String = format2(value)

    /**
     * Número formateado que cabe en tarjetas y resúmenes.
     * Hasta 15 caracteres usa el formato habitual; si es más largo, notación compacta.
     */
    fun formatDisplay(value: Double, maxChars: Int = 16): String {
        val safe = finiteOrZero(value)
        val normal = format2(safe)
        if (normal.length <= maxChars) return normal
        val sign = if (safe < 0) "-" else ""
        val abs = kotlin.math.abs(safe)
        if (abs < 1000.0) return normal
        val exp = kotlin.math.floor(kotlin.math.log10(abs)).toInt().coerceAtLeast(0)
        val mantissa = abs / Math.pow(10.0, exp.toDouble())
        return "$sign${format2(mantissa)}e$exp"
    }

    fun finiteOrZero(value: Double): Double = if (value.isFinite()) value else 0.0

    fun safeAdd(a: Double, b: Double): Double {
        val sum = finiteOrZero(a) + finiteOrZero(b)
        return when {
            sum.isFinite() -> sum
            a >= 0.0 && b >= 0.0 -> Double.MAX_VALUE
            else -> -Double.MAX_VALUE
        }
    }

    fun safeMul(a: Double, b: Double): Double {
        val left = finiteOrZero(a)
        val right = finiteOrZero(b)
        val product = left * right
        return when {
            product.isFinite() -> product
            (left >= 0.0) == (right >= 0.0) -> Double.MAX_VALUE
            else -> -Double.MAX_VALUE
        }
    }

    private fun roundScale(value: Double, scale: Int): Double {
        if (!value.isFinite()) return 0.0
        return try {
            BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP).toDouble()
        } catch (_: NumberFormatException) {
            0.0
        }
    }

    fun convert(
        amount: Double,
        fromRateToVes: Double,
        toRateToVes: Double
    ): Double {
        if (fromRateToVes <= 0.0 || toRateToVes <= 0.0) return 0.0
        if (!amount.isFinite()) return 0.0
        return MoneyMath.convert(MoneyMath.of(amount), MoneyMath.of(fromRateToVes), MoneyMath.of(toRateToVes)).toDouble()
    }

    fun convertExact(amount: java.math.BigDecimal, fromRateToVes: java.math.BigDecimal, toRateToVes: java.math.BigDecimal) =
        MoneyMath.convert(amount, fromRateToVes, toRateToVes)

    /** Convierte un monto a USD usando tasas BCV y/o internacionales. */
    fun toUsd(
        amount: Double,
        currency: String,
        bcvRates: Map<String, com.codeonyx.codivisas.data.model.CurrencyRate>,
        worldRatesUsd: Map<String, Double> = emptyMap()
    ): Double {
        if (amount <= 0.0) return 0.0
        if (currency == "USD") return round2(amount)
        if (currency == "VES") {
            val usd = bcvRates["USD"]?.rateToVes ?: return 0.0
            if (usd <= 0.0) return 0.0
            return round2(amount / usd)
        }
        bcvRates[currency]?.rateToVes?.let { from ->
            val usd = bcvRates["USD"]?.rateToVes ?: return 0.0
            if (usd <= 0.0) return 0.0
            return round2(amount * from / usd)
        }
        worldRatesUsd[currency]?.takeIf { it > 0 }?.let { usdToCurrency ->
            return round2(amount / usdToCurrency)
        }
        return 0.0
    }

    /** Convierte USD a otra moneda. */
    fun fromUsd(
        amountUsd: Double,
        currency: String,
        bcvRates: Map<String, com.codeonyx.codivisas.data.model.CurrencyRate>,
        worldRatesUsd: Map<String, Double> = emptyMap()
    ): Double {
        if (amountUsd <= 0.0) return 0.0
        if (currency == "USD") return round2(amountUsd)
        if (currency == "VES") {
            val usd = bcvRates["USD"]?.rateToVes ?: return 0.0
            return round2(amountUsd * usd)
        }
        bcvRates[currency]?.rateToVes?.let { toRate ->
            val usd = bcvRates["USD"]?.rateToVes ?: return 0.0
            if (usd <= 0.0 || toRate <= 0.0) return 0.0
            return round2(amountUsd * usd / toRate)
        }
        worldRatesUsd[currency]?.takeIf { it > 0 }?.let { usdToCurrency ->
            return round2(amountUsd * usdToCurrency)
        }
        return 0.0
    }

    fun formatRateLine(currency: String, rate: Double): String =
        "1 $currency = ${format2(rate)} VES"

    fun currencyLabel(code: String): String = when (code) {
        "USD" -> "Dólar"
        "USDT" -> "USDT Binance P2P"
        "EUR" -> "Euro"
        "CNY" -> "Yuan chino"
        "TRY" -> "Lira turca"
        "RUB" -> "Rublo"
        "VES" -> "Bolívar"
        "COP" -> "Peso colombiano"
        "MXN" -> "Peso mexicano"
        "BRL" -> "Real"
        "ARS" -> "Peso argentino"
        "PEN" -> "Sol"
        "CLP" -> "Peso chileno"
        "DOP" -> "Peso dominicano"
        "GBP" -> "Libra"
        "CAD" -> "Dólar canadiense"
        else -> code
    }

    fun currencySymbol(code: String): String = when (code) {
        "USD" -> "$"
        "USDT" -> "USDT"
        "EUR" -> "€"
        "CNY" -> "¥"
        "TRY" -> "₺"
        "RUB" -> "₽"
        "VES" -> "Bs."
        "COP" -> "$"
        "MXN" -> "$"
        "BRL" -> "R$"
        "ARS" -> "$"
        "PEN" -> "S/"
        "CLP" -> "$"
        "DOP" -> "RD$"
        "GBP" -> "£"
        "CAD" -> "C$"
        else -> code
    }

    fun formatUpdatedAt(isoOrDate: String?): String {
        if (isoOrDate.isNullOrBlank()) return "—"
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd"
        )
        for (pattern in patterns) {
            runCatching {
                val parser = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val date = parser.parse(isoOrDate) ?: return@runCatching
                val formatter = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                return formatter.format(date)
            }
        }
        return isoOrDate
    }
}
