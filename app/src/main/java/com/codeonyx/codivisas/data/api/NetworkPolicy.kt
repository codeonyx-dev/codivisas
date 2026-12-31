package com.codeonyx.codivisas.data.api

/** Peticiones Retrofit que deben omitir caché HTTP (p. ej. pull-to-refresh). */
object NetworkPolicy {
    private val forceFresh = ThreadLocal.withInitial { false }

    val isForceFresh: Boolean get() = forceFresh.get()

    fun beginForceFresh() {
        forceFresh.set(true)
    }

    fun endForceFresh() {
        forceFresh.set(false)
    }
}