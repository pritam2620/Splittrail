package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.SettlementCalculator
import com.example.model.ExpenseGroup
import com.example.model.ExpensePaymentSource
import com.example.model.GROUP_FUND_PAYER_ID
import com.example.model.GroupMember
import com.example.model.SplitScope
import com.example.model.SplitType
import com.example.model.formatCurrency
import com.example.model.parseAmountToCents
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun GroupSplitSection(
    group: ExpenseGroup,
    amountCentsPreview: Long,
    availableFundCents: Long?,
    paymentSource: ExpensePaymentSource,
    onPaymentSourceChange: (ExpensePaymentSource) -> Unit,
    fundPaidAmountText: String,
    onFundPaidAmountTextChange: (String) -> Unit,
    paidByMemberId: String,
    onPaidByChange: (String) -> Unit,
    splitScope: SplitScope,
    onSplitScopeChange: (SplitScope) -> Unit,
    selectedParticipantIds: List<String>,
    onSelectedParticipantIdsChange: (List<String>) -> Unit,
    splitType: SplitType,
    onSplitTypeChange: (SplitType) -> Unit,
    exactInputs: SnapshotStateMap<String, String>,
    percentInputs: SnapshotStateMap<String, String>,
    onAddMemberToGroup: (ExpenseGroup, String, (GroupMember) -> Unit) -> Unit
) {
    var showInlineAddUser by remember { mutableStateOf(false) }
    var newUserName by remember { mutableStateOf("") }
    var isAddingUser by remember { mutableStateOf(false) }

    val activeParticipants = remember(splitScope, group.members, selectedParticipantIds) {
        if (splitScope == SplitScope.ALL) {
            group.members.map { it.id }
        } else {
            val validIds = group.members.map { it.id }.toSet()
            selectedParticipantIds.filter { it in validIds }
        }
    }

    // Paid by / Group Fund selector
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Paid Through", style = MaterialTheme.typography.labelLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val isFundSelected = paymentSource == ExpensePaymentSource.FUND ||
                paymentSource == ExpensePaymentSource.FUND_PLUS_MEMBER
            val fundChipLabel = if (availableFundCents != null) {
                "Group Fund (${formatCurrency(availableFundCents, group.currency)} avail.)"
            } else {
                "Group Fund"
            }
            FilterChip(
                selected = isFundSelected,
                onClick = {
                    val avail = availableFundCents
                    if (avail != null && amountCentsPreview > 0L && avail in 1L until amountCentsPreview) {
                        onPaymentSourceChange(ExpensePaymentSource.FUND_PLUS_MEMBER)
                        onFundPaidAmountTextChange(String.format(Locale.US, "%.2f", avail / 100.0))
                        if (paidByMemberId.isBlank() || paidByMemberId == GROUP_FUND_PAYER_ID) {
                            group.members.firstOrNull()?.id?.let(onPaidByChange)
                        }
                    } else {
                        onPaymentSourceChange(ExpensePaymentSource.FUND)
                        onPaidByChange(GROUP_FUND_PAYER_ID)
                    }
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text(fundChipLabel) },
                modifier = Modifier.testTag("paid_by_group_fund")
            )

            group.members.forEach { member ->
                FilterChip(
                    selected = paymentSource == ExpensePaymentSource.MEMBER && paidByMemberId == member.id,
                    onClick = {
                        onPaymentSourceChange(ExpensePaymentSource.MEMBER)
                        onPaidByChange(member.id)
                    },
                    label = { Text(member.name) },
                    modifier = Modifier.testTag("paid_by_${member.id}")
                )
            }
        }

        if (paymentSource == ExpensePaymentSource.FUND && availableFundCents != null && amountCentsPreview > 0L) {
            if (availableFundCents >= amountCentsPreview) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Covered by Group Fund • ${formatCurrency(availableFundCents - amountCentsPreview, group.currency)} will remain in fund",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            } else {
                val shortfallCents = amountCentsPreview - availableFundCents.coerceAtLeast(0L)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (availableFundCents > 0L) {
                                "Group Fund has ${formatCurrency(availableFundCents, group.currency)} — short by ${formatCurrency(shortfallCents, group.currency)}."
                            } else {
                                "Group Fund balance is ${formatCurrency(availableFundCents, group.currency)} — ${formatCurrency(shortfallCents, group.currency)} needed."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (availableFundCents > 0L) {
                                AssistChip(
                                    onClick = {
                                        onPaymentSourceChange(ExpensePaymentSource.FUND_PLUS_MEMBER)
                                        onFundPaidAmountTextChange(
                                            String.format(Locale.US, "%.2f", availableFundCents / 100.0)
                                        )
                                        if (paidByMemberId.isBlank() || paidByMemberId == GROUP_FUND_PAYER_ID) {
                                            group.members.firstOrNull()?.id?.let(onPaidByChange)
                                        }
                                    },
                                    label = {
                                        Text("Use ${formatCurrency(availableFundCents, group.currency)} Fund + Member pays rest")
                                    },
                                    modifier = Modifier.testTag("switch_to_fund_plus_member")
                                )
                            }
                            AssistChip(
                                onClick = {
                                    onPaymentSourceChange(ExpensePaymentSource.MEMBER)
                                    val fallbackMember = if (paidByMemberId.isBlank() || paidByMemberId == GROUP_FUND_PAYER_ID) {
                                        group.members.firstOrNull()?.id ?: ""
                                    } else paidByMemberId
                                    onPaidByChange(fallbackMember)
                                },
                                label = { Text("Member pays full amount") },
                                modifier = Modifier.testTag("switch_to_member_paid")
                            )
                        }
                    }
                }
            }
        } else if (paymentSource == ExpensePaymentSource.FUND_PLUS_MEMBER) {
            val parsedFundCents = (parseAmountToCents(fundPaidAmountText) ?: 0L).coerceIn(0L, amountCentsPreview)
            val memberExtraCents = (amountCentsPreview - parsedFundCents).coerceAtLeast(0L)

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = fundPaidAmountText,
                            onValueChange = onFundPaidAmountTextChange,
                            label = { Text("From Fund (${group.currency})") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("fund_portion_input")
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Member Pays",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatCurrency(memberExtraCents, group.currency),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text(
                        text = "Who paid the remaining ${formatCurrency(memberExtraCents, group.currency)}?",
                        style = MaterialTheme.typography.labelMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        group.members.forEach { member ->
                            FilterChip(
                                selected = paidByMemberId == member.id,
                                onClick = { onPaidByChange(member.id) },
                                label = { Text(member.name) },
                                modifier = Modifier.testTag("shortfall_payer_${member.id}")
                            )
                        }
                    }
                }
            }
        }
    }

    // Share With: All vs Selected Members + Inline Add User
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Share Expense With", style = MaterialTheme.typography.labelLarge)
            AssistChip(
                onClick = { showInlineAddUser = !showInlineAddUser },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.PersonAdd,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text("Add User") },
                modifier = Modifier.testTag("inline_add_member_button")
            )
        }

        if (showInlineAddUser) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newUserName,
                        onValueChange = { newUserName = it.take(40) },
                        label = { Text("User name") },
                        placeholder = { Text("e.g., Priya") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("inline_add_member_input")
                    )
                    FilledTonalButton(
                        onClick = {
                            val trimmed = newUserName.trim()
                            if (trimmed.isNotEmpty() && !isAddingUser) {
                                isAddingUser = true
                                onAddMemberToGroup(group, trimmed) { newMember ->
                                    isAddingUser = false
                                    newUserName = ""
                                    showInlineAddUser = false
                                    val nextIds = (selectedParticipantIds + newMember.id).distinct()
                                    onSelectedParticipantIdsChange(nextIds)
                                    if (splitType == SplitType.PERCENT && percentInputs[newMember.id].isNullOrBlank()) {
                                        percentInputs[newMember.id] = "0"
                                    } else if (splitType == SplitType.EXACT && exactInputs[newMember.id].isNullOrBlank()) {
                                        exactInputs[newMember.id] = "0.00"
                                    }
                                }
                            }
                        },
                        enabled = newUserName.isNotBlank() && !isAddingUser,
                        modifier = Modifier.testTag("inline_add_member_confirm")
                    ) {
                        Text("Add")
                    }
                    IconButton(
                        onClick = {
                            showInlineAddUser = false
                            newUserName = ""
                        }
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel add user")
                    }
                }
            }
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = splitScope == SplitScope.ALL,
                onClick = {
                    onSplitScopeChange(SplitScope.ALL)
                    onSelectedParticipantIdsChange(group.members.map { it.id })
                },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                modifier = Modifier.testTag("scope_all_button")
            ) {
                Text("All (${group.members.size})")
            }
            SegmentedButton(
                selected = splitScope == SplitScope.SELECTED,
                onClick = { onSplitScopeChange(SplitScope.SELECTED) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                modifier = Modifier.testTag("scope_selected_button")
            ) {
                Text("Selected (${activeParticipants.size})")
            }
        }

        if (splitScope == SplitScope.SELECTED) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                group.members.forEach { member ->
                    val included = selectedParticipantIds.contains(member.id)
                    FilterChip(
                        selected = included,
                        onClick = {
                            val next = if (included) {
                                selectedParticipantIds - member.id
                            } else {
                                selectedParticipantIds + member.id
                            }
                            if (next.isNotEmpty()) {
                                onSelectedParticipantIdsChange(next)
                            }
                        },
                        label = { Text(member.name) },
                        modifier = Modifier.testTag("participant_chip_${member.id}")
                    )
                }
            }
        }
    }

    // Split Type: Equal / Exact / Percent
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Split Method", style = MaterialTheme.typography.labelLarge)
            if (splitType != SplitType.EQUAL && activeParticipants.isNotEmpty()) {
                TextButton(
                    onClick = {
                        if (splitType == SplitType.PERCENT) {
                            val even = distributeEvenPercents(activeParticipants)
                            even.forEach { (id, pctStr) -> percentInputs[id] = pctStr }
                        } else if (splitType == SplitType.EXACT && amountCentsPreview > 0L) {
                            val equal = SettlementCalculator.computeEqualSplits(
                                amountCentsPreview,
                                activeParticipants
                            )
                            equal.forEach { (id, cents) ->
                                exactInputs[id] = String.format(Locale.US, "%.2f", cents / 100.0)
                            }
                        }
                    },
                    modifier = Modifier.testTag("split_evenly_button")
                ) {
                    Text("Split Evenly")
                }
            }
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SplitType.entries.forEachIndexed { index, type ->
                SegmentedButton(
                    selected = splitType == type,
                    onClick = {
                        onSplitTypeChange(type)
                        if (type == SplitType.PERCENT && activeParticipants.isNotEmpty()) {
                            val hasAny = activeParticipants.any { !percentInputs[it].isNullOrBlank() }
                            if (!hasAny) {
                                val even = distributeEvenPercents(activeParticipants)
                                even.forEach { (id, pctStr) -> percentInputs[id] = pctStr }
                            }
                        } else if (type == SplitType.EXACT && activeParticipants.isNotEmpty() && amountCentsPreview > 0L) {
                            val hasAny = activeParticipants.any { !exactInputs[it].isNullOrBlank() }
                            if (!hasAny) {
                                val equal = SettlementCalculator.computeEqualSplits(
                                    amountCentsPreview,
                                    activeParticipants
                                )
                                equal.forEach { (id, cents) ->
                                    exactInputs[id] = String.format(Locale.US, "%.2f", cents / 100.0)
                                }
                            }
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = SplitType.entries.size
                    ),
                    modifier = Modifier.testTag("split_type_${type.name.lowercase()}")
                ) {
                    Text(type.label)
                }
            }
        }

        val activeMembers = group.members.filter { activeParticipants.contains(it.id) }
        if (splitType == SplitType.EQUAL && amountCentsPreview > 0L && activeParticipants.isNotEmpty()) {
            val equalSplits = SettlementCalculator.computeEqualSplits(
                amountCentsPreview,
                activeParticipants
            )
            val firstShare = equalSplits.values.firstOrNull() ?: 0L
            Text(
                text = "${formatCurrency(firstShare, group.currency)} per person (${activeParticipants.size} sharing)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        } else if (splitType == SplitType.EXACT) {
            var assignedCents = 0L
            activeMembers.forEach { member ->
                val raw = exactInputs[member.id] ?: ""
                val cents = parseAmountToCents(raw) ?: 0L
                assignedCents += cents
                val impliedPct = if (amountCentsPreview > 0L) (cents * 100.0) / amountCentsPreview else 0.0

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = raw,
                        onValueChange = { exactInputs[member.id] = it },
                        label = { Text("${member.name} (${group.currency})") },
                        placeholder = { Text("0.00") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("exact_input_${member.id}")
                    )
                    if (amountCentsPreview > 0L) {
                        Text(
                            text = "${formatPercentInput(impliedPct)}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.widthIn(min = 56.dp)
                        )
                    }
                }
            }

            if (amountCentsPreview > 0L) {
                val diff = amountCentsPreview - assignedCents
                val statusText = when {
                    diff == 0L -> "Exact total matched: ${formatCurrency(assignedCents, group.currency)}"
                    diff > 0L -> "Assigned ${formatCurrency(assignedCents, group.currency)} • ${formatCurrency(diff, group.currency)} remaining"
                    else -> "Over by ${formatCurrency(-diff, group.currency)}"
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = if (diff == 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }
        } else if (splitType == SplitType.PERCENT) {
            var totalPercent = 0.0
            activeMembers.forEach { member ->
                val raw = percentInputs[member.id] ?: ""
                val pct = raw.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                totalPercent += pct
                val shareCents = if (amountCentsPreview > 0L) {
                    ((amountCentsPreview * pct) / 100.0).roundToLong()
                } else 0L

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = raw,
                        onValueChange = { percentInputs[member.id] = it },
                        label = { Text("${member.name}'s %") },
                        placeholder = { Text("0") },
                        suffix = { Text("%") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("percent_input_${member.id}")
                    )
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.widthIn(min = 76.dp)
                    ) {
                        Text(
                            text = formatCurrency(shareCents, group.currency),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            val isValidPct = abs(totalPercent - 100.0) <= 0.05
            val remainingPct = 100.0 - totalPercent
            val pctStatus = if (isValidPct) {
                "100% allocated (${formatCurrency(amountCentsPreview, group.currency)})"
            } else if (remainingPct > 0) {
                "Total ${formatPercentInput(totalPercent)}% • ${formatPercentInput(remainingPct)}% left to assign"
            } else {
                "Total ${formatPercentInput(totalPercent)}% • ${formatPercentInput(-remainingPct)}% over 100%"
            }
            Text(
                text = pctStatus,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = if (isValidPct) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
    }
}

fun formatPercentInput(value: Double): String {
    val rounded = (value * 10.0).roundToLong() / 10.0
    return if (abs(rounded - rounded.toLong().toDouble()) < 0.05) {
        rounded.toLong().toString()
    } else {
        String.format(Locale.US, "%.1f", rounded)
    }
}

fun distributeEvenPercents(participantIds: List<String>): Map<String, String> {
    if (participantIds.isEmpty()) return emptyMap()
    val count = participantIds.size
    val totalTenths = 1000
    val baseTenths = totalTenths / count
    val remainder = totalTenths % count
    return buildMap {
        participantIds.forEachIndexed { index, id ->
            val tenths = baseTenths + if (index < remainder) 1 else 0
            put(id, formatPercentInput(tenths / 10.0))
        }
    }
}
