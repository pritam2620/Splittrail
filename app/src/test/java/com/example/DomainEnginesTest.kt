package com.example

import com.example.domain.AccountAnalyticsCalculator
import com.example.domain.AnalyticsPeriod
import com.example.domain.ExpenseSourceFilter
import com.example.domain.GroupFundCalculator
import com.example.domain.OfflineReceiptParser
import com.example.domain.SettlementCalculator
import com.example.domain.YearMonthKey
import com.example.model.ExpenseCategory
import com.example.model.ExpenseGroup
import com.example.model.ExpensePaymentSource
import com.example.model.GROUP_FUND_PAYER_ID
import com.example.model.GroupExpense
import com.example.model.GroupFundContribution
import com.example.model.GroupMember
import com.example.model.PersonalExpense
import com.example.model.SettlementRecord
import com.example.model.SplitScope
import com.example.model.SplitType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class DomainEnginesTest {

    private val alex = GroupMember(id = "alex", name = "Alex")
    private val maya = GroupMember(id = "maya", name = "Maya")
    private val sam = GroupMember(id = "sam", name = "Sam")
    private val tripGroup = ExpenseGroup(
        id = "trip_1",
        name = "Kyoto Trip",
        currency = "USD",
        members = listOf(alex, maya, sam)
    )

    @Test
    fun `settlement calculator handles all-member and selected-member expenses plus settlements`() {
        // Expense 1: Alex pays $90 shared with ALL (Alex, Maya, Sam -> $30 each)
        val exp1 = GroupExpense(
            id = "e1",
            groupId = "trip_1",
            amountCents = 9000L,
            paidByMemberId = "alex",
            splitScope = SplitScope.ALL.name,
            splitType = SplitType.EQUAL.name,
            participantIds = listOf("alex", "maya", "sam"),
            splits = mapOf("alex" to 3000L, "maya" to 3000L, "sam" to 3000L)
        )
        // Expense 2: Maya pays $40 shared with SELECTED (Maya, Sam only -> $20 each; Alex owes $0)
        val exp2 = GroupExpense(
            id = "e2",
            groupId = "trip_1",
            amountCents = 4000L,
            paidByMemberId = "maya",
            splitScope = SplitScope.SELECTED.name,
            splitType = SplitType.EQUAL.name,
            participantIds = listOf("maya", "sam"),
            splits = mapOf("maya" to 2000L, "sam" to 2000L)
        )

        val balances = SettlementCalculator.calculateMemberBalances(
            group = tripGroup,
            expenses = listOf(exp1, exp2),
            settlements = emptyList()
        )

        // Alex: paid 9000, share 3000 => +6000
        // Maya: paid 4000, share 3000+2000=5000 => -1000
        // Sam: paid 0, share 3000+2000=5000 => -5000
        assertEquals(6000L, balances.first { it.member.id == "alex" }.netCents)
        assertEquals(-1000L, balances.first { it.member.id == "maya" }.netCents)
        assertEquals(-5000L, balances.first { it.member.id == "sam" }.netCents)

        val transfers = SettlementCalculator.simplifyDebts(balances)
        assertEquals(2, transfers.size)
        assertEquals("sam", transfers[0].fromMember.id)
        assertEquals("alex", transfers[0].toMember.id)
        assertEquals(5000L, transfers[0].amountCents)
        assertEquals("maya", transfers[1].fromMember.id)
        assertEquals("alex", transfers[1].toMember.id)
        assertEquals(1000L, transfers[1].amountCents)

        // Record Sam paying Alex $50
        val settledBalances = SettlementCalculator.calculateMemberBalances(
            group = tripGroup,
            expenses = listOf(exp1, exp2),
            settlements = listOf(
                SettlementRecord(
                    id = "s1",
                    groupId = "trip_1",
                    fromMemberId = "sam",
                    toMemberId = "alex",
                    amountCents = 5000L
                )
            )
        )
        assertEquals(0L, settledBalances.first { it.member.id == "sam" }.netCents)
        assertEquals(1000L, settledBalances.first { it.member.id == "alex" }.netCents)
    }

    @Test
    fun `split computation validates exact and percent inputs accurately`() {
        val validExact = SettlementCalculator.computeSplits(
            amountCents = 5000L,
            participantIds = listOf("alex", "maya"),
            splitType = SplitType.EXACT,
            exactInputsCents = mapOf("alex" to 3200L, "maya" to 1800L),
            percentInputs = emptyMap()
        )
        assertTrue(validExact.isValid)
        assertEquals(3200L, validExact.splits["alex"])

        val invalidPercent = SettlementCalculator.computeSplits(
            amountCents = 5000L,
            participantIds = listOf("alex", "maya"),
            splitType = SplitType.PERCENT,
            exactInputsCents = emptyMap(),
            percentInputs = mapOf("alex" to 60.0, "maya" to 30.0)
        )
        assertFalse(invalidPercent.isValid)

        val validThreeWayPercent = SettlementCalculator.computeSplits(
            amountCents = 10000L,
            participantIds = listOf("alex", "maya", "sam"),
            splitType = SplitType.PERCENT,
            exactInputsCents = emptyMap(),
            percentInputs = mapOf("alex" to 50.0, "maya" to 30.0, "sam" to 20.0)
        )
        assertTrue(validThreeWayPercent.isValid)
        assertEquals(5000L, validThreeWayPercent.splits["alex"])
        assertEquals(3000L, validThreeWayPercent.splits["maya"])
        assertEquals(2000L, validThreeWayPercent.splits["sam"])
        assertEquals(10000L, validThreeWayPercent.splits.values.sum())
    }

    @Test
    fun `offline receipt parser extracts merchant total date items and category`() {
        val sampleReceipt = """
            Blue Bottle Coffee
            2026-11-14
            Iced Latte      6.50
            Almond Croissant 4.75
            Subtotal        11.25
            Tax             0.95
            TOTAL           12.20
        """.trimIndent()

        val draft = OfflineReceiptParser.parseReceiptText(sampleReceipt)
        assertEquals("Blue Bottle Coffee", draft.merchant)
        assertEquals(1220L, draft.amountCents)
        assertEquals(ExpenseCategory.FOOD, draft.category)
        assertEquals(2, draft.lineItems.size)
        assertTrue(draft.occurredAtMillis != null)
    }

    @Test
    fun `account analytics aggregates personal and group expenses on monthly and yearly basis`() {
        val tz = TimeZone.getTimeZone("UTC")
        fun utcMillis(year: Int, monthZeroBased: Int, day: Int): Long =
            Calendar.getInstance(tz).apply {
                set(year, monthZeroBased, day, 12, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

        val dec5 = utcMillis(2026, Calendar.DECEMBER, 5)   // W1 of Dec
        val dec18 = utcMillis(2026, Calendar.DECEMBER, 18) // W3 of Dec
        val oct10 = utcMillis(2026, Calendar.OCTOBER, 10)  // Oct 2026

        val personalExpenses = listOf(
            PersonalExpense(
                id = "p1",
                userId = "alex",
                title = "Coffee",
                amountCents = 1500L,
                category = ExpenseCategory.FOOD.name,
                occurredAtMillis = dec5
            ),
            PersonalExpense(
                id = "p2",
                userId = "alex",
                title = "Train Pass",
                amountCents = 4500L,
                category = ExpenseCategory.TRANSPORT.name,
                occurredAtMillis = oct10
            )
        )

        val groupExpenses = listOf(
            GroupExpense(
                id = "g1",
                groupId = "trip_1",
                amountCents = 9000L,
                category = ExpenseCategory.LODGING.name,
                paidByMemberId = "maya",
                participantIds = listOf("alex", "maya", "sam"),
                splits = mapOf("alex" to 3000L, "maya" to 3000L, "sam" to 3000L),
                occurredAtMillis = dec18
            ),
            // Expense only between maya and sam -> alex share is 0
            GroupExpense(
                id = "g2",
                groupId = "trip_1",
                amountCents = 4000L,
                category = ExpenseCategory.FOOD.name,
                paidByMemberId = "maya",
                participantIds = listOf("maya", "sam"),
                splits = mapOf("maya" to 2000L, "sam" to 2000L),
                occurredAtMillis = dec5
            )
        )

        val monthlySummary = AccountAnalyticsCalculator.computeDashboardSummary(
            personalExpenses = personalExpenses,
            groupExpenses = groupExpenses,
            groups = listOf(tripGroup),
            currentUserId = "alex",
            period = AnalyticsPeriod.MONTHLY,
            year = 2026,
            monthZeroBased = Calendar.DECEMBER,
            sourceFilter = ExpenseSourceFilter.ALL,
            timeZone = tz
        )
        assertEquals(1500L, monthlySummary.personalTotalCents)
        assertEquals(3000L, monthlySummary.groupTotalCents)
        assertEquals(4500L, monthlySummary.combinedTotalCents)
        assertEquals(5, monthlySummary.timeBuckets.size) // Dec has 31 days -> W1..W5
        assertEquals(1500L, monthlySummary.timeBuckets[0].personalCents) // W1
        assertEquals(3000L, monthlySummary.timeBuckets[2].groupCents)    // W3
        assertEquals(2, monthlySummary.categoryBreakdown.size)

        val yearlyGroupOnly = AccountAnalyticsCalculator.computeDashboardSummary(
            personalExpenses = personalExpenses,
            groupExpenses = groupExpenses,
            groups = listOf(tripGroup),
            currentUserId = "alex",
            period = AnalyticsPeriod.YEARLY,
            year = 2026,
            monthZeroBased = Calendar.DECEMBER,
            sourceFilter = ExpenseSourceFilter.GROUP,
            timeZone = tz
        )
        assertEquals(6000L, yearlyGroupOnly.personalTotalCents) // 1500 + 4500
        assertEquals(3000L, yearlyGroupOnly.groupTotalCents)
        assertEquals(3000L, yearlyGroupOnly.filteredTotalCents)
        assertEquals(12, yearlyGroupOnly.timeBuckets.size)
        assertEquals(ExpenseCategory.LODGING, yearlyGroupOnly.categoryBreakdown.single().category)
    }

    @Test
    fun `group fund carries forward unused balance across months and handles fund plus member shortfall`() {
        val tz = TimeZone.getTimeZone("UTC")
        fun utcMillis(year: Int, monthZeroBased: Int, day: Int): Long =
            Calendar.getInstance(tz).apply {
                set(year, monthZeroBased, day, 12, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

        val nov5 = utcMillis(2026, Calendar.NOVEMBER, 5)
        val nov12 = utcMillis(2026, Calendar.NOVEMBER, 12)
        val dec3 = utcMillis(2026, Calendar.DECEMBER, 3)
        val dec10 = utcMillis(2026, Calendar.DECEMBER, 10)
        val dec20 = utcMillis(2026, Calendar.DECEMBER, 20)

        // November: Alex adds $100, Maya adds $100 -> $200 fund
        // November expense: $120 paid fully from Fund ($40 each) -> $80 carries forward to December!
        // December: Maya adds $20 (fund pool becomes $80 carry + $20 = $100)
        // December expense 1: $150 total -> $100 from Fund + $50 paid directly by Alex ($50 each share)
        // Total spend: $120 + $150 = $270 -> $90 share each.
        // Paid total: Alex = $100 fund + $50 direct = $150 (net +$60)
        //             Maya = $100 fund + $20 fund = $120 (net +$30)
        //             Sam  = $0 (net -$90)
        val contributions = listOf(
            GroupFundContribution(
                id = "c1",
                groupId = "trip_1",
                memberId = "alex",
                amountCents = 10000L,
                contributedAtMillis = nov5
            ),
            GroupFundContribution(
                id = "c2",
                groupId = "trip_1",
                memberId = "maya",
                amountCents = 10000L,
                contributedAtMillis = nov5
            ),
            GroupFundContribution(
                id = "c3",
                groupId = "trip_1",
                memberId = "maya",
                amountCents = 2000L,
                contributedAtMillis = dec3
            )
        )

        val expenses = listOf(
            GroupExpense(
                id = "e1",
                groupId = "trip_1",
                amountCents = 12000L,
                paidByMemberId = GROUP_FUND_PAYER_ID,
                paymentSource = ExpensePaymentSource.FUND.name,
                fundPaidCents = 12000L,
                participantIds = listOf("alex", "maya", "sam"),
                splits = mapOf("alex" to 4000L, "maya" to 4000L, "sam" to 4000L),
                occurredAtMillis = nov12
            ),
            GroupExpense(
                id = "e2",
                groupId = "trip_1",
                amountCents = 15000L,
                paidByMemberId = "alex",
                paymentSource = ExpensePaymentSource.FUND_PLUS_MEMBER.name,
                fundPaidCents = 10000L,
                participantIds = listOf("alex", "maya", "sam"),
                splits = mapOf("alex" to 5000L, "maya" to 5000L, "sam" to 5000L),
                occurredAtMillis = dec10
            )
        )

        val summary = GroupFundCalculator.computeFundSummary(
            contributions = contributions,
            expenses = expenses,
            referenceMonth = YearMonthKey(2027, Calendar.JANUARY),
            timeZone = tz
        )

        val novLedger = summary.ledgerForMonth(YearMonthKey(2026, Calendar.NOVEMBER), contributions, expenses)
        assertEquals(0L, novLedger.openingCarryForwardCents)
        assertEquals(20000L, novLedger.contributionsCents)
        assertEquals(12000L, novLedger.fundSpentCents)
        assertEquals(8000L, novLedger.closingCarryForwardCents)

        val decLedger = summary.ledgerForMonth(YearMonthKey(2026, Calendar.DECEMBER), contributions, expenses)
        assertEquals(8000L, decLedger.openingCarryForwardCents) // carried forward from Nov!
        assertEquals(2000L, decLedger.contributionsCents)
        assertEquals(10000L, decLedger.fundSpentCents)
        assertEquals(5000L, decLedger.memberDirectSpentCents)
        assertEquals(0L, decLedger.closingCarryForwardCents)

        val janLedger = summary.ledgerForMonth(YearMonthKey(2027, Calendar.JANUARY), contributions, expenses)
        assertEquals(0L, janLedger.openingCarryForwardCents)

        val plan = SettlementCalculator.buildSettlementPlan(
            group = tripGroup,
            expenses = expenses,
            settlements = emptyList(),
            contributions = contributions
        )

        val alexBal = plan.balances.first { it.member.id == "alex" }
        val mayaBal = plan.balances.first { it.member.id == "maya" }
        val samBal = plan.balances.first { it.member.id == "sam" }

        assertEquals(15000L, alexBal.paidCents)
        assertEquals(10000L, alexBal.fundContributedCents)
        assertEquals(5000L, alexBal.directPaidCents)
        assertEquals(9000L, alexBal.owedShareCents)
        assertEquals(6000L, alexBal.netCents)

        assertEquals(12000L, mayaBal.paidCents)
        assertEquals(3000L, mayaBal.netCents)

        assertEquals(0L, samBal.paidCents)
        assertEquals(-9000L, samBal.netCents)

        assertEquals(2, plan.suggestedTransfers.size)
        assertEquals(6000L, plan.suggestedTransfers.first { it.toMember.id == "alex" }.amountCents)
        assertEquals(3000L, plan.suggestedTransfers.first { it.toMember.id == "maya" }.amountCents)
        assertTrue(plan.fundTopUps.isEmpty())

        // Deficit scenario: add a $30 Fund expense when fund balance is $0 -> debtors must top up Fund by $30!
        val deficitExpenses = expenses + GroupExpense(
            id = "e3",
            groupId = "trip_1",
            amountCents = 3000L,
            paidByMemberId = GROUP_FUND_PAYER_ID,
            paymentSource = ExpensePaymentSource.FUND.name,
            fundPaidCents = 3000L,
            participantIds = listOf("alex", "maya", "sam"),
            splits = mapOf("alex" to 1000L, "maya" to 1000L, "sam" to 1000L),
            occurredAtMillis = dec20
        )
        val deficitPlan = SettlementCalculator.buildSettlementPlan(
            group = tripGroup,
            expenses = deficitExpenses,
            settlements = emptyList(),
            contributions = contributions
        )
        assertEquals(-3000L, deficitPlan.fundBalanceCents)
        assertEquals(3000L, deficitPlan.fundTopUps.sumOf { it.amountCents })
    }
}
