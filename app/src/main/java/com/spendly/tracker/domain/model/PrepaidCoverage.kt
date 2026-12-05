package com.spendly.tracker.domain.model

import com.spendly.tracker.data.database.entity.PrepaidExpenseEntity
import com.spendly.tracker.data.database.entity.PrepaidExpenseStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class PrepaidCoverage(val start: LocalDate, val end: LocalDate) {
    val isValid: Boolean
        get() = end >= start && end < start.plusMonths(MAX_MONTHS.toLong())

    val calendarMonths: Int
        get() = ChronoUnit.MONTHS.between(YearMonth.from(start), YearMonth.from(end)).toInt() + 1

    // Use anniversaries so a full month remains a full month even for a start on the 31st.
    val durationMonths: BigDecimal
        get() {
            val endExclusive = end.plusDays(1)
            val estimated = ChronoUnit.MONTHS.between(YearMonth.from(start), YearMonth.from(endExclusive))
            val fullMonths = if (start.plusMonths(estimated) > endExclusive) estimated - 1 else estimated
            val anniversary = start.plusMonths(fullMonths)
            val intervalDays = ChronoUnit.DAYS.between(anniversary, start.plusMonths(fullMonths + 1))
            val extraDays = ChronoUnit.DAYS.between(anniversary, endExclusive)
            return BigDecimal.valueOf(fullMonths) + BigDecimal.valueOf(extraDays)
                .divide(BigDecimal.valueOf(intervalDays), 10, RoundingMode.HALF_UP)
        }

    fun monthlyEquivalent(amount: BigDecimal): BigDecimal =
        amount.divide(durationMonths, 2, RoundingMode.HALF_UP)

    fun daysUntilEnd(today: LocalDate): Long = ChronoUnit.DAYS.between(today, end)

    fun progress(today: LocalDate): Float {
        val totalDays = ChronoUnit.DAYS.between(start, end.plusDays(1)).coerceAtLeast(1)
        val elapsedDays = ChronoUnit.DAYS.between(start, today).coerceIn(0, totalDays)
        return elapsedDays.toFloat() / totalDays
    }

    companion object {
        const val MAX_MONTHS = 120
        const val DEFAULT_MONTHS = 6

        fun forMonths(start: LocalDate, months: Int): PrepaidCoverage =
            PrepaidCoverage(start, start.plusMonths(months.toLong()).minusDays(1))
    }
}

enum class PrepaidPlanState {
    SCHEDULED, ACTIVE, EXPIRING, EXPIRED, CANCELLED, REFUNDED
}

val PrepaidExpenseEntity.coverage: PrepaidCoverage
    get() = PrepaidCoverage(startDate, endDate)

val PrepaidExpenseEntity.monthlyEquivalent: BigDecimal
    get() = if (exactCoverage) coverage.monthlyEquivalent(totalAmount)
    else totalAmount.divide(BigDecimal(totalMonths.coerceAtLeast(1)), 2, RoundingMode.HALF_UP)

fun PrepaidExpenseEntity.coverageState(today: LocalDate): PrepaidPlanState = when {
    status == PrepaidExpenseStatus.CANCELLED -> PrepaidPlanState.CANCELLED
    status == PrepaidExpenseStatus.REFUNDED -> PrepaidPlanState.REFUNDED
    status == PrepaidExpenseStatus.COMPLETED || today > endDate -> PrepaidPlanState.EXPIRED
    today < startDate -> PrepaidPlanState.SCHEDULED
    coverage.daysUntilEnd(today) <= 30 -> PrepaidPlanState.EXPIRING
    else -> PrepaidPlanState.ACTIVE
}

fun observePrepaidDate() = flow {
    while (true) {
        emit(LocalDate.now())
        delay(30_000)
    }
}.distinctUntilChanged()
