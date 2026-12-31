package com.codeonyx.codivisas.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConverterWidgetLogicTest {

  private val rates = ConverterWidgetLogic.CachedRates(
    bcvUsdPerUsd = 950.77,
    p2pVesPerUsd = 980.50,
    bcvFetchedAtMs = 1_000_000L,
    p2pFetchedAtMs = 2_000_000L
  )

  @Test fun usdToBsConversionAndFormat() {
    val state = ConverterWidgetLogic.WidgetState(amount = 20.0)
    val out = ConverterWidgetLogic.convert(state, rates, nowMs = 1_000_000L + 120_000L)
    assertEquals("20,00 \$ = 19.015,40 Bs.", out.summaryLine)
    assertTrue(out.rateLine.startsWith("BCV · 950,77 Bs./\$"))
    assertEquals(out.summaryLine, out.copyText)
  }

  @Test fun bsToUsdUsesPresetsAndDivide() {
    var state = ConverterWidgetLogic.toggleDirection(
      ConverterWidgetLogic.WidgetState(amount = 20.0, direction = ConverterWidgetLogic.Direction.USD_TO_BS)
    )
    assertEquals(ConverterWidgetLogic.Direction.BS_TO_USD, state.direction)
    state = state.copy(amount = 1_000.0)
    val out = ConverterWidgetLogic.convert(state, rates, nowMs = 3_000_000L)
    assertTrue(out.summaryLine.contains("Bs."))
    assertTrue(out.summaryLine.contains("\$"))
    assertEquals(FxCalculator.round2(1_000.0 / 950.77), out.resultAmount)
  }

  @Test fun stepPresetUsd() {
    val start = ConverterWidgetLogic.WidgetState(amount = 20.0, presetIndex = 3)
    val up = ConverterWidgetLogic.stepPreset(start, 1)
    assertEquals(50.0, up.amount, 0.01)
    val down = ConverterWidgetLogic.stepPreset(up, -1)
    assertEquals(20.0, down.amount, 0.01)
  }

  @Test fun stepPresetClampsAtEnds() {
    val low = ConverterWidgetLogic.stepPreset(
      ConverterWidgetLogic.WidgetState(amount = 1.0),
      -1
    )
    assertEquals(1.0, low.amount, 0.01)
    val high = ConverterWidgetLogic.stepPreset(
      ConverterWidgetLogic.WidgetState(amount = 100.0),
      1
    )
    assertEquals(100.0, high.amount, 0.01)
  }

  @Test fun applyPresetBs() {
    val state = ConverterWidgetLogic.applyPreset(
      ConverterWidgetLogic.WidgetState(direction = ConverterWidgetLogic.Direction.BS_TO_USD),
      5_000.0
    )
    assertEquals(5_000.0, state.amount, 0.01)
  }

  @Test fun toggleRateSourceWhenBothCached() {
    val state = ConverterWidgetLogic.WidgetState(rateSource = ConverterWidgetLogic.RateSource.BCV)
    val toggled = ConverterWidgetLogic.toggleRateSource(state, rates)
    assertNotNull(toggled)
    assertEquals(ConverterWidgetLogic.RateSource.P2P, toggled!!.rateSource)
    val p2pLine = ConverterWidgetLogic.convert(toggled, rates, nowMs = 2_000_000L)
    assertTrue(p2pLine.rateLine.startsWith("P2P"))
  }

  @Test fun toggleRateSourceFailsWithSingleSource() {
    val onlyBcv = rates.copy(p2pVesPerUsd = null)
    assertNull(ConverterWidgetLogic.toggleRateSource(
      ConverterWidgetLogic.WidgetState(),
      onlyBcv
    ))
  }
}