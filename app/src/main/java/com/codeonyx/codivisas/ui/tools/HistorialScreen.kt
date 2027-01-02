package com.codeonyx.codivisas.ui.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.codeonyx.codivisas.domain.FxCalculator
import com.codeonyx.codivisas.domain.HistoryChartPoint
import com.codeonyx.codivisas.domain.HistoryChartData
import com.codeonyx.codivisas.ui.MainViewModel
import com.codeonyx.codivisas.ui.appViewModel
import com.codeonyx.codivisas.ui.theme.LocalDarkTheme
import com.codeonyx.codivisas.ui.theme.RateDown
import com.codeonyx.codivisas.ui.theme.RateUp

@Composable
fun HistorialScreen(viewModel: MainViewModel = appViewModel()) {
    val history by viewModel.history.collectAsStateWithLifecycle()
    val chart by viewModel.historyChart.collectAsStateWithLifecycle()
    val loading by viewModel.historyLoading.collectAsStateWithLifecycle()
    val error by viewModel.historyError.collectAsStateWithLifecycle()
    val dark = LocalDarkTheme.current

    var days by remember { mutableIntStateOf(30) }
    var selected by remember { mutableIntStateOf(-1) }

    LaunchedEffect(days) {
        selected = -1
        viewModel.loadHistory(days)
    }

    val bcvColor = MaterialTheme.colorScheme.primary
    val usdtColor = Color(0xFFF0B90B)
    val gapColor = MaterialTheme.colorScheme.tertiary.copy(alpha = if (dark) 0.35f else 0.22f)

    ToolScaffold {
        ToolIntro("Dólar BCV y USDT compra (Binance) de 7, 30 y 90 días. Solo publicaciones reales. Toca el gráfico para ver fecha y valores.")

        ToolPanel {
            Text("Período", fontWeight = FontWeight.SemiBold)
            ToolChoiceFlow(maxItemsInEachRow = 3) {
                listOf(7, 30, 90).forEach { d ->
                    FilterChip(
                        selected = days == d,
                        onClick = { days = d },
                        modifier = Modifier.widthIn(min = 88.dp),
                        label = { Text("$d días", fontWeight = if (days == d) FontWeight.Bold else FontWeight.Medium) },
                        colors = toolChipColors()
                    )
                }
            }
        }

        when {
            loading && (chart?.points.isNullOrEmpty()) && history.isEmpty() -> {
                Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            error != null && history.isEmpty() && chart?.points.isNullOrEmpty() -> {
                ToolErrorState(error ?: "Revisa tu conexión.", onRetry = { viewModel.loadHistory(days) })
            }
            else -> {
                val series = chart
                val points = series?.points.orEmpty()
                if (points.isEmpty()) {
                    ToolPanel {
                        Text("Sin historial para este período.", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Cuando haya publicaciones del BCV guardadas, aquí verás el gráfico. El USDT se registra desde ahora, un valor por día.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    val last = points.last()
                    val first = points.first()
                    val change = FxCalculator.round2(last.bcvUsd - first.bcvUsd)
                    val pct = if (first.bcvUsd > 0) FxCalculator.round2((last.bcvUsd - first.bcvUsd) / first.bcvUsd * 100.0) else 0.0
                    val periodColor = when {
                        pct > 0.005 -> RateUp
                        pct < -0.005 -> RateDown
                        else -> MaterialTheme.colorScheme.primary
                    }
                    ToolResultCard(
                        title = "Última tasa USD",
                        value = "${FxCalculator.format2(last.bcvUsd)} Bs.",
                        detail = "${FxCalculator.format2(change)} Bs. en $days días",
                        accent = periodColor,
                        changePercent = pct
                    )

                    Surface(
                        modifier = Modifier.fillMaxWidth().height(320.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 2.dp
                    ) {
                        HistoryGapChart(
                            points = points,
                            selectedIndex = selected,
                            bcvColor = bcvColor,
                            usdtColor = usdtColor,
                            gapColor = gapColor,
                            gridColor = MaterialTheme.colorScheme.outlineVariant,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            onSelect = { selected = it }
                        )
                    }

                    val shown = points.getOrNull(selected) ?: last
                    ToolPanel {
                        Text(
                            com.codeonyx.codivisas.domain.BcvCalendar.valueDate(shown.date)
                                ?.let { com.codeonyx.codivisas.domain.BcvCalendar.formatLong(it) }
                                ?: shown.date,
                            fontWeight = FontWeight.Bold
                        )
                        Text("BCV: ${FxCalculator.format2(shown.bcvUsd)} Bs.")
                        Text(
                            shown.usdtBuy?.let { "USDT: ${FxCalculator.format2(it)} Bs." }
                                ?: "USDT: sin registro ese día"
                        )
                        shown.gapPercent?.let {
                            Text("Brecha: ${FxCalculator.format2(it)} %")
                        }
                    }

                    if (!series!!.hasUsdt) {
                        Text(
                            "Aún no hay historial USDT. Codivisas guarda un valor de compra por día a partir de ahora.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    ToolPanel {
                        Text("Últimos días", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        points.takeLast(10).asReversed().forEachIndexed { index, point ->
                            val older = points.takeLast(10).asReversed().getOrNull(index + 1)?.bcvUsd
                            val dayPct = if (older != null && older > 0) {
                                FxCalculator.round2((point.bcvUsd - older) / older * 100.0)
                            } else null
                            HistoryDayRow(date = point.date, rate = point.bcvUsd, dayChangePct = dayPct)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun HistoryGapChart(
    points: List<HistoryChartPoint>,
    selectedIndex: Int,
    bcvColor: Color,
    usdtColor: Color,
    gapColor: Color,
    gridColor: Color,
    labelColor: Color,
    onSelect: (Int) -> Unit
) {
    if (points.size < 2) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Pocos datos para graficar")
        }
        return
    }
    val values = points.flatMap { listOfNotNull(it.bcvUsd, it.usdtBuy) }
    val min = values.minOrNull() ?: 0.0
    val max = values.maxOrNull() ?: 1.0
    val range = (max - min).takeIf { it > 0 } ?: 1.0
    val ticks = HistoryChartData.yTicks(min, max)
    val startLabel = axisDate(points.first().date)
    val endLabel = axisDate(points.last().date)

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
            .pointerInput(points) {
                detectTapGestures { offset ->
                    val left = 96f
                    val plotWidth = (size.width - left).coerceAtLeast(1f)
                    val fraction = ((offset.x - left) / plotWidth).coerceIn(0f, 1f)
                    onSelect(HistoryChartData.nearestIndex(points, fraction))
                }
            }
    ) {
        val left = 96f
        val top = 36f
        val bottom = size.height - 36f
        val right = size.width
        val plotW = (right - left).coerceAtLeast(1f)
        val plotH = (bottom - top).coerceAtLeast(1f)
        val stepX = plotW / (points.size - 1).coerceAtLeast(1)
        fun yOf(v: Double) = bottom - (((v - min) / range).toFloat() * plotH)
        fun xOf(index: Int) = left + index * stepX

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = labelColor.toArgb()
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val legendPaint = Paint(labelPaint).apply { textSize = 24f }

        drawContext.canvas.nativeCanvas.drawText("Dólar BCV", left + 22f, 24f, legendPaint)
        drawContext.canvas.nativeCanvas.drawCircle(left + 8f, 16f, 7f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bcvColor.toArgb()
        })
        val usdtLegendX = left + 150f
        drawContext.canvas.nativeCanvas.drawCircle(usdtLegendX + 8f, 16f, 7f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = usdtColor.toArgb()
        })
        drawContext.canvas.nativeCanvas.drawText("USDT", usdtLegendX + 22f, 24f, legendPaint)

        ticks.forEach { tick ->
            val y = yOf(tick)
            drawLine(gridColor, Offset(left, y), Offset(right, y), strokeWidth = 1f)
            val text = FxCalculator.format2(tick)
            labelPaint.textAlign = Paint.Align.RIGHT
            drawContext.canvas.nativeCanvas.drawText(text, left - 8f, y + 8f, labelPaint)
        }
        labelPaint.textAlign = Paint.Align.LEFT

        val gapPath = Path()
        var gapStarted = false
        points.forEachIndexed { index, point ->
            val usdt = point.usdtBuy ?: return@forEachIndexed
            val x = xOf(index)
            if (!gapStarted) {
                gapPath.moveTo(x, yOf(point.bcvUsd))
                gapStarted = true
            } else {
                gapPath.lineTo(x, yOf(point.bcvUsd))
            }
        }
        if (gapStarted) {
            for (index in points.lastIndex downTo 0) {
                val usdt = points[index].usdtBuy ?: continue
                gapPath.lineTo(xOf(index), yOf(usdt))
            }
            gapPath.close()
            drawPath(gapPath, gapColor)
        }

        fun line(selector: (HistoryChartPoint) -> Double?, color: Color) {
            val path = Path()
            var started = false
            points.forEachIndexed { index, point ->
                val v = selector(point) ?: return@forEachIndexed
                val x = xOf(index)
                val y = yOf(v)
                if (!started) {
                    path.moveTo(x, y)
                    started = true
                } else path.lineTo(x, y)
            }
            if (started) drawPath(path, color, style = Stroke(width = 5f))
        }
        line({ it.bcvUsd }, bcvColor)
        line({ it.usdtBuy }, usdtColor)

        val sel = selectedIndex.takeIf { it in points.indices } ?: points.lastIndex
        val sx = xOf(sel)
        drawLine(bcvColor.copy(alpha = 0.45f), Offset(sx, top), Offset(sx, bottom), strokeWidth = 2f)
        drawCircle(bcvColor, radius = 8f, center = Offset(sx, yOf(points[sel].bcvUsd)))
        points[sel].usdtBuy?.let { drawCircle(usdtColor, radius = 8f, center = Offset(sx, yOf(it))) }

        labelPaint.textAlign = Paint.Align.LEFT
        drawContext.canvas.nativeCanvas.drawText(startLabel, left, size.height - 6f, labelPaint)
        labelPaint.textAlign = Paint.Align.RIGHT
        drawContext.canvas.nativeCanvas.drawText(endLabel, right, size.height - 6f, labelPaint)
    }
}

private fun axisDate(raw: String): String =
    com.codeonyx.codivisas.domain.BcvCalendar.valueDate(raw)
        ?.let { com.codeonyx.codivisas.domain.BcvCalendar.formatLong(it) }
        ?: raw

@Composable
private fun HistoryDayRow(date: String, rate: Double, dayChangePct: Double?) {
    val up = (dayChangePct ?: 0.0) > 0.005
    val down = (dayChangePct ?: 0.0) < -0.005
    val color = when {
        up -> RateUp
        down -> RateDown
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(34.dp).clip(CircleShape).background(color.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            when {
                up -> Icon(Icons.AutoMirrored.Filled.TrendingUp, null, tint = color, modifier = Modifier.size(18.dp))
                down -> Icon(Icons.AutoMirrored.Filled.TrendingDown, null, tint = color, modifier = Modifier.size(18.dp))
                else -> Text("·", color = color, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                com.codeonyx.codivisas.domain.BcvCalendar.valueDate(date)
                    ?.let { com.codeonyx.codivisas.domain.BcvCalendar.formatLong(it) }
                    ?: date.ifBlank { "—" },
                fontWeight = FontWeight.SemiBold
            )
            if (dayChangePct != null) {
                val sign = if (dayChangePct > 0) "+" else ""
                Text(
                    text = "$sign${FxCalculator.format2(dayChangePct)}% vs publicación anterior",
                    style = MaterialTheme.typography.labelSmall,
                    color = color
                )
            }
        }
        Text(
            text = "${FxCalculator.format2(rate)} Bs.",
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
