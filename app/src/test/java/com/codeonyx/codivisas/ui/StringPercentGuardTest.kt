package com.codeonyx.codivisas.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Evita "%%" literales en pantalla y "%" sueltos que rompen String.format.
 * Un string sin argumentos de formato se muestra tal cual: "%%" se vería doble.
 */
class StringPercentGuardTest {

    private val stringsFile = listOf(
        File("src/main/res/values/strings.xml"),
        File("app/src/main/res/values/strings.xml")
    ).first { it.exists() }

    private val sourceRoot = listOf(File("src/main/java"), File("app/src/main/java")).first { it.exists() }

    @Test
    fun brechaSubtitleShowsSinglePercent() {
        val xml = stringsFile.readText()
        assertTrue(xml.contains("Diferencia % entre BCV y USDT"))
        assertFalse(xml.contains("Diferencia %% entre BCV y USDT"))
    }

    @Test
    fun percentSignsMatchHowEachStringIsUsed() {
        val strings = parseStrings(stringsFile.readText())
        val formatted = formattedStringNames()
        val problems = mutableListOf<String>()
        strings.forEach { (name, value) ->
            val formattedUse = name in formatted || FORMAT_ARG.containsMatchIn(value)
            if (formattedUse) {
                leftoverPercents(value).forEach { problems += "$name (con formato) tiene '%' sin escapar: $value" }
            } else if (value.contains("%%")) {
                problems += "$name se muestra sin format y contiene '%%': $value"
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun formattedHomeGapChipKeepsEscapedPercent() {
        val strings = parseStrings(stringsFile.readText())
        assertEquals("Brecha BCV/USDT %1\$s %%", strings.getValue("home_gap_chip"))
        assertTrue(leftoverPercents(strings.getValue("home_gap_chip")).isEmpty())
    }

    companion object {
        private val FORMAT_ARG = Regex("""%\d+\$[sdif]|%[sdif]""")
    }

    private fun parseStrings(xml: String): Map<String, String> {
        val regex = Regex("""<string\s+name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
        return regex.findAll(xml).associate { it.groupValues[1] to it.groupValues[2] }
    }

    /** Nombres usados con argumentos: stringResource(R.string.x, …) o getString(R.string.x, …). */
    private fun formattedStringNames(): Set<String> {
        val regex = Regex("""(?:stringResource|getString)\(\s*(?:id\s*=\s*)?R\.string\.([A-Za-z0-9_]+)\s*,""")
        return sourceRoot.walkTopDown()
            .filter { it.extension == "kt" }
            .flatMap { regex.findAll(it.readText()).map { m -> m.groupValues[1] } }
            .toSet()
    }

    /** '%' que no forman %% ni un especificador tipo %1$s / %d. */
    private fun leftoverPercents(value: String): List<String> {
        val stripped = value
            .replace("%%", "")
            .replace(Regex("""%\d+\$[sdif]"""), "")
            .replace(Regex("""%[sdif]"""), "")
        return if (stripped.contains('%')) listOf(stripped) else emptyList()
    }
}
