package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AuthManager
import com.example.data.ExpenseRepository
import com.example.data.FirebaseConfigStore
import com.example.model.GroupExpense
import com.example.model.PersonalExpense
import com.example.ui.screens.AddExpenseBottomSheet
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.FirebaseSetupScreen
import com.example.ui.screens.GroupsRouteScreen
import com.example.ui.screens.PersonalScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.SplitTrailTheme
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SplitTrailTheme {
                AppNavigation()
            }
        }
    }
}

private data class NavDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun AppNavigation() {
    val context = LocalContext.current
    var isFirebaseReady by remember(context) {
        mutableStateOf(FirebaseConfigStore.ensureFirebaseInitialized(context))
    }

    if (!isFirebaseReady) {
        FirebaseSetupScreen(
            onConfigured = {
                isFirebaseReady = FirebaseConfigStore.ensureFirebaseInitialized(context)
            }
        )
        return
    }

    val auth = remember { Firebase.auth }
    val currentUser by AuthManager.authStateFlow(auth).collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            SplitTrailShell(
                currentUserId = user.uid,
                userEmail = user.email ?: "",
                userDisplayName = user.displayName ?: user.email?.substringBefore("@") ?: "Me"
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SplitTrailShell(
    currentUserId: String,
    userEmail: String,
    userDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = ExpenseRepository.createConfiguredFirestore(app.applicationContext)
                MainViewModel(ExpenseRepository(db), currentUserId)
            }
        }
    )

    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val personalExpensesState by viewModel.personalExpensesState.collectAsStateWithLifecycle()
    val groupsState by viewModel.groupsState.collectAsStateWithLifecycle()
    val allGroupExpensesState by viewModel.allGroupExpensesState.collectAsStateWithLifecycle()
    val selectedGroupId by viewModel.selectedGroupId.collectAsStateWithLifecycle()
    val selectedGroupDetailState by viewModel.selectedGroupDetailState.collectAsStateWithLifecycle()
    val selectedCategoryFilter by viewModel.selectedCategoryFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val isScanningReceipt by viewModel.isScanningReceipt.collectAsStateWithLifecycle()
    val scannedDraft by viewModel.scannedDraft.collectAsStateWithLifecycle()

    var currentTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var showAddSheet by remember { mutableStateOf(false) }
    var addSheetInitialGroupId by remember { mutableStateOf<String?>(null) }
    var editingPersonalExpense by remember { mutableStateOf<PersonalExpense?>(null) }
    var editingGroupExpense by remember { mutableStateOf<GroupExpense?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val destinations = remember {
        listOf(
            NavDestination("Personal", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_personal"),
            NavDestination("Groups", Icons.Filled.Groups, Icons.Outlined.Groups, "nav_groups"),
            NavDestination("Account", Icons.Filled.Person, Icons.Outlined.Person, "nav_account")
        )
    }

    val profile = (profileState as? UiState.Success)?.data
    val groups = (groupsState as? UiState.Success)?.data ?: emptyList()
    val resolvedCurrency = profile?.defaultCurrency ?: "USD"
    val resolvedName = profile?.displayName?.ifBlank { userDisplayName } ?: userDisplayName

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (!(currentTabIndex == 1 && selectedGroupId != null)) {
                    CenterAlignedTopAppBar(
                        title = {
                            Text(
                                text = when (currentTabIndex) {
                                    0 -> "SplitTrail"
                                    1 -> "Groups & Trips"
                                    else -> "Account"
                                },
                                style = MaterialTheme.typography.titleLarge
                            )
                        },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                }
            },
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar {
                        destinations.forEachIndexed { index, dest ->
                            val selected = currentTabIndex == index
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTabIndex = index },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                val showFab = currentTabIndex == 0 || (currentTabIndex == 1 && selectedGroupId != null)
                if (showFab) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            editingPersonalExpense = null
                            editingGroupExpense = null
                            addSheetInitialGroupId = if (currentTabIndex == 1) selectedGroupId else null
                            showAddSheet = true
                        },
                        icon = { Icon(Icons.Default.Add, contentDescription = null) },
                        text = { Text("Add / Scan") },
                        modifier = Modifier.testTag("fab_add_expense")
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail {
                        destinations.forEachIndexed { index, dest ->
                            val selected = currentTabIndex == index
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTabIndex = index },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentModifier = Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxSize()

                    when (currentTabIndex) {
                        0 -> PersonalScreen(
                            profileState = profileState,
                            expensesState = personalExpensesState,
                            selectedCategory = selectedCategoryFilter,
                            searchQuery = searchQuery,
                            groupCount = groups.size,
                            onSelectCategory = viewModel::setCategoryFilter,
                            onSearchQueryChange = viewModel::setSearchQuery,
                            onEditExpense = { expense ->
                                editingPersonalExpense = expense
                                editingGroupExpense = null
                                addSheetInitialGroupId = null
                                showAddSheet = true
                            },
                            onDeleteExpense = viewModel::deletePersonalExpense,
                            onOpenAddExpense = {
                                editingPersonalExpense = null
                                editingGroupExpense = null
                                addSheetInitialGroupId = null
                                showAddSheet = true
                            },
                            onNavigateToGroups = { currentTabIndex = 1 },
                            modifier = contentModifier
                        )

                        1 -> GroupsRouteScreen(
                            currentUserId = currentUserId,
                            groupsState = groupsState,
                            selectedGroupId = selectedGroupId,
                            selectedGroupDetailState = selectedGroupDetailState,
                            defaultDisplayName = resolvedName,
                            defaultCurrency = resolvedCurrency,
                            onSelectGroup = viewModel::selectGroup,
                            onCreateGroup = { name, currency, tripMode, creatorName, buddies ->
                                viewModel.createGroup(name, currency, tripMode, creatorName, buddies)
                            },
                            onJoinGroup = { code, name ->
                                viewModel.joinGroupByInviteCode(code, name)
                            },
                            onLeaveGroup = viewModel::leaveGroup,
                            onDeleteGroup = viewModel::deleteGroup,
                            onAddMember = { grp, name -> viewModel.addLocalMember(grp, name) },
                            onEditGroupExpense = { grp, expense ->
                                editingGroupExpense = expense
                                editingPersonalExpense = null
                                addSheetInitialGroupId = grp.id
                                showAddSheet = true
                            },
                            onDeleteGroupExpense = viewModel::deleteGroupExpense,
                            onAddFundContribution = { grp, memberId, amountCents, contributedAtMillis, note, onDone ->
                                viewModel.addFundContribution(grp, memberId, amountCents, contributedAtMillis, note, onDone)
                            },
                            onUpdateFundContribution = { grp, contribId, memberId, amountCents, contributedAtMillis, note, onDone ->
                                viewModel.updateFundContribution(grp, contribId, memberId, amountCents, contributedAtMillis, note, onDone)
                            },
                            onDeleteFundContribution = viewModel::deleteFundContribution,
                            onRecordSettlement = { group, transfer ->
                                viewModel.recordSettlement(group, transfer)
                            },
                            onSyncMembers = viewModel::syncGroupMembersIfNeeded,
                            onShowMessage = viewModel::showMessage,
                            onOpenAddGroupExpense = { grp ->
                                editingPersonalExpense = null
                                editingGroupExpense = null
                                addSheetInitialGroupId = grp.id
                                showAddSheet = true
                            },
                            modifier = contentModifier
                        )

                        else -> ProfileScreen(
                            userEmail = userEmail,
                            currentUserId = currentUserId,
                            profileState = profileState,
                            personalExpensesState = personalExpensesState,
                            groupsState = groupsState,
                            allGroupExpensesState = allGroupExpensesState,
                            onSavePreferences = viewModel::updateProfilePreferences,
                            onSignOut = {
                                AuthManager.signOut(credentialManager, scope)
                            },
                            modifier = contentModifier
                        )
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        val personalToEdit = editingPersonalExpense
        val groupToEdit = editingGroupExpense
        AddExpenseBottomSheet(
            groups = groups,
            initialGroupId = addSheetInitialGroupId,
            selectedGroupDetail = (selectedGroupDetailState as? UiState.Success)?.data,
            editingPersonalExpense = personalToEdit,
            editingGroupExpense = groupToEdit,
            defaultCurrency = resolvedCurrency,
            isScanningReceipt = isScanningReceipt,
            scannedDraft = scannedDraft,
            onScanReceiptUri = { uri -> viewModel.scanReceiptImage(context, uri) },
            onParseReceiptText = viewModel::parseReceiptTextInput,
            onClearScannedDraft = viewModel::clearScannedDraft,
            onAddMemberToGroup = viewModel::addLocalMember,
            onShowMessage = viewModel::showMessage,
            onSavePersonal = { title, merchant, amountCents, category, occurredAtMillis, notes, receiptSummary ->
                if (personalToEdit != null) {
                    viewModel.updatePersonalExpense(
                        expenseId = personalToEdit.id,
                        title = title,
                        merchant = merchant,
                        amountCents = amountCents,
                        category = category,
                        occurredAtMillis = occurredAtMillis,
                        notes = notes,
                        receiptSummary = receiptSummary,
                        onSuccess = {
                            viewModel.clearScannedDraft()
                            editingPersonalExpense = null
                            showAddSheet = false
                        }
                    )
                } else {
                    viewModel.addPersonalExpense(
                        title = title,
                        merchant = merchant,
                        amountCents = amountCents,
                        category = category,
                        occurredAtMillis = occurredAtMillis,
                        notes = notes,
                        receiptSummary = receiptSummary,
                        onSuccess = {
                            viewModel.clearScannedDraft()
                            showAddSheet = false
                        }
                    )
                }
            },
            onSaveGroup = { group, title, merchant, amountCents, category, paidBy, paymentSource, fundPaidCents, scopeType, splitType, participants, splits, lat, lon, label, receiptSummary, occurredAtMillis ->
                if (groupToEdit != null) {
                    viewModel.updateGroupExpense(
                        group = group,
                        expenseId = groupToEdit.id,
                        title = title,
                        merchant = merchant,
                        amountCents = amountCents,
                        category = category,
                        paidByMemberId = paidBy,
                        paymentSource = paymentSource,
                        fundPaidCents = fundPaidCents,
                        splitScope = scopeType,
                        splitType = splitType,
                        participantIds = participants,
                        splits = splits,
                        latitude = lat,
                        longitude = lon,
                        locationLabel = label,
                        receiptSummary = receiptSummary,
                        occurredAtMillis = occurredAtMillis,
                        onSuccess = {
                            viewModel.clearScannedDraft()
                            editingGroupExpense = null
                            showAddSheet = false
                        }
                    )
                } else {
                    viewModel.addGroupExpense(
                        group = group,
                        title = title,
                        merchant = merchant,
                        amountCents = amountCents,
                        category = category,
                        paidByMemberId = paidBy,
                        paymentSource = paymentSource,
                        fundPaidCents = fundPaidCents,
                        splitScope = scopeType,
                        splitType = splitType,
                        participantIds = participants,
                        splits = splits,
                        latitude = lat,
                        longitude = lon,
                        locationLabel = label,
                        receiptSummary = receiptSummary,
                        occurredAtMillis = occurredAtMillis,
                        onSuccess = {
                            viewModel.clearScannedDraft()
                            showAddSheet = false
                        }
                    )
                }
            },
            onDismiss = {
                viewModel.clearScannedDraft()
                editingPersonalExpense = null
                editingGroupExpense = null
                showAddSheet = false
            }
        )
    }
}
