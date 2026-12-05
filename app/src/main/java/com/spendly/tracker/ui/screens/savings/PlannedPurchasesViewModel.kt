package com.spendly.tracker.ui.screens.savings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.tracker.R
import com.spendly.tracker.data.preferences.UserPreferencesRepository
import com.spendly.tracker.data.repository.PlannedPurchaseRepository
import com.spendly.tracker.data.repository.PurchasePlanner
import com.spendly.tracker.data.repository.SalaryMonthOverrideRepository
import com.spendly.tracker.domain.usecase.PlannedPurchase
import com.spendly.tracker.ui.screens.analytics.SAVINGS_RATE_DEFAULT_WINDOW
import com.spendly.tracker.ui.screens.analytics.SAVINGS_RATE_MAX_RANGE_MONTHS
import com.spendly.tracker.ui.screens.analytics.SavingsCustomRange
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.YearMonth
import javax.inject.Inject

data class PlannedPurchasesState(
    val currency: String,
    val planner: PurchasePlanner? = null,
    val suggestedRate: Int? = null,
    val failedToLoad: Boolean = false,
    val goalEndMonth: YearMonth = defaultSavingsGoalEndMonth(),
) {
    val goalForecastMonths = planner?.forecast?.monthsThrough(goalEndMonth).orEmpty()
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlannedPurchasesViewModel @Inject constructor(
    preferences: UserPreferencesRepository,
    private val repository: PlannedPurchaseRepository,
    salaryMonthOverrideRepository: SalaryMonthOverrideRepository,
) : ViewModel() {
    private val savingsHistory = combine(
        savingsDates(),
        preferences.getSavingsRateRange().distinctUntilChanged(),
        preferences.getSavingsRateWindowMonths().distinctUntilChanged(),
        preferences.useFinancialMonth.distinctUntilChanged(),
        combine(
            preferences.monthStartDay,
            salaryMonthOverrideRepository.overridesMap,
            preferences.useFixedBudgetPeriodEnd,
            preferences.budgetPeriodEndDay,
            preferences.salaryDayAdjustment,
            ::SavingsNav,
        ).distinctUntilChanged(),
    ) { date, savedRange, savedWindow, financialMonth, nav ->
        val custom = savedRange?.let { (start, end) ->
            runCatching { SavingsCustomRange(YearMonth.parse(start), end?.let(YearMonth::parse)) }.getOrNull()
        }
        val window = (savedWindow ?: SAVINGS_RATE_DEFAULT_WINDOW).coerceIn(2, SAVINGS_RATE_MAX_RANGE_MONTHS)
        val ranges = savingsMonthRanges(window, !financialMonth, nav, date, custom)
        date to ranges.mapNotNull { (_, dates) ->
            val (start, end) = dates
            (start..end).takeIf { end < date }
        }
    }.distinctUntilChanged()

    val state = combine(
        preferences.baseCurrency.distinctUntilChanged().flatMapLatest { currency ->
            savingsHistory.flatMapLatest { (date, periods) ->
                repository.observePlanner(currency, date, periods)
                    .map { PlannedPurchasesState(currency, it) }
                    .catch { emit(PlannedPurchasesState(currency, failedToLoad = true)) }
            }
        },
        preferences.getSavingsGoals().distinctUntilChanged(),
    ) { planner, goals ->
        val mainGoal = goals.goals.firstOrNull { it.id == DEFAULT_SAVINGS_GOAL_ID }
        planner.copy(
            suggestedRate = mainGoal?.takeIf { it.kind == SavingsGoalKind.PERCENT }?.normalizedPercent,
            goalEndMonth = goals.activeGoal?.endMonth ?: planner.goalEndMonth,
        )
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000, 0), null)

    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val messageChannel = Channel<Int>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()

    fun saveFunding(currency: String, percent: Int, funds: BigDecimal, onSaved: () -> Unit) = mutate {
        repository.saveFunding(currency, percent, funds)
        onSaved()
    }

    fun savePurchase(currency: String, purchase: PlannedPurchase, onSaved: () -> Unit) = mutate {
        repository.savePurchase(currency, purchase)
        onSaved()
    }

    fun move(id: String, direction: Int) = mutate { repository.movePurchase(id, direction) }

    fun skip(id: String, onSaved: () -> Unit) = mutate {
        repository.setSkipped(id, true)
        onSaved()
    }

    fun returnToQueue(id: String, clearLink: Boolean, onSaved: () -> Unit) = mutate {
        repository.setSkipped(id, false, clearLink)
        onSaved()
    }

    fun linkCandidates(currency: String) = repository.observeLinkCandidates(currency)

    fun link(id: String, transactionId: Long, onSaved: () -> Unit) = mutate {
        if (repository.linkPurchase(id, transactionId)) {
            onSaved()
        } else {
            messageChannel.send(R.string.planned_purchases_link_unavailable)
        }
    }

    private fun mutate(action: suspend () -> Unit) {
        if (!_busy.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                messageChannel.send(R.string.planned_purchases_save_error)
            } finally {
                _busy.value = false
            }
        }
    }
}
