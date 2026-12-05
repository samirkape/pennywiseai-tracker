package com.spendly.tracker.presentation.report

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.tracker.BuildConfig
import com.spendly.tracker.data.manager.PremiumManager
import com.spendly.tracker.data.preferences.UserPreferencesRepository
import com.spendly.tracker.data.repository.SalaryMonthOverrideRepository
import com.spendly.tracker.data.repository.TransactionRepository
import com.spendly.tracker.utils.DateRangeUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

internal sealed interface ReportExport {
    data object Writing : ReportExport
    data object Failed : ReportExport
    data class Saved(val uri: Uri, val report: MonthlyReport) : ReportExport
}

internal sealed interface ReportState {
    data object Loading : ReportState
    data object Failed : ReportState
    data class Ready(val report: MonthlyReport) : ReportState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MonthlyReportViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: TransactionRepository,
    userPreferences: UserPreferencesRepository,
    salaryOverrides: SalaryMonthOverrideRepository,
    private val premium: PremiumManager,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val preferences = context.getSharedPreferences("monthly_report", Context.MODE_PRIVATE)
    internal val baseCurrency = userPreferences.baseCurrency
    private val periodKind = savedState.getStateFlow("period_kind", ReportPeriodKind.CalendarMonth.name)
    private val periodsBack = savedState.getStateFlow("periods_back", 0L)
    internal val savedFilters = MutableStateFlow(readSavedFilters())
    private val accounts = savedState.getStateFlow("accounts", arrayListOf<String>())
    private val categories = savedState.getStateFlow("categories", arrayListOf<String>())
    private val refresh = MutableStateFlow(0)
    private var exportSnapshot: MonthlyReport? = null
    internal val exportStatus = MutableStateFlow<ReportExport?>(null)

    private val filters = combine(accounts, categories) { selectedAccounts, selectedCategories ->
        ReportFilters(selectedAccounts.toSet(), selectedCategories.toSet())
    }

    private val payPeriodSettings = combine(
        userPreferences.monthStartDay,
        userPreferences.useFixedBudgetPeriodEnd,
        userPreferences.budgetPeriodEndDay,
        salaryOverrides.overridesMap,
        userPreferences.salaryDayAdjustment,
        ::PayPeriodSettings,
    )

    internal val window = combine(periodKind, periodsBack, payPeriodSettings) { kind, offset, settings ->
        val today = LocalDate.now()
        fun period(periodOffset: Long) = when (ReportPeriodKind.valueOf(kind)) {
            ReportPeriodKind.CalendarMonth -> ReportPeriod.month(YearMonth.from(today).minusMonths(periodOffset))
            ReportPeriodKind.PayPeriod -> settings.period(today, periodOffset)
        }
        ReportWindow(period(offset), period(offset + 1), offset)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    internal val state = combine(window, refresh) { window, _ -> window?.period }
        .flatMapLatest { period ->
            if (period == null) return@flatMapLatest flowOf(ReportState.Loading)
            // The repository end time has second precision. Query through the next day,
            // then apply the report dates so the closing day's fractional seconds are included.
            combine(
                repository.getTransactionsWithSplitsFiltered(period.start, period.endInclusive.plusDays(1)),
                filters,
            ) { transactions, filters -> buildMonthlyReport(period, transactions, filters) }
                .map<MonthlyReport, ReportState> { ReportState.Ready(it) }
                .catch { emit(ReportState.Failed) }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReportState.Loading)

    internal val canTestPlus = BuildConfig.DEBUG && BuildConfig.FLAVOR == "standard"
    private val testPlus = MutableStateFlow(canTestPlus && preferences.getBoolean("test_plus", false))
    internal val isTestingPlus: StateFlow<Boolean> = testPlus.asStateFlow()
    internal val isPremium = if (canTestPlus) {
        combine(premium.isPremium, isTestingPlus) { owned, testing -> owned || testing }
            .stateIn(viewModelScope, SharingStarted.Eagerly, hasPlusAccess())
    } else {
        premium.isPremium
    }
    internal val formattedPrice = premium.formattedPrice
    internal val isPurchasing = premium.isPurchasing
    internal val isPurchasePending = premium.isPurchasePending
    internal val isRestoring = premium.isRestoring
    internal val purchaseError = premium.purchaseError

    internal fun selectPeriod(kind: ReportPeriodKind) {
        if (periodKind.value == kind.name) return
        savedState["periods_back"] = 0L
        savedState["period_kind"] = kind.name
    }

    internal fun movePeriod(periods: Long) {
        savedState["periods_back"] = (periodsBack.value + periods).coerceAtLeast(0)
    }

    internal fun retry() {
        refresh.update { it + 1 }
    }

    internal suspend fun loadCashFlow(period: ReportPeriod): ReportCashFlow =
        withContext(Dispatchers.Default) {
            val transactions = repository.getTransactionsWithSplitsFiltered(
                period.start, period.endInclusive.plusDays(1),
            ).first()
            buildReportCashFlow(period, transactions)
        }

    internal suspend fun compare(window: ReportWindow, filters: ReportFilters): ReportComparison =
        withContext(Dispatchers.Default) {
            check(hasPlusAccess())
            val (selected, previous) = window.comparisonPeriods(LocalDate.now())
            val transactions = repository.getTransactionsWithSplitsFiltered(
                minOf(previous.start, selected.start),
                maxOf(previous.endInclusive, selected.endInclusive).plusDays(1),
            ).first()
            check(hasPlusAccess())
            ReportComparison(
                selected,
                previous,
                compareSpending(
                    buildMonthlyReport(selected, transactions, filters).spending,
                    buildMonthlyReport(previous, transactions, filters).spending,
                ),
            )
        }

    internal fun applyFilters(filters: ReportFilters) {
        savedState["accounts"] = ArrayList(filters.accounts)
        savedState["categories"] = ArrayList(filters.categories)
    }

    internal fun saveFilters(): Boolean {
        if (!hasPlusAccess()) return false
        val filters = currentFilters()
        preferences.edit()
            .putStringSet("saved_accounts", filters.accounts)
            .putStringSet("saved_categories", filters.categories)
            .apply()
        savedFilters.value = filters
        return true
    }

    internal fun applySavedFilters() {
        if (!hasPlusAccess()) return
        savedFilters.value?.let(::applyFilters)
    }

    internal fun loadPurchaseOptions() = premium.connect()

    internal fun setTestPlus(enabled: Boolean) {
        if (!canTestPlus) return
        preferences.edit().putBoolean("test_plus", enabled).apply()
        testPlus.value = enabled
    }

    internal fun purchase(activity: Activity) {
        premium.clearError()
        premium.launchPurchaseFlow(activity)
    }

    internal suspend fun restore(): PremiumManager.RestoreResult {
        premium.clearError()
        return premium.restorePurchases()
    }

    internal fun prepareExport(): String? {
        if (!hasPlusAccess() || exportSnapshot != null || exportStatus.value == ReportExport.Writing) return null
        val report = (state.value as? ReportState.Ready)?.report ?: return null
        val selected = window.value ?: return null
        if (report.period != selected.period || selected.period.kind.name != periodKind.value ||
            selected.periodsBack != periodsBack.value || report.filters != currentFilters()
        ) return null
        if (report.spending.isEmpty()) return null
        exportSnapshot = report
        return report.period.suggestedPdfName()
    }

    internal fun finishExport(uri: Uri?) {
        val report = exportSnapshot
        exportSnapshot = null
        if (uri == null) return
        exportStatus.value = ReportExport.Writing
        viewModelScope.launch {
            exportStatus.value = if (report == null || !hasPlusAccess()) {
                ReportExport.Failed
            } else {
                withContext(Dispatchers.IO) {
                    try {
                        writeMonthlyReportPdf(context, uri, report)
                        ReportExport.Saved(uri, report)
                    } catch (_: IOException) {
                        ReportExport.Failed
                    } catch (_: SecurityException) {
                        ReportExport.Failed
                    } catch (_: IllegalArgumentException) {
                        ReportExport.Failed
                    }
                }
            }
        }
    }

    private fun currentFilters() = ReportFilters(accounts.value.toSet(), categories.value.toSet())

    private fun hasPlusAccess(): Boolean = premium.isPremium.value || (canTestPlus && testPlus.value)

    private fun readSavedFilters(): ReportFilters? {
        if (!preferences.contains("saved_accounts")) return null
        return ReportFilters(
            preferences.getStringSet("saved_accounts", emptySet()).orEmpty().toSet(),
            preferences.getStringSet("saved_categories", emptySet()).orEmpty().toSet(),
        )
    }
}

private data class PayPeriodSettings(
    val startDay: Int,
    val useFixedEnd: Boolean,
    val endDay: Int,
    val overrides: Map<String, Int>,
    val adjustment: DateRangeUtils.SalaryDayAdjustment,
) {
    fun period(today: LocalDate, offset: Long): ReportPeriod {
        val (start, end) = DateRangeUtils.budgetPeriodRangeForOffset(
            today, offset, startDay, useFixedEnd, endDay, overrides, adjustment,
        )
        return ReportPeriod(ReportPeriodKind.PayPeriod, start, end)
    }
}
