package com.example.domain

import com.example.model.ExpenseGroup
import com.example.model.GROUP_FUND_PAYER_ID
import com.example.model.GroupExpense
import com.example.model.GroupFundContribution
import com.example.model.GroupMember
import com.example.model.SettlementRecord
import com.example.model.SplitType
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToLong

data class MemberBalance(
    val member: GroupMember,
    val paidCents: Long,
    val owedShareCents: Long,
    val netCents: Long,
    val fundContributedCents: Long = 0L,
    val directPaidCents: Long = 0L,
    val settlementsSentCents: Long = 0L,
    val settlementsReceivedCents: Long = 0L
)

data class SuggestedTransfer(
    val fromMember: GroupMember,
    val toMember: GroupMember,
    val amountCents: Long
)

data class FundTopUpSuggestion(
    val member: GroupMember,
    val amountCents: Long
)

data class FundCreditHolder(
    val member: GroupMember,
    val creditCents: Long
)

data class GroupSettlementPlan(
    val balances: List<MemberBalance>,
    val suggestedTransfers: List<SuggestedTransfer>,
    val fundTopUps: List<FundTopUpSuggestion>,
    val fundHeldCredits: List<FundCreditHolder>,
    val fundBalanceCents: Long
)

data class SplitComputationResult(
    val splits: Map<String, Long>,
    val isValid: Boolean,
    val errorMessage: String? = null
)

object SettlementCalculator {

    /**
     * Calculates net balance per member including:
     * - direct member payments on expenses
     * - contributions deposited into the shared group fund
     * - member expense shares (from both fund-paid and member-paid expenses)
     * - recorded member-to-member settlements
     *
     * netCents > 0 means this member paid more than their share (overpaid / gets back).
     * netCents < 0 means this member paid less than their share (needs to pay more).
     */
    fun calculateMemberBalances(
        group: ExpenseGroup,
        expenses: List<GroupExpense>,
        settlements: List<SettlementRecord>,
        contributions: List<GroupFundContribution> = emptyList()
    ): List<MemberBalance> {
        val fundContribMap = mutableMapOf<String, Long>()
        val directPaidMap = mutableMapOf<String, Long>()
        val shareMap = mutableMapOf<String, Long>()
        val sentSettlementsMap = mutableMapOf<String, Long>()
        val receivedSettlementsMap = mutableMapOf<String, Long>()

        group.members.forEach { member ->
            fundContribMap[member.id] = 0L
            directPaidMap[member.id] = 0L
            shareMap[member.id] = 0L
            sentSettlementsMap[member.id] = 0L
            receivedSettlementsMap[member.id] = 0L
        }

        for (contribution in contributions) {
            val amount = contribution.amountCents.coerceAtLeast(0L)
            if (amount > 0L) {
                fundContribMap[contribution.memberId] =
                    (fundContribMap[contribution.memberId] ?: 0L) + amount
            }
        }

        for (expense in expenses) {
            val memberPaid = expense.resolvedMemberPaidCents()
            if (memberPaid > 0L && expense.paidByMemberId.isNotBlank() && expense.paidByMemberId != GROUP_FUND_PAYER_ID) {
                directPaidMap[expense.paidByMemberId] =
                    (directPaidMap[expense.paidByMemberId] ?: 0L) + memberPaid
            }

            val effectiveSplits = if (expense.splits.isNotEmpty()) {
                expense.splits
            } else {
                computeEqualSplits(expense.amountCents, expense.participantIds)
            }

            effectiveSplits.forEach { (memberId, shareCents) ->
                shareMap[memberId] = (shareMap[memberId] ?: 0L) + shareCents
            }
        }

        for (settlement in settlements) {
            val amount = settlement.amountCents.coerceAtLeast(0L)
            sentSettlementsMap[settlement.fromMemberId] =
                (sentSettlementsMap[settlement.fromMemberId] ?: 0L) + amount
            receivedSettlementsMap[settlement.toMemberId] =
                (receivedSettlementsMap[settlement.toMemberId] ?: 0L) + amount
        }

        return group.members.map { member ->
            val fundContrib = fundContribMap[member.id] ?: 0L
            val directPaid = directPaidMap[member.id] ?: 0L
            val totalPaid = fundContrib + directPaid
            val share = shareMap[member.id] ?: 0L
            val sent = sentSettlementsMap[member.id] ?: 0L
            val received = receivedSettlementsMap[member.id] ?: 0L
            val net = (totalPaid - share) + (sent - received)
            MemberBalance(
                member = member,
                paidCents = totalPaid,
                owedShareCents = share,
                netCents = net,
                fundContributedCents = fundContrib,
                directPaidCents = directPaid,
                settlementsSentCents = sent,
                settlementsReceivedCents = received
            )
        }
    }

    /**
     * Produces a complete settlement plan incorporating peer-to-peer transfers,
     * group fund deficit top-ups (when fund was overspent), and carried-forward fund credits.
     */
    fun buildSettlementPlan(
        group: ExpenseGroup,
        expenses: List<GroupExpense>,
        settlements: List<SettlementRecord>,
        contributions: List<GroupFundContribution>
    ): GroupSettlementPlan {
        val balances = calculateMemberBalances(
            group = group,
            expenses = expenses,
            settlements = settlements,
            contributions = contributions
        )
        val totalContributed = contributions.sumOf { it.amountCents.coerceAtLeast(0L) }
        val totalFundSpent = expenses.sumOf { it.resolvedFundPaidCents() }
        val fundBalanceCents = totalContributed - totalFundSpent

        data class MutableNode(val member: GroupMember?, var remaining: Long)

        val creditors = balances
            .filter { it.netCents > 0L }
            .map { MutableNode(it.member, it.netCents) }
            .sortedByDescending { it.remaining }
            .toMutableList()

        // If the fund has a deficit (spent more from fund than contributed),
        // treat the Group Fund itself as a creditor for the deficit amount so debtors top it up.
        if (fundBalanceCents < 0L) {
            creditors += MutableNode(member = null, remaining = -fundBalanceCents)
            creditors.sortByDescending { it.remaining }
        }

        val debtors = balances
            .filter { it.netCents < 0L }
            .map { MutableNode(it.member, -it.netCents) }
            .sortedByDescending { it.remaining }
            .toMutableList()

        val transfers = mutableListOf<SuggestedTransfer>()
        val topUpByMember = mutableMapOf<String, Long>()

        var cIdx = 0
        var dIdx = 0
        while (cIdx < creditors.size && dIdx < debtors.size) {
            val creditor = creditors[cIdx]
            val debtor = debtors[dIdx]
            val debtorMember = debtor.member ?: break
            val transferAmount = min(creditor.remaining, debtor.remaining)

            if (transferAmount > 0L) {
                val creditorMember = creditor.member
                if (creditorMember != null) {
                    transfers += SuggestedTransfer(
                        fromMember = debtorMember,
                        toMember = creditorMember,
                        amountCents = transferAmount
                    )
                } else {
                    topUpByMember[debtorMember.id] =
                        (topUpByMember[debtorMember.id] ?: 0L) + transferAmount
                }
            }

            creditor.remaining -= transferAmount
            debtor.remaining -= transferAmount
            if (creditor.remaining == 0L) cIdx++
            if (debtor.remaining == 0L) dIdx++
        }

        val fundTopUps = group.members.mapNotNull { member ->
            val amt = topUpByMember[member.id] ?: 0L
            if (amt > 0L) FundTopUpSuggestion(member = member, amountCents = amt) else null
        }

        val fundHeldCredits = if (fundBalanceCents > 0L) {
            creditors.mapNotNull { node ->
                val member = node.member ?: return@mapNotNull null
                if (node.remaining > 0L) FundCreditHolder(member = member, creditCents = node.remaining) else null
            }
        } else {
            emptyList()
        }

        return GroupSettlementPlan(
            balances = balances,
            suggestedTransfers = transfers,
            fundTopUps = fundTopUps,
            fundHeldCredits = fundHeldCredits,
            fundBalanceCents = fundBalanceCents
        )
    }

    /**
     * Greedy minimum-cash-flow algorithm simplifying group balances into direct transfers.
     */
    fun simplifyDebts(balances: List<MemberBalance>): List<SuggestedTransfer> {
        data class MutableNode(val member: GroupMember, var remaining: Long)

        val creditors = balances
            .filter { it.netCents > 0L }
            .map { MutableNode(it.member, it.netCents) }
            .sortedByDescending { it.remaining }
            .toMutableList()

        val debtors = balances
            .filter { it.netCents < 0L }
            .map { MutableNode(it.member, -it.netCents) }
            .sortedByDescending { it.remaining }
            .toMutableList()

        val transfers = mutableListOf<SuggestedTransfer>()
        var cIdx = 0
        var dIdx = 0

        while (cIdx < creditors.size && dIdx < debtors.size) {
            val creditor = creditors[cIdx]
            val debtor = debtors[dIdx]
            val transferAmount = min(creditor.remaining, debtor.remaining)

            if (transferAmount > 0L) {
                transfers += SuggestedTransfer(
                    fromMember = debtor.member,
                    toMember = creditor.member,
                    amountCents = transferAmount
                )
            }

            creditor.remaining -= transferAmount
            debtor.remaining -= transferAmount

            if (creditor.remaining == 0L) cIdx++
            if (debtor.remaining == 0L) dIdx++
        }

        return transfers
    }

    fun computeEqualSplits(amountCents: Long, participantIds: List<String>): Map<String, Long> {
        if (participantIds.isEmpty() || amountCents <= 0L) return emptyMap()
        val count = participantIds.size
        val base = amountCents / count
        val remainder = (amountCents % count).toInt()
        return buildMap {
            participantIds.forEachIndexed { index, id ->
                put(id, base + if (index < remainder) 1L else 0L)
            }
        }
    }

    fun computeSplits(
        amountCents: Long,
        participantIds: List<String>,
        splitType: SplitType,
        exactInputsCents: Map<String, Long>,
        percentInputs: Map<String, Double>
    ): SplitComputationResult {
        if (amountCents <= 0L) {
            return SplitComputationResult(emptyMap(), false, "Enter an amount greater than zero.")
        }
        if (participantIds.isEmpty()) {
            return SplitComputationResult(emptyMap(), false, "Select at least one group member.")
        }

        return when (splitType) {
            SplitType.EQUAL -> {
                SplitComputationResult(computeEqualSplits(amountCents, participantIds), true)
            }

            SplitType.EXACT -> {
                val splits = participantIds.associateWith { (exactInputsCents[it] ?: 0L).coerceAtLeast(0L) }
                val sum = splits.values.sum()
                if (sum != amountCents) {
                    val diff = amountCents - sum
                    val msg = if (diff > 0) {
                        "Assign remaining ${"%.2f".format(diff / 100.0)} to match total."
                    } else {
                        "Exact splits exceed total by ${"%.2f".format(abs(diff) / 100.0)}."
                    }
                    SplitComputationResult(splits, false, msg)
                } else {
                    SplitComputationResult(splits, true)
                }
            }

            SplitType.PERCENT -> {
                val percents = participantIds.associateWith { (percentInputs[it] ?: 0.0).coerceAtLeast(0.0) }
                val totalPercent = percents.values.sum()
                if (abs(totalPercent - 100.0) > 0.05) {
                    SplitComputationResult(
                        emptyMap(),
                        false,
                        "Percentages currently sum to ${"%.1f".format(totalPercent)}% (must equal 100%)."
                    )
                } else {
                    val rawSplits = participantIds.associateWith { id ->
                        ((amountCents * (percents[id] ?: 0.0)) / 100.0).roundToLong()
                    }.toMutableMap()
                    val diff = amountCents - rawSplits.values.sum()
                    if (diff != 0L) {
                        val firstId = participantIds.first()
                        rawSplits[firstId] = ((rawSplits[firstId] ?: 0L) + diff).coerceAtLeast(0L)
                    }
                    SplitComputationResult(rawSplits, true)
                }
            }
        }
    }
}
