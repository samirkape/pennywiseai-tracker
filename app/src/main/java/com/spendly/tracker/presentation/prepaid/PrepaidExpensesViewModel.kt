package com.spendly.tracker.presentation.prepaid

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.tracker.data.database.entity.PrepaidExpenseEntity
import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.repository.PrepaidExpenseRepository
import com.spendly.tracker.data.repository.TransactionRepository
import com.spendly.tracker.data.repository.canTrackAsPrepaid
import com.spendly.tracker.domain.model.PrepaidCoverage
import com.spendly.tracker.domain.model.observePrepaidDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

internal data class PrepaidExpensesUiState(
    val plans: List<PrepaidExpenseEntity> = emptyList(),
    val today: LocalDate = LocalDate.now(),
    val isLoading: Boolean = true
)

@HiltViewModel
class PrepaidExpensesViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val prepaidExpenseRepository: PrepaidExpenseRepository,
    private val transactionRepository: TransactionRepository
) : ViewModel() {
    internal val uiState = combine(prepaidExpenseRepository.getAllPlans(), observePrepaidDate()) { plans, today ->
        PrepaidExpensesUiState(plans, today, isLoading = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PrepaidExpensesUiState())

    val searchQuery = savedStateHandle.getStateFlow("query", "")
    fun updateSearchQuery(query: String) { savedStateHandle["query"] = query }

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    val candidates: StateFlow<List<TransactionEntity>?> = searchQuery
        .debounce(200)
        .flatMapLatest { query ->
            val source = if (query.isBlank()) transactionRepository.getAllTransactions()
            else transactionRepository.searchTransactions(query.trim())
            combine<List<TransactionEntity>, List<PrepaidExpenseEntity>, List<TransactionEntity>?>(
                source, prepaidExpenseRepository.getAllPlans()
            ) { transactions, plans ->
                val linkedIds = plans.mapTo(mutableSetOf()) { it.sourceTransactionId }
                transactions.asSequence()
                    .filter { it.canTrackAsPrepaid() && it.id !in linkedIds }
                    .sortedByDescending { it.dateTime }
                    .take(60)
                    .toList()
            }.onStart { emit(null) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedPayment = savedStateHandle.getStateFlow<Long?>("payment", null)
        .mapLatest { id -> id?.let { transactionRepository.getTransactionById(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun selectPayment(payment: TransactionEntity?) {
        clearError()
        savedStateHandle["payment"] = payment?.id
    }

    private val _isSaving = MutableStateFlow(false)
    val isSaving = _isSaving.asStateFlow()
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage = _errorMessage.asStateFlow()

    fun clearError() { _errorMessage.value = null }

    fun convertTransaction(transactionId: Long, coverage: PrepaidCoverage, onDone: (Long) -> Unit) =
        save("Couldn’t save the prepaid plan.") {
            val id = prepaidExpenseRepository.createPlanFromTransaction(transactionId, coverage)
            selectPayment(null)
            onDone(id)
        }

    fun updateCoverage(planId: Long, coverage: PrepaidCoverage, onDone: () -> Unit) =
        save("Couldn’t save coverage.") {
            prepaidExpenseRepository.updateCoverage(planId, coverage)
            onDone()
        }

    fun cancelPlan(planId: Long) = save("Couldn’t cancel the prepaid plan.") {
        prepaidExpenseRepository.cancelPlan(planId)
    }

    fun removeTracking(planId: Long, onDone: () -> Unit) = save("Couldn’t remove prepaid tracking.") {
        prepaidExpenseRepository.removeTracking(planId)
        onDone()
    }

    private fun save(error: String, action: suspend () -> Unit) {
        if (!_isSaving.compareAndSet(expect = false, update = true)) return
        clearError()
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                _errorMessage.value = e.message ?: error
            } catch (_: Exception) {
                _errorMessage.value = error
            } finally {
                _isSaving.value = false
            }
        }
    }
}
