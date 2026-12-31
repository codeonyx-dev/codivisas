package com.codeonyx.codivisas.widget

import android.content.Context
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.test.core.app.ApplicationProvider
import com.codeonyx.codivisas.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** RemoteViews solo admite un subconjunto de vistas; fallos aquí reproducen "Can't load widget". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WidgetRemoteViewsInflationTest {

  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test fun inflater_converterCompact() {
    applyLayout(R.layout.widget_converter)
  }

  @Test fun inflater_converterExpanded() {
    applyLayout(R.layout.widget_converter_expanded)
  }

  @Test fun inflater_converterPreviewMatchesInitial() {
    applyLayout(R.layout.widget_converter)
  }

  @Test fun inflater_rateWidgets() {
    applyLayout(R.layout.widget_rate)
    applyLayout(R.layout.widget_rate_small)
    applyLayout(R.layout.widget_rate_large)
  }

  @Test fun inflater_spread() {
    applyLayout(R.layout.widget_spread)
  }

  private fun applyLayout(layoutId: Int) {
    val parent = FrameLayout(context)
    parent.layoutParams = FrameLayout.LayoutParams(400, 400)
    val views = RemoteViews(context.packageName, layoutId)
    views.apply(context, parent)
  }
}