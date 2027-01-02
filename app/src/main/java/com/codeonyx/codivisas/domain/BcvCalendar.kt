package com.codeonyx.codivisas.domain

import com.codeonyx.codivisas.data.model.BcvRateResponse
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * La fecha valor del BCV es un día de calendario, no un instante.
 * Se lee el yyyy-MM-dd publicado y no se convierte de zona horaria.
 */
object BcvCalendar {
    val CARACAS: ZoneId = ZoneId.of("America/Caracas")

    private val dayMonthYear = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val dayMonth = DateTimeFormatter.ofPattern("dd/MM")

    /**
     * Día de la semana de una fecha valor.
     * Es un día de calendario: no se convierte a instante ni a UTC.
     */
    fun weekdayLabel(date: LocalDate): String = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> "lun"
        DayOfWeek.TUESDAY -> "mar"
        DayOfWeek.WEDNESDAY -> "mié"
        DayOfWeek.THURSDAY -> "jue"
        DayOfWeek.FRIDAY -> "vie"
        DayOfWeek.SATURDAY -> "sáb"
        DayOfWeek.SUNDAY -> "dom"
    }

    fun today(clock: Clock = Clock.system(CARACAS)): LocalDate = LocalDate.now(clock)

    /** Extrae la fecha valor sin interpretar hora ni zona. */
    fun valueDate(raw: String?): LocalDate? {
        val text = raw?.trim().orEmpty()
        if (text.length < 10) return null
        return runCatching { LocalDate.parse(text.take(10)) }.getOrNull()
    }

    fun valueDateOf(entry: BcvRateResponse): LocalDate? =
        valueDate(entry.effectiveDate) ?: valueDate(entry.date) ?: valueDate(entry.updatedAt)

    /** "lun 04/01/2027" */
    fun formatLong(date: LocalDate): String = "${weekdayLabel(date)} ${date.format(dayMonthYear)}"

    /** "lun 04/01" */
    fun formatShort(date: LocalDate): String = "${weekdayLabel(date)} ${date.format(dayMonth)}"

    fun vigenteDesde(date: LocalDate): String = "Vigente desde: ${formatLong(date)}"

    fun vigenteDesde(raw: String?): String? = valueDate(raw)?.let(::vigenteDesde)

    /**
     * Publicaciones reales: una por fecha valor.
     * El histórico de bcv.today repite la última tasa en feriados y fines de semana
     * cambiando solo `date`; esas filas no son publicaciones nuevas.
     */
    fun publications(history: List<BcvRateResponse>): List<BcvRateResponse> {
        val byDate = linkedMapOf<LocalDate, BcvRateResponse>()
        history.forEach { row ->
            val date = valueDate(row.effectiveDate) ?: return@forEach
            byDate[date] = row.copy(
                effectiveDate = date.toString(),
                date = date.toString()
            )
        }
        return byDate.values.sortedBy { it.effectiveDate }
    }

    fun publishedOnOrBefore(history: List<BcvRateResponse>, today: LocalDate): List<BcvRateResponse> =
        publications(history).filter { entry ->
            val date = valueDate(entry.effectiveDate) ?: return@filter false
            !date.isAfter(today)
        }

    fun nextPublication(history: List<BcvRateResponse>, today: LocalDate): BcvRateResponse? =
        publications(history).firstOrNull { entry ->
            val date = valueDate(entry.effectiveDate) ?: return@firstOrNull false
            date.isAfter(today)
        }

    /**
     * Tasa vigente [today] y, si ya está publicada, la del próximo día hábil.
     * Una fecha valor futura nunca reemplaza a la vigente.
     */
    fun resolve(
        currentFeed: BcvRateResponse?,
        history: List<BcvRateResponse>,
        today: LocalDate
    ): ResolvedBcv {
        val published = publications(history)
        val feedDate = currentFeed?.let(::valueDateOf)
        val current = when {
            feedDate != null && !feedDate.isAfter(today) -> {
                val newer = published.lastOrNull { entry ->
                    val date = valueDate(entry.effectiveDate) ?: return@lastOrNull false
                    !date.isAfter(today) && date.isAfter(feedDate)
                }
                newer ?: currentFeed
            }
            else -> published.lastOrNull { entry ->
                val date = valueDate(entry.effectiveDate) ?: return@lastOrNull false
                !date.isAfter(today)
            } ?: currentFeed?.takeIf { feed ->
                val date = valueDateOf(feed) ?: return@takeIf true
                !date.isAfter(today)
            }
        }
        val currentDate = current?.let(::valueDateOf)
        val next = published.firstOrNull { entry ->
            val date = valueDate(entry.effectiveDate) ?: return@firstOrNull false
            date.isAfter(today) && (currentDate == null || date.isAfter(currentDate))
        } ?: currentFeed?.takeIf {
            val date = valueDateOf(it) ?: return@takeIf false
            date.isAfter(today)
        }
        return ResolvedBcv(current = current, next = next, valueDate = currentDate)
    }

    /** "Próxima tasa: Bs. 950,77 · vigente desde el lun 04/01" */
    fun proximaTasa(rateText: String, date: LocalDate): String =
        "Próxima tasa: Bs. $rateText · vigente desde el ${formatShort(date)}"
}

data class ResolvedBcv(
    val current: BcvRateResponse?,
    val next: BcvRateResponse?,
    val valueDate: LocalDate?
)
