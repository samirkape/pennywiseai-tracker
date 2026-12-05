package com.spendly.tracker.presentation.add

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.spendly.tracker.R
import com.spendly.tracker.navigation.AddTransaction
import com.spendly.tracker.presentation.prepaid.PrepaidCoverageInput
import com.spendly.tracker.presentation.prepaid.renewalInput
import com.spendly.tracker.data.database.entity.AccountBalanceEntity
import com.spendly.tracker.data.database.entity.BudgetImpactType
import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.database.entity.TransactionType
import com.spendly.tracker.data.database.entity.TransferKind
import com.spendly.tracker.data.database.entity.SubscriptionState
import com.spendly.tracker.domain.model.getAccountType
import com.spendly.tracker.presentation.accounts.AccountType
import com.spendly.tracker.data.preferences.UserPreferencesRepository
import com.spendly.tracker.data.receipt.ReceiptManager
import com.spendly.tracker.data.repository.AccountBalanceRepository
import com.spendly.tracker.data.repository.BudgetGroupRepository
import com.spendly.tracker.data.repository.UnrecognizedSmsRepository
import com.spendly.tracker.domain.usecase.AddTransactionUseCase
import com.spendly.tracker.domain.usecase.AddSubscriptionUseCase
import com.spendly.tracker.domain.repository.RuleRepository
import com.spendly.tracker.domain.service.RuleEngine
import com.spendly.tracker.data.repository.CategoryRepository
import com.spendly.tracker.data.repository.PrepaidExpenseRepository
import com.spendly.tracker.data.repository.PlannedPurchaseRepository
import com.spendly.tracker.data.repository.TransactionRepository
import com.spendly.tracker.domain.usecase.GetCategoriesUseCase
import android.util.Log
import com.spendly.tracker.data.manager.TaughtMessageBooker
import com.spendly.tracker.data.mapper.toEntityType
import com.spendly.tracker.data.database.entity.TransactionSplitEntity
import com.spendly.tracker.ui.components.SplitItem
import com.spendly.tracker.utils.MerchantNameMatcher
import com.spendly.tracker.utils.UnrecognizedSmsPrefillParser
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class AddViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    savedStateHandle: SavedStateHandle,
    private val addTransactionUseCase: AddTransactionUseCase,
    private val addSubscriptionUseCase: AddSubscriptionUseCase,
    private val prepaidExpenseRepository: PrepaidExpenseRepository,
    private val getCategoriesUseCase: GetCategoriesUseCase,
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val accountBalanceRepository: AccountBalanceRepository,
    private val budgetGroupRepository: BudgetGroupRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val receiptManager: ReceiptManager,
    private val unrecognizedSmsRepository: UnrecognizedSmsRepository,
    private val plannedPurchaseRepository: PlannedPurchaseRepository,
    private val taughtMessageBooker: TaughtMessageBooker,
    private val ruleRepository: RuleRepository,
    private val ruleEngine: RuleEngine,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<AddTransaction>()
    private val unrecognizedSmsId = route.unrecognizedSmsId
    private val sharedText = route.sharedText
    private val plannedPurchaseId = route.plannedPurchaseId

    private var isCategoryManuallySet = false

    // General UI State
    private val _uiState = MutableStateFlow(AddUiState())
    val uiState: StateFlow<AddUiState> = _uiState.asStateFlow()
    
    // Transaction Tab State
    private val _transactionUiState = MutableStateFlow(TransactionUiState())
    val transactionUiState: StateFlow<TransactionUiState> = _transactionUiState.asStateFlow()
    
    // Subscription Tab State
    private val _subscriptionUiState = MutableStateFlow(SubscriptionUiState())
    val subscriptionUiState: StateFlow<SubscriptionUiState> = _subscriptionUiState.asStateFlow()

    // Prepaid Expense Tab State
    private val _prepaidExpenseUiState = MutableStateFlow(PrepaidExpenseUiState())
    internal val prepaidExpenseUiState: StateFlow<PrepaidExpenseUiState> = _prepaidExpenseUiState.asStateFlow()


    init {
        viewModelScope.launch {
            val baseCurrency = userPreferencesRepository.baseCurrency.first()
            val purchase = plannedPurchaseId.takeIf { it.isNotEmpty() }
                ?.let { plannedPurchaseRepository.queuedPurchase(it) }
            _transactionUiState.update {
                it.copy(currency = purchase?.currency ?: baseCurrency, amount = purchase?.price?.toPlainString() ?: it.amount)
            }
            _subscriptionUiState.update { it.copy(currency = baseCurrency) }
            val renewal = route.renewPrepaidPlanId.takeIf { it > 0 }?.let { prepaidExpenseRepository.getPlanById(it) }
            _prepaidExpenseUiState.update { state ->
                if (renewal == null) state.copy(currency = baseCurrency)
                else state.copy(
                    merchantName = renewal.merchantName,
                    category = renewal.category,
                    currency = renewal.currency,
                    coverageInput = renewal.renewalInput(state.paymentDate)
                )
            }
            _allUsedTags.value = transactionRepository.getAllUsedTags()
            _allKnownMerchants.value = transactionRepository.getDistinctMerchantNames()
            if (unrecognizedSmsId > 0) {
                loadUnrecognizedSmsPrefill(unrecognizedSmsId)
            } else if (sharedText.isNotBlank()) {
                applySharedTextPrefill(sharedText)
            }
        }
        observeMerchantForCategoryPrefill()
        observeRulesForCategoryPrefill()
    }

    @OptIn(FlowPreview::class)
    private fun observeMerchantForCategoryPrefill() {
        viewModelScope.launch {
            _transactionUiState
                .map { it.merchant }
                .distinctUntilChanged()
                .debounce(500)
                .collect { merchant ->
                    if (merchant.isNotBlank() && !isCategoryManuallySet) {
                        val majority = transactionRepository.getMajorityCategoryForMerchant(merchant)
                        if (majority != null) {
                            _transactionUiState.update { it.copy(category = majority) }
                        }
                    }
                }
        }
    }

    /**
     * Fills the category from the user's rules before the transaction is saved, so the
     * Add form shows what the SMS path would apply. Only the category is taken from a
     * rule; blocking, renames, tags and moves are not applied. A category the user
     * picked (or a transfer, which has none) is left alone. Runs after the learned
     * merchant category, so a rule has the last word.
     */
    @OptIn(FlowPreview::class)
    private fun observeRulesForCategoryPrefill() {
        viewModelScope.launch {
            _transactionUiState
                .map { Triple(it.merchant, it.amount, it.transactionType) }
                .distinctUntilChanged()
                .debounce(RULES_DEBOUNCE_MS)
                .collect {
                    val state = _transactionUiState.value
                    val amount = state.amount.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
                        ?: return@collect
                    if (isCategoryManuallySet || state.merchant.isBlank() ||
                        state.transactionType == TransactionType.TRANSFER
                    ) {
                        return@collect
                    }
                    val body = state.sourceSmsBody ?: sharedText.takeIf { it.isNotBlank() }
                    val draft = TransactionEntity(
                        amount = amount,
                        merchantName = state.merchant.trim(),
                        category = state.category,
                        transactionType = state.transactionType,
                        dateTime = state.date,
                        smsBody = body,
                        bankName = state.selectedAccount?.bankName,
                        smsSender = state.sourceSmsSender,
                        transactionHash = "",
                        currency = state.currency
                    )
                    val rules = ruleRepository.getActiveRulesByType(state.transactionType)
                    val ruled = ruleEngine.evaluateRules(draft, body, rules).first.category
                    if (ruled == state.category) return@collect
                    _transactionUiState.update { current ->
                        // Still the form we evaluated, and the user hasn't picked a category meanwhile.
                        if (!isCategoryManuallySet && current.merchant == state.merchant &&
                            current.amount == state.amount &&
                            current.transactionType == state.transactionType
                        ) {
                            current.copy(category = ruled, categoryError = validateCategory(ruled))
                        } else {
                            current
                        }
                    }
                }
        }
    }

    /**
     * Text shared into the app (receipt, forwarded bank SMS): kept verbatim in
     * notes, with a best-guess amount/currency prefilled when the text makes one
     * clear. The user reviews and saves — nothing is written automatically.
     */
    private fun applySharedTextPrefill(text: String) {
        val guess = SharedTextAmount.extract(text)
        _transactionUiState.update { current ->
            current.copy(
                notes = text,
                amount = guess?.amount?.stripTrailingZeros()?.toPlainString() ?: current.amount,
                currency = guess?.currency ?: current.currency,
            )
        }
    }

    private suspend fun loadUnrecognizedSmsPrefill(id: Long) {
        val message = unrecognizedSmsRepository.getById(id) ?: return
        val timestamp = message.receivedAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val taught = taughtMessageBooker.read(message.sender, message.smsBody, timestamp)
        val prefill = UnrecognizedSmsPrefillParser.parse(message)
        _transactionUiState.update { current ->
            current.copy(
                amount = (taught?.amount ?: prefill.amount)?.stripTrailingZeros()?.toPlainString().orEmpty(),
                merchant = (taught?.merchant ?: prefill.merchant).orEmpty(),
                category = when (taught?.type?.toEntityType() ?: prefill.transactionType) {
                    TransactionType.INCOME -> "Income"
                    TransactionType.INVESTMENT -> "Investment"
                    else -> current.category
                },
                transactionType = taught?.type?.toEntityType() ?: prefill.transactionType,
                currency = taught?.currency ?: prefill.currency ?: current.currency,
                paymentChannel = if ((taught?.type?.toEntityType() ?: prefill.transactionType) == TransactionType.CREDIT) {
                    PaymentChannel.CREDIT_CARD
                } else {
                    PaymentChannel.ACCOUNT
                },
                date = prefill.dateTime,
                sourceSmsBody = prefill.smsBody,
                sourceSmsSender = prefill.smsSender,
                fromUnrecognizedSms = true,
                sourceUnrecognizedSmsId = id,
            )
        }
    }

    // Merchant autocomplete
    private val _allKnownMerchants = MutableStateFlow<List<String>>(emptyList())
    val merchantAutocompleteSuggestions: StateFlow<List<String>> = combine(
        _allKnownMerchants,
        transactionUiState,
    ) { merchants, state ->
        MerchantNameMatcher.autocompleteMatches(
            query = state.merchant,
            knownMerchants = merchants,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Tag state
    private val _allUsedTags = MutableStateFlow<List<String>>(emptyList())
    private val _tagQuery = MutableStateFlow("")

    val tagSuggestions: StateFlow<List<String>> = combine(
        _allUsedTags,
        _tagQuery,
        transactionUiState,
    ) { all, query, uiState ->
        val filtered = if (query.isBlank()) all else all.filter { it.contains(query.trim(), ignoreCase = true) }
        filtered.filter { it !in uiState.tags }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Categories for dropdowns
    val categories = getCategoriesUseCase.execute()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // All accounts for selection in manual transaction entry
    val accounts = accountBalanceRepository.getAllLatestBalances()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _accountSearchQuery = MutableStateFlow("")

    /** Accounts filtered by the current payment channel / transaction type, then by search query. */
    val filteredAccounts: StateFlow<List<AccountBalanceEntity>> = combine(
        accounts,
        transactionUiState,
        _accountSearchQuery
    ) { allAccounts, state, query ->
        val typeFiltered = when {
            state.transactionType == TransactionType.TRANSFER -> allAccounts
            state.paymentChannel == PaymentChannel.CREDIT_CARD ->
                allAccounts.filter { it.getAccountType() == AccountType.CREDIT }
            state.paymentChannel == PaymentChannel.CASH ->
                allAccounts.filter { it.getAccountType() == AccountType.CASH }
            else -> allAccounts.filter {
                it.getAccountType() in listOf(AccountType.SAVINGS, AccountType.CURRENT)
            }
        }
        if (query.isBlank()) typeFiltered
        else typeFiltered.filter {
            it.bankName.contains(query, ignoreCase = true) ||
                it.accountLast4.contains(query, ignoreCase = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun updateAccountSearchQuery(query: String) {
        _accountSearchQuery.value = query
    }

    val activeBudgetCategories = budgetGroupRepository.getActiveGroups()
        .map { groups ->
            groups.flatMap { it.categories.map { cat -> cat.categoryName } }.distinct().sorted()
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Transaction Tab Functions
    fun updateSelectedAccount(account: AccountBalanceEntity?) {
        _transactionUiState.update { currentState ->
            currentState.copy(selectedAccount = account)
        }
    }

    // Transaction Tab Functions
    fun updateTransactionAmount(amount: String) {
        val filtered = amount.filter { it.isDigit() || it == '.' }
        val decimalCount = filtered.count { it == '.' }
        val validAmount = if (decimalCount <= 1) filtered else _transactionUiState.value.amount
        
        _transactionUiState.update { currentState ->
            val newAmount = validAmount
            val total = newAmount.toBigDecimalOrNull()
            val rebalancedSplits =
                if (currentState.isSplitEnabled && currentState.splits.size >= 2 && total != null && total > BigDecimal.ZERO) {
                    val sumExceptLast = currentState.splits.dropLast(1).fold(BigDecimal.ZERO) { acc, s -> acc + s.amount }
                    val lastAmt = (total - sumExceptLast).coerceAtLeast(BigDecimal.ZERO)
                    currentState.splits.dropLast(1) + currentState.splits.last().copy(amount = lastAmt)
                } else {
                    currentState.splits
                }
            currentState.copy(
                amount = newAmount,
                amountError = validateAmount(newAmount),
                splits = rebalancedSplits,
            )
        }
    }
    
    fun updateTransactionType(type: TransactionType) {
        isCategoryManuallySet = false
        _transactionUiState.update { currentState ->
            val newTransferKind = if (type == TransactionType.TRANSFER) {
                currentState.transferKind?.takeIf {
                    it == TransferKind.SELF_TRANSFER ||
                        it == TransferKind.OTHERS_TRANSFER ||
                        it == TransferKind.CC_BILL_PAYMENT
                } ?: TransferKind.SELF_TRANSFER
            } else {
                null
            }
            val shouldClearAccount = when (type) {
                TransactionType.INCOME, TransactionType.INVESTMENT ->
                    currentState.selectedAccount?.getAccountType()
                        ?.let { it == AccountType.CREDIT || it == AccountType.CASH } ?: false
                else -> false
            }
            currentState.copy(
                transactionType = type,
                transferKind = newTransferKind,
                paymentChannel = if (type != TransactionType.EXPENSE && type != TransactionType.CREDIT) {
                    PaymentChannel.ACCOUNT
                } else currentState.paymentChannel,
                category = when (type) {
                    TransactionType.INCOME -> "Income"
                    TransactionType.EXPENSE, TransactionType.CREDIT -> "Others"
                    TransactionType.INVESTMENT -> "Investment"
                    TransactionType.TRANSFER -> when (newTransferKind) {
                        TransferKind.CC_BILL_PAYMENT -> "Credit Card Payment"
                        TransferKind.SELF_TRANSFER -> ""
                        else -> currentState.category.ifBlank { "Others" }
                    }
                },
                budgetImpactType = if (type != TransactionType.INCOME) null else currentState.budgetImpactType,
                budgetCategory = if (type != TransactionType.INCOME) null else currentState.budgetCategory,
                isSplitEnabled = if (type == TransactionType.TRANSFER) false else currentState.isSplitEnabled,
                splits = if (type == TransactionType.TRANSFER) emptyList() else currentState.splits,
                selectedAccount = if (shouldClearAccount) null else currentState.selectedAccount
            )
        }
    }

    fun updateTransferKind(kind: String) {
        _transactionUiState.update { current ->
            when (kind) {
                TransferKind.CC_BILL_PAYMENT -> current.copy(transferKind = kind, category = "Credit Card Payment")
                TransferKind.SELF_TRANSFER -> current.copy(transferKind = kind, category = "")
                else -> current.copy(transferKind = kind)
            }
        }
    }

    fun updatePaymentChannel(channel: PaymentChannel) {
        _transactionUiState.update { currentState ->
            val shouldClearAccount = currentState.selectedAccount?.let { account ->
                when (channel) {
                    PaymentChannel.CREDIT_CARD -> account.getAccountType() != AccountType.CREDIT
                    PaymentChannel.CASH -> account.getAccountType() != AccountType.CASH
                    PaymentChannel.ACCOUNT -> account.getAccountType() !in listOf(AccountType.SAVINGS, AccountType.CURRENT)
                }
            } ?: false
            currentState.copy(
                paymentChannel = channel,
                transactionType = if (channel == PaymentChannel.CREDIT_CARD) {
                    TransactionType.CREDIT
                } else {
                    TransactionType.EXPENSE
                },
                selectedAccount = if (shouldClearAccount) null else currentState.selectedAccount
            )
        }
    }
    
    fun updateTransactionMerchant(merchant: String) {
        _transactionUiState.update { currentState ->
            currentState.copy(
                merchant = merchant,
                merchantError = validateMerchant(merchant)
            )
        }
    }
    
    private val _applyToAllFromMerchant = MutableStateFlow(false)
    val applyToAllFromMerchant: StateFlow<Boolean> = _applyToAllFromMerchant.asStateFlow()

    fun toggleApplyToAllFromMerchant() {
        _applyToAllFromMerchant.value = !_applyToAllFromMerchant.value
    }

    fun updateTransactionCategory(category: String) {
        isCategoryManuallySet = true
        _transactionUiState.update {
            it.copy(
                category = category,
                categoryError = validateCategory(category)
            )
        }
    }

    fun createAndSelectTransactionCategory(name: String, color: String, isIncome: Boolean, icon: String) {
        viewModelScope.launch {
            categoryRepository.createCategory(name, color, isIncome, icon)
            updateTransactionCategory(name)
        }
    }

    fun updateTransactionDate(dateMillis: Long) {
        val instant = Instant.ofEpochMilli(dateMillis)
        val localDate = instant.atZone(ZoneId.systemDefault()).toLocalDate()
        val currentTime = _transactionUiState.value.date.toLocalTime()
        val newDateTime = LocalDateTime.of(localDate, currentTime)
        
        _transactionUiState.update { currentState ->
            currentState.copy(date = newDateTime)
        }
    }
    
    fun updateTransactionTime(hour: Int, minute: Int) {
        val currentDate = _transactionUiState.value.date.toLocalDate()
        val newDateTime = currentDate.atTime(hour, minute)
        
        _transactionUiState.update { currentState ->
            currentState.copy(date = newDateTime)
        }
    }
    
    fun updateTransactionNotes(notes: String) {
        _transactionUiState.update { currentState ->
            currentState.copy(notes = notes)
        }
    }
    
    fun updateTagQuery(query: String) {
        _tagQuery.value = query
    }

    fun addTag(tag: String) {
        val trimmed = tag.trim()
        if (trimmed.isNotBlank() && trimmed !in _transactionUiState.value.tags) {
            _transactionUiState.update { it.copy(tags = it.tags + trimmed) }
        }
    }

    fun removeTag(tag: String) {
        _transactionUiState.update { it.copy(tags = it.tags - tag) }
    }

    fun updateTransactionRecurring(isRecurring: Boolean) {
        _transactionUiState.update { currentState ->
            currentState.copy(isRecurring = isRecurring)
        }
    }

    fun updateTransactionCurrency(currency: String) {
        _transactionUiState.update { currentState ->
            currentState.copy(currency = currency)
        }
    }

    fun addReceiptUri(uri: Uri) {
        _transactionUiState.update { it.copy(receiptUris = it.receiptUris + uri) }
    }

    fun removeReceiptUri(index: Int) {
        _transactionUiState.update {
            val updated = it.receiptUris.toMutableList().also { list ->
                if (index in list.indices) list.removeAt(index)
            }
            it.copy(receiptUris = updated)
        }
    }

    fun createCameraUri(): Uri = receiptManager.createCameraUri()
    
    fun updateBudgetImpactType(type: BudgetImpactType?) {
        _transactionUiState.update { it.copy(budgetImpactType = type, budgetCategory = if (type == null) null else it.budgetCategory) }
    }

    fun updateBudgetCategory(category: String?) {
        _transactionUiState.update { it.copy(budgetCategory = category) }
    }

    fun toggleSplit() {
        val state = _transactionUiState.value
        if (state.isSplitEnabled) {
            _transactionUiState.update { it.copy(isSplitEnabled = false, splits = emptyList()) }
        } else {
            val total = state.amount.toBigDecimalOrNull() ?: BigDecimal.ZERO
            val half = total.divide(BigDecimal("2"), 2, RoundingMode.HALF_UP)
            val remainder = total - half
            _transactionUiState.update {
                it.copy(
                    isSplitEnabled = true,
                    splits = listOf(
                        SplitItem(category = it.category, amount = half),
                        SplitItem(category = "Others", amount = remainder)
                    )
                )
            }
        }
    }

    fun updateSplits(splits: List<SplitItem>) {
        _transactionUiState.update { it.copy(splits = splits) }
    }

    fun saveTransaction(onSuccess: (Long) -> Unit) {
        val state = _transactionUiState.value
        
        val amountError = validateAmount(state.amount)
        val merchantError = validateMerchant(state.merchant)
        val categoryError = validateCategory(state.category)
        
        if (amountError != null || merchantError != null || categoryError != null) {
            _transactionUiState.update { currentState ->
                currentState.copy(
                    amountError = amountError,
                    merchantError = merchantError,
                    categoryError = categoryError
                )
            }
            return
        }
        
        viewModelScope.launch {
            try {
                _transactionUiState.update { it.copy(isLoading = true) }

                val amount = BigDecimal(state.amount)
                val selectedAccount = state.selectedAccount

                val receiptPaths = receiptManager.saveReceipts(state.receiptUris)

                val transactionId = addTransactionUseCase.execute(
                    amount = amount,
                    merchant = state.merchant.trim(),
                    category = state.category,
                    type = state.transactionType,
                    date = state.date,
                    notes = state.notes.takeIf { it.isNotBlank() },
                    isRecurring = state.isRecurring,
                    bankName = selectedAccount?.bankName,
                    accountLast4 = selectedAccount?.accountLast4,
                    currency = state.currency,
                    receiptPaths = receiptPaths,
                    budgetCategory = state.budgetCategory,
                    budgetImpactType = state.budgetImpactType,
                    smsBody = state.sourceSmsBody,
                    smsSender = state.sourceSmsSender,
                    transferKind = state.transferKind,
                    tags = state.tags.joinToString(","),
                )

                if (transactionId != -1L && state.sourceUnrecognizedSmsId != null) {
                    unrecognizedSmsRepository.deleteMessage(state.sourceUnrecognizedSmsId)
                }

                if (state.isSplitEnabled && state.splits.size >= 2 && transactionId != -1L) {
                    val splitEntities = state.splits.map { split ->
                        TransactionSplitEntity(
                            transactionId = transactionId,
                            category = split.category,
                            amount = split.amount,
                            tags = split.tags.joinToString(",")
                        )
                    }
                    transactionRepository.saveSplits(transactionId, splitEntities)
                }

                if (_applyToAllFromMerchant.value) {
                    transactionRepository.updateCategoryForMerchant(state.merchant.trim(), state.category)
                    _applyToAllFromMerchant.value = false
                }

                com.spendly.tracker.widget.WidgetRefresher.refreshTransactionWidgets(appContext)

                if (plannedPurchaseId.isNotEmpty()) {
                    val linked = try {
                        plannedPurchaseRepository.linkPurchase(plannedPurchaseId, transactionId, onlyQueued = true)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        false
                    }
                    if (!linked) Toast.makeText(appContext, R.string.planned_purchases_record_link_error, Toast.LENGTH_LONG).show()
                }

                onSuccess(transactionId)
            } catch (e: Exception) {
                _transactionUiState.update { currentState ->
                    currentState.copy(
                        isLoading = false,
                        error = e.message ?: "Failed to save transaction"
                    )
                }
            }
        }
    }
    
    // Subscription Tab Functions
    fun updateSubscriptionService(service: String) {
        _subscriptionUiState.update { currentState ->
            currentState.copy(
                serviceName = service,
                serviceError = if (service.isBlank()) "Service name is required" else null
            )
        }
    }
    
    fun updateSubscriptionAmount(amount: String) {
        val filtered = amount.filter { it.isDigit() || it == '.' }
        val decimalCount = filtered.count { it == '.' }
        val validAmount = if (decimalCount <= 1) filtered else _subscriptionUiState.value.amount
        
        _subscriptionUiState.update { currentState ->
            currentState.copy(
                amount = validAmount,
                amountError = validateAmount(validAmount)
            )
        }
    }
    
    fun updateSubscriptionBillingCycle(cycle: String) {
        _subscriptionUiState.update { currentState ->
            currentState.copy(
                billingCycle = cycle,
                billingCycleError = null
            )
        }
    }
    
    fun updateSubscriptionNextPaymentDate(dateMillis: Long) {
        val instant = Instant.ofEpochMilli(dateMillis)
        val localDate = instant.atZone(ZoneId.systemDefault()).toLocalDate()
        
        _subscriptionUiState.update { currentState ->
            currentState.copy(nextPaymentDate = localDate)
        }
    }
    
    fun updateSubscriptionCategory(category: String) {
        _subscriptionUiState.update { currentState ->
            currentState.copy(
                category = category,
                categoryError = validateCategory(category)
            )
        }
    }

    fun createAndSelectSubscriptionCategory(name: String, color: String, isIncome: Boolean, icon: String) {
        viewModelScope.launch {
            categoryRepository.createCategory(name, color, isIncome, icon)
            updateSubscriptionCategory(name)
        }
    }

    fun updateSubscriptionNotes(notes: String) {
        _subscriptionUiState.update { currentState ->
            currentState.copy(notes = notes)
        }
    }

    fun updateSubscriptionCurrency(currency: String) {
        _subscriptionUiState.update { currentState ->
            currentState.copy(currency = currency)
        }
    }
    
    fun saveSubscription(onSuccess: () -> Unit) {
        val state = _subscriptionUiState.value
        Log.d("AddViewModel", "saveSubscription called with state: $state")
        
        // Validate all fields
        val serviceError = if (state.serviceName.isBlank()) "Service name is required" else null
        val amountError = validateAmount(state.amount)
        val categoryError = validateCategory(state.category)
        
        Log.d("AddViewModel", "Validation - serviceError: $serviceError, amountError: $amountError, categoryError: $categoryError")
        
        if (serviceError != null || amountError != null || categoryError != null) {
            _subscriptionUiState.update { currentState ->
                currentState.copy(
                    serviceError = serviceError,
                    amountError = amountError,
                    categoryError = categoryError
                )
            }
            return
        }
        
        viewModelScope.launch {
            try {
                Log.d("AddViewModel", "Starting to save subscription...")
                _subscriptionUiState.update { it.copy(isLoading = true) }
                
                val amount = BigDecimal(state.amount)
                Log.d("AddViewModel", "Calling addSubscriptionUseCase.execute with: " +
                    "merchantName=${state.serviceName.trim()}, amount=$amount, " +
                    "nextPaymentDate=${state.nextPaymentDate}, billingCycle=${state.billingCycle}, " +
                    "category=${state.category}")
                
                val subscriptionId = addSubscriptionUseCase.execute(
                    merchantName = state.serviceName.trim(),
                    amount = amount,
                    nextPaymentDate = state.nextPaymentDate,
                    billingCycle = state.billingCycle,
                    category = state.category,
                    autoRenewal = false, // Not implemented yet
                    paymentReminder = false, // Not implemented yet
                    notes = state.notes.takeIf { it.isNotBlank() },
                    currency = state.currency
                )
                
                Log.d("AddViewModel", "Subscription saved successfully with ID: $subscriptionId")
                onSuccess()
            } catch (e: Exception) {
                Log.e("AddViewModel", "Error saving subscription", e)
                e.printStackTrace()
                _subscriptionUiState.update { currentState ->
                    currentState.copy(
                        isLoading = false,
                        error = e.message ?: "Failed to save subscription"
                    )
                }
            } finally {
                _subscriptionUiState.update { it.copy(isLoading = false) }
            }
        }
    }

    // Prepaid Expense Tab Functions
    fun updatePrepaidMerchant(merchant: String) {
        _prepaidExpenseUiState.update { currentState ->
            currentState.copy(
                merchantName = merchant,
                merchantError = if (merchant.isBlank()) "Merchant name is required" else null
            )
        }
    }

    fun updatePrepaidAmount(amount: String) {
        val filtered = amount.filter { it.isDigit() || it == '.' }
        val decimalCount = filtered.count { it == '.' }
        val validAmount = if (decimalCount <= 1) filtered else _prepaidExpenseUiState.value.amount

        _prepaidExpenseUiState.update { currentState ->
            currentState.copy(
                amount = validAmount,
                amountError = validateAmount(validAmount)
            )
        }
    }

    internal fun updatePrepaidCoverage(input: PrepaidCoverageInput) {
        _prepaidExpenseUiState.update { it.copy(coverageInput = input) }
    }

    fun updatePrepaidPaymentDate(date: LocalDate) {
        _prepaidExpenseUiState.update { state ->
            val input = state.coverageInput
            state.copy(
                paymentDate = date,
                coverageInput = if (input.start == state.paymentDate) input.copy(start = date) else input
            )
        }
    }

    fun updatePrepaidCategory(category: String) {
        _prepaidExpenseUiState.update { currentState ->
            currentState.copy(
                category = category,
                categoryError = validateCategory(category)
            )
        }
    }

    fun createAndSelectPrepaidCategory(name: String, color: String, isIncome: Boolean, icon: String) {
        viewModelScope.launch {
            categoryRepository.createCategory(name, color, isIncome, icon)
            updatePrepaidCategory(name)
        }
    }

    fun updatePrepaidNotes(notes: String) {
        _prepaidExpenseUiState.update { currentState -> currentState.copy(notes = notes) }
    }

    fun updatePrepaidCurrency(currency: String) {
        _prepaidExpenseUiState.update { currentState -> currentState.copy(currency = currency) }
    }

    fun savePrepaidExpense(onSuccess: (Long) -> Unit) {
        val state = _prepaidExpenseUiState.value
        val coverage = state.coverageInput.coverage ?: return
        if (state.isLoading) return

        val merchantError = if (state.merchantName.isBlank()) "Merchant name is required" else null
        val amountError = validateAmount(state.amount)
        val categoryError = validateCategory(state.category)

        if (merchantError != null || amountError != null || categoryError != null) {
            _prepaidExpenseUiState.update { currentState ->
                currentState.copy(
                    merchantError = merchantError,
                    amountError = amountError,
                    categoryError = categoryError
                )
            }
            return
        }

        _prepaidExpenseUiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val id = prepaidExpenseRepository.createPlan(
                    merchantName = state.merchantName.trim(),
                    category = state.category,
                    totalAmount = BigDecimal(state.amount),
                    currency = state.currency,
                    coverage = coverage,
                    paymentDateTime = state.paymentDate.atStartOfDay(),
                    accountNumber = null,
                    notes = state.notes.takeIf { it.isNotBlank() }
                )
                onSuccess(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AddViewModel", "Error saving prepaid expense", e)
                _prepaidExpenseUiState.update { currentState ->
                    currentState.copy(
                        isLoading = false,
                        error = e.message ?: "Failed to save prepaid expense"
                    )
                }
            } finally {
                _prepaidExpenseUiState.update { it.copy(isLoading = false) }
            }
        }
    }

    // Validation helpers
    private fun validateAmount(amount: String): String? {
        return when {
            amount.isBlank() -> "Amount is required"
            amount.toDoubleOrNull() == null -> "Invalid amount"
            amount.toDouble() <= 0 -> "Amount must be greater than 0"
            else -> null
        }
    }
    
    private fun validateMerchant(merchant: String): String? {
        return when {
            merchant.isBlank() -> "Merchant/Description is required"
            merchant.length < 2 -> "Too short"
            else -> null
        }
    }
    
    private fun validateCategory(category: String): String? {
        return when {
            category.isBlank() -> "Category is required"
            else -> null
        }
    }
}

enum class PaymentChannel {
    CASH, CREDIT_CARD, ACCOUNT
}

// UI State Classes
data class AddUiState(
    val currentTab: Int = 0
)

data class TransactionUiState(
    val amount: String = "",
    val amountError: String? = null,
    val transactionType: TransactionType = TransactionType.EXPENSE,
    /** When [transactionType] is [TransactionType.TRANSFER], e.g. [TransferKind.CC_BILL_PAYMENT]. */
    val transferKind: String? = null,
    val paymentChannel: PaymentChannel = PaymentChannel.ACCOUNT,
    val merchant: String = "",
    val merchantError: String? = null,
    val category: String = "Others",
    val categoryError: String? = null,
    val date: LocalDateTime = LocalDateTime.now(),
    val notes: String = "",
    val isRecurring: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
    val selectedAccount: AccountBalanceEntity? = null,
    val currency: String = "INR",
    val receiptUris: List<Uri> = emptyList(),
    val budgetImpactType: BudgetImpactType? = null,
    val budgetCategory: String? = null,
    val isSplitEnabled: Boolean = false,
    val splits: List<SplitItem> = emptyList(),
    val tags: List<String> = emptyList(),
    val fromUnrecognizedSms: Boolean = false,
    val sourceSmsBody: String? = null,
    val sourceSmsSender: String? = null,
    val sourceUnrecognizedSmsId: Long? = null,
) {
    private val areSplitsBalanced: Boolean
        get() {
            if (splits.size < 2) return false
            val total = amount.toBigDecimalOrNull() ?: return false
            val splitsSum = splits.fold(BigDecimal.ZERO) { acc, s -> acc + s.amount }
            return (total - splitsSum).abs() <= BigDecimal("0.01")
        }

    val isValid: Boolean
        get() = amount.isNotBlank() &&
                amount.toDoubleOrNull() != null &&
                amount.toDouble() > 0 &&
                merchant.isNotBlank() &&
                category.isNotBlank() &&
                amountError == null &&
                merchantError == null &&
                categoryError == null &&
                (budgetImpactType == null || budgetCategory != null) &&
                (!isSplitEnabled || areSplitsBalanced)
}

data class SubscriptionUiState(
    val serviceName: String = "",
    val serviceError: String? = null,
    val amount: String = "",
    val amountError: String? = null,
    val billingCycle: String = "Monthly",
    val billingCycleError: String? = null,
    val nextPaymentDate: LocalDate = LocalDate.now().plusMonths(1),
    val category: String = "Subscriptions",
    val categoryError: String? = null,
    val notes: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    val currency: String = "INR"
) {
    val isValid: Boolean
        get() = serviceName.isNotBlank() &&
                amount.isNotBlank() &&
                amount.toDoubleOrNull() != null &&
                amount.toDouble() > 0 &&
                billingCycle.isNotBlank() &&
                category.isNotBlank() &&
                serviceError == null &&
                amountError == null &&
                categoryError == null
}

internal data class PrepaidExpenseUiState(
    val merchantName: String = "",
    val merchantError: String? = null,
    val amount: String = "",
    val amountError: String? = null,
    val paymentDate: LocalDate = LocalDate.now(),
    val coverageInput: PrepaidCoverageInput = PrepaidCoverageInput(start = paymentDate),
    val category: String = "Others",
    val categoryError: String? = null,
    val notes: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    val currency: String = "INR"
) {
    val isValid: Boolean
        get() = merchantName.isNotBlank() &&
                amount.toBigDecimalOrNull()?.let { it > BigDecimal.ZERO } == true &&
                coverageInput.coverage != null &&
                category.isNotBlank() &&
                merchantError == null &&
                amountError == null &&
                categoryError == null
}

private const val RULES_DEBOUNCE_MS = 700L
