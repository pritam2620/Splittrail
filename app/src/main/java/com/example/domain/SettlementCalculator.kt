package com.example.domain

import com.example.model.ExpenseGroup
import com.example.model.GroupExpense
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
    val netCents: Long
)

data class SuggestedTransfer(
    val fromMember: GroupMember,
    val toMember: GroupMember,
    val amountCents: Long
)

data class SplitComputationResult(
    val splits: Map<String, Long>,
    val isValid: Boolean,
    val errorMessage: String? = null
)

object SettlementCalculator {

    /**
     * Calculates net balance per member:
     * netCents > 0 means this member paid more than their share and is owed money.
     * netCents < 0 means this member owes money to the group.
     */
    fun calculateMemberBalances(
        group: ExpenseGroup,
        expenses: List<GroupExpense>,
        settlements: List<SettlementRecord>
    ): List<MemberBalance> {
        val paidMap = mutableMapOf<String, Long>()
        val shareMap = mutableMapOf<String, Long>()
        val settlementAdjustment = mutableMapOf<String, Long>()

        group.members.forEach { member ->
            paidMap[member.id] = 0L
            shareMap[member.id] = 0L
            settlementAdjustment[member.id] = 0L
        }

        for (expense in expenses) {
            paidMap[expense.paidByMemberId] =
                (paidMap[expense.paidByMemberId] ?: 0L) + expense.amountCents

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
            // Paying a settlement reduces the payer's debt (pushes net upward)
            settlementAdjustment[settlement.fromMemberId] =
                (settlementAdjustment[settlement.fromMemberId] ?: 0L) + settlement.amountCents
            // Receiving a settlement reduces the creditor's receivable (pushes net downward)
            settlementAdjustment[settlement.toMemberId] =
                (settlementAdjustment[settlement.toMemberId] ?: 0L) - settlement.amountCents
        }

        return group.members.map { member ->
            val paid = paidMap[member.id] ?: 0L
            val share = shareMap[member.id] ?: 0L
            val adj = settlementAdjustment[member.id] ?: 0L
            val net = (paid - share) + adj
            MemberBalance(
                member = member,
                paidCents = paid,
                owedShareCents = share,
                netCents = net
            )
        }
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
