package com.codeonyx.codivisas.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.test.core.app.ApplicationProvider
import com.codeonyx.codivisas.R
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WidgetRemoteViewsInflationTest {

  private val baseContext: Context = ApplicationProvider.getApplicationContext()

  private val rateLayouts = listOf(
    R.layout.widget_rate_small to "rate_small",
    R.layout.widget_rate to "rate_medium",
    R.layout.widget_rate_large to "rate_large",
  )

  private val spreadLayouts = listOf(
    R.layout.widget_spread_small to "spread_small",
    R.layout.widget_spread to "spread_medium",
    R.layout.widget_spread_large to "spread_large",
  )

  @Test fun inflateAllRateVariants() {
    rateLayouts.forEach { (id, _) -> applyLayout(id) }
  }

  @Test fun inflateAllSpreadVariants() {
    spreadLayouts.forEach { (id, _) -> applyLayout(id) }
  }

  @Test fun inflateWidgetPreviews() {
    applyLayout(R.layout.widget_rate)
    applyLayout(R.layout.widget_spread)
  }

  @Test fun exportPreviewPngsLightAndDark() {
    val dir = File("/opt/cursor/artifacts/widgets")
    dir.mkdirs()
    for (night in listOf(false, true)) {
      val mode = if (night) "dark" else "light"
      val ctx = themedContext(night)
      (rateLayouts + spreadLayouts).forEach { (layoutId, name) ->
        val view = applyRemoteViews(ctx, WidgetPreviewSamples.decorate(ctx, layoutId))
        assertTrue("Vista sin medir: $name-$mode", view.measuredHeight > 20)
        val bmp = renderToBitmap(view)
        val outFile = File(dir, "${name}_$mode.png")
        FileOutputStream(outFile).use { out ->
          bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()
        assertTrue("PNG vacío: $name-$mode", outFile.length() > 2_000)
      }
    }
  }

  private fun themedContext(night: Boolean): Context {
    val cfg = Configuration(baseContext.resources.configuration)
    cfg.uiMode = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
      if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    return baseContext.createConfigurationContext(cfg)
  }

  private fun applyLayout(layoutId: Int): View =
    applyRemoteViews(baseContext, RemoteViews(baseContext.packageName, layoutId))

  private fun applyRemoteViews(context: Context, views: RemoteViews): View {
    val parent = FrameLayout(context)
    val applied = views.apply(context, parent)
    applied.measure(
      View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY),
      View.MeasureSpec.makeMeasureSpec(280, View.MeasureSpec.EXACTLY)
    )
    applied.layout(0, 0, applied.measuredWidth, applied.measuredHeight)
    return applied
  }

  private fun renderToBitmap(view: View): Bitmap {
    val w = view.measuredWidth.coerceAtLeast(480)
    val h = view.measuredHeight.coerceAtLeast(200)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(0xFF94A3B8.toInt())
    view.draw(canvas)
    return bmp
  }
}