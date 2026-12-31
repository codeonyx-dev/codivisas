package com.codeonyx.codivisas.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.test.core.app.ApplicationProvider
import com.codeonyx.codivisas.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WidgetRemoteViewsInflationTest {

  private val context: Context = ApplicationProvider.getApplicationContext()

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

  @Test fun exportPreviewPngs() {
    val dir = File("/opt/cursor/artifacts/widgets")
    dir.mkdirs()
    (rateLayouts + spreadLayouts).forEach { (layoutId, name) ->
      val view = applyLayout(layoutId)
      val bmp = Bitmap.createBitmap(480, 280, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(bmp)
      canvas.drawColor(0xFFE2E8F0.toInt())
      view.draw(canvas)
      FileOutputStream(File(dir, "$name.png")).use { out ->
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
      }
      bmp.recycle()
    }
  }

  private fun applyLayout(layoutId: Int): View {
    val parent = FrameLayout(context)
    val views = RemoteViews(context.packageName, layoutId)
    val applied = views.apply(context, parent)
    applied.measure(
      View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY),
      View.MeasureSpec.makeMeasureSpec(280, View.MeasureSpec.EXACTLY)
    )
    applied.layout(0, 0, applied.measuredWidth, applied.measuredHeight)
    return applied
  }
}