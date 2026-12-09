package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.FundCreditHolder
import com.example.domain.FundTopUpSuggestion
import com.example.domain.GroupFundSummary
import com.example.domain.MemberBalance
import com.example.domain.SuggestedTransfer
import com.example.domain.YearMonthKey
import com.example.model.ExpenseGroup
import com.example.model.ExpensePaymentSource
import com.example.model.GroupExpense
import com.example.model.SettlementRecord
import com.example.model.SplitScope
import com.example.model.SplitType
import com.example.model.formatCurrency
import com.example.ui.components.OpenStreetMapTripView
import com.example.ui.theme.LocalSplitTrailColors
import com.example.viewmodel.GroupDetailUiModel
import com.example.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun GroupsRouteScreen(
    currentUserId: String,
    groupsState: UiState<List<ExpenseGroup>>,
    selectedGroupId: String?,
    selectedGroupDetailState: UiState<GroupDetailUiModel?>,
    defaultDisplayName: String,
    defaultCurrency: String,
    onSelectGroup: (String?) -> Unit,
    onCreateGroup: (name: String, currency: String, tripMode: Boolean, creatorName: String, buddies: List<String>) -> Unit,
    onJoinGroup: (inviteCode: String, displayName: String) -> Unit,
    onLeaveGroup: (ExpenseGroup) -> Unit,
    onDeleteGroup: (ExpenseGroup) -> Unit,
    onAddMember: (ExpenseGroup, String) -> Unit,
    onEditGroupExpense: (ExpenseGroup, GroupExpense) -> Unit,
    onDeleteGroupExpense: (groupId: String, expenseId: String) -> Unit,
    onAddFundContribution: (group: ExpenseGroup, memberId: String, amountCents: Long, contributedAtMillis: Long, note: String?, onSuccess: () -> Unit) -> Unit,
    onUpdateFundContribution: (group: ExpenseGroup, contributionId: String, memberId: String, amountCents: Long, contributedAtMillis: Long, note: String?, onSuccess: () -> Unit) -> Unit,
    onDeleteFundContribution: (groupId: String, contributionId: String) -> Unit,
    onRecordSettlement: (ExpenseGroup, SuggestedTransfer) -> Unit,
    onSyncMembers: (GroupDetailUiModel) -> Unit,
    onShowMessage: (String) -> Unit,
    onOpenAddGroupExpense: (ExpenseGroup) -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedGroupId == null) {
        GroupsListScreen(
            currentUserId = currentUserId,
            groupsState = groupsState,
            defaultDisplayName = defaultDisplayName,
            defaultCurrency = defaultCurrency,
            onGroupClick = onSelectGroup,
            onCreateGroup = onCreateGroup,
            onJoinGroup = onJoinGroup,
            onLeaveGroup = onLeaveGroup,
            onDeleteGroup = onDeleteGroup,
            modifier = modifier
        )
    } else {
        BackHandler { onSelectGroup(null) }
        GroupDetailScreen(
            currentUserId = currentUserId,
            detailState = selectedGroupDetailState,
            onBack = { onSelectGroup(null) },
            onLeaveGroup = onLeaveGroup,
            onDeleteGroup = onDeleteGroup,
            onAddMember = onAddMember,
            onEditExpense = onEditGroupExpense,
            onDeleteExpense = onDeleteGroupExpense,
            onAddFundContribution = onAddFundContribution,
            onUpdateFundContribution = onUpdateFundContribution,
            onDeleteFundContribution = onDeleteFundContribution,
            onRecordSettlement = onRecordSettlement,
            onSyncMembers = onSyncMembers,
            onShowMessage = onShowMessage,
            onOpenAddGroupExpense = onOpenAddGroupExpense,
            modifier = modifier
        )
    }
}

@Composable
private fun GroupsListScreen(
    currentUserId: String,
    groupsState: UiState<List<ExpenseGroup>>,
    defaultDisplayName: String,
    defaultCurrency: String,
    onGroupClick: (String) -> Unit,
    onCreateGroup: (name: String, currency: String, tripMode: Boolean, creatorName: String, buddies: List<String>) -> Unit,
    onJoinGroup: (inviteCode: String, displayName: String) -> Unit,
    onLeaveGroup: (ExpenseGroup) -> Unit,
    onDeleteGroup: (ExpenseGroup) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var groupPendingLeave by remember { mutableStateOf<ExpenseGroup?>(null) }
    var groupPendingRemove by remember { mutableStateOf<ExpenseGroup?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { showCreateDialog = true },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("create_group_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("New Group")
            }
            OutlinedButton(
                onClick = { showJoinDialog = true },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("join_group_button")
            ) {
                Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Join Code")
            }
        }

        when (groupsState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> {
                Text(
                    text = groupsState.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge
                )
            }

            is UiState.Success -> {
                val groups = groupsState.data
                if (groups.isEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Groups,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = "No shared groups or trips yet",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Create a group to split expenses with everyone or specific members, simplify who owes whom, and optionally map trip stops.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(groups, key = { it.id }) { group ->
                            GroupSummaryCard(
                                group = group,
                                canRemoveGroup = group.createdBy == currentUserId || group.memberUids.size <= 1,
                                onClick = { onGroupClick(group.id) },
                                onLeaveClick = { groupPendingLeave = group },
                                onRemoveClick = { groupPendingRemove = group }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateGroupDialog(
            defaultCurrency = defaultCurrency,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, currency, tripMode, buddies ->
                showCreateDialog = false
                onCreateGroup(name, currency, tripMode, defaultDisplayName, buddies)
            }
        )
    }

    if (showJoinDialog) {
        JoinGroupDialog(
            onDismiss = { showJoinDialog = false },
            onJoin = { code ->
                showJoinDialog = false
                onJoinGroup(code, defaultDisplayName)
            }
        )
    }

    groupPendingLeave?.let { target ->
        LeaveGroupConfirmDialog(
            group = target,
            currentUserId = currentUserId,
            onDismiss = { groupPendingLeave = null },
            onConfirm = {
                groupPendingLeave = null
                onLeaveGroup(target)
            }
        )
    }

    groupPendingRemove?.let { target ->
        RemoveGroupConfirmDialog(
            group = target,
            onDismiss = { groupPendingRemove = null },
            onConfirm = {
                groupPendingRemove = null
                onDeleteGroup(target)
            }
        )
    }
}

@Composable
private fun GroupSummaryCard(
    group: ExpenseGroup,
    canRemoveGroup: Boolean,
    onClick: () -> Unit,
    onLeaveClick: () -> Unit,
    onRemoveClick: () -> Unit
) {
    var showMenu by remember(group.id) { mutableStateOf(false) }
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("group_card_${group.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (group.tripMode) Icons.Default.Map else Icons.Default.Groups,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (group.tripMode) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape
                        ) {
                            Text(
                                text = "Trip Map",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${group.members.size} members • ${group.currency} • Code ${group.inviteCode}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("group_menu_${group.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Group options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Leave Group") },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                        },
                        onClick = {
                            showMenu = false
                            onLeaveClick()
                        },
                        modifier = Modifier.testTag("leave_group_menu_${group.id}")
                    )
                    if (canRemoveGroup) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Remove Group",
                                    color = MaterialTheme.colorScheme.error
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                showMenu = false
                                onRemoveClick()
                            },
                            modifier = Modifier.testTag("remove_group_menu_${group.id}")
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun GroupDetailScreen(
    currentUserId: String,
    detailState: UiState<GroupDetailUiModel?>,
    onBack: () -> Unit,
    onLeaveGroup: (ExpenseGroup) -> Unit,
    onDeleteGroup: (ExpenseGroup) -> Unit,
    onAddMember: (ExpenseGroup, String) -> Unit,
    onEditExpense: (ExpenseGroup, GroupExpense) -> Unit,
    onDeleteExpense: (groupId: String, expenseId: String) -> Unit,
    onAddFundContribution: (group: ExpenseGroup, memberId: String, amountCents: Long, contributedAtMillis: Long, note: String?, onSuccess: () -> Unit) -> Unit,
    onUpdateFundContribution: (group: ExpenseGroup, contributionId: String, memberId: String, amountCents: Long, contributedAtMillis: Long, note: String?, onSuccess: () -> Unit) -> Unit,
    onDeleteFundContribution: (groupId: String, contributionId: String) -> Unit,
    onRecordSettlement: (ExpenseGroup, SuggestedTransfer) -> Unit,
    onSyncMembers: (GroupDetailUiModel) -> Unit,
    onShowMessage: (String) -> Unit,
    onOpenAddGroupExpense: (ExpenseGroup) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboardManager = LocalClipboardManager.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddMemberDialog by remember { mutableStateOf(false) }
    var showDetailMenu by remember { mutableStateOf(false) }
    var showLeaveDialog by remember { mutableStateOf(false) }
    var showRemoveDialog by remember { mutableStateOf(false) }
    var fundDepositSheetPrefill by remember { mutableStateOf<FundDepositPrefill?>(null) }

    when (detailState) {
        is UiState.Loading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is UiState.Error -> {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = detailState.message,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        is UiState.Success -> {
            val detail = detailState.data
            if (detail == null) {
                Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    TextButton(onClick = onBack) { Text("Return to Groups") }
                }
                return
            }

            LaunchedEffect(
                detail.group.memberUids.size,
                detail.expenses.size,
                detail.fundContributions.size
            ) {
                onSyncMembers(detail)
            }

            val group = detail.group
            val memberNames = remember(group.members) {
                group.members.associate { it.id to it.name }
            }

            Column(modifier = modifier.fillMaxSize()) {
                // Header
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("group_back_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to groups")
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = group.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${group.members.size} members • ${group.currency}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(group.inviteCode))
                                    onShowMessage("Invite code ${group.inviteCode} copied.")
                                },
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape,
                                modifier = Modifier.testTag("copy_invite_code_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = group.inviteCode,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        Icons.Default.ContentCopy,
                                        contentDescription = "Copy invite code",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showAddMemberDialog = true },
                                modifier = Modifier.testTag("add_member_button")
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = "Add member")
                            }
                            Box {
                                IconButton(
                                    onClick = { showDetailMenu = true },
                                    modifier = Modifier.testTag("group_detail_menu_button")
                                ) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Group options")
                                }
                                DropdownMenu(
                                    expanded = showDetailMenu,
                                    onDismissRequest = { showDetailMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Leave Group") },
                                        leadingIcon = {
                                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                                        },
                                        onClick = {
                                            showDetailMenu = false
                                            showLeaveDialog = true
                                        },
                                        modifier = Modifier.testTag("detail_leave_group_button")
                                    )
                                    if (group.createdBy == currentUserId || group.memberUids.size <= 1) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "Remove Group",
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Default.DeleteOutline,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            },
                                            onClick = {
                                                showDetailMenu = false
                                                showRemoveDialog = true
                                            },
                                            modifier = Modifier.testTag("detail_remove_group_button")
                                        )
                                    }
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            group.members.forEach { member ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = member.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                val tabTitles = listOf("Expenses", "Fund", "Balances", "Map")
                PrimaryTabRow(selectedTabIndex = selectedTab) {
                    tabTitles.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.testTag("group_tab_${title.lowercase()}")
                        )
                    }
                }

                when (selectedTab) {
                    0 -> GroupExpensesTab(
                        group = group,
                        expenses = detail.expenses,
                        fundSummary = detail.fundSummary,
                        contributions = detail.fundContributions,
                        memberNames = memberNames,
                        onOpenFundTab = { selectedTab = 1 },
                        onOpenAddFund = { fundDepositSheetPrefill = FundDepositPrefill() },
                        onEditExpense = { expense -> onEditExpense(group, expense) },
                        onDeleteExpense = { expenseId -> onDeleteExpense(group.id, expenseId) },
                        onAddExpenseClick = { onOpenAddGroupExpense(group) }
                    )

                    1 -> GroupFundTab(
                        group = group,
                        expenses = detail.expenses,
                        contributions = detail.fundContributions,
                        fundSummary = detail.fundSummary,
                        memberNames = memberNames,
                        onOpenAddFundDeposit = { fundDepositSheetPrefill = FundDepositPrefill() },
                        onEditContribution = { contribution ->
                            fundDepositSheetPrefill = FundDepositPrefill(editingContribution = contribution)
                        },
                        onDeleteContribution = { contributionId ->
                            onDeleteFundContribution(group.id, contributionId)
                        }
                    )

                    2 -> GroupBalancesTab(
                        group = group,
                        detail = detail,
                        memberNames = memberNames,
                        onRecordSettlement = { transfer -> onRecordSettlement(group, transfer) },
                        onTopUpFund = { topUp ->
                            fundDepositSheetPrefill = FundDepositPrefill(
                                initialMemberId = topUp.member.id,
                                initialAmountCents = topUp.amountCents,
                                initialNote = "Group fund top-up"
                            )
                        }
                    )

                    3 -> GroupMapTab(
                        group = group,
                        expenses = detail.expenses,
                        memberNames = memberNames
                    )
                }
            }

            fundDepositSheetPrefill?.let { prefill ->
                FundContributionBottomSheet(
                    group = group,
                    prefill = prefill,
                    onSave = { contributionId, memberId, amountCents, contributedAtMillis, note ->
                        if (contributionId != null) {
                            onUpdateFundContribution(
                                group,
                                contributionId,
                                memberId,
                                amountCents,
                                contributedAtMillis,
                                note
                            ) {
                                fundDepositSheetPrefill = null
                            }
                        } else {
                            onAddFundContribution(
                                group,
                                memberId,
                                amountCents,
                                contributedAtMillis,
                                note
                            ) {
                                fundDepositSheetPrefill = null
                            }
                        }
                    },
                    onDismiss = { fundDepositSheetPrefill = null }
                )
            }

            if (showAddMemberDialog) {
                var newMemberName by remember { mutableStateOf("") }
                AlertDialog(
                    onDismissRequest = { showAddMemberDialog = false },
                    title = { Text("Add Member to ${group.name}") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Add a travel buddy by name right away, or share code ${group.inviteCode} so they can sync from their own device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = newMemberName,
                                onValueChange = { newMemberName = it.take(40) },
                                label = { Text("Member Name") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("new_member_name_input")
                            )
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                if (newMemberName.isNotBlank()) {
                                    onAddMember(group, newMemberName)
                                    showAddMemberDialog = false
                                }
                            },
                            enabled = newMemberName.isNotBlank(),
                            modifier = Modifier.testTag("confirm_add_member_button")
                        ) {
                            Text("Add")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showAddMemberDialog = false }) {
                            Text("Cancel")
                        }
                    }
                )
            }

            if (showLeaveDialog) {
                LeaveGroupConfirmDialog(
                    group = group,
                    currentUserId = currentUserId,
                    onDismiss = { showLeaveDialog = false },
                    onConfirm = {
                        showLeaveDialog = false
                        onLeaveGroup(group)
                    }
                )
            }

            if (showRemoveDialog) {
                RemoveGroupConfirmDialog(
                    group = group,
                    onDismiss = { showRemoveDialog = false },
                    onConfirm = {
                        showRemoveDialog = false
                        onDeleteGroup(group)
                    }
                )
            }
        }
    }
}

@Composable
private fun LeaveGroupConfirmDialog(
    group: ExpenseGroup,
    currentUserId: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val hasOtherSyncedUsers = group.memberUids.any { it != currentUserId }
    val isCreator = group.createdBy == currentUserId
    val message = when {
        !hasOtherSyncedUsers ->
            "You are the only synced account in \"${group.name}\". Leaving will remove this group and all its records."
        isCreator ->
            "You'll leave \"${group.name}\" and ownership will pass to another synced member. The group will be removed from your list."
        else ->
            "You'll be removed from \"${group.name}\" and it will disappear from your Groups list. Other members keep the shared history."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Leave ${group.name}?") },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = if (!hasOtherSyncedUsers) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier.testTag("confirm_leave_group_button")
            ) {
                Text(if (hasOtherSyncedUsers) "Leave Group" else "Leave & Remove")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun RemoveGroupConfirmDialog(
    group: ExpenseGroup,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remove ${group.name}?") },
        text = {
            Text(
                text = "This permanently deletes \"${group.name}\", all shared expenses, fund deposits, and settlement history.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_remove_group_button")
            ) {
                Text("Remove Group")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun GroupExpensesTab(
    group: ExpenseGroup,
    expenses: List<GroupExpense>,
    fundSummary: GroupFundSummary,
    contributions: List<com.example.model.GroupFundContribution>,
    memberNames: Map<String, String>,
    onOpenFundTab: () -> Unit,
    onOpenAddFund: () -> Unit,
    onEditExpense: (GroupExpense) -> Unit,
    onDeleteExpense: (String) -> Unit,
    onAddExpenseClick: () -> Unit
) {
    val extendedColors = LocalSplitTrailColors.current
    val currentMonthLedger = remember(fundSummary, contributions, expenses) {
        fundSummary.ledgerForMonth(YearMonthKey.current(), contributions, expenses)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                onClick = onOpenFundTab,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("group_fund_banner_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Group Fund: ${formatCurrency(fundSummary.currentFundBalanceCents, group.currency)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (fundSummary.currentFundBalanceCents < 0L) {
                                extendedColors.negative
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                        Text(
                            text = if (currentMonthLedger.openingCarryForwardCents != 0L) {
                                "Incl. ${formatCurrency(currentMonthLedger.openingCarryForwardCents, group.currency)} carry-forward • Tap for monthly ledger"
                            } else {
                                "Tap to view carry-forward & member deposits"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = onOpenAddFund,
                        modifier = Modifier.testTag("banner_add_fund_button")
                    ) {
                        Text("+ Fund")
                    }
                }
            }
        }

        if (expenses.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "No shared expenses yet",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Add expenses paid from the Group Fund or directly by any member, and split across everyone or selected people.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = onAddExpenseClick) {
                            Text("Add Group Expense")
                        }
                    }
                }
            }
        } else {
            items(expenses, key = { it.id }) { expense ->
                GroupExpenseCard(
                    expense = expense,
                    currency = group.currency,
                    totalGroupMembers = group.members.size,
                    memberNames = memberNames,
                    onEdit = { onEditExpense(expense) },
                    onDelete = { onDeleteExpense(expense.id) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupExpenseCard(
    expense: GroupExpense,
    currency: String,
    totalGroupMembers: Int,
    memberNames: Map<String, String>,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val memberName = memberNames[expense.paidByMemberId] ?: "Member"
    val fundPaid = expense.resolvedFundPaidCents()
    val memberPaid = expense.resolvedMemberPaidCents()
    val payerSummary = when (expense.paymentSourceEnum()) {
        ExpensePaymentSource.FUND -> "Paid from Group Fund"
        ExpensePaymentSource.FUND_PLUS_MEMBER -> {
            if (memberPaid > 0L) {
                "Paid: ${formatCurrency(fundPaid, currency)} Fund + ${formatCurrency(memberPaid, currency)} by $memberName"
            } else {
                "Paid from Group Fund"
            }
        }
        ExpensePaymentSource.MEMBER -> "Paid by $memberName"
    }
    val dateLabel = remember(expense.occurredAtMillis) {
        SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(expense.occurredAtMillis))
    }
    val scopeBadge = if (expense.splitScopeEnum() == SplitScope.ALL && expense.participantIds.size == totalGroupMembers) {
        "Shared with all ($totalGroupMembers)"
    } else {
        val names = expense.participantIds.mapNotNull { memberNames[it] }
        if (names.size <= 3) "Shared with ${names.joinToString(", ")}"
        else "Shared with ${names.size} of $totalGroupMembers"
    }

    Card(
        onClick = onEdit,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("group_expense_card_${expense.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = expense.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$payerSummary • $dateLabel • ${expense.splitTypeEnum().label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = formatCurrency(expense.amountCents, currency),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("edit_group_expense_${expense.id}")
                ) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = "Edit group expense",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("delete_group_expense_${expense.id}")
                ) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = "Delete group expense",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape
                ) {
                    Text(
                        text = scopeBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                expense.locationLabel?.takeIf { it.isNotBlank() }?.let { loc ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = CircleShape
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                Icons.Default.LocationOn,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = loc,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            if (expense.splits.isNotEmpty()) {
                val isPercent = expense.splitTypeEnum() == SplitType.PERCENT && expense.amountCents > 0L
                val breakdown = expense.splits.entries.joinToString("  •  ") { (id, cents) ->
                    val baseLabel = "${memberNames[id] ?: "Member"}: ${formatCurrency(cents, currency)}"
                    if (isPercent) {
                        val pct = ((cents * 100.0) / expense.amountCents).roundToInt()
                        "$baseLabel ($pct%)"
                    } else {
                        baseLabel
                    }
                }
                Text(
                    text = breakdown,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun GroupBalancesTab(
    group: ExpenseGroup,
    detail: GroupDetailUiModel,
    memberNames: Map<String, String>,
    onRecordSettlement: (SuggestedTransfer) -> Unit,
    onTopUpFund: (FundTopUpSuggestion) -> Unit
) {
    val extendedColors = LocalSplitTrailColors.current
    val balances = detail.balances
    val transfers = detail.suggestedTransfers
    val fundTopUps = detail.fundTopUps
    val fundHeldCredits = detail.fundHeldCredits
    val settlements = detail.settlements
    val fundSummary = detail.fundSummary
    val totalGroupSpendCents = fundSummary.totalFundSpentCents + fundSummary.totalMemberDirectSpentCents

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Group Fund & Spend Summary Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Group Spending & Fund Overview",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Total Group Expenses",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatCurrency(totalGroupSpendCents, group.currency),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Paid via Group Fund / Direct",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${formatCurrency(fundSummary.totalFundSpentCents, group.currency)} / ${formatCurrency(fundSummary.totalMemberDirectSpentCents, group.currency)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Group Fund Balance (Carries Forward)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = formatCurrency(fundSummary.currentFundBalanceCents, group.currency),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (fundSummary.currentFundBalanceCents < 0L) extendedColors.negative else extendedColors.positive
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = "Who Needs to Pay More & To Whom",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (transfers.isEmpty() && fundTopUps.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Everyone in ${group.name} is settled up!",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        } else {
            items(fundTopUps, key = { "topup_${it.member.id}" }) { topUp ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fund_topup_card_${topUp.member.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${topUp.member.name} pays to Group Fund",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = formatCurrency(topUp.amountCents, group.currency),
                                style = MaterialTheme.typography.titleLarge,
                                color = extendedColors.negative,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        FilledTonalButton(
                            onClick = { onTopUpFund(topUp) },
                            modifier = Modifier.testTag("topup_fund_button_${topUp.member.id}")
                        ) {
                            Text("Add to Fund")
                        }
                    }
                }
            }

            items(transfers, key = { "${it.fromMember.id}_${it.toMember.id}" }) { transfer ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transfer_card_${transfer.fromMember.id}_${transfer.toMember.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${transfer.fromMember.name} pays ${transfer.toMember.name}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = formatCurrency(transfer.amountCents, group.currency),
                                style = MaterialTheme.typography.titleLarge,
                                color = extendedColors.negative,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        FilledTonalButton(
                            onClick = { onRecordSettlement(transfer) },
                            modifier = Modifier.testTag("settle_button_${transfer.fromMember.id}")
                        ) {
                            Text("Settle Up")
                        }
                    }
                }
            }
        }

        if (fundHeldCredits.isNotEmpty() && fundSummary.currentFundBalanceCents > 0L) {
            item {
                val creditDetails = fundHeldCredits.joinToString(" • ") {
                    "${it.member.name}: ${formatCurrency(it.creditCents, group.currency)}"
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Held in Group Fund (${formatCurrency(fundSummary.currentFundBalanceCents, group.currency)} carried forward)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "Unspent fund equity belonging to: $creditDetails",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Who Paid How Much & Net Standing",
                style = MaterialTheme.typography.titleMedium
            )
        }

        items(balances, key = { it.member.id }) { bal ->
            val netColor = when {
                bal.netCents > 0L -> extendedColors.positive
                bal.netCents < 0L -> extendedColors.negative
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val statusText = when {
                bal.netCents > 0L -> "Gets back ${formatCurrency(bal.netCents, group.currency)}"
                bal.netCents < 0L -> "Needs to pay ${formatCurrency(-bal.netCents, group.currency)}"
                else -> "Settled"
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = bal.member.name,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Paid ${formatCurrency(bal.paidCents, group.currency)} (Fund: ${formatCurrency(bal.fundContributedCents, group.currency)} • Direct: ${formatCurrency(bal.directPaidCents, group.currency)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Share: ${formatCurrency(bal.owedShareCents, group.currency)}" +
                                if (bal.settlementsSentCents > 0L || bal.settlementsReceivedCents > 0L) {
                                    " • Settled: +${formatCurrency(bal.settlementsSentCents, group.currency)} / -${formatCurrency(bal.settlementsReceivedCents, group.currency)}"
                                } else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleSmall,
                        color = netColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (settlements.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Recorded Settlements",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            items(settlements, key = { it.id }) { settlement ->
                val fromName = memberNames[settlement.fromMemberId] ?: "Member"
                val toName = memberNames[settlement.toMemberId] ?: "Member"
                val dateLabel = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
                    .format(Date(settlement.settledAtMillis))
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
                        Column {
                            Text(
                                text = "$fromName paid $toName",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = dateLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = formatCurrency(settlement.amountCents, group.currency),
                            style = MaterialTheme.typography.titleSmall,
                            color = extendedColors.positive,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupMapTab(
    group: ExpenseGroup,
    expenses: List<GroupExpense>,
    memberNames: Map<String, String>
) {
    val pinned = remember(expenses) {
        expenses.filter { it.latitude != null && it.longitude != null }
    }
    var selectedPin by remember { mutableStateOf<GroupExpense?>(null) }

    if (pinned.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Map,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = "Optional OpenStreetMap Trip View",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Pin any trip expense on OpenStreetMap while adding it to see all your shared travel costs plotted here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                OpenStreetMapTripView(
                    pinnedExpenses = pinned,
                    currencyCode = group.currency,
                    memberNames = memberNames,
                    onExpenseSelected = { selectedPin = it },
                    modifier = Modifier.fillMaxSize()
                )
            }
            val active = selectedPin ?: pinned.first()
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = active.title,
                            style = MaterialTheme.typography.titleMedium
                        )
                        val pinPayerLabel = when (active.paymentSourceEnum()) {
                            ExpensePaymentSource.FUND -> "Paid from Group Fund"
                            ExpensePaymentSource.FUND_PLUS_MEMBER -> "Fund + ${memberNames[active.paidByMemberId] ?: "Member"}"
                            ExpensePaymentSource.MEMBER -> "Paid by ${memberNames[active.paidByMemberId] ?: "Member"}"
                        }
                        Text(
                            text = "${active.locationLabel ?: "Pinned Stop"} • $pinPayerLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = formatCurrency(active.amountCents, group.currency),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateGroupDialog(
    defaultCurrency: String,
    onDismiss: () -> Unit,
    onCreate: (name: String, currency: String, tripMode: Boolean, buddies: List<String>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf(defaultCurrency) }
    var tripMode by remember { mutableStateOf(true) }
    var buddyDraft by remember { mutableStateOf("") }
    val buddies = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Group / Trip") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Group or Trip Name") },
                    placeholder = { Text("e.g., Kyoto Trip, Apt 4B") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_group_name_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Trip Map Mode", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Enable optional OpenStreetMap pins",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = tripMode,
                        onCheckedChange = { tripMode = it },
                        modifier = Modifier.testTag("trip_mode_switch")
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("USD", "EUR", "GBP", "INR", "JPY").forEach { code ->
                        Surface(
                            onClick = { currency = code },
                            color = if (currency == code) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = CircleShape
                        ) {
                            Text(
                                text = code,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = buddyDraft,
                        onValueChange = { buddyDraft = it.take(40) },
                        label = { Text("Add Buddy (optional)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("buddy_name_input")
                    )
                    FilledTonalButton(
                        onClick = {
                            val clean = buddyDraft.trim()
                            if (clean.isNotEmpty() && !buddies.contains(clean)) {
                                buddies += clean
                                buddyDraft = ""
                            }
                        },
                        modifier = Modifier.testTag("add_buddy_chip_button")
                    ) {
                        Text("Add")
                    }
                }

                if (buddies.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        buddies.forEach { buddy ->
                            Surface(
                                onClick = { buddies.remove(buddy) },
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = CircleShape
                            ) {
                                Text(
                                    text = "$buddy ×",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, currency, tripMode, buddies.toList()) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_create_group_button")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun JoinGroupDialog(
    onDismiss: () -> Unit,
    onJoin: (String) -> Unit
) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Join Shared Group") },
        text = {
            OutlinedTextField(
                value = code,
                onValueChange = { code = it.uppercase().take(12) },
                label = { Text("Invite Code") },
                placeholder = { Text("e.g., KYOTO9") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("join_code_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onJoin(code) },
                enabled = code.trim().length >= 6,
                modifier = Modifier.testTag("confirm_join_group_button")
            ) {
                Text("Join")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
