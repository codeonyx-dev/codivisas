package com.codeonyx.codivisas.domain

/**
 * Entrada numérica en formato venezolano.
 *
 * Forma canónica del campo: sin separador de miles y con coma decimal (ej. "1234,56").
 * Acepta texto pegado como "Bs. 1.234,56", "1,234.56", "$ 50" o "1.500".
 *
 * Límite de entrada: [MAX_INTEGER_DIGITS] dígitos enteros y [MAX_DECIMALS] decimales.
 */
object VeNumber {
    const val MAX_INTEGER_DIGITS = 12
    const val MAX_DECIMALS = 4
    /** 999.999.999.999,9999 — máximo representable con el límite de entrada. */
    const val MAX_AMOUNT = 999_999_999_999.9999
    const val MAX_DESCRIPTION_CHARS = 80

    /** Convierte cualquier texto (tecleado o pegado) a la forma canónica del campo. */
    fun sanitize(
        raw: String,
        maxDecimals: Int = MAX_DECIMALS,
        maxIntegerDigits: Int = MAX_INTEGER_DIGITS
    ): String {
        var cleaned = raw.filter { it.isDigit() || it == ',' || it == '.' }
        // Punto tecleado después de una coma ya existente: se ignora.
        if (cleaned.contains(',') && cleaned.endsWith('.')) cleaned = cleaned.dropLast(1)
        if (cleaned.isEmpty()) return ""
        val decimalIndex = decimalSeparatorIndex(cleaned)
        val decimals = maxDecimals.coerceAtLeast(0)
        val ints = maxIntegerDigits.coerceAtLeast(1)
        return if (decimalIndex < 0) {
            cleaned.filter(Char::isDigit).trimLeadingZeros().take(ints)
        } else {
            val intPart = cleaned.substring(0, decimalIndex).filter(Char::isDigit).trimLeadingZeros().take(ints)
            val decPart = cleaned.substring(decimalIndex + 1).filter(Char::isDigit).take(decimals)
            (intPart.ifEmpty { "0" }) + "," + decPart
        }
    }

    /** Solo dígitos enteros, con tope de longitud (personas, cuotas, etc.). */
    fun sanitizeInteger(raw: String, maxDigits: Int = MAX_INTEGER_DIGITS): String {
        val head = raw.takeWhile { it != ',' && it != '.' }
        return head.filter(Char::isDigit).trimLeadingZerosAllowEmpty().take(maxDigits.coerceAtLeast(1))
    }

    /** Valor exacto del texto (canónico o pegado). Cero si no es válido. */
    fun parseDecimal(raw: String): java.math.BigDecimal {
        val canonical = sanitize(raw, maxDecimals = MAX_DECIMALS, maxIntegerDigits = MAX_INTEGER_DIGITS)
        if (canonical.isEmpty()) return java.math.BigDecimal.ZERO
        return canonical.replace(',', '.').toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO
    }

    /** Valor numérico del texto (canónico o pegado). Devuelve 0.0 si no es válido o se sale de rango. */
    fun parse(raw: String): Double = parseDecimal(raw).toDouble()

    /** Valor -> texto canónico editable (sin miles), ej. 1234.5 -> "1234,5". */
    fun toInput(value: Double): String {
        if (!value.isFinite() || value <= 0.0) return ""
        val clamped = value.coerceAtMost(MAX_AMOUNT)
        if (!clamped.isFinite() || clamped <= 0.0) return ""
        val text = java.math.BigDecimal.valueOf(clamped).stripTrailingZeros().toPlainString()
        return sanitize(text.replace('.', ','))
    }

    fun isPositiveRate(value: Double): Boolean = value.isFinite() && value > 0.0 && value <= MAX_AMOUNT

    fun clampAmount(value: Double): Double = when {
        !value.isFinite() -> 0.0
        value < 0.0 -> 0.0
        value > MAX_AMOUNT -> MAX_AMOUNT
        else -> value
    }

    fun clampSigned(value: Double): Double = when {
        !value.isFinite() -> 0.0
        value > MAX_AMOUNT -> MAX_AMOUNT
        value < -MAX_AMOUNT -> -MAX_AMOUNT
        else -> value
    }

    fun clampDescription(text: String, maxChars: Int = MAX_DESCRIPTION_CHARS): String =
        text.take(maxChars.coerceAtLeast(0))

    /**
     * Decide qué carácter es el decimal:
     *  - Si hay coma y punto, el último que aparece es el decimal.
     *  - Solo comas: la última es decimal (formato venezolano).
     *  - Solo puntos: varios = miles; uno seguido de exactamente 3 dígitos en un
     *    texto pegado ("1.500") = miles; en otro caso es decimal.
     */
    private fun decimalSeparatorIndex(text: String): Int {
        val lastComma = text.lastIndexOf(',')
        val lastDot = text.lastIndexOf('.')
        if (lastComma >= 0 && lastDot >= 0) return maxOf(lastComma, lastDot)
        if (lastComma >= 0) return lastComma
        if (lastDot < 0) return -1
        val dots = text.count { it == '.' }
        if (dots > 1) return -1
        val after = text.length - lastDot - 1
        val before = lastDot
        return if (after == 3 && before in 1..3) -1 else lastDot
    }

    private fun String.trimLeadingZeros(): String {
        val trimmed = trimStart('0')
        return if (trimmed.isEmpty() && isNotEmpty()) "0" else trimmed
    }

    private fun String.trimLeadingZerosAllowEmpty(): String {
        if (isEmpty()) return ""
        val trimmed = trimStart('0')
        return trimmed.ifEmpty { "0" }
    }
}
