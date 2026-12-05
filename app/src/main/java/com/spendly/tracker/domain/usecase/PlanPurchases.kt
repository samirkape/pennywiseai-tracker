package com.spendly.tracker.domain.usecase

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

const val PURCHASE_FORECAST_MONTHS = 12

data class PurchaseFunding(
    val startedAt: LocalDateTime,
    val openingFunds: BigDecimal,
    val protectedRates: Map<YearMonth, Int>,
) {
    val firstMonth: YearMonth get() = YearMonth.from(startedAt).plusMonths(1)

    fun protectedRate(month: YearMonth): Int = protectedRates.entries
        .filter { it.key <= month }
        .maxByOrNull { it.key }?.value ?: 0
}

data class PlannedPurchase(
    val id: String,
    val name: String,
    val price: BigDecimal,
    val neededBy: YearMonth? = null,
    val plannedFor: YearMonth? = null,
    val skipped: Boolean = false,
    val hasLink: Boolean = false,
    val category: PlannedPurchaseCategory = PlannedPurchaseCategory.OPTIONAL,
    val requiredBy: LocalDate? = null,
    val fundingSource: PurchaseFundingSource = PurchaseFundingSource.SET_ASIDE,
)

enum class PlannedPurchaseCategory { ESSENTIAL, OPTIONAL }
enum class PurchaseFundingSource { SET_ASIDE, MONTHLY_SPENDABLE }

data class PurchaseMonthActuals(
    val income: BigDecimal = BigDecimal.ZERO,
    val ordinarySpending: BigDecimal = BigDecimal.ZERO,
    val recordedPurchases: BigDecimal = BigDecimal.ZERO,
    val salary: BigDecimal = BigDecimal.ZERO,
    val monthlySpendablePurchases: BigDecimal = BigDecimal.ZERO,
)

data class PurchaseTiming(
    val month: YearMonth? = null,
    val shortfall: BigDecimal? = null,
    val overdue: Boolean = false,
    val fundingMonth: YearMonth? = null,
    val conflictsWithEssential: Boolean = false,
) {
    internal fun projectedFundingFraction(price: BigDecimal): Float? {
        if (month == null || overdue || conflictsWithEssential || price.signum() <= 0) return null
        val covered = (price - (shortfall ?: BigDecimal.ZERO)).coerceIn(BigDecimal.ZERO, price)
        return covered.divide(price, 4, RoundingMode.HALF_UP).toFloat()
    }
}

data class PurchaseForecastMonth(
    val month: YearMonth,
    val income: BigDecimal,
    val spendingBeforePlans: BigDecimal,
    val plannedSpending: BigDecimal,
    val remainingFunds: BigDecimal?,
    val remainingMonthlySpendable: BigDecimal?,
)

data class PurchaseRateComparison(
    val withoutPlans: BigDecimal,
    val withPlans: BigDecimal,
    val change: BigDecimal,
)

data class PurchaseForecast(
    val months: List<PurchaseForecastMonth>,
    val timings: Map<String, PurchaseTiming>,
    val basisMonths: Int,
    val hasIncomeBaseline: Boolean,
    val usesSalary: Boolean,
    val recentSavingsRate: BigDecimal?,
) {
    fun monthsThrough(endMonth: YearMonth): List<PurchaseForecastMonth> =
        months.takeWhile { it.month <= endMonth }

    fun rates(range: List<PurchaseForecastMonth>): PurchaseRateComparison? {
        if (!hasIncomeBaseline) return null
        val income = range.sumOf { it.income }
        if (income.signum() <= 0) return null
        val saved = income - range.sumOf { it.spendingBeforePlans }
        val planned = range.sumOf { it.plannedSpending }
        fun asPercent(amount: BigDecimal) = amount.movePointRight(2).divide(income, 4, RoundingMode.HALF_UP)
        return PurchaseRateComparison(asPercent(saved), asPercent(saved - planned), asPercent(-planned))
    }
}

/** Calculates one shared schedule for purchases supplied in priority order. */
fun planPurchases(
    funding: PurchaseFunding,
    purchases: List<PlannedPurchase>,
    actuals: Map<YearMonth, PurchaseMonthActuals>,
    history: List<PurchaseMonthActuals>,
    setupMonthPurchases: BigDecimal,
    today: LocalDate,
): PurchaseForecast {
    val currentMonth = YearMonth.from(today)
    val active = purchases.filter { !it.skipped && !it.hasLink }
    val firstSetAsideMonth = maxOf(currentMonth, funding.firstMonth)
    val firstMonth = if (active.any { it.fundingSource == PurchaseFundingSource.MONTHLY_SPENDABLE }) {
        currentMonth
    } else {
        firstSetAsideMonth
    }
    val salaryMonths = history.filter { it.salary.signum() > 0 }
    val usesSalary = salaryMonths.size >= 2
    val hasBaseline = history.count { it.income.signum() > 0 } >= 2
    val estimatedIncome = if (usesSalary) {
        average(salaryMonths.sumOf { it.salary }, salaryMonths.size)
    } else {
        average(history.sumOf { it.income }, history.size)
    }
    val estimatedSpending = average(history.sumOf { it.ordinarySpending }, history.size)
    var openingFunds = funding.openingFunds - setupMonthPurchases + actuals.entries
        .filter { it.key >= funding.firstMonth && it.key < firstSetAsideMonth }
        .sumOf { (month, actual) ->
            actual.income - actual.ordinarySpending - actual.recordedPurchases -
                protectedSavings(actual.income, funding.protectedRate(month))
        }

    var balance = openingFunds
    val setupMonthCount = if (firstMonth < firstSetAsideMonth) 1 else 0
    val months = List(PURCHASE_FORECAST_MONTHS + setupMonthCount) { offset ->
        val month = firstMonth.plusMonths(offset.toLong())
        val actual = actuals[month].takeIf { month == currentMonth } ?: PurchaseMonthActuals()
        val income = maxOf(estimatedIncome, actual.income)
        val ordinarySpending = maxOf(estimatedSpending, actual.ordinarySpending)
        val spending = ordinarySpending + actual.recordedPurchases
        val spendable = income - protectedSavings(income, funding.protectedRate(maxOf(month, funding.firstMonth)))
        if (month >= funding.firstMonth) balance += spendable - spending
        PurchaseForecastMonth(
            month, income, spending, BigDecimal.ZERO,
            balance.takeIf { hasBaseline || month < funding.firstMonth },
            (spendable - ordinarySpending - actual.monthlySpendablePurchases).takeIf { hasBaseline },
        )
    }.toMutableList()
    val timings = mutableMapOf<String, PurchaseTiming>()

    fun monthIndex(month: YearMonth): Int = if (month < firstMonth) {
        -1
    } else {
        months.indexOfFirst { it.month == month }.takeIf { it >= 0 } ?: months.size
    }

    fun debitsSetAside(index: Int, source: PurchaseFundingSource): Boolean =
        source == PurchaseFundingSource.SET_ASIDE || months[index].month >= funding.firstMonth

    fun reserve(index: Int, paymentMonth: YearMonth, purchase: PlannedPurchase): BigDecimal? {
        val price = purchase.price
        val debitsSetAside = debitsSetAside(index, purchase.fundingSource)
        if (debitsSetAside) {
            if (index < 0) openingFunds -= price
            for (offset in maxOf(0, index) until months.size) {
                val month = months[offset]
                months[offset] = month.copy(remainingFunds = month.remainingFunds?.minus(price))
            }
        }
        val monthlyBalance = if (purchase.fundingSource == PurchaseFundingSource.MONTHLY_SPENDABLE && index >= 0) {
            val month = months[index]
            month.remainingMonthlySpendable?.minus(price).also { remaining ->
                months[index] = month.copy(remainingMonthlySpendable = remaining)
            }
        } else {
            null
        }
        val paymentIndex = monthIndex(paymentMonth)
        if (paymentIndex in months.indices) {
            val month = months[paymentIndex]
            months[paymentIndex] = month.copy(plannedSpending = month.plannedSpending + price)
        }
        if (index < 0) return openingFunds
        val rollingBalance = months[index].remainingFunds.takeIf { debitsSetAside }
        return listOfNotNull(rollingBalance, monthlyBalance).minOrNull()
    }

    fun scheduleFlexible(purchase: PlannedPurchase): Int? {
        if (!hasBaseline) return null
        val source = purchase.fundingSource
        val candidateIndices = if (source == PurchaseFundingSource.MONTHLY_SPENDABLE) {
            months.indices.take(PURCHASE_FORECAST_MONTHS)
        } else {
            months.indices.drop(setupMonthCount)
        }
        val firstFit = candidateIndices.firstOrNull { index ->
            val fitsWithinMonth = source == PurchaseFundingSource.SET_ASIDE ||
                checkNotNull(months[index].remainingMonthlySpendable) >= purchase.price
            val protectsLaterPurchases = !debitsSetAside(index, source) ||
                (index until months.size).all { checkNotNull(months[it].remainingFunds) >= purchase.price }
            fitsWithinMonth && protectsLaterPurchases
        } ?: return null
        val month = months[firstFit].month
        reserve(firstFit, month, purchase)
        timings[purchase.id] = PurchaseTiming(month = month)
        return firstFit
    }

    val (essentials, optional) = active.partition { it.category == PlannedPurchaseCategory.ESSENTIAL }
    val commitments = essentials.mapNotNull { essentialCommitment(it, today) }
        .sortedWith(compareBy({ it.fundingMonth }, { it.purchase.requiredBy ?: it.paymentMonth.atEndOfMonth() }))
    val essentialFundingIndices = mutableSetOf<Int>()
    val essentialMonthlyIndices = mutableSetOf<Int>()
    for (commitment in commitments) {
        val fundingIndex = monthIndex(commitment.fundingMonth)
        if (fundingIndex >= months.size) continue
        val purchase = commitment.purchase
        val monthlyFundingClosed = fundingIndex < 0 && purchase.fundingSource == PurchaseFundingSource.MONTHLY_SPENDABLE
        val index = if (monthlyFundingClosed) 0 else fundingIndex
        val balanceAfter = reserve(index, commitment.paymentMonth, purchase)
        if (debitsSetAside(index, purchase.fundingSource)) essentialFundingIndices += index
        if (purchase.fundingSource == PurchaseFundingSource.MONTHLY_SPENDABLE) essentialMonthlyIndices += index
        timings[commitment.purchase.id] = PurchaseTiming(
            month = commitment.paymentMonth,
            shortfall = if (monthlyFundingClosed) purchase.price else balanceAfter.shortfall(),
            overdue = commitment.overdue,
            fundingMonth = commitment.fundingMonth,
        )
    }
    for (purchase in essentials) {
        if (purchase.requiredBy != null || purchase.plannedFor != null) continue
        val index = scheduleFlexible(purchase) ?: continue
        if (debitsSetAside(index, purchase.fundingSource)) essentialFundingIndices += index
        if (purchase.fundingSource == PurchaseFundingSource.MONTHLY_SPENDABLE) essentialMonthlyIndices += index
    }

    for (purchase in optional) {
        val pinned = purchase.plannedFor ?: continue
        val index = monthIndex(pinned)
        if (index !in months.indices) {
            timings[purchase.id] = PurchaseTiming(overdue = pinned < firstMonth)
            continue
        }
        val conflictsWithRollingFunds = debitsSetAside(index, purchase.fundingSource) && essentialFundingIndices.any { essentialIndex ->
            essentialIndex >= index && months[essentialIndex].remainingFunds?.let { it < purchase.price } == true
        }
        val conflictsWithMonthlyFunds = purchase.fundingSource == PurchaseFundingSource.MONTHLY_SPENDABLE &&
            index in essentialMonthlyIndices && months[index].remainingMonthlySpendable?.let { it < purchase.price } == true
        val balanceAfter = reserve(index, pinned, purchase)
        timings[purchase.id] = PurchaseTiming(
            month = pinned, shortfall = balanceAfter.shortfall(),
            conflictsWithEssential = conflictsWithRollingFunds || conflictsWithMonthlyFunds,
        )
    }
    for (purchase in optional) {
        if (purchase.plannedFor == null) scheduleFlexible(purchase)
    }

    val recentSavingsRate = if (hasBaseline && estimatedIncome.signum() > 0) {
        (estimatedIncome - estimatedSpending).movePointRight(2).divide(estimatedIncome, 4, RoundingMode.HALF_UP)
    } else {
        null
    }
    return PurchaseForecast(months, timings, history.size, hasBaseline, usesSalary, recentSavingsRate)
}

private data class EssentialCommitment(
    val purchase: PlannedPurchase,
    val paymentMonth: YearMonth,
    val fundingMonth: YearMonth,
    val overdue: Boolean,
)

private fun essentialCommitment(purchase: PlannedPurchase, today: LocalDate): EssentialCommitment? {
    val currentMonth = YearMonth.from(today)
    val requiredBy = purchase.requiredBy
    val pinned = purchase.plannedFor
    if (requiredBy == null) {
        if (pinned == null) return null
        return if (pinned < currentMonth) {
            EssentialCommitment(purchase, currentMonth, currentMonth.minusMonths(1), overdue = true)
        } else {
            EssentialCommitment(purchase, pinned, pinned, overdue = false)
        }
    }
    if (requiredBy < today) {
        return EssentialCommitment(purchase, currentMonth, currentMonth.minusMonths(1), overdue = true)
    }
    val dueMonth = YearMonth.from(requiredBy)
    if (pinned != null && pinned in currentMonth..<dueMonth) {
        return EssentialCommitment(purchase, pinned, pinned, overdue = false)
    }
    // Income forecast at month-end cannot fund a payment due earlier in that month.
    val fundingMonth = if (requiredBy == dueMonth.atEndOfMonth()) dueMonth else dueMonth.minusMonths(1)
    return EssentialCommitment(purchase, dueMonth, fundingMonth, overdue = false)
}

private fun BigDecimal?.shortfall(): BigDecimal? = this?.negate()?.takeIf { it.signum() > 0 }

private fun average(sum: BigDecimal, count: Int): BigDecimal = if (count == 0) {
    BigDecimal.ZERO
} else {
    sum.divide(BigDecimal(count), 8, RoundingMode.HALF_UP)
}

private fun protectedSavings(income: BigDecimal, rate: Int): BigDecimal =
    income.multiply(BigDecimal(rate)).movePointLeft(2)
