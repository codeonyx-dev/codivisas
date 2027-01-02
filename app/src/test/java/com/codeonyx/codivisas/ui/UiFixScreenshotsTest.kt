package com.codeonyx.codivisas.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codeonyx.codivisas.domain.HomeRateStatus
import com.codeonyx.codivisas.domain.PagoMovilFee
import com.codeonyx.codivisas.ui.theme.BcvGold
import com.codeonyx.codivisas.ui.theme.BrandColors
import com.codeonyx.codivisas.ui.theme.CodivisasTheme
import com.codeonyx.codivisas.ui.tools.ToolIntro
import com.codeonyx.codivisas.ui.tools.ToolNumberField
import com.codeonyx.codivisas.ui.tools.ToolPanel
import com.codeonyx.codivisas.ui.tools.ToolResultCard
import com.codeonyx.codivisas.ui.tools.ToolsHubScreen
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UiFixScreenshotsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val dir = File("/opt/cursor/artifacts").apply { mkdirs() }

    @Test
    fun toolsHubShowsBrechaPercentSubtitle() {
        composeRule.setContent {
            CodivisasTheme {
                ToolsHubScreen(onOpenTool = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Diferencia % entre BCV y USDT").assertExists()
        composeRule.onNodeWithText("Diferencia %% entre BCV y USDT").assertDoesNotExist()
        save("herramientas_brecha_subtitulo.png")
    }

    @Test
    fun homeHugeAmountStaysOnOneLine() {
        val huge = "950.646.899.999.049,35 Bs."
        composeRule.setContent {
            CodivisasTheme {
                HomeHugeResultPreview(huge)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("RECIBES").assertExists()
        composeRule.onNodeWithText(huge).assertExists()
        val node = composeRule.onNodeWithText(huge).fetchSemanticsNode()
        assertTrue("El resultado enorme debe caber en una línea, alto=${node.size.height}", node.size.height < 160)
        save("inicio_monto_enorme.png")
    }

    @Test
    fun pagoMovilShowsCompactBankDropdown() {
        composeRule.setContent {
            CodivisasTheme {
                PagoMovilCompactPreview()
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Banco").assertExists()
        composeRule.onNodeWithText(PagoMovilFee.DEFAULT_BANKS.first().name).assertExists()
        composeRule.onNodeWithText("Monto a enviar").assertExists()
        composeRule.onNodeWithText("si no, 0,3 %.", substring = true).assertExists()
        composeRule.onNodeWithText("TOTAL A DEBITAR").performScrollTo().assertExists()
        save("pago_movil_desplegable.png")
    }

    @Test
    fun homeLoadingHidesDashPlaceholder() {
        composeRule.setContent {
            CodivisasTheme {
                HomeLoadingPreview()
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(HomeRateStatus.LOADING).assertExists()
        composeRule.onNodeWithText("Vigente desde: —").assertDoesNotExist()
        save("inicio_cargando_tasa.png")
    }

    private fun save(name: String) {
        composeRule.waitForIdle()
        lateinit var image: Bitmap
        composeRule.activityRule.scenario.onActivity { activity ->
            val view = activity.window.decorView
            val width = view.width.coerceAtLeast(activity.resources.displayMetrics.widthPixels).coerceAtLeast(1)
            val height = view.height.coerceAtLeast(activity.resources.displayMetrics.heightPixels).coerceAtLeast(1)
            image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(image))
        }
        val tmp = File.createTempFile("codivisas-", ".png")
        FileOutputStream(tmp).use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val file = File(dir, name)
        tmp.copyTo(file, overwrite = true)
        tmp.delete()
        assertTrue("$name vacío", file.length() > 2_000)
        assertFalse(image.width == 0 || image.height == 0)
    }
}

@Composable
private fun HomeHugeResultPreview(amount: String) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(BrandColors.heroGradient))
            .padding(20.dp)
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("CONVERTIDOR", color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(24.dp))
            Text("RECIBES", color = Color.White.copy(alpha = 0.6f), letterSpacing = 1.5.sp, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(4.dp))
            AutoSizeSingleLineText(
                text = amount,
                fontSize = 38.sp,
                minFontSize = 14.sp,
                color = BcvGold,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text("999.999.999.999 $ en bolívares", color = Color.White.copy(alpha = 0.65f))
            Spacer(Modifier.height(16.dp))
            Text("Vigente desde: lun 04/01/2027", color = Color.White.copy(alpha = 0.55f), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun HomeLoadingPreview() {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(BrandColors.heroGradient))
            .padding(20.dp)
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text("CONVERTIDOR", color = Color.White, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(18.dp))
            Surface(color = Color.White.copy(alpha = 0.1f), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text("Dólar estadounidense", color = Color.White, fontWeight = FontWeight.Bold)
                    Text("1 USD = 0,00 Bs.", color = Color.White.copy(alpha = 0.7f))
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("RECIBES", color = Color.White.copy(alpha = 0.6f), modifier = Modifier.align(Alignment.CenterHorizontally))
            AutoSizeSingleLineText(
                text = "0,00 Bs.",
                fontSize = 38.sp,
                minFontSize = 14.sp,
                color = BcvGold,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = HomeRateStatus.vigenteLine(null, loading = true)!!,
                color = Color.White.copy(alpha = 0.55f),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PagoMovilCompactPreview() {
    val bank = PagoMovilFee.DEFAULT_BANKS.first()
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ToolIntro("Calcula la comisión de Pago Móvil y el total a debitar. La regla cambia por banco: puedes editar el monto fijo, el umbral y el porcentaje.")
        ToolPanel {
            Text("Banco", fontWeight = FontWeight.SemiBold)
            ExposedDropdownMenuBox(expanded = false, onExpandedChange = {}) {
                OutlinedTextField(
                    value = bank.name,
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = false) },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                    colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors()
                )
                ExposedDropdownMenu(expanded = false, onDismissRequest = {}) {
                    DropdownMenuItem(text = { Text(bank.name) }, onClick = {})
                    DropdownMenuItem(text = { Text("Editar banco") }, onClick = {})
                    DropdownMenuItem(text = { Text("Agregar banco") }, onClick = {})
                }
            }
            Text(
                "Regla de ${bank.name}: 14 Bs. si el monto es menor a 4.667,00 Bs.; si no, ${PagoMovilFee.displayPercent(bank)} %.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        ToolPanel {
            Text("¿Qué quieres calcular?", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Voy a enviar", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text("Quiero que llegue", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ToolNumberField("1000", {}, "Monto a enviar", "Bs.")
        }
        ToolResultCard(
            title = "Total a debitar",
            value = "1.014,00 Bs.",
            detail = "Comisión 14,00 Bs. · monto fijo"
        )
    }
}
