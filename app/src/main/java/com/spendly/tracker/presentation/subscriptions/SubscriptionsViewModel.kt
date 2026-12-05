package com.spendly.tracker.presentation.subscriptions

import androidx.lifecycle.ViewModel
import com.spendly.tracker.R
import androidx.lifecycle.viewModelScope
import com.spendly.tracker.data.currency.CurrencyConversionService
import com.spendly.tracker.data.database.entity.PrepaidExpenseEntity
import com.spendly.tracker.domain.model.PrepaidPlanState
import com.spendly.tracker.domain.model.coverageState
import com.spendly.tracker.domain.model.monthlyEquivalent
import com.spendly.tracker.domain.model.observePrepaidDate
import com.spendly.tracker.data.database.entity.SubscriptionEntity
import com.spendly.tracker.data.database.entity.SubscriptionSuggestionEntity
import com.spendly.tracker.data.database.entity.SubscriptionState
import com.spendly.tracker.data.preferences.UserPreferencesRepository
import com.spendly.tracker.data.repository.PrepaidExpenseRepository
import com.spendly.tracker.data.repository.SubscriptionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import com.spendly.tracker.data.repository.CategoryRepository
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class SubscriptionsViewModel @Inject constructor(
    private val subscriptionRepository: SubscriptionRepository,
    private val prepaidExpenseRepository: PrepaidExpenseRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val currencyConversionService: CurrencyConversionService,
    categoryRepository: CategoryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SubscriptionsUiState())
    internal val uiState: StateFlow<SubscriptionsUiState> = _uiState.asStateFlow()

    val categoryIcons = categoryRepository.getAllCategories()
        .map { categories -> categories.associate { it.name to it.icon } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val suggestions = subscriptionRepository.observeSuggestions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val _reviewingSuggestion = MutableStateFlow<String?>(null)
    val reviewingSuggestion = _reviewingSuggestion.asStateFlow()
    private val _suggestionMessage = MutableStateFlow<Int?>(null)
    val suggestionMessage = _suggestionMessage.asStateFlow()

    fun clearSuggestionMessage() {
        _suggestionMessage.value = null
    }

    internal fun reviewSuggestion(suggestion: SubscriptionSuggestionEntity, decision: SubscriptionReviewDecision) {
        if (!_reviewingSuggestion.compareAndSet(null, suggestion.key)) return
        viewModelScope.launch {
            try {
                when (decision) {
                    SubscriptionReviewDecision.ADD -> {
                        val added = subscriptionRepository.addSuggestion(suggestion.key, suggestion.observedAt)
                        _suggestionMessage.value = if (added) R.string.subscription_review_added
                        else R.string.subscription_review_unavailable
                    }
                    SubscriptionReviewDecision.SKIP -> subscriptionRepository.dismissSuggestion(suggestion.key, suggestion.observedAt, ignoreForever = false)
                    SubscriptionReviewDecision.IGNORE -> subscriptionRepository.dismissSuggestion(suggestion.key, suggestion.observedAt, ignoreForever = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _suggestionMessage.value = R.string.subscription_review_error
            } finally {
                _reviewingSuggestion.value = null
            }
        }
    }

    init {
        loadSubscriptions()
    }

    private fun loadSubscriptions() {
        viewModelScope.launch {
            combine(
                subscriptionRepository.getActiveSubscriptions(),
                prepaidExpenseRepository.getAllPlans(),
                userPreferencesRepository.unifiedCurrencyMode,
                userPreferencesRepository.displayCurrency,
                observePrepaidDate()
            ) { subscriptions, prepaid, unified, currency, today ->
                val recurring = subscriptions.deduplicated()
                val currentPrepaid = prepaid.filter {
                    val state = it.coverageState(today)
                    state == PrepaidPlanState.ACTIVE || state == PrepaidPlanState.EXPIRING
                }
                val displayCurrency = currency.takeIf { unified }?.uppercase(Locale.ROOT)
                val rates = mutableMapOf<String, BigDecimal>()
                if (displayCurrency != null) {
                    val currencies = (recurring.map { it.currency } + currentPrepaid.map { it.currency })
                        .map { it.uppercase(Locale.ROOT) }.toSet() - displayCurrency
                    for (source in currencies) {
                        currencyConversionService.getExchangeRate(source, displayCurrency)?.let { rates[source] = it }
                    }
                }
                val prices = SubscriptionPrices(displayCurrency, rates)
                SubscriptionsUiState(
                    activeSubscriptions = recurring,
                    prepaidPlans = prepaid,
                    today = today,
                    prices = prices,
                    recurringCosts = prices.totals(recurring.map { prices.amount(it.amount, it.currency) }),
                    prepaidCosts = prices.totals(currentPrepaid.map { prices.amount(it.monthlyEquivalent, it.currency) }),
                    activePrepaidCount = currentPrepaid.size,
                    isLoading = false
                )
            }.collect { next ->
                _uiState.update { next.copy(lastHiddenSubscription = it.lastHiddenSubscription) }
            }
        }
    }

    fun hideSubscription(subscriptionId: Long) {
        viewModelScope.launch {
            val subscription = _uiState.value.activeSubscriptions.firstOrNull { it.id == subscriptionId }
                ?: return@launch
            subscriptionRepository.hideSubscription(subscriptionId)
            _uiState.update { it.copy(lastHiddenSubscription = subscription) }
        }
    }
    
    fun undoHide() {
        _uiState.value.lastHiddenSubscription?.let { subscription ->
            viewModelScope.launch {
                subscriptionRepository.unhideSubscription(subscription.id)
                clearHiddenSubscription()
            }
        }
    }

    fun clearHiddenSubscription() {
        _uiState.update { it.copy(lastHiddenSubscription = null) }
    }

    fun deleteSubscriptionPermanently(subscriptionId: Long) {
        viewModelScope.launch {
            subscriptionRepository.deleteSubscription(subscriptionId)
        }
    }

    fun saveSubscriptionEdits(subscription: SubscriptionEntity) {
        viewModelScope.launch {
            subscriptionRepository.updateSubscription(
                subscription.copy(updatedAt = java.time.LocalDateTime.now())
            )
        }
    }

    private fun List<SubscriptionEntity>.deduplicated(): List<SubscriptionEntity> {
        val result = mutableListOf<SubscriptionEntity>()
        for (sub in this) {
            val existingIndex = result.indexOfFirst { existing ->
                existing.amount == sub.amount &&
                existing.currency.equals(sub.currency, ignoreCase = true) &&
                merchantNamesOverlap(existing.merchantName, sub.merchantName)
            }
            if (existingIndex == -1) {
                result.add(sub)
            } else if (isBetterCandidate(sub, result[existingIndex])) {
                result[existingIndex] = sub
            }
        }
        return result
    }

    private fun merchantNamesOverlap(a: String, b: String): Boolean {
        val normA = a.trim().lowercase()
        val normB = b.trim().lowercase()
        return normA == normB || normA.contains(normB) || normB.contains(normA)
    }

    private fun isBetterCandidate(candidate: SubscriptionEntity, current: SubscriptionEntity): Boolean {
        if (candidate.umn != null && current.umn == null) return true
        if (candidate.bankName != "Manual Entry" && current.bankName == "Manual Entry") return true
        return false
    }
}

internal data class SubscriptionsUiState(
    val activeSubscriptions: List<SubscriptionEntity> = emptyList(),
    val prepaidPlans: List<PrepaidExpenseEntity> = emptyList(),
    val today: LocalDate = LocalDate.now(),
    val prices: SubscriptionPrices = SubscriptionPrices(),
    val recurringCosts: List<SubscriptionAmount> = emptyList(),
    val prepaidCosts: List<SubscriptionAmount> = emptyList(),
    val activePrepaidCount: Int = 0,
    val isLoading: Boolean = true,
    val lastHiddenSubscription: SubscriptionEntity? = null
)

internal data class SubscriptionAmount(val value: BigDecimal, val currency: String)

internal data class SubscriptionPrices(
    val displayCurrency: String? = null,
    private val exchangeRates: Map<String, BigDecimal> = emptyMap()
) {
    fun amount(value: BigDecimal, currency: String): SubscriptionAmount {
        val code = currency.uppercase(Locale.ROOT)
        val rate = exchangeRates[code]
        return if (rate != null && displayCurrency != null) {
            SubscriptionAmount(value.multiply(rate).setScale(2, RoundingMode.HALF_UP), displayCurrency)
        } else {
            SubscriptionAmount(value, code)
        }
    }

    fun totals(amounts: List<SubscriptionAmount>): List<SubscriptionAmount> = amounts
        .groupingBy { it.currency }
        .fold(BigDecimal.ZERO) { sum, price -> sum + price.value }
        .toSortedMap()
        .map { (currency, value) -> SubscriptionAmount(value, currency) }
}
