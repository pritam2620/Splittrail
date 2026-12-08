package com.example.domain

import com.example.model.ExpenseCategory
import com.example.model.ExpenseGroup
import com.example.model.GroupExpense
import com.example.model.PersonalExpense
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class AnalyticsPeriod(val label: String) {
    MONTHLY("Monthly"),
    YEARLY("Yearly")
}

enum class ExpenseSourceFilter(val label: String) {
    ALL("All"),
    PERSONAL("Personal"),
    GROUP("Group")
}

data class TimeBucketSpend(
    val label: String,
    val personalCents: Long,
    val groupCents: Long
) {
    val totalCents: Long get() = personalCents + groupCents

    fun amountFor(filter: ExpenseSourceFilter): Long = when (filter) {
        ExpenseSourceFilter.ALL -> totalCents
        ExpenseSourceFilter.PERSONAL -> personalCents
        ExpenseSourceFilter.GROUP -> groupCents
    }
}

data class CategoryBreakdownItem(
    val category: ExpenseCategory,
    val personalCents: Long,
    val groupCents: Long
) {
    val totalCents: Long get() = personalCents + groupCents

    fun amountFor(filter: ExpenseSourceFilter): Long = when (filter) {
        ExpenseSourceFilter.ALL -> totalCents
        ExpenseSourceFilter.PERSONAL -> personalCents
        ExpenseSourceFilter.GROUP -> groupCents
    }
}

data class AccountDashboardSummary(
    val periodLabel: String,
    val personalTotalCents: Long,
    val groupTotalCents: Long,
    val combinedTotalCents: Long,
    val filteredTotalCents: Long,
    val personalCount: Int,
    val groupCount: Int,
    val filteredCount: Int,
    val categoryBreakdown: List<CategoryBreakdownItem>,
    val timeBuckets: List<TimeBucketSpend>
)

object AccountAnalyticsCalculator {

    fun resolveUserShareCents(
        expense: GroupExpense,
        groupsById: Map<String, ExpenseGroup>,
        currentUserId: String
    ): Long {
        val group = groupsById[expense.groupId]
        val myMemberIds = buildSet {
            add(currentUserId)
            group?.members?.forEach { member ->
                if (member.id == currentUserId || member.linkedUid == currentUserId) {
                    add(member.id)
                }
            }
        }
        if (expense.splits.isNotEmpty()) {
            return myMemberIds.sumOf { memberId -> expense.splits[memberId] ?: 0L }
        }
        val participants = expense.participantIds
        val matchingCount = participants.count { it in myMemberIds }
        return if (matchingCount > 0 && participants.isNotEmpty() && expense.amountCents > 0L) {
            (expense.amountCents * matchingCount) / participants.size
        } else {
            0L
        }
    }

    fun computeDashboardSummary(
        personalExpenses: List<PersonalExpense>,
        groupExpenses: List<GroupExpense>,
        groups: List<ExpenseGroup>,
        currentUserId: String,
        period: AnalyticsPeriod,
        year: Int,
        monthZeroBased: Int,
        sourceFilter: ExpenseSourceFilter,
        timeZone: TimeZone = TimeZone.getDefault()
    ): AccountDashboardSummary {
        val groupsById = groups.associateBy { it.id }
        val cal = Calendar.getInstance(timeZone)

        val bucketCount = when (period) {
            AnalyticsPeriod.MONTHLY -> {
                cal.set(Calendar.YEAR, year)
                cal.set(Calendar.MONTH, monthZeroBased)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                if (maxDay > 28) 5 else 4
            }
            AnalyticsPeriod.YEARLY -> 12
        }

        val personalBuckets = LongArray(bucketCount)
        val groupBuckets = LongArray(bucketCount)
        val personalByCategory = mutableMapOf<ExpenseCategory, Long>()
        val groupByCategory = mutableMapOf<ExpenseCategory, Long>()

        var personalTotal = 0L
        var groupTotal = 0L
        var personalCount = 0
        var groupCount = 0

        fun bucketIndexFor(millis: Long): Int? {
            cal.timeInMillis = millis
            val itemYear = cal.get(Calendar.YEAR)
            if (itemYear != year) return null
            return when (period) {
                AnalyticsPeriod.MONTHLY -> {
                    if (cal.get(Calendar.MONTH) != monthZeroBased) return null
                    val day = cal.get(Calendar.DAY_OF_MONTH)
                    ((day - 1) / 7).coerceIn(0, bucketCount - 1)
                }
                AnalyticsPeriod.YEARLY -> {
                    cal.get(Calendar.MONTH).coerceIn(0, 11)
                }
            }
        }

        for (expense in personalExpenses) {
            val idx = bucketIndexFor(expense.occurredAtMillis) ?: continue
            val amount = expense.amountCents.coerceAtLeast(0L)
            if (amount == 0L) continue
            personalTotal += amount
            personalCount++
            personalBuckets[idx] += amount
            val cat = expense.categoryEnum()
            personalByCategory[cat] = (personalByCategory[cat] ?: 0L) + amount
        }

        for (expense in groupExpenses) {
            val idx = bucketIndexFor(expense.occurredAtMillis) ?: continue
            val shareCents = resolveUserShareCents(expense, groupsById, currentUserId).coerceAtLeast(0L)
            if (shareCents == 0L) continue
            groupTotal += shareCents
            groupCount++
            groupBuckets[idx] += shareCents
            val cat = expense.categoryEnum()
            groupByCategory[cat] = (groupByCategory[cat] ?: 0L) + shareCents
        }

        val bucketLabels = when (period) {
            AnalyticsPeriod.MONTHLY -> (1..bucketCount).map { "W$it" }
            AnalyticsPeriod.YEARLY -> {
                val shortMonths = DateFormatSymbols(Locale.getDefault()).shortMonths
                (0 until 12).map { m ->
                    shortMonths.getOrNull(m)?.take(1)?.uppercase(Locale.getDefault()) ?: "${m + 1}"
                }
            }
        }

        val timeBuckets = (0 until bucketCount).map { idx ->
            TimeBucketSpend(
                label = bucketLabels[idx],
                personalCents = personalBuckets[idx],
                groupCents = groupBuckets[idx]
            )
        }

        val categoryBreakdown = ExpenseCategory.entries.mapNotNull { cat ->
            val p = personalByCategory[cat] ?: 0L
            val g = groupByCategory[cat] ?: 0L
            val item = CategoryBreakdownItem(category = cat, personalCents = p, groupCents = g)
            if (item.amountFor(sourceFilter) > 0L) item else null
        }.sortedByDescending { it.amountFor(sourceFilter) }

        val periodLabel = when (period) {
            AnalyticsPeriod.MONTHLY -> {
                val monthName = DateFormatSymbols(Locale.getDefault()).months
                    .getOrNull(monthZeroBased)
                    ?.takeIf { it.isNotBlank() }
                    ?: "Month ${monthZeroBased + 1}"
                "$monthName $year"
            }
            AnalyticsPeriod.YEARLY -> year.toString()
        }

        val filteredTotal = when (sourceFilter) {
            ExpenseSourceFilter.ALL -> personalTotal + groupTotal
            ExpenseSourceFilter.PERSONAL -> personalTotal
            ExpenseSourceFilter.GROUP -> groupTotal
        }
        val filteredCount = when (sourceFilter) {
            ExpenseSourceFilter.ALL -> personalCount + groupCount
            ExpenseSourceFilter.PERSONAL -> personalCount
            ExpenseSourceFilter.GROUP -> groupCount
        }

        return AccountDashboardSummary(
            periodLabel = periodLabel,
            personalTotalCents = personalTotal,
            groupTotalCents = groupTotal,
            combinedTotalCents = personalTotal + groupTotal,
            filteredTotalCents = filteredTotal,
            personalCount = personalCount,
            groupCount = groupCount,
            filteredCount = filteredCount,
            categoryBreakdown = categoryBreakdown,
            timeBuckets = timeBuckets
        )
    }
}
