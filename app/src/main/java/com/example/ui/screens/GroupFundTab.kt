package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.GroupFundSummary
import com.example.domain.YearMonthKey
import com.example.model.ExpenseGroup
import com.example.model.ExpensePaymentSource
import com.example.model.GroupExpense
import com.example.model.GroupFundContribution
import com.example.model.formatCurrency
import com.example.model.parseAmountToCents
import com.example.ui.theme.LocalSplitTrailColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class FundDepositPrefill(
    val editingContribution: GroupFundContribution? = null,
    val initialMemberId: String? = null,
    val initialAmountCents: Long? = null,
    val initialNote: String? = null
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupFundTab(
    group: ExpenseGroup,
    expenses: List<GroupExpense>,
    contributions: List<GroupFundContribution>,
    fundSummary: GroupFundSummary,
    memberNames: Map<String, String>,
    onOpenAddFundDeposit: () -> Unit,
    onEditContribution: (GroupFundContribution) -> Unit,
    onDeleteContribution: (String) -> Unit
) {
    val extendedColors = LocalSplitTrailColors.current
    var selectedMonth by remember { mutableStateOf(YearMonthKey.current()) }
    var showAllHistory by remember { mutableStateOf(false) }

    val ledger = remember(selectedMonth, fundSummary, contributions, expenses) {
        fundSummary.ledgerForMonth(
            month = selectedMonth,
            allContributions = contributions,
            allExpenses = expenses
        )
    }

    val displayedContributions = remember(showAllHistory, ledger, contributions) {
        if (showAllHistory) contributions.sortedByDescending { it.contributedAtMillis }
        else ledger.contributionsInMonth
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Month Switcher
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { selectedMonth = selectedMonth.prevMonth() },
                        modifier = Modifier.testTag("fund_prev_month_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Previous month"
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = selectedMonth.label(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Group Fund & Carry Forward",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { selectedMonth = selectedMonth.nextMonth() },
                        modifier = Modifier.testTag("fund_next_month_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next month"
                        )
                    }
                }
            }
        }

        // Monthly Carry-Forward Summary Card
        item {
            val closingColor = when {
                ledger.closingCarryForwardCents > 0L -> extendedColors.positive
                ledger.closingCarryForwardCents < 0L -> extendedColors.negative
                else -> MaterialTheme.colorScheme.onSurface
            }
            val badgeText = when {
                ledger.closingCarryForwardCents > 0L -> "Carries Forward"
                ledger.closingCarryForwardCents < 0L -> "Fund Deficit"
                else -> "Balanced"
            }
            val badgeContainer = when {
                ledger.closingCarryForwardCents > 0L -> MaterialTheme.colorScheme.primaryContainer
                ledger.closingCarryForwardCents < 0L -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
            val badgeContent = when {
                ledger.closingCarryForwardCents > 0L -> MaterialTheme.colorScheme.onPrimaryContainer
                ledger.closingCarryForwardCents < 0L -> MaterialTheme.colorScheme.onErrorContainer
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("monthly_fund_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Available End of ${selectedMonth.shortLabel()}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatCurrency(ledger.closingCarryForwardCents, group.currency),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = closingColor
                            )
                        }
                        Surface(
                            color = badgeContainer,
                            shape = CircleShape
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelMedium,
                                color = badgeContent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    HorizontalDivider()

                    FundSummaryLine(
                        label = "Carried forward from ${selectedMonth.prevMonth().shortLabel()}",
                        value = formatCurrency(ledger.openingCarryForwardCents, group.currency),
                        valueColor = if (ledger.openingCarryForwardCents < 0L) extendedColors.negative else MaterialTheme.colorScheme.onSurface
                    )
                    FundSummaryLine(
                        label = "Paid into fund (${selectedMonth.shortLabel()})",
                        value = "+${formatCurrency(ledger.contributionsCents, group.currency)}",
                        valueColor = extendedColors.positive
                    )
                    FundSummaryLine(
                        label = "Spent via Group Fund",
                        value = "-${formatCurrency(ledger.fundSpentCents, group.currency)}",
                        valueColor = MaterialTheme.colorScheme.onSurface
                    )

                    HorizontalDivider()

                    FundSummaryLine(
                        label = "Carry forward to ${selectedMonth.nextMonth().shortLabel()}",
                        value = formatCurrency(ledger.closingCarryForwardCents, group.currency),
                        valueColor = closingColor,
                        bold = true
                    )

                    if (ledger.memberDirectSpentCents > 0L) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Extra paid directly by members in ${selectedMonth.shortLabel()}: ${formatCurrency(ledger.memberDirectSpentCents, group.currency)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        // Primary Add Deposit Action + All-Time Total Per Member
        item {
            Button(
                onClick = onOpenAddFundDeposit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("add_fund_payment_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Record Fund Payment")
            }
        }

        if (group.members.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Total Paid to Fund by Member",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Pool: ${formatCurrency(fundSummary.totalContributedCents, group.currency)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            group.members.forEach { member ->
                                val totalByMember = fundSummary.memberContributedTotals[member.id] ?: 0L
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = "${member.name}: ${formatCurrency(totalByMember, group.currency)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Contribution History Header & Filter
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Fund Payment History",
                    style = MaterialTheme.typography.titleMedium
                )
                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(
                        selected = !showAllHistory,
                        onClick = { showAllHistory = false },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text(selectedMonth.shortLabel())
                    }
                    SegmentedButton(
                        selected = showAllHistory,
                        onClick = { showAllHistory = true },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text("All")
                    }
                }
            }
        }

        if (displayedContributions.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = if (showAllHistory) "No fund payments recorded yet"
                            else "No fund payments in ${selectedMonth.label()}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (ledger.openingCarryForwardCents != 0L && !showAllHistory) {
                                "Carried forward ${formatCurrency(ledger.openingCarryForwardCents, group.currency)} from earlier months is still available."
                            } else {
                                "Record how much each member contributes and on which date. Unused balance automatically carries forward to next month."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(displayedContributions, key = { it.id }) { contribution ->
                val payerName = memberNames[contribution.memberId] ?: "Member"
                val dateText = remember(contribution.contributedAtMillis) {
                    SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
                        .format(Date(contribution.contributedAtMillis))
                }
                Card(
                    onClick = { onEditContribution(contribution) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fund_contribution_card_${contribution.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = payerName.take(1).uppercase(Locale.getDefault()),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = payerName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("Paid on $dateText")
                                    contribution.note?.takeIf { it.isNotBlank() }?.let {
                                        append(" • $it")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "+${formatCurrency(contribution.amountCents, group.currency)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = extendedColors.positive
                        )
                        IconButton(
                            onClick = { onEditContribution(contribution) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("edit_fund_contribution_${contribution.id}")
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "Edit fund payment",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = { onDeleteContribution(contribution.id) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("delete_fund_contribution_${contribution.id}")
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "Delete fund payment",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (ledger.fundExpensesInMonth.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Expenses Paid via Fund (${selectedMonth.shortLabel()})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            items(ledger.fundExpensesInMonth, key = { "fund_exp_${it.id}" }) { exp ->
                val dateText = remember(exp.occurredAtMillis) {
                    SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(exp.occurredAtMillis))
                }
                val fundAmt = exp.resolvedFundPaidCents()
                val memberExtra = exp.resolvedMemberPaidCents()
                val subtitle = if (exp.paymentSourceEnum() == ExpensePaymentSource.FUND_PLUS_MEMBER && memberExtra > 0L) {
                    "$dateText • ${formatCurrency(fundAmt, group.currency)} fund + ${formatCurrency(memberExtra, group.currency)} by ${memberNames[exp.paidByMemberId] ?: "Member"}"
                } else {
                    "$dateText • Paid from Group Fund"
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = exp.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "-${formatCurrency(fundAmt, group.currency)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = extendedColors.negative
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FundSummaryLine(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            color = valueColor
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FundContributionBottomSheet(
    group: ExpenseGroup,
    prefill: FundDepositPrefill,
    onSave: (
        contributionId: String?,
        memberId: String,
        amountCents: Long,
        contributedAtMillis: Long,
        note: String?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val editing = prefill.editingContribution
    val sheetKey = editing?.id ?: "${prefill.initialMemberId ?: "new"}_${prefill.initialAmountCents ?: 0}"
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedMemberId by remember(sheetKey, group.id) {
        mutableStateOf(
            editing?.memberId
                ?: prefill.initialMemberId
                ?: group.members.firstOrNull()?.id
                ?: ""
        )
    }
    var amountText by remember(sheetKey) {
        val cents = editing?.amountCents ?: prefill.initialAmountCents
        mutableStateOf(
            if (cents != null && cents > 0L) String.format(Locale.US, "%.2f", cents / 100.0) else ""
        )
    }
    var contributedAtMillis by remember(sheetKey) {
        mutableStateOf(editing?.contributedAtMillis ?: System.currentTimeMillis())
    }
    var note by remember(sheetKey) {
        mutableStateOf(editing?.note ?: prefill.initialNote ?: "")
    }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editing != null) "Edit Fund Payment" else "Record Fund Payment",
                    style = MaterialTheme.typography.headlineSmall
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close fund payment editor")
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Paid By Member", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    group.members.forEach { member ->
                        FilterChip(
                            selected = selectedMemberId == member.id,
                            onClick = { selectedMemberId = member.id },
                            label = { Text(member.name) },
                            modifier = Modifier.testTag("fund_member_chip_${member.id}")
                        )
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Amount (${group.currency})") },
                placeholder = { Text("0.00") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fund_amount_input")
            )

            val dateLabel = remember(contributedAtMillis) {
                SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()).format(Date(contributedAtMillis))
            }
            val isToday = remember(contributedAtMillis) {
                fundIsSameDay(contributedAtMillis, System.currentTimeMillis())
            }
            val isYesterday = remember(contributedAtMillis) {
                fundIsSameDay(contributedAtMillis, fundYesterdayNoonMillis())
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Payment Date", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = isToday,
                        onClick = { contributedAtMillis = System.currentTimeMillis() },
                        label = { Text("Today") }
                    )
                    FilterChip(
                        selected = isYesterday,
                        onClick = { contributedAtMillis = fundYesterdayNoonMillis() },
                        label = { Text("Yesterday") }
                    )
                    FilterChip(
                        selected = !isToday && !isYesterday,
                        onClick = { showDatePicker = true },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(dateLabel) },
                        modifier = Modifier.testTag("fund_date_picker_button")
                    )
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(120) },
                label = { Text("Note (optional)") },
                placeholder = { Text("e.g., December monthly contribution") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fund_note_input")
            )

            validationError?.let { err ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Button(
                onClick = {
                    val cents = parseAmountToCents(amountText)
                    if (selectedMemberId.isBlank()) {
                        validationError = "Please select who paid into the fund."
                        return@Button
                    }
                    if (cents == null || cents <= 0L) {
                        validationError = "Enter a valid positive amount."
                        return@Button
                    }
                    onSave(
                        editing?.id,
                        selectedMemberId,
                        cents,
                        contributedAtMillis,
                        note.trim().takeIf { it.isNotEmpty() }
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_fund_payment_button")
            ) {
                Text(
                    text = if (editing != null) "Update Fund Payment" else "Save Fund Payment",
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = fundLocalToUtcMillis(contributedAtMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMillis ->
                            contributedAtMillis = fundUtcToLocalNoon(utcMillis)
                        }
                        showDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

private fun fundYesterdayNoonMillis(): Long =
    Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, -1)
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

private fun fundIsSameDay(a: Long, b: Long): Boolean {
    val c1 = Calendar.getInstance().apply { timeInMillis = a }
    val c2 = Calendar.getInstance().apply { timeInMillis = b }
    return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
        c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
}

private fun fundLocalToUtcMillis(localMillis: Long): Long {
    val local = Calendar.getInstance().apply { timeInMillis = localMillis }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        set(
            local.get(Calendar.YEAR),
            local.get(Calendar.MONTH),
            local.get(Calendar.DAY_OF_MONTH),
            0,
            0,
            0
        )
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun fundUtcToLocalNoon(utcMillis: Long): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
    return Calendar.getInstance().apply {
        set(
            utc.get(Calendar.YEAR),
            utc.get(Calendar.MONTH),
            utc.get(Calendar.DAY_OF_MONTH),
            12,
            0,
            0
        )
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}
