package com.aistudio.ecotobacco.kfzqw.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.aistudio.ecotobacco.kfzqw.MainActivity
import com.aistudio.ecotobacco.kfzqw.R
import com.aistudio.ecotobacco.kfzqw.data.local.TobaccoDatabase
import com.aistudio.ecotobacco.kfzqw.ui.Routes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TobaccoAppWidgetProvider : AppWidgetProvider() {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateAppWidget(context, appWidgetManager, appWidgetId)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WIDGET || intent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val thisWidget = ComponentName(context, TobaccoAppWidgetProvider::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(thisWidget)
            for (appWidgetId in appWidgetIds) {
                updateAppWidget(context, appWidgetManager, appWidgetId)
            }
        }
    }

    private data class WidgetData(
        val totalKulakanAmount: Double = 0.0,
        val totalKulakanCount: Int = 0,
        val totalKulakanQty: Double = 0.0,
        val activePlansCount: Int = 0,
        val pendingItemsCount: Int = 0,
        val totalProductsCount: Int = 0,
        val lastUpdateTime: String? = null
    )

    private fun updateAppWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int
    ) {
        try {
            val config = WidgetDisplayConfigStore.load(context)

            // Commit immediate initial layout with current config
            val initialViews = createResponsiveRemoteViews(context, appWidgetManager, appWidgetId, null, config)
            appWidgetManager.updateAppWidget(appWidgetId, initialViews)

            // Asynchronously fetch live data and update metrics
            scope.launch {
                try {
                    val dao = TobaccoDatabase.getDatabase(context).tobaccoDao()
                    val products = dao.getAllProductsDirect()
                    val transactions = dao.getAllTransactionsDirect()
                    val plans = dao.getAllProcurementPlansDirect()

                    val filteredTx = WidgetMetricsCalculator.filterTransactionsByPeriod(
                        transactions = transactions,
                        period = config.kulakanPeriod
                    )

                    val totalKulakanAmount = filteredTx.sumOf { it.total }
                    val totalKulakanCount = filteredTx.size
                    val totalKulakanQty = filteredTx.sumOf { it.quantity }

                    val activePlansCount = plans.size
                    val pendingItemsCount = plans.sumOf { plan -> plan.items.count { !it.isBought } }
                    val totalProductsCount = products.size

                    val timeFormat = SimpleDateFormat("HH:mm 'WIB'", Locale.getDefault())
                    val lastUpdateTime = timeFormat.format(Date())

                    val data = WidgetData(
                        totalKulakanAmount = totalKulakanAmount,
                        totalKulakanCount = totalKulakanCount,
                        totalKulakanQty = totalKulakanQty,
                        activePlansCount = activePlansCount,
                        pendingItemsCount = pendingItemsCount,
                        totalProductsCount = totalProductsCount,
                        lastUpdateTime = lastUpdateTime
                    )

                    val updatedViews = createResponsiveRemoteViews(context, appWidgetManager, appWidgetId, data, config)
                    appWidgetManager.updateAppWidget(appWidgetId, updatedViews)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun createResponsiveRemoteViews(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        data: WidgetData?,
        config: WidgetDisplayConfig
    ): RemoteViews {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val viewMapping = mapOf(
                SizeF(70f, 60f) to buildRemoteViewsForLayout(context, R.layout.widget_tobacco_tiny, data, config),
                SizeF(110f, 40f) to buildRemoteViewsForLayout(context, R.layout.widget_tobacco_compact, data, config),
                SizeF(110f, 90f) to buildRemoteViewsForLayout(context, R.layout.widget_tobacco_medium, data, config),
                SizeF(200f, 90f) to buildRemoteViewsForLayout(context, R.layout.widget_tobacco_dashboard, data, config)
            )
            RemoteViews(viewMapping)
        } else {
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            val minWidth = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
            val minHeight = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) ?: 0
            val layoutId = when {
                minHeight < 80 && minWidth < 110 -> R.layout.widget_tobacco_tiny
                minHeight < 80 -> R.layout.widget_tobacco_compact
                minWidth < 200 || minHeight < 140 -> R.layout.widget_tobacco_medium
                else -> R.layout.widget_tobacco_dashboard
            }
            buildRemoteViewsForLayout(context, layoutId, data, config)
        }
    }

    private fun buildRemoteViewsForLayout(
        context: Context,
        layoutId: Int,
        data: WidgetData?,
        config: WidgetDisplayConfig
    ): RemoteViews {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        val views = RemoteViews(context.packageName, layoutId)
        val isDashboard = layoutId == R.layout.widget_tobacco_dashboard
        val isMedium = layoutId == R.layout.widget_tobacco_medium
        val isCompact = layoutId == R.layout.widget_tobacco_compact
        val isTiny = layoutId == R.layout.widget_tobacco_tiny

        // 1. Header Brand Title & Period Badge
        views.setTextViewText(
            R.id.widget_tv_brand,
            if (isDashboard || isMedium) config.resolvedFullTitle() else config.resolvedCompactTitle()
        )
        views.setTextViewText(
            R.id.widget_tv_month_badge,
            WidgetMetricsCalculator.formatPeriodBadge(config.kulakanPeriod, isFullWidth = isDashboard)
        )
        views.setTextViewText(
            R.id.widget_tv_kulakan_label,
            if (isDashboard || isMedium) {
                config.kulakanPeriod.widgetLabel
            } else {
                when (config.kulakanPeriod) {
                    WidgetKulakanPeriod.TODAY -> "HARI INI"
                    WidgetKulakanPeriod.WEEK -> "7 HARI"
                    WidgetKulakanPeriod.MONTH -> "KULAKAN"
                    WidgetKulakanPeriod.ALL_TIME -> "TOTAL"
                }
            }
        )

        // 2. Apply User Display Preferences Safely per Layout
        views.setViewVisibility(R.id.btn_widget_refresh, if (config.showRefreshButton) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_tv_kulakan_stats, if (config.showKulakanStats) View.VISIBLE else View.GONE)

        views.setViewVisibility(R.id.card_widget_hero, if (config.showKulakanCard) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.btn_widget_input_kulakan, if (config.showInputButton) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.btn_widget_bikin_rencana, if (config.showPlanButton) View.VISIBLE else View.GONE)
        views.setViewVisibility(
            R.id.widget_actions_spacer,
            if (config.showInputButton && config.showPlanButton) View.VISIBLE else View.GONE
        )
        views.setViewVisibility(
            R.id.widget_actions_row,
            if (config.hasAnyActionButton()) View.VISIBLE else View.GONE
        )

        when {
            isDashboard || isMedium -> {
                views.setViewVisibility(
                    R.id.widget_tv_month_badge,
                    if (config.showTimestampAndBadge) View.VISIBLE else View.GONE
                )
                if (isDashboard) {
                    views.setViewVisibility(
                        R.id.widget_tv_last_update,
                        if (config.showTimestampAndBadge) View.VISIBLE else View.GONE
                    )
                }

                views.setViewVisibility(R.id.card_widget_plans, if (config.showPlansCard) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.card_widget_stock, if (config.showStockCard) View.VISIBLE else View.GONE)
                views.setViewVisibility(
                    R.id.widget_secondary_spacer,
                    if (config.showPlansCard && config.showStockCard) View.VISIBLE else View.GONE
                )
                views.setViewVisibility(
                    R.id.widget_secondary_col,
                    if (config.hasSecondaryCards()) View.VISIBLE else View.GONE
                )
                views.setViewVisibility(
                    R.id.widget_grid_spacer,
                    if (config.showKulakanCard && config.hasSecondaryCards()) View.VISIBLE else View.GONE
                )
                views.setViewVisibility(
                    R.id.widget_content_grid,
                    if (config.hasAnyMetricCard()) View.VISIBLE else View.GONE
                )
            }
            isCompact -> {
                val showRightStub = config.hasAnyActionButton() || config.showRefreshButton
                views.setViewVisibility(R.id.card_widget_plans, if (config.showPlansCard) View.VISIBLE else View.GONE)
                views.setViewVisibility(
                    R.id.widget_grid_spacer,
                    if (config.showKulakanCard && config.showPlansCard) View.VISIBLE else View.GONE
                )
                views.setViewVisibility(
                    R.id.widget_content_grid,
                    if (config.showKulakanCard || config.showPlansCard) View.VISIBLE else View.GONE
                )
                views.setViewVisibility(
                    R.id.widget_ticket_tear_col,
                    if (showRightStub) View.VISIBLE else View.GONE
                )
                views.setViewVisibility(
                    R.id.widget_right_cluster,
                    if (showRightStub) View.VISIBLE else View.GONE
                )
            }
            isTiny -> {
                // Keep tiny compatibility stubs permanently GONE
            }
        }

        // 3. Action Click PendingIntents
        val quickKulakanIntent = Intent(context, QuickKulakanActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        views.setOnClickPendingIntent(
            R.id.btn_widget_input_kulakan,
            PendingIntent.getActivity(context, REQ_QUICK_KULAKAN, quickKulakanIntent, flags)
        )

        val quickPlanIntent = Intent(context, QuickPlanActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        views.setOnClickPendingIntent(
            R.id.btn_widget_bikin_rencana,
            PendingIntent.getActivity(context, REQ_QUICK_PLAN, quickPlanIntent, flags)
        )

        val refreshIntent = Intent(context, TobaccoAppWidgetProvider::class.java).apply {
            action = ACTION_REFRESH_WIDGET
        }
        views.setOnClickPendingIntent(
            R.id.btn_widget_refresh,
            PendingIntent.getBroadcast(context, REQ_REFRESH, refreshIntent, flags)
        )

        // Navigation actions: metric cards open standalone floating popups directly over launcher
        views.setOnClickPendingIntent(
            R.id.card_widget_hero,
            createQuickViewPendingIntent(context, QuickWidgetViewMode.KULAKAN, REQ_NAV_REPORTS, flags)
        )
        views.setOnClickPendingIntent(
            R.id.card_widget_plans,
            createQuickViewPendingIntent(context, QuickWidgetViewMode.PLANS, REQ_NAV_PLANS, flags)
        )
        views.setOnClickPendingIntent(
            R.id.card_widget_stock,
            createQuickViewPendingIntent(context, QuickWidgetViewMode.STOCK, REQ_NAV_PRODUCTS, flags)
        )
        views.setOnClickPendingIntent(
            R.id.widget_header,
            createNavPendingIntent(context, Routes.HOME, REQ_NAV_HOME, flags)
        )

        // 4. Populate Dynamic Metrics
        if (data != null) {
            views.setTextViewText(
                R.id.widget_tv_total_kulakan_amount,
                formatRupiah(data.totalKulakanAmount)
            )

            views.setTextViewText(
                R.id.widget_tv_kulakan_stats,
                when (layoutId) {
                    R.layout.widget_tobacco_dashboard -> {
                        "${data.totalKulakanCount} Transaksi • ${formatDecimal(data.totalKulakanQty)} kg"
                    }
                    R.layout.widget_tobacco_tiny -> {
                        "${data.totalKulakanCount} Trx"
                    }
                    R.layout.widget_tobacco_compact -> {
                        "• ${data.totalKulakanCount} Trx"
                    }
                    else -> {
                        "${data.totalKulakanCount} Trx • ${formatDecimal(data.totalKulakanQty)} kg"
                    }
                }
            )

            views.setTextViewText(R.id.widget_tv_active_plans, "${data.activePlansCount} Rencana")
            views.setTextViewText(
                R.id.widget_tv_plan_items,
                if (isMedium || isCompact) {
                    if (data.pendingItemsCount > 0) "${data.pendingItemsCount} Belum Beli" else "Selesai"
                } else {
                    if (data.pendingItemsCount > 0) "${data.pendingItemsCount} Item Belum Beli" else "Semua Terbeli"
                }
            )
            views.setTextViewText(
                R.id.widget_tv_total_products,
                "${data.totalProductsCount} Produk"
            )

            if (data.lastUpdateTime != null) {
                views.setTextViewText(R.id.widget_tv_last_update, data.lastUpdateTime)
            }
        }

        return views
    }

    private fun createQuickViewPendingIntent(
        context: Context,
        mode: QuickWidgetViewMode,
        requestCode: Int,
        flags: Int
    ): PendingIntent {
        val intent = Intent(context, QuickWidgetViewActivity::class.java).apply {
            putExtra(QuickWidgetViewActivity.EXTRA_WIDGET_VIEW_MODE, mode.key)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
        }
        return PendingIntent.getActivity(context, requestCode, intent, flags)
    }

    private fun createNavPendingIntent(
        context: Context,
        route: String,
        requestCode: Int,
        flags: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(EXTRA_NAVIGATE_TO, route)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(context, requestCode, intent, flags)
    }

    private fun formatRupiah(amount: Double): String {
        return "Rp " + NumberFormat.getNumberInstance(Locale("id", "ID")).format(amount.toLong())
    }

    private fun formatDecimal(value: Double): String {
        return if (value % 1.0 == 0.0) {
            value.toLong().toString()
        } else {
            String.format(Locale.getDefault(), "%.1f", value)
        }
    }

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.ekofebri.ecotobacco.ACTION_REFRESH_WIDGET"
        const val EXTRA_NAVIGATE_TO = "navigate_to"

        private const val REQ_REFRESH = 101
        private const val REQ_NAV_HOME = 102
        private const val REQ_QUICK_KULAKAN = 103
        private const val REQ_QUICK_PLAN = 104
        private const val REQ_NAV_PRODUCTS = 105
        private const val REQ_NAV_PLANS = 106
        private const val REQ_NAV_REPORTS = 107

        fun notifyDataChanged(context: Context) {
            try {
                val appWidgetManager = AppWidgetManager.getInstance(context)
                val thisWidget = ComponentName(context, TobaccoAppWidgetProvider::class.java)
                val appWidgetIds = appWidgetManager.getAppWidgetIds(thisWidget)
                if (appWidgetIds.isEmpty()) return

                val intent = Intent(context, TobaccoAppWidgetProvider::class.java).apply {
                    action = ACTION_REFRESH_WIDGET
                }
                context.sendBroadcast(intent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
