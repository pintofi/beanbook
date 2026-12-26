package io.github.pintofi.beanbook.app

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.res.Configuration
import android.os.Bundle
import android.os.CancellationSignal
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pintofi.beanbook.app.widget.BalanceWidget
import io.github.pintofi.beanbook.app.widget.WidgetMetric
import io.github.pintofi.beanbook.app.widget.WidgetRenderer
import io.github.pintofi.beanbook.core.data.WidgetSnapshot
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** The account rows, on a launcher and inside a widget that shows other apps' widgets in its own. */
@RunWith(AndroidJUnit4::class)
class NestedWidgetTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val context = inst.targetContext
    private val accounts = List(3) { "Assets:Bank:Invented$it" }

    private val snapshot = WidgetSnapshot(
        projectId = "p",
        projectTitle = "Books",
        generatedAtEpochMs = System.currentTimeMillis(),
        balances = accounts.associateWith { "7.00 USD" },
        netWorth = "21.00 USD",
        periodIncome = null,
        periodExpense = null,
        clean = true,
    )

    private fun ours(redacted: Boolean = false) =
        WidgetRenderer.render(context, WidgetMetric.BALANCE, snapshot, redacted, chosenAccounts = accounts, sizes = tall)

    /** Room for every row; without a size the widget is taken to be small. */
    private val tall = Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 300)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 300)
    }
    private fun nested() = RemoteViews(context.packageName, R.layout.widget_balances).apply {
        removeAllViews(R.id.widget_root)
        addView(R.id.widget_root, ours())
    }

    private fun shown(views: RemoteViews, async: Boolean) = all(views, async).filter { it.startsWith("Invented") }

    private fun all(views: RemoteViews, async: Boolean): List<String> {
        val pool = Executors.newSingleThreadExecutor()
        lateinit var host: AppWidgetHostView
        inst.runOnMainSync {
            host = AppWidgetHostView(context)
            // Android 10 reads the provider from the view while drawing.
            val provider = AppWidgetManager.getInstance(context).installedProviders
                .first { it.provider == ComponentName(context, BalanceWidget::class.java) }
            host.setAppWidget(AppWidgetManager.INVALID_APPWIDGET_ID, provider)
            if (async) host.setExecutor(pool)
            host.updateAppWidget(views)
        }
        Thread.sleep(1500)
        val texts = mutableListOf<String>()
        inst.runOnMainSync {
            repeat(2) {
                host.measure(View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.EXACTLY))
                host.layout(0, 0, 900, 1200)
            }
            fun walk(v: View) {
                if (v.visibility != View.VISIBLE) return
                if (v is TextView) texts += v.text.toString()
                if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(host)
        }
        pool.shutdown()
        android.util.Log.i("NestedWidget", "async=$async $texts")
        return texts
    }

    private val rows = List(3) { "Invented$it" }
    @Test fun onALauncher() = assertEquals(rows, shown(ours(), false))
    @Test fun onALauncherAsync() = assertEquals(rows, shown(ours(), true))
    @Test fun insideAnotherWidget() = assertEquals(rows, shown(nested(), false))
    @Test fun insideAnotherWidgetAsync() = assertEquals(rows, shown(nested(), true))

    @Test fun rowsThatDoNotFitAreCountedNotCutOff() {
        assertEquals(3, WidgetRenderer.stillRowsThatFit(listOf(1, 1, 1), 72))
        assertEquals(2, WidgetRenderer.stillRowsThatFit(listOf(1, 1, 1, 1), 72))
        assertEquals(1, WidgetRenderer.stillRowsThatFit(listOf(2, 2, 1), 72))
        assertEquals(2, WidgetRenderer.stillRowsThatFit(listOf(1, 1, 1), 0))
    }

    @Test fun hiddenAmountsStayHiddenInsideAnotherWidget() {
        val hidden = RemoteViews(context.packageName, R.layout.widget_balances).apply {
            removeAllViews(R.id.widget_root)
            addView(R.id.widget_root, ours(redacted = true))
        }
        val texts = all(hidden, true)
        assertEquals(texts.toString(), true, "Invented0" in texts)
        assertEquals(texts.toString(), false, texts.any { "7.00" in it })
    }

    /** Drawn at the height it reports: every line that is added is wholly inside the space for the rows. */
    @Test fun whatIsDrawnFitsAtTheReportedHeight() {
        val many = List(30) { "Assets:Bank:Invented$it" }
        for (scale in listOf(1f, 1.5f, 2f)) {
            for (height in listOf(180, 250, 400)) {
                val config = Configuration(context.resources.configuration).apply { fontScale = scale }
                val scaled = context.createConfigurationContext(config)
                val sizes = Bundle().apply {
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height)
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height)
                }
                val views = WidgetRenderer.render(
                    scaled, WidgetMetric.BALANCE, snapshot, false, chosenAccounts = many, sizes = sizes,
                )
                inst.runOnMainSync {
                    val root = views.apply(scaled, FrameLayout(scaled))
                    val dp = scaled.resources.displayMetrics.density
                    root.measure(exactly((300 * dp).toInt()), exactly((height * dp).toInt()))
                    root.layout(0, 0, root.measuredWidth, root.measuredHeight)
                    val box = root.findViewById<ViewGroup>(R.id.widget_list_empty)
                    val bottoms = (0 until box.childCount).map { box.getChildAt(it).bottom }
                    val where = "height $height, font $scale: $bottoms in ${box.height}"
                    assertEquals(where, true, bottoms.all { it <= box.height })
                    // A row cut off by the box is measured shorter than it wants to be rather than ending below it.
                    for (i in 0 until box.childCount) {
                        val row = box.getChildAt(i) as ViewGroup
                        val text = row.getChildAt(0) as TextView
                        assertEquals(where, true, text.height >= text.layout.height)
                    }
                }
            }
        }
    }

    private fun exactly(px: Int) = View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.EXACTLY)
}
