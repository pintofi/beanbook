package io.github.pintofi.beanbook.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.widget.RemoteViews
import io.github.pintofi.beanbook.app.MainActivity
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.core.data.WidgetSnapshot
import io.github.pintofi.beanbook.core.domain.Valuation
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What a widget shows. */
enum class WidgetMetric(val label: String, val provider: Class<out MetricWidget>) {
    BALANCE("Balance", BalanceWidget::class.java),
    NET_WORTH("Net worth", NetWorthWidget::class.java),
}

/**
 * Turns a cached snapshot into a widget, and decides what to say when there isn't one.
 *
 * The rule this exists to enforce: **never show a plausible but outdated number as if it
 * were current**. Someone glances at a balance to decide whether to buy something. So every
 * widget carries when it was taken, an old one says so before it says the figure, and a
 * ledger that failed to parse is reported rather than papered over with the last good number
 * (docs/dev/ux.md §8).
 */
object WidgetRenderer {

    fun render(
        context: Context,
        metric: WidgetMetric,
        snapshot: WidgetSnapshot?,
        redacted: Boolean,
        nowEpochMs: Long = System.currentTimeMillis(),
        chosenAccounts: List<String> = emptyList(),
        widgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
        option: WidgetOption = WidgetOption(),
        sizes: Bundle? = null,
    ): RemoteViews {
        // Several accounts on one widget is its own layout: a row each, rather than one
        // figure with a label. One account keeps the original single-figure shape,
        // which reads better at the size most people place a balance widget at.
        if (metric == WidgetMetric.BALANCE && chosenAccounts.size > 1) {
            return renderRows(context, snapshot, chosenAccounts, redacted, nowEpochMs, widgetId, option, sizes)
        }
        val chosenAccount = chosenAccounts.firstOrNull()
        val views = RemoteViews(context.packageName, R.layout.widget_metric)
        // The figure is coloured here rather than in `paint`, because the multi-account
        // layout has rows instead of one figure and an action naming a view it does not have
        // fails when the launcher applies it.
        val palette = WidgetPalette.of(context).let { if (metric == WidgetMetric.NET_WORTH) it.onAccent() else it }
        views.paint(palette)
        val shape = shapeOf(context, widgetId, sizes)

        // The balance widget says *which* account, because an unlabelled figure on a home
        // screen is not information. Only the leaf: "Checking" fits where
        // "Assets:Bank:Checking" would be truncated mid-word.
        // The account this widget is for: the one the user picked when they placed it, and
        // otherwise the deterministic default. Resolved before the snapshot is checked so the
        // label is right even when there is nothing to show yet.
        val account = if (metric == WidgetMetric.BALANCE) {
            chosenAccount ?: snapshot?.primaryBalance?.first
        } else {
            null
        }
        val shownCommodities = account?.let { option.commodities[it] }.orEmpty().sorted()
        val label = listOfNotNull(
            account?.substringAfterLast(':')?.let { "${metric.label} · $it" } ?: metric.label,
            shownCommodities.joinToString(" ").takeIf { it.isNotEmpty() },
        ).joinToString(" · ")
        views.setTextViewText(R.id.widget_label, label)
        // The whole widget, not just the figure: a home-screen tile is one target, and a tap
        // that lands on the label or the footnote and does nothing reads as a broken widget.
        views.setOnClickPendingIntent(R.id.widget_root, launchIntent(context, snapshot, metric))
        views.setOnClickPendingIntent(R.id.widget_add, addIntent(context, snapshot))
        views.bindBasis(context, metric.provider, widgetId, effectiveBasis(option, snapshot), palette, shape)

        if (snapshot == null) {
            views.bindFigure(context, "—", metric, palette, shape)
            views.setTextViewText(R.id.widget_footnote, "Open the app once to set this up.")
            return views
        }

        val value = when (metric) {
            WidgetMetric.NET_WORTH -> option.basis?.let { snapshot.netWorthBy[it.name] } ?: snapshot.netWorth
            WidgetMetric.BALANCE -> account?.let { figureFor(snapshot, it, option) }
        }

        val figure = when {
            value == null -> "—"
            redacted -> "•••"
            else -> widgetFigure(value)
        }
        views.bindFigure(context, figure, metric, palette, shape)

        // An account the user chose that the ledger no longer has is said plainly, and the
        // widget does **not** quietly fall back to the default account. Falling back would
        // put a different account's money under this widget's label, which is precisely the
        // "plausible but outdated number" this class exists to prevent -- and worse, because
        // it would not even be the same account.
        val missing = metric == WidgetMetric.BALANCE && account != null && value == null
        views.setTextViewText(
            R.id.widget_footnote,
            if (missing) "$account is not in this ledger any more."
            else footnote(snapshot, nowEpochMs, redacted),
        )
        return views
    }

    /**
     * Several balances, one row each, in a list that scrolls.
     *
     * Every chosen account has a row. The list used to stop at six and say how many it had
     * left out; a list the launcher scrolls has no reason to leave any out.
     */
    private fun renderRows(
        context: Context,
        snapshot: WidgetSnapshot?,
        accounts: List<String>,
        redacted: Boolean,
        nowEpochMs: Long,
        widgetId: Int,
        option: WidgetOption,
        sizes: Bundle?,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_balances)
        val palette = WidgetPalette.of(context)
        views.paint(palette)
        val shape = shapeOf(context, widgetId, sizes)
        val basis = effectiveBasis(option, snapshot)
        views.bindBasis(context, WidgetMetric.BALANCE.provider, widgetId, basis, palette, shape)
        views.setTextViewText(R.id.widget_label, WidgetMetric.BALANCE.label)
        views.setOnClickPendingIntent(
            R.id.widget_root,
            launchIntent(context, snapshot, WidgetMetric.BALANCE),
        )
        views.setOnClickPendingIntent(R.id.widget_add, addIntent(context, snapshot))

        // The rows are a list the launcher scrolls, filled by [WidgetRowsService] from
        // the same cache. It used to be six rows and "N more not shown". The widget id is in
        // the intent's data, not only its extras, because the launcher keeps one adapter per
        // distinct intent and two widgets must not share one.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            // The rows travel inside the update itself. The service form below makes the system treat
            // the update as a "legacy list" one: it tells the launcher only that something changed,
            // and the launcher has to ask for the views, which a launcher can do late or not at all,
            // so a tap on the basis row redrew the figures but the widget on screen stayed as it was.
            views.setRemoteAdapter(R.id.widget_list, rowItems(context, accounts, snapshot, redacted, palette, option))
        } else {
            val rows = Intent(context, WidgetRowsService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            rows.data = android.net.Uri.parse(rows.toUri(Intent.URI_INTENT_SCHEME))
            @Suppress("DEPRECATION") // The collection API that replaces it is API 31; minSdk is 29.
            views.setRemoteAdapter(R.id.widget_list, rows)
        }
        views.setEmptyView(R.id.widget_list, R.id.widget_list_empty)
        val height = listHeightDp(context, widgetId, sizes, shape)
        views.fillStillRows(context, accounts, snapshot, redacted, palette, option, height)
        // A row is part of the widget, so tapping one opens the journal like the rest of it.
        views.setPendingIntentTemplate(
            R.id.widget_list,
            launchIntent(context, snapshot, WidgetMetric.BALANCE),
        )

        if (snapshot == null) {
            views.setTextViewText(R.id.widget_footnote, "Open the app once to set this up.")
            return views
        }

        val missing = accounts.filter { snapshot.balances[it] == null && snapshot.holdings[it].isNullOrEmpty() }
        views.setTextViewText(
            R.id.widget_footnote,
            if (missing.isNotEmpty()) {
                missing.joinToString(", ") + " is not in this ledger any more."
            } else {
                footnote(snapshot, nowEpochMs, redacted)
            },
        )
        return views
    }

    /**
     * The rows drawn into the list's empty view, which is what shows where Android will not fill the list: inside
     * another app's widget. They cannot scroll, so those that do not fit are counted on the last line.
     */
    private fun RemoteViews.fillStillRows(
        context: Context,
        accounts: List<String>,
        snapshot: WidgetSnapshot?,
        redacted: Boolean,
        palette: WidgetPalette,
        option: WidgetOption,
        heightDp: Int,
    ) {
        removeAllViews(R.id.widget_list_empty)
        val rows = accounts.map { row(context, it, snapshot, redacted, palette, option, inList = false) }
        val lines = accounts.map { account ->
            snapshot?.let { figureFor(it, account, option) }?.let { widgetFigure(it).lines().size } ?: 1
        }
        val fit = stillRowsThatFit(lines, heightDp, context.resources.configuration.fontScale)
        rows.take(fit).forEach { addView(R.id.widget_list_empty, it) }
        if (fit < rows.size) {
            val more = RemoteViews(context.packageName, R.layout.widget_balance_row)
            more.setTextTint(R.id.row_account, palette) { it.label }
            val left = (rows.size - fit).toString()
            more.setTextViewText(R.id.row_account, context.getString(R.string.widget_more_in_app, left))
            addView(R.id.widget_list_empty, more)
        }
    }

    /**
     * What is left for the rows under the header and footnote, or 0 where the launcher gives no height.
     *
     * shortcut: worked out when the widget is drawn, and a resize redraws only when its shape changes; draw
     * again for every height step if a place that shows these rows is found to resize them.
     */
    private fun listHeightDp(context: Context, widgetId: Int, sizes: Bundle?, shape: WidgetShape): Int {
        val options = sizes ?: runCatching {
            AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
        }.getOrNull() ?: return 0
        val landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        // Upright, a widget has the larger of the two heights reported.
        val height = options.getInt(
            if (landscape) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
            else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,
            0,
        )
        val around = if (shape.basisRow) AROUND_ROWS_WITH_BASIS_DP else AROUND_ROWS_DP
        // The title and footnote grow with the font too.
        val grown = (AROUND_TEXT_DP * (context.resources.configuration.fontScale - 1)).toInt().coerceAtLeast(0)
        return if (height == 0) 0 else (height - around - grown).coerceAtLeast(1)
    }

    /** How many rows, of [lines] text lines each, to draw in [heightDp]; one line is kept for "N more". */
    internal fun stillRowsThatFit(lines: List<Int>, heightDp: Int, fontScale: Float = 1f): Int {
        if (heightDp == 0) return minOf(lines.size, ROWS_WHEN_UNKNOWN)
        val line = kotlin.math.ceil(LINE_DP * fontScale).toInt()
        val row = ROW_PADDING_DP + line
        val heights = lines.map { row + (it - 1) * line }
        if (heights.sum() <= heightDp) return lines.size
        var used = row
        return heights.takeWhile { used += it; used <= heightDp }.size
    }

    private const val AROUND_ROWS_WITH_BASIS_DP = 110
    private const val AROUND_ROWS_DP = 76
    private const val AROUND_TEXT_DP = 40
    private const val ROW_PADDING_DP = 6
    private const val LINE_DP = 18
    private const val ROWS_WHEN_UNKNOWN = 2

    /** The rows as items carried in the update itself (API 31), the same rows [WidgetRowsService] gives. */
    @androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.S)
    private fun rowItems(
        context: Context,
        accounts: List<String>,
        snapshot: WidgetSnapshot?,
        redacted: Boolean,
        palette: WidgetPalette,
        option: WidgetOption,
    ): RemoteViews.RemoteCollectionItems {
        val items = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1)
        accounts.forEach { account ->
            items.addItem(account.hashCode().toLong(), row(context, account, snapshot, redacted, palette, option))
        }
        return items.build()
    }

    /**
     * One row of the multi-account widget, for [WidgetRowsService].
     *
     * An account the ledger no longer has keeps its row and shows an em dash: the row names
     * an account, so putting some other account's money beside that name would be worse than
     * showing nothing.
     */
    internal fun row(
        context: Context,
        account: String,
        snapshot: WidgetSnapshot?,
        redacted: Boolean,
        palette: WidgetPalette,
        option: WidgetOption = WidgetOption(),
        inList: Boolean = true,
    ): RemoteViews {
        val row = RemoteViews(context.packageName, R.layout.widget_balance_row)
        row.setTextTint(R.id.row_account, palette) { it.label }
        row.setTextTint(R.id.row_amount, palette) { it.value }
        row.setTextViewText(R.id.row_account, account.substringAfterLast(':'))
        val value = snapshot?.let { figureFor(it, account, option) }
        row.setTextViewText(
            R.id.row_amount,
            when {
                value == null -> "—"
                redacted -> "•••"
                else -> widgetFigure(value)
            },
        )
        // Only a row of a list may have a fill-in intent.
        if (inList) row.setOnClickFillInIntent(R.id.row_root, Intent())
        return row
    }

    /** The basis a widget is showing: its own choice, else the one the app was set to, else market value. */
    internal fun effectiveBasis(option: WidgetOption, snapshot: WidgetSnapshot?): Valuation =
        option.basis
            ?: snapshot?.valuation?.let { runCatching { Valuation.valueOf(it) }.getOrNull() }
            ?: Valuation.VALUE

    private fun basisViewId(basis: Valuation): Int = when (basis) {
        Valuation.UNITS -> R.id.widget_basis_units
        Valuation.COST -> R.id.widget_basis_cost
        Valuation.VALUE -> R.id.widget_basis_value
    }

    private fun basisBackgroundId(basis: Valuation): Int = when (basis) {
        Valuation.UNITS -> R.id.widget_basis_units_bg
        Valuation.COST -> R.id.widget_basis_cost_bg
        Valuation.VALUE -> R.id.widget_basis_value_bg
    }

    /**
     * The Units, At cost and Market value row on the widget itself, drawn the way the app's
     * connected buttons are: three segments side by side, the outer corners round, the chosen one
     * filled with the app's sage container, the others on the raised paper.
     *
     * Tapping one asks the widget's provider to show that basis, for this widget only. The row is left
     * out on a widget too short to hold it beside the figure.
     */
    private fun RemoteViews.bindBasis(
        context: Context,
        provider: Class<out MetricWidget>,
        widgetId: Int,
        selected: Valuation,
        palette: WidgetPalette,
        shape: WidgetShape,
    ) {
        setShown(R.id.widget_basis, shape.basisRow)
        if (!shape.basisRow) return
        Valuation.entries.forEach { basis ->
            val id = basisViewId(basis)
            val on = basis == selected
            setFilterTint(basisBackgroundId(basis), palette) { if (on) it.segmentOn else it.segment }
            setTextViewText(id, basis.label)
            // With no tick, a screen reader is told which one is chosen in words.
            val spoken = if (on) R.string.widget_basis_chosen else R.string.widget_basis_show
            setContentDescription(id, context.getString(spoken, basis.label))
            setTextTint(id, palette) { if (on) it.segmentOnText else it.label }
            val intent = Intent(context, provider)
                .setAction(MetricWidget.ACTION_BASIS)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                .putExtra(MetricWidget.EXTRA_BASIS, basis.name)
            setOnClickPendingIntent(
                id,
                PendingIntent.getBroadcast(
                    context,
                    BASIS_REQUEST + widgetId * BASES + basis.ordinal,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        }
    }

    /**
     * What the widget's size and place allow it to draw; one whose size is not known gets the basis row
     * and the ordinary figure.
     *
     * [sizes] are the options the launcher just reported, which a resize passes along: reading them
     * again from the manager while the widget is still being dragged can return the size from a
     * step before, and the row then comes and goes.
     */
    private fun shapeOf(context: Context, widgetId: Int, sizes: Bundle?): WidgetShape {
        val options = sizes ?: runCatching {
            AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
        }.getOrNull()
        return WidgetShape.of(
            options ?: Bundle.EMPTY,
            landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE,
        )
    }

    /**
     * The launcher reports the height twice: the smaller one is what the widget gets held upright
     * and the larger one held on its side. The row has to be judged by the one in use.
     */
    internal fun basisRowFits(minHeightDp: Int, maxHeightDp: Int, landscape: Boolean): Boolean {
        val height = if (landscape) maxHeightDp else minHeightDp
        return height == 0 || height >= MIN_HEIGHT_FOR_BASIS_DP
    }

    /**
     * Whether there is room for the larger figure and the double rule under it, beside everything else.
     *
     * As Android documents the sizes: upright, a widget has the smaller width and the larger height; on its
     * side, the larger width and the smaller height.
     */
    internal fun isRoomy(
        minWidthDp: Int,
        maxWidthDp: Int,
        minHeightDp: Int,
        maxHeightDp: Int,
        landscape: Boolean,
    ): Boolean = (if (landscape) maxWidthDp else minWidthDp) >= ROOMY_WIDTH_DP &&
        (if (landscape) minHeightDp else maxHeightDp) >= ROOMY_HEIGHT_DP

    /**
     * Whether [figure] fits one line of a roomy widget at the ordinary size, so the larger line it is given
     * can grow and is never cut. The digits are monospaced, 0.6 of the text size each.
     */
    internal fun fitsLargeLine(figure: String, fontScale: Float): Boolean =
        '\n' !in figure && figure.length * 0.6f * ORDINARY_FIGURE_SP * fontScale <= ROOMY_WIDTH_DP - FIGURE_MARGINS_DP

    /**
     * The figure, in the larger line where the widget has the room and the figure is one short line, and in the
     * ordinary two otherwise. Net worth is a total, so it is double-ruled where there is room for that.
     */
    private fun RemoteViews.bindFigure(
        context: Context,
        figure: String,
        metric: WidgetMetric,
        palette: WidgetPalette,
        shape: WidgetShape,
    ) {
        val large = shape.roomy && fitsLargeLine(figure, context.resources.configuration.fontScale)
        listOf(R.id.widget_value to !large, R.id.widget_value_large to large).forEach { (id, shown) ->
            setTextTint(id, palette) { it.value }
            setTextViewText(id, figure)
            setShown(id, shown)
        }
        setFilterTint(R.id.widget_total_rule, palette) { it.value }
        setShown(R.id.widget_total_rule, shape.roomy && metric == WidgetMetric.NET_WORTH)
    }

    private fun RemoteViews.setShown(viewId: Int, shown: Boolean) =
        setViewVisibility(viewId, if (shown) android.view.View.VISIBLE else android.view.View.GONE)

    private const val ROOMY_WIDTH_DP = 220
    private const val ROOMY_HEIGHT_DP = 150
    private const val ORDINARY_FIGURE_SP = 22

    /** The rule and the space each side of the figure in widget_metric.xml. */
    private const val FIGURE_MARGINS_DP = 34

    private const val BASIS_REQUEST = 1000
    private const val BASES = 3
    private const val MIN_HEIGHT_FOR_BASIS_DP = 90

    /**
     * Sets a text colour. Where [palette] carries a dark set (Android 14 and later) both go with the
     * update and the launcher picks, so a change of light or dark shows without a redraw.
     */
    private fun RemoteViews.setTextTint(viewId: Int, palette: WidgetPalette, pick: (WidgetPalette) -> Int) =
        tint(viewId, "setTextColor", palette, pick)

    /** Sets the colour filter of an image, the way [setTextTint] sets a text colour. */
    private fun RemoteViews.setFilterTint(viewId: Int, palette: WidgetPalette, pick: (WidgetPalette) -> Int) =
        tint(viewId, "setColorFilter", palette, pick)

    private fun RemoteViews.tint(viewId: Int, method: String, palette: WidgetPalette, pick: (WidgetPalette) -> Int) {
        val night = palette.night
        if (night != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            setColorInt(viewId, method, pick(palette), pick(night))
        } else {
            setInt(viewId, method, pick(palette))
        }
    }

    /**
     * Colours one widget from the app's appearance settings.
     *
     * The paper and the rule are tinted rather than set as background colours: a tint works on
     * every supported API, where `setBackgroundTintList` needs 31, and it keeps the rounded
     * corners a flat background colour would lose.
     */
    private fun RemoteViews.paint(palette: WidgetPalette) {
        setFilterTint(R.id.widget_paper, palette) { it.paper }
        setFilterTint(R.id.widget_rule, palette) { it.rule }
        setTextTint(R.id.widget_label, palette) { it.label }
        setTextTint(R.id.widget_footnote, palette) { it.footnote }
        setFilterTint(R.id.widget_add_ground, palette) { it.rule }
        setTextTint(R.id.widget_add, palette) { it.onRule }
    }

    /**
     * The line under the figure, which is doing more work than it looks.
     *
     * Order matters: a stale or broken ledger is said **first**, because the reason to read
     * this line at all is to find out whether to trust the number above it.
     */
    private fun footnote(snapshot: WidgetSnapshot, nowEpochMs: Long, redacted: Boolean): String {
        val time = SimpleDateFormat("d MMM HH:mm", Locale.getDefault())
            .format(Date(snapshot.generatedAtEpochMs))
        return when {
            !snapshot.clean ->
                "${snapshot.projectTitle} has errors to review · $time"
            snapshot.isStale(nowEpochMs) ->
                "Out of date, from $time. Open the app to refresh."
            redacted -> "Hidden · $time"
            else -> "${snapshot.projectTitle} · $time"
        }
    }

    /**
     * Whether amounts should be hidden.
     *
     * Two reasons, and the second is not a setting: the user asked for it, or the widget is
     * on the **lock screen**, where the platform says so and where anyone who picks the
     * phone up can read it (docs/dev/threat-model.md — no secrets in widget previews).
     */
    fun shouldRedact(context: Context, widgetId: Int, userPreference: Boolean): Boolean {
        if (userPreference) return true
        val options: Bundle = runCatching {
            AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
        }.getOrNull() ?: return false
        val category = options.getInt(
            AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,
            AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
        )
        return category == AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD
    }

    /**
     * Where tapping a widget goes.
     *
     * The project id travels in the intent, and `MainActivity` checks it against the projects
     * that actually exist before opening anything: a widget left behind by a deleted project
     * must not be able to name a directory and have the app take its word for it.
     */
    private fun launchIntent(
        context: Context,
        snapshot: WidgetSnapshot?,
        metric: WidgetMetric,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_PROJECT, snapshot?.projectId)
            // Each widget opens where its own figure lives: a balance is a line in the
            // journal, and net worth is the headline on Home. Both used to land on Balances,
            // which answered a question the user had not asked.
            putExtra(
                EXTRA_SURFACE,
                when (metric) {
                    WidgetMetric.BALANCE -> SURFACE_JOURNAL
                    WidgetMetric.NET_WORTH -> SURFACE_HOME
                },
            )
        }
        return PendingIntent.getActivity(
            context,
            metric.ordinal,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /**
     * The + on every widget: straight to the entry form. It replaced a widget that did
     * only this. Its own request code, so it does not replace the intent that opens the
     * widget's figure.
     */
    private fun addIntent(context: Context, snapshot: WidgetSnapshot?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_PROJECT, snapshot?.projectId)
            putExtra(EXTRA_SURFACE, SURFACE_ADD)
        }
        return PendingIntent.getActivity(
            context,
            ADD_REQUEST,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private const val ADD_REQUEST = 100

    const val EXTRA_PROJECT = "bca_widget_project"
    const val EXTRA_SURFACE = "bca_widget_surface"
    const val SURFACE_ADD = "ADD"
    const val SURFACE_BALANCES = "BALANCES"
    const val SURFACE_JOURNAL = "JOURNAL"
    const val SURFACE_HOME = "HOME"
}

/**
 * The figure for [account] as this widget is set to show it.
 *
 * Without a choice of basis or commodities this is the text the cache already holds, exactly as
 * before. With one, it is built from the account's holdings: only the chosen commodities, on the
 * chosen basis, added up per currency and formatted the way the ledger writes numbers. A cache
 * with no holdings for the account (written before they were kept) can only show what it has, so
 * the choice is ignored rather than showing nothing.
 */
internal fun figureFor(snapshot: WidgetSnapshot, account: String, option: WidgetOption): String? {
    val holdings = snapshot.holdings[account].orEmpty()
    val chosen = option.commodities[account].orEmpty()
    if (holdings.isEmpty() || (option.basis == null && chosen.isEmpty())) return snapshot.balances[account]
    val basis = option.basis
        ?: snapshot.valuation?.let {
            runCatching { io.github.pintofi.beanbook.core.domain.Valuation.valueOf(it) }.getOrNull()
        }
        ?: io.github.pintofi.beanbook.core.domain.Valuation.VALUE
    val picked = if (chosen.isEmpty()) holdings else holdings.filter { it.commodity in chosen }
    if (picked.isEmpty()) return null
    val summed = io.github.pintofi.beanbook.core.domain.LedgerSummary.sumByCurrency(picked.flatMap { it.of(basis) })
    return io.github.pintofi.beanbook.core.domain.LedgerSummary.format(summed, snapshot.formatting.toLedgerFormat())
}

/**
 * A figure a widget can show whole, in its one-figure box or a balance row.
 *
 * In Units a net worth is one line per commodity, and the widget's two lines showed whichever
 * of them landed in the middle of the box -- "80.00 EGF-E" under "Net worth", with the
 * operating currency cut off above it. Two lines or fewer are shown as they are; more become
 * the first line and how many were left out, the same "+N more" Home uses. Nothing is
 * reformatted: the lines are the ledger's own.
 */
internal fun widgetFigure(value: String): String {
    val lines = value.lines().filter { it.isNotBlank() }
    return if (lines.size <= WIDGET_FIGURE_LINES) {
        lines.joinToString("\n")
    } else {
        lines.first() + "\n+${lines.size - 1} more"
    }
}

private const val WIDGET_FIGURE_LINES = 2
