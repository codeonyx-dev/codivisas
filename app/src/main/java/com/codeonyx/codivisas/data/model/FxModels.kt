package com.codeonyx.codivisas.data.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable(with = BcvRateResponseSerializer::class)
data class BcvRateResponse(
    val USD: Double? = null,
    val EUR: Double? = null,
    val CNY: Double? = null,
    val TRY: Double? = null,
    val RUB: Double? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("effective_date") val effectiveDate: String? = null,
    val date: String? = null,
    val source: String? = null,
    val usdExact: String? = null,
    val eurExact: String? = null,
    val cnyExact: String? = null,
    val tryExact: String? = null,
    val rubExact: String? = null
) {
    fun exactOf(code: String): String? = when (code) {
        "USD" -> usdExact
        "EUR" -> eurExact
        "CNY" -> cnyExact
        "TRY" -> tryExact
        "RUB" -> rubExact
        else -> null
    }
}

/** Conserva el texto del número JSON para no perder decimales publicados por el BCV. */
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
object BcvRateResponseSerializer : KSerializer<BcvRateResponse> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("BcvRateResponse")

    override fun deserialize(decoder: Decoder): BcvRateResponse {
        val obj = (decoder as JsonDecoder).decodeJsonElement().jsonObject
        fun decimal(key: String): Pair<Double?, String?> {
            val el = obj[key] ?: return null to null
            if (el is JsonNull) return null to null
            val text = el.jsonPrimitive.contentOrNull ?: return null to null
            return text.toDoubleOrNull() to text
        }
        val usd = decimal("USD")
        val eur = decimal("EUR")
        val cny = decimal("CNY")
        val tryRate = decimal("TRY")
        val rub = decimal("RUB")
        fun str(key: String) = obj[key]?.jsonPrimitive?.contentOrNull
        return BcvRateResponse(
            USD = usd.first, EUR = eur.first, CNY = cny.first, TRY = tryRate.first, RUB = rub.first,
            updatedAt = str("updated_at"),
            effectiveDate = str("effective_date"),
            date = str("date"),
            source = str("source"),
            usdExact = usd.second ?: str("usdExact"),
            eurExact = eur.second ?: str("eurExact"),
            cnyExact = cny.second ?: str("cnyExact"),
            tryExact = tryRate.second ?: str("tryExact"),
            rubExact = rub.second ?: str("rubExact")
        )
    }

    override fun serialize(encoder: Encoder, value: BcvRateResponse) {
        val json = encoder as JsonEncoder
        json.encodeJsonElement(buildJsonObject {
            fun putRate(key: String, number: Double?, exact: String?) {
                val raw = exact?.takeIf { it.toBigDecimalOrNull() != null }
                when {
                    raw != null -> put(key, JsonUnquotedLiteral(raw))
                    number != null -> put(key, JsonPrimitive(number))
                }
            }
            putRate("USD", value.USD, value.usdExact)
            putRate("EUR", value.EUR, value.eurExact)
            putRate("CNY", value.CNY, value.cnyExact)
            putRate("TRY", value.TRY, value.tryExact)
            putRate("RUB", value.RUB, value.rubExact)
            value.updatedAt?.let { put("updated_at", JsonPrimitive(it)) }
            value.effectiveDate?.let { put("effective_date", JsonPrimitive(it)) }
            value.date?.let { put("date", JsonPrimitive(it)) }
            value.source?.let { put("source", JsonPrimitive(it)) }
        })
    }
}

@Serializable
data class DolarApiQuote(
    val moneda: String? = null,
    val fuente: String? = null,
    val promedio: Double? = null,
    val fechaActualizacion: String? = null
)

@Serializable
data class DolarApiHistoryEntry(
    val fuente: String? = null,
    val promedio: Double? = null,
    val fecha: String? = null
)

/** Entrada del histórico diario BCV (misma forma que rate.json). */
typealias BcvHistoryEntry = BcvRateResponse

@Serializable
data class WorldRatesResponse(
    val result: String? = null,
    @SerialName("base_code") val baseCode: String? = null,
    val rates: Map<String, Double>? = null,
    @SerialName("time_last_update_utc") val updatedAt: String? = null
)

@Serializable
data class CurrencyRate(
    val code: String,
    val rateToVes: Double,
    val updatedAt: String? = null,
    /** Texto de la tasa tal como la publicó la fuente, para mostrarla sin redondear. */
    val rateExact: String? = null
) {
    fun exactRate(): java.math.BigDecimal =
        rateExact?.toBigDecimalOrNull()
            ?: com.codeonyx.codivisas.domain.MoneyMath.of(rateToVes)
}

data class FxDashboard(
    val bcvRates: Map<String, CurrencyRate>,
    val bcvUpdatedAt: String?,
    val worldRatesUsd: Map<String, Double> = emptyMap(),
    val worldRatesUpdatedAt: String? = null,
    /** Mediana aproximada USDT/VES en Binance P2P (compra). */
    val binanceUsdtVes: Double? = null,
    val binanceError: String? = null,
    val isFromCache: Boolean,
    val errorMessage: String? = null,
    /** Tasa BCV USD del próximo día hábil, si ya fue publicada. */
    val nextBcvUsd: com.codeonyx.codivisas.domain.NextRate? = null,
    /** Fecha valor de la tasa vigente, yyyy-MM-dd. */
    val bcvValueDate: String? = null,
    /** Tasas del próximo día hábil, si el BCV ya las publicó. */
    val nextBcvRates: Map<String, CurrencyRate> = emptyMap(),
    /** USDT/VES compra, venta y promedio (Binance P2P). */
    val usdtQuote: com.codeonyx.codivisas.domain.UsdtQuote? = null,
    /** Momento (epoch ms) de la última carga exitosa mostrada. */
    val loadedAtMs: Long? = null
)

@Serializable
data class BinanceSearchRequest(
    val asset: String = "USDT",
    val fiat: String = "VES",
    val tradeType: String = "BUY",
    val page: Int = 1,
    val rows: Int = 10,
    val payTypes: List<String> = emptyList()
)

@Serializable
data class BinanceP2pResponse(
    val code: String? = null,
    val message: String? = null,
    val data: List<BinanceAdvRow>? = null
)

@Serializable
data class BinanceAdvRow(
    val adv: BinanceAdv? = null
)

@Serializable
data class BinanceAdv(
    val price: String? = null
)

/** Destinos / monedas disponibles en la pestaña "Dónde". */
data class WhereDestination(
    val code: String,
    val country: String,
    val adjective: String,
    val flag: String,
    /** Etiqueta corta en chips (ej. Bs, COP). */
    val chipLabel: String = code
) {
    companion object {
        val ALL = listOf(
            WhereDestination("VES", "Venezuela", "bolívares", "🇻🇪", "Bs"),
            WhereDestination("USD", "Estados Unidos", "dólares", "🇺🇸", "USD"),
            WhereDestination("COP", "Colombia", "pesos colombianos", "🇨🇴", "COP"),
            WhereDestination("MXN", "México", "pesos mexicanos", "🇲🇽", "MXN"),
            WhereDestination("BRL", "Brasil", "reales", "🇧🇷", "BRL"),
            WhereDestination("ARS", "Argentina", "pesos argentinos", "🇦🇷", "ARS"),
            WhereDestination("PEN", "Perú", "soles", "🇵🇪", "PEN"),
            WhereDestination("CLP", "Chile", "pesos chilenos", "🇨🇱", "CLP"),
            WhereDestination("DOP", "Rep. Dominicana", "pesos dominicanos", "🇩🇴", "DOP"),
            WhereDestination("EUR", "Europa", "euros", "🇪🇺", "EUR"),
            WhereDestination("GBP", "Reino Unido", "libras", "🇬🇧", "GBP"),
            WhereDestination("CAD", "Canadá", "dólares canadienses", "🇨🇦", "CAD"),
            WhereDestination("CNY", "China", "yuanes", "🇨🇳", "CNY"),
            WhereDestination("TRY", "Turquía", "liras", "🇹🇷", "TRY"),
            WhereDestination("RUB", "Rusia", "rublos", "🇷🇺", "RUB")
        )

        val DEFAULT_CODES = listOf("VES", "USD", "COP", "MXN")

        fun byCode(code: String): WhereDestination? = ALL.find { it.code == code }
    }
}

