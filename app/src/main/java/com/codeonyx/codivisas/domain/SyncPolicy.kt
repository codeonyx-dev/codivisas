package com.codeonyx.codivisas.domain

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Reglas puras de sincronización en segundo plano (testeables sin Android). */
object SyncPolicy {
    val CARACAS: ZoneId = ZoneId.of("America/Caracas")

    /** El BCV suele publicar la tasa del día hábil siguiente entre 15:00 y 18:00 (hora de Caracas). */
    val BCV_PUBLISH_CHECK: LocalTime = LocalTime.of(17, 30)

    const val WIDGET_INTERVAL_MINUTES = 60L

    /**
     * Intervalo del sync periódico único, o null si no hace falta ninguno
     * (sin widgets y sin notificaciones).
     */
    fun periodicIntervalMinutes(hasWidgets: Boolean, notificationHours: Int): Long? {
        val notif = if (notificationHours > 0) notificationHours * 60L else null
        val widget = if (hasWidgets) WIDGET_INTERVAL_MINUTES else null
        return listOfNotNull(notif, widget).minOrNull()
    }

    const val NEW_RATE_WINDOW_START_HOUR = 15
    const val NEW_RATE_WINDOW_END_HOUR = 20
    const val NEW_RATE_FAST_MINUTES = 15L
    const val NEW_RATE_SLOW_MINUTES = 180L

    /** Días hábiles, 15:00 inclusive a 20:00 exclusive, hora de Caracas. */
    fun inBcvPublishWindow(now: ZonedDateTime): Boolean {
        val local = now.withZoneSameInstant(CARACAS)
        if (local.dayOfWeek == DayOfWeek.SATURDAY || local.dayOfWeek == DayOfWeek.SUNDAY) return false
        val hour = local.hour
        return hour >= NEW_RATE_WINDOW_START_HOUR && hour < NEW_RATE_WINDOW_END_HOUR
    }

    /**
     * Espera hasta el próximo chequeo de tasa nueva.
     * En horario de publicación: 15 min. Fuera: 3 h, o menos si la ventana empieza antes.
     */
    fun delayToNextNewRateCheckMs(now: ZonedDateTime): Long {
        val local = now.withZoneSameInstant(CARACAS)
        if (inBcvPublishWindow(local)) return NEW_RATE_FAST_MINUTES * 60_000L
        val slow = NEW_RATE_SLOW_MINUTES * 60_000L
        val untilWindow = millisUntilNextPublishWindow(local)
        return minOf(slow, untilWindow).coerceAtLeast(60_000L)
    }

    private fun millisUntilNextPublishWindow(local: ZonedDateTime): Long {
        var target = local.withHour(NEW_RATE_WINDOW_START_HOUR).withMinute(0).withSecond(0).withNano(0)
        if (!target.isAfter(local)) target = target.plusDays(1)
        while (target.dayOfWeek == DayOfWeek.SATURDAY || target.dayOfWeek == DayOfWeek.SUNDAY) {
            target = target.plusDays(1)
        }
        return Duration.between(local, target).toMillis()
    }

    /** Milisegundos hasta el próximo chequeo de publicación BCV (lunes a viernes 17:30 Caracas). */
    fun delayToNextBcvPublishMs(now: ZonedDateTime): Long {
        val local = now.withZoneSameInstant(CARACAS)
        var target = local.with(BCV_PUBLISH_CHECK).withSecond(0).withNano(0)
        if (!target.isAfter(local)) target = target.plusDays(1)
        while (target.dayOfWeek == DayOfWeek.SATURDAY || target.dayOfWeek == DayOfWeek.SUNDAY) {
            target = target.plusDays(1)
        }
        return Duration.between(local, target).toMillis()
    }
}
