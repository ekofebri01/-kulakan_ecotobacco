package com.aistudio.ecotobacco.kfzqw.widget

import android.content.Context
import androidx.core.content.edit
import com.aistudio.ecotobacco.kfzqw.data.local.entities.TransactionEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class WidgetKulakanPeriod(
    val key: String,
    val label: String,
    val widgetLabel: String,
    val shortBadge: String
) {
    TODAY(
        key = "today",
        label = "Hari Ini",
        widgetLabel = "KULAKAN HARI INI",
        shortBadge = "Hari Ini"
    ),
    WEEK(
        key = "week",
        label = "Minggu Ini",
        widgetLabel = "KULAKAN MINGGU INI",
        shortBadge = "Minggu Ini"
    ),
    MONTH(
        key = "month",
        label = "Bulan Ini",
        widgetLabel = "KULAKAN BULAN INI",
        shortBadge = "Bulan Ini"
    ),
    ALL_TIME(
        key = "all_time",
        label = "Semua",
        widgetLabel = "TOTAL KULAKAN",
        shortBadge = "Semua"
    );

    companion object {
        fun fromKey(key: String?): WidgetKulakanPeriod {
            return entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: MONTH
        }
    }
}

data class WidgetDisplayConfig(
    val headerTitle: String = DEFAULT_HEADER_TITLE,
    val kulakanPeriod: WidgetKulakanPeriod = WidgetKulakanPeriod.MONTH,
    val showKulakanCard: Boolean = true,
    val showKulakanStats: Boolean = true,
    val showPlansCard: Boolean = true,
    val showStockCard: Boolean = true,
    val showInputButton: Boolean = true,
    val showPlanButton: Boolean = true,
    val showTimestampAndBadge: Boolean = true,
    val showRefreshButton: Boolean = true
) {
    fun hasAnyMetricCard(): Boolean = showKulakanCard || showPlansCard || showStockCard

    fun hasSecondaryCards(): Boolean = showPlansCard || showStockCard

    fun hasAnyActionButton(): Boolean = showInputButton || showPlanButton

    fun resolvedFullTitle(): String = headerTitle.trim().ifBlank { DEFAULT_HEADER_TITLE }

    fun resolvedCompactTitle(): String {
        val cleaned = headerTitle.trim()
        return if (cleaned.isEmpty() || cleaned.equals(DEFAULT_HEADER_TITLE, ignoreCase = true)) {
            "ECO"
        } else {
            cleaned
        }
    }

    fun activeSectionCount(): Int {
        var count = 0
        if (showKulakanCard) count++
        if (showPlansCard) count++
        if (showStockCard) count++
        if (showInputButton) count++
        if (showPlanButton) count++
        return count
    }

    companion object {
        const val DEFAULT_HEADER_TITLE = "ECO TOBACCO"
        const val MAX_HEADER_LENGTH = 24
    }
}

object WidgetDisplayConfigStore {
    private const val PREFS_NAME = "eco_widget_prefs"
    private const val KEY_HEADER_TITLE = "widget_header_title"
    private const val KEY_KULAKAN_PERIOD = "widget_kulakan_period"
    private const val KEY_SHOW_KULAKAN_CARD = "widget_show_kulakan_card"
    private const val KEY_SHOW_KULAKAN_STATS = "widget_show_kulakan_stats"
    private const val KEY_SHOW_PLANS_CARD = "widget_show_plans_card"
    private const val KEY_SHOW_STOCK_CARD = "widget_show_stock_card"
    private const val KEY_SHOW_INPUT_BTN = "widget_show_input_btn"
    private const val KEY_SHOW_PLAN_BTN = "widget_show_plan_btn"
    private const val KEY_SHOW_TIMESTAMP_BADGE = "widget_show_timestamp_badge"
    private const val KEY_SHOW_REFRESH_BTN = "widget_show_refresh_btn"

    fun load(context: Context): WidgetDisplayConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawTitle = prefs.getString(KEY_HEADER_TITLE, WidgetDisplayConfig.DEFAULT_HEADER_TITLE)
            ?.trim()
            ?.take(WidgetDisplayConfig.MAX_HEADER_LENGTH)
            .orEmpty()
        return WidgetDisplayConfig(
            headerTitle = rawTitle.ifBlank { WidgetDisplayConfig.DEFAULT_HEADER_TITLE },
            kulakanPeriod = WidgetKulakanPeriod.fromKey(prefs.getString(KEY_KULAKAN_PERIOD, null)),
            showKulakanCard = prefs.getBoolean(KEY_SHOW_KULAKAN_CARD, true),
            showKulakanStats = prefs.getBoolean(KEY_SHOW_KULAKAN_STATS, true),
            showPlansCard = prefs.getBoolean(KEY_SHOW_PLANS_CARD, true),
            showStockCard = prefs.getBoolean(KEY_SHOW_STOCK_CARD, true),
            showInputButton = prefs.getBoolean(KEY_SHOW_INPUT_BTN, true),
            showPlanButton = prefs.getBoolean(KEY_SHOW_PLAN_BTN, true),
            showTimestampAndBadge = prefs.getBoolean(KEY_SHOW_TIMESTAMP_BADGE, true),
            showRefreshButton = prefs.getBoolean(KEY_SHOW_REFRESH_BTN, true)
        )
    }

    fun save(context: Context, config: WidgetDisplayConfig) {
        val sanitizedTitle = config.headerTitle
            .trim()
            .take(WidgetDisplayConfig.MAX_HEADER_LENGTH)
            .ifBlank { WidgetDisplayConfig.DEFAULT_HEADER_TITLE }

        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_HEADER_TITLE, sanitizedTitle)
            putString(KEY_KULAKAN_PERIOD, config.kulakanPeriod.key)
            putBoolean(KEY_SHOW_KULAKAN_CARD, config.showKulakanCard)
            putBoolean(KEY_SHOW_KULAKAN_STATS, config.showKulakanStats)
            putBoolean(KEY_SHOW_PLANS_CARD, config.showPlansCard)
            putBoolean(KEY_SHOW_STOCK_CARD, config.showStockCard)
            putBoolean(KEY_SHOW_INPUT_BTN, config.showInputButton)
            putBoolean(KEY_SHOW_PLAN_BTN, config.showPlanButton)
            putBoolean(KEY_SHOW_TIMESTAMP_BADGE, config.showTimestampAndBadge)
            putBoolean(KEY_SHOW_REFRESH_BTN, config.showRefreshButton)
        }
    }

    fun reset(context: Context): WidgetDisplayConfig {
        val defaults = WidgetDisplayConfig()
        save(context, defaults)
        return defaults
    }
}

object WidgetMetricsCalculator {

    fun filterTransactionsByPeriod(
        transactions: List<TransactionEntity>,
        period: WidgetKulakanPeriod,
        nowMillis: Long = System.currentTimeMillis()
    ): List<TransactionEntity> {
        val active = transactions.filter { !it.isDeleted }
        if (period == WidgetKulakanPeriod.ALL_TIME) return active

        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return when (period) {
            WidgetKulakanPeriod.TODAY -> {
                val targetYear = cal.get(Calendar.YEAR)
                val targetDay = cal.get(Calendar.DAY_OF_YEAR)
                active.filter { tx ->
                    cal.timeInMillis = tx.date
                    cal.get(Calendar.YEAR) == targetYear && cal.get(Calendar.DAY_OF_YEAR) == targetDay
                }
            }
            WidgetKulakanPeriod.WEEK -> {
                // Start of current week (Monday) or last 7 days rolling — aligned with start of calendar day 6 days ago
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.add(Calendar.DAY_OF_YEAR, -6)
                val startMillis = cal.timeInMillis
                active.filter { tx -> tx.date >= startMillis }
            }
            WidgetKulakanPeriod.MONTH -> {
                val currentMonth = cal.get(Calendar.MONTH)
                val currentYear = cal.get(Calendar.YEAR)
                active.filter { tx ->
                    cal.timeInMillis = tx.date
                    cal.get(Calendar.MONTH) == currentMonth && cal.get(Calendar.YEAR) == currentYear
                }
            }
            WidgetKulakanPeriod.ALL_TIME -> active
        }
    }

    fun formatPeriodBadge(
        period: WidgetKulakanPeriod,
        isFullWidth: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val localeId = Locale("id", "ID")
        val date = Date(nowMillis)
        return when (period) {
            WidgetKulakanPeriod.TODAY -> {
                val fmt = if (isFullWidth) SimpleDateFormat("dd MMM yyyy", localeId) else SimpleDateFormat("dd MMM", localeId)
                fmt.format(date)
            }
            WidgetKulakanPeriod.WEEK -> if (isFullWidth) "7 Hari Terakhir" else "7 Hari"
            WidgetKulakanPeriod.MONTH -> {
                val fmt = if (isFullWidth) SimpleDateFormat("MMMM yyyy", localeId) else SimpleDateFormat("MMM yyyy", localeId)
                fmt.format(date)
            }
            WidgetKulakanPeriod.ALL_TIME -> if (isFullWidth) "Semua Waktu" else "Semua"
        }
    }
}
