package com.codeonyx.codivisas.domain

import com.codeonyx.codivisas.data.model.VenezuelanBanks
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Comisión de Pago Móvil de un banco.
 * Por defecto: 14 Bs fijos si el monto es menor a 4.667 Bs, y 0,3 % si es mayor o igual.
 * Cada banco puede cambiar esos tres valores.
 */
@Serializable
data class PagoMovilBankFee(
    val id: String,
    val name: String,
    val bankCode: String = "",
    val fixedFee: String = DEFAULT_FIXED,
    val threshold: String = DEFAULT_THRESHOLD,
    val percent: String = DEFAULT_PERCENT
) {
    fun fixedAmount(): BigDecimal = MoneyMath.of(fixedFee).max(BigDecimal.ZERO)
    fun thresholdAmount(): BigDecimal = MoneyMath.of(threshold).max(BigDecimal.ZERO)
    fun percentValue(): BigDecimal = MoneyMath.of(percent).max(BigDecimal.ZERO)

    companion object {
        const val DEFAULT_FIXED = "14"
        const val DEFAULT_THRESHOLD = "4667"
        const val DEFAULT_PERCENT = "0.3"
    }
}

data class PagoMovilQuote(
    val sendAmount: BigDecimal,
    val fee: BigDecimal,
    val totalDebit: BigDecimal,
    val arrives: BigDecimal,
    val usedFixed: Boolean
)

object PagoMovilFee {
    val DEFAULT_BANKS: List<PagoMovilBankFee> = VenezuelanBanks.ALL.map { bank ->
        PagoMovilBankFee(id = bank.code, name = bank.name, bankCode = bank.code)
    }

    fun feeFor(amount: BigDecimal, rule: PagoMovilBankFee): Pair<BigDecimal, Boolean> {
        if (amount <= BigDecimal.ZERO) return BigDecimal.ZERO to true
        return if (amount < rule.thresholdAmount()) {
            rule.fixedAmount() to true
        } else {
            MoneyMath.percentOf(amount, rule.percentValue()) to false
        }
    }

    /** El usuario envía [amount]: comisión y total debitado. El destinatario recibe [amount]. */
    fun quoteSend(amount: BigDecimal, rule: PagoMovilBankFee): PagoMovilQuote {
        val send = amount.max(BigDecimal.ZERO)
        val (fee, fixed) = feeFor(send, rule)
        return PagoMovilQuote(send, fee, send.add(fee), send, fixed)
    }

    /**
     * Cuánto enviar para que lleguen [arrives].
     * La comisión se cobra aparte, así que el envío es [arrives] y el total es envío + comisión.
     */
    fun quoteArrive(arrives: BigDecimal, rule: PagoMovilBankFee): PagoMovilQuote =
        quoteSend(arrives, rule)

    fun shareText(
        bankName: String,
        quote: PagoMovilQuote,
        inverse: Boolean,
        precision: PrecisionMode
    ): String = buildString {
        appendLine("Pago Móvil · $bankName")
        if (inverse) {
            appendLine("Para que lleguen: ${MoneyMath.formatAmount(quote.arrives, precision)} Bs.")
            appendLine("Debes enviar: ${MoneyMath.formatAmount(quote.sendAmount, precision)} Bs.")
        } else {
            appendLine("Monto a enviar: ${MoneyMath.formatAmount(quote.sendAmount, precision)} Bs.")
            appendLine("Llega: ${MoneyMath.formatAmount(quote.arrives, precision)} Bs.")
        }
        appendLine("Comisión: ${MoneyMath.formatAmount(quote.fee, precision)} Bs.")
        append("Total a debitar: ${MoneyMath.formatAmount(quote.totalDebit, precision)} Bs.")
    }

    fun sanitize(rule: PagoMovilBankFee): PagoMovilBankFee {
        fun clean(raw: String, fallback: String): String {
            val n = VeNumber.parseDecimal(raw)
            return if (n < BigDecimal.ZERO) fallback else n.stripTrailingZeros().toPlainString()
        }
        return rule.copy(
            name = rule.name.trim().ifBlank { "Banco" }.take(40),
            fixedFee = clean(rule.fixedFee, PagoMovilBankFee.DEFAULT_FIXED),
            threshold = clean(rule.threshold, PagoMovilBankFee.DEFAULT_THRESHOLD),
            percent = clean(rule.percent, PagoMovilBankFee.DEFAULT_PERCENT)
        )
    }

    fun displayFixed(rule: PagoMovilBankFee): String =
        MoneyMath.formatAmount(rule.fixedAmount().setScale(2, RoundingMode.HALF_UP), PrecisionMode.TWO_DECIMALS)

    fun displayPercent(rule: PagoMovilBankFee): String =
        MoneyMath.formatVeCompact(rule.percentValue())

    fun displayThreshold(rule: PagoMovilBankFee): String =
        MoneyMath.formatVeCompact(rule.thresholdAmount())

    /** Texto editable en formato venezolano (coma decimal, sin separador de miles). */
    fun toEditorInput(raw: String): String {
        val n = VeNumber.parseDecimal(raw).max(BigDecimal.ZERO).stripTrailingZeros()
        val plain = if (n.scale() < 0) n.setScale(0).toPlainString() else n.toPlainString()
        return plain.replace('.', ',')
    }
}
