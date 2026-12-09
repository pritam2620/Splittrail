package com.example.domain

import com.example.model.GroupExpense
import com.example.model.GroupFundContribution
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class YearMonthKey(
    val year: Int,
    val monthZeroBased: Int
) : Comparable<YearMonthKey> {

    override fun compareTo(other: YearMonthKey): Int {
        val yearCmp = year.compareTo(other.year)
        return if (yearCmp != 0) yearCmp else monthZeroBased.compareTo(other.monthZeroBased)
    }

    fun prevMonth(): YearMonthKey =
        if (monthZeroBased == Calendar.JANUARY) YearMonthKey(year - 1, Calendar.DECEMBER)
        else YearMonthKey(year, monthZeroBased - 1)

    fun nextMonth(): YearMonthKey =
        if (monthZeroBased == Calendar.DECEMBER) YearMonthKey(year + 1, Calendar.JANUARY)
        else YearMonthKey(year, monthZeroBased + 1)

    fun label(locale: Locale = Locale.getDefault()): String {
        val monthName = DateFormatSymbols(locale).months
            .getOrNull(monthZeroBased)
            ?.takeIf { it.isNotBlank() }
            ?: "Month ${monthZeroBased + 1}"
        return "$monthName $year"
    }

    fun shortLabel(locale: Locale = Locale.getDefault()): String {
        val shortMonth = DateFormatSymbols(locale).shortMonths
            .getOrNull(monthZeroBased)
            ?.takeIf { it.isNotBlank() }
            ?: "M${monthZeroBased + 1}"
        return "$shortMonth $year"
    }

    companion object {
        fun current(timeZone: TimeZone = TimeZone.getDefault()): YearMonthKey =
            fromMillis(System.currentTimeMillis(), timeZone)

        fun fromMillis(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): YearMonthKey {
            val cal = Calendar.getInstance(timeZone).apply { timeInMillis = millis }
            return YearMonthKey(
                year = cal.get(Calendar.YEAR),
                monthZeroBased = cal.get(Calendar.MONTH)
            )
        }
    }
}

data class MonthlyFundLedger(
    val month: YearMonthKey,
    val openingCarryForwardCents: Long,
    val contributionsCents: Long,
    val fundSpentCents: Long,
    val memberDirectSpentCents: Long,
    val closingCarryForwardCents: Long,
    val contributionsInMonth: List<GroupFundContribution>,
    val fundExpensesInMonth: List<GroupExpense>
) {
    val availablePoolInMonthCents: Long
        get() = openingCarryForwardCents + contributionsCents

    val totalExpensesInMonthCents: Long
        get() = fundSpentCents + memberDirectSpentCents
}

data class GroupFundSummary(
    val totalContributedCents: Long,
    val totalFundSpentCents: Long,
    val totalMemberDirectSpentCents: Long,
    val currentFundBalanceCents: Long,
    val memberContributedTotals: Map<String, Long>,
    val monthlyLedgers: List<MonthlyFundLedger>,
    val timeZone: TimeZone = TimeZone.getDefault()
) {
    fun ledgerForMonth(
        month: YearMonthKey,
        allContributions: List<GroupFundContribution>,
        allExpenses: List<GroupExpense>
    ): MonthlyFundLedger {
        monthlyLedgers.firstOrNull { it.month == month }?.let { return it }

        val cal = Calendar.getInstance(timeZone)
        fun monthOf(millis: Long): YearMonthKey {
            cal.timeInMillis = millis
            return YearMonthKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
        }

        val openingCarry = allContributions
            .filter { monthOf(it.contributedAtMillis) < month }
            .sumOf { it.amountCents.coerceAtLeast(0L) } -
            allExpenses
                .filter { monthOf(it.occurredAtMillis) < month }
                .sumOf { it.resolvedFundPaidCents() }

        val monthContribs = allContributions
            .filter { monthOf(it.contributedAtMillis) == month }
            .sortedByDescending { it.contributedAtMillis }

        val monthExpenses = allExpenses.filter { monthOf(it.occurredAtMillis) == month }
        val monthContributed = monthContribs.sumOf { it.amountCents.coerceAtLeast(0L) }
        val monthFundSpent = monthExpenses.sumOf { it.resolvedFundPaidCents() }
        val monthMemberDirect = monthExpenses.sumOf { it.resolvedMemberPaidCents() }

        return MonthlyFundLedger(
            month = month,
            openingCarryForwardCents = openingCarry,
            contributionsCents = monthContributed,
            fundSpentCents = monthFundSpent,
            memberDirectSpentCents = monthMemberDirect,
            closingCarryForwardCents = openingCarry + monthContributed - monthFundSpent,
            contributionsInMonth = monthContribs,
            fundExpensesInMonth = monthExpenses.filter { it.resolvedFundPaidCents() > 0L }
        )
    }

    fun availableBalanceThroughMonth(
        month: YearMonthKey,
        allContributions: List<GroupFundContribution>,
        allExpenses: List<GroupExpense>
    ): Long = ledgerForMonth(month, allContributions, allExpenses).closingCarryForwardCents
}

object GroupFundCalculator {

    fun computeFundSummary(
        contributions: List<GroupFundContribution>,
        expenses: List<GroupExpense>,
        referenceMonth: YearMonthKey = YearMonthKey.current(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): GroupFundSummary {
        val contribsByMonth = contributions.groupBy {
            YearMonthKey.fromMillis(it.contributedAtMillis, timeZone)
        }
        val expensesByMonth = expenses.groupBy {
            YearMonthKey.fromMillis(it.occurredAtMillis, timeZone)
        }

        val activeMonths = (contribsByMonth.keys + expensesByMonth.keys + referenceMonth)
            .sorted()

        val earliest = activeMonths.first()
        val latest = maxOf(activeMonths.last(), referenceMonth)

        val continuousMonths = mutableListOf<YearMonthKey>()
        var cursor = earliest
        var guard = 0
        while (cursor <= latest && guard < 240) {
            continuousMonths += cursor
            cursor = cursor.nextMonth()
            guard++
        }

        val ledgers = mutableListOf<MonthlyFundLedger>()
        var runningBalance = 0L

        for (month in continuousMonths) {
            val opening = runningBalance
            val monthContribs = (contribsByMonth[month] ?: emptyList())
                .sortedByDescending { it.contributedAtMillis }
            val monthExps = expensesByMonth[month] ?: emptyList()

            val contributed = monthContribs.sumOf { it.amountCents.coerceAtLeast(0L) }
            val fundSpent = monthExps.sumOf { it.resolvedFundPaidCents() }
            val directSpent = monthExps.sumOf { it.resolvedMemberPaidCents() }
            val closing = opening + contributed - fundSpent

            ledgers += MonthlyFundLedger(
                month = month,
                openingCarryForwardCents = opening,
                contributionsCents = contributed,
                fundSpentCents = fundSpent,
                memberDirectSpentCents = directSpent,
                closingCarryForwardCents = closing,
                contributionsInMonth = monthContribs,
                fundExpensesInMonth = monthExps
                    .filter { it.resolvedFundPaidCents() > 0L }
                    .sortedByDescending { it.occurredAtMillis }
            )
            runningBalance = closing
        }

        val totalContributed = contributions.sumOf { it.amountCents.coerceAtLeast(0L) }
        val totalFundSpent = expenses.sumOf { it.resolvedFundPaidCents() }
        val totalDirectSpent = expenses.sumOf { it.resolvedMemberPaidCents() }
        val memberContribs = mutableMapOf<String, Long>()
        for (c in contributions) {
            val amt = c.amountCents.coerceAtLeast(0L)
            if (amt > 0L) {
                memberContribs[c.memberId] = (memberContribs[c.memberId] ?: 0L) + amt
            }
        }

        return GroupFundSummary(
            totalContributedCents = totalContributed,
            totalFundSpentCents = totalFundSpent,
            totalMemberDirectSpentCents = totalDirectSpent,
            currentFundBalanceCents = totalContributed - totalFundSpent,
            memberContributedTotals = memberContribs,
            monthlyLedgers = ledgers,
            timeZone = timeZone
        )
    }
}
