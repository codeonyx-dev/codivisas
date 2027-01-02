package com.codeonyx.codivisas

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.codeonyx.codivisas.data.local.ThemeModes
import com.codeonyx.codivisas.ui.appViewModel
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.codeonyx.codivisas.ui.CodivisasNavHost
import com.codeonyx.codivisas.ui.theme.CodivisasTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : ComponentActivity() {

    private val holdSystemSplash = AtomicBoolean(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Paleta leída de forma síncrona: tema del splash y colores listos antes del primer frame.
        val startPalette = com.codeonyx.codivisas.ui.theme.PaletteStore.read(applicationContext)
        com.codeonyx.codivisas.ui.theme.ActivePalette.current = startPalette
        setTheme(com.codeonyx.codivisas.ui.theme.PaletteManager.splashTheme(startPalette))
        installSplashScreen().setKeepOnScreenCondition { holdSystemSplash.get() }
        super.onCreate(savedInstanceState)
        com.codeonyx.codivisas.ui.theme.PaletteManager.cancelScheduledRelaunch(this)
        lifecycleScope.launch {
            delay(850)
            holdSystemSplash.set(false)
        }
        enableEdgeToEdge()
        lifecycleScope.launch {
            // Ícono/splash acordes a la paleta guardada (p. ej. tras importar un respaldo).
            val saved = com.codeonyx.codivisas.domain.AppPalette.from(
                com.codeonyx.codivisas.data.local.PreferencesRepository(applicationContext).preferences.first().palette
            )
            if (saved != com.codeonyx.codivisas.ui.theme.ActivePalette.current) {
                com.codeonyx.codivisas.ui.theme.PaletteStore.write(applicationContext, saved)
            }
            com.codeonyx.codivisas.ui.theme.PaletteManager.sync(this@MainActivity, saved)
        }
        setContent {
            val viewModel = appViewModel()
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val dark = when (prefs.themeMode) {
                ThemeModes.LIGHT -> false
                ThemeModes.DARK -> true
                else -> systemDark
            }
            LaunchedEffect(dark, prefs.themeMode, prefs.palette) {
                com.codeonyx.codivisas.widget.Widgets.updateAll(applicationContext)
            }
            DisposableEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                // La barra superior es azul en ambos temas: iconos de estado claros.
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                    navigationBarStyle = style
                )
                onDispose { }
            }
            // Fuente inmediata (SharedPreferences), no el valor por defecto de DataStore al arrancar.
            val palette = com.codeonyx.codivisas.ui.theme.ActivePalette.current
            CodivisasTheme(darkTheme = dark, palette = palette) {
                CodivisasNavHost()
            }
        }
    }
}
