package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ExpenseRepository
import com.example.domain.FundCreditHolder
import com.example.domain.FundTopUpSuggestion
import com.example.domain.GroupFundCalculator
import com.example.domain.GroupFundSummary
import com.example.domain.MemberBalance
import com.example.domain.OfflineReceiptParser
import com.example.domain.ParsedReceiptDraft
import com.example.domain.SettlementCalculator
import com.example.domain.SuggestedTransfer
import com.example.model.ExpenseCategory
import com.example.model.ExpenseGroup
import com.example.model.ExpensePaymentSource
import com.example.model.GroupExpense
import com.example.model.GroupFundContribution
import com.example.model.GroupMember
import com.example.model.PersonalExpense
import com.example.model.SettlementRecord
import com.example.model.SplitScope
import com.example.model.SplitType
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class GroupDetailUiModel(
    val group: ExpenseGroup,
    val expenses: List<GroupExpense>,
    val settlements: List<SettlementRecord>,
    val fundContributions: List<GroupFundContribution>,
    val fundSummary: GroupFundSummary,
    val balances: List<MemberBalance>,
    val suggestedTransfers: List<SuggestedTransfer>,
    val fundTopUps: List<FundTopUpSuggestion>,
    val fundHeldCredits: List<FundCreditHolder>
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repository: ExpenseRepository,
    val currentUserId: String
) : ViewModel() {

    private val _selectedGroupId = MutableStateFlow<String?>(null)
    val selectedGroupId: StateFlow<String?> = _selectedGroupId.asStateFlow()

    private val _selectedCategoryFilter = MutableStateFlow<ExpenseCategory?>(null)
    val selectedCategoryFilter: StateFlow<ExpenseCategory?> = _selectedCategoryFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isScanningReceipt = MutableStateFlow(false)
    val isScanningReceipt: StateFlow<Boolean> = _isScanningReceipt.asStateFlow()

    private val _scannedDraft = MutableStateFlow<ParsedReceiptDraft?>(null)
    val scannedDraft: StateFlow<ParsedReceiptDraft?> = _scannedDraft.asStateFlow()

    init {
        Firebase.auth.currentUser?.let { user ->
            if (user.uid == currentUserId) {
                viewModelScope.launch {
                    repository.ensureUserProfile(user)
                }
            }
        }
    }

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error ->
                emit(UiState.Error(unwrapFirestoreError(error, "Failed to load profile")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val personalExpensesState: StateFlow<UiState<List<PersonalExpense>>> =
        repository.observePersonalExpenses(currentUserId)
            .map<List<PersonalExpense>, UiState<List<PersonalExpense>>> { UiState.Success(it) }
            .catch { error ->
                emit(UiState.Error(unwrapFirestoreError(error, "Failed to observe personal expenses")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val groupsState: StateFlow<UiState<List<ExpenseGroup>>> =
        repository.observeGroups(currentUserId)
            .map<List<ExpenseGroup>, UiState<List<ExpenseGroup>>> { UiState.Success(it) }
            .catch { error ->
                emit(UiState.Error(unwrapFirestoreError(error, "Failed to observe groups")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val allGroupExpensesState: StateFlow<UiState<List<GroupExpense>>> =
        repository.observeAllGroupExpenses(currentUserId)
            .map<List<GroupExpense>, UiState<List<GroupExpense>>> { UiState.Success(it) }
            .catch { error ->
                emit(UiState.Error(unwrapFirestoreError(error, "Failed to observe all group expenses")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val selectedGroupDetailState: StateFlow<UiState<GroupDetailUiModel?>> =
        _selectedGroupId.flatMapLatest { groupId ->
            if (groupId.isNullOrBlank()) {
                flowOf(UiState.Success(null))
            } else {
                combine(
                    repository.observeGroup(groupId, currentUserId),
                    repository.observeGroupExpenses(groupId, currentUserId),
                    repository.observeGroupSettlements(groupId, currentUserId),
                    repository.observeGroupFundContributions(groupId, currentUserId)
                ) { group, expenses, settlements, contributions ->
                    if (group == null) {
                        null
                    } else {
                        val fundSummary = GroupFundCalculator.computeFundSummary(
                            contributions = contributions,
                            expenses = expenses
                        )
                        val plan = SettlementCalculator.buildSettlementPlan(
                            group = group,
                            expenses = expenses,
                            settlements = settlements,
                            contributions = contributions
                        )
                        GroupDetailUiModel(
                            group = group,
                            expenses = expenses,
                            settlements = settlements,
                            fundContributions = contributions,
                            fundSummary = fundSummary,
                            balances = plan.balances,
                            suggestedTransfers = plan.suggestedTransfers,
                            fundTopUps = plan.fundTopUps,
                            fundHeldCredits = plan.fundHeldCredits
                        )
                    }
                }
                    .map<GroupDetailUiModel?, UiState<GroupDetailUiModel?>> { UiState.Success(it) }
                    .catch { error ->
                        emit(UiState.Error(unwrapFirestoreError(error, "Failed to observe group details")))
                    }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    fun selectGroup(groupId: String?) {
        _selectedGroupId.value = groupId
    }

    fun setCategoryFilter(category: ExpenseCategory?) {
        _selectedCategoryFilter.value = category
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun clearScannedDraft() {
        _scannedDraft.value = null
    }

    fun scanReceiptImage(context: Context, imageUri: Uri) {
        viewModelScope.launch {
            _isScanningReceipt.value = true
            val result = OfflineReceiptParser.scanReceiptFromUri(context, imageUri)
            _isScanningReceipt.value = false
            result.onSuccess { draft ->
                _scannedDraft.value = draft
                if (draft.rawText.isBlank()) {
                    _snackbarMessage.value = "No readable text found on image. You can enter details manually."
                } else {
                    _snackbarMessage.value = "Receipt scanned offline (${draft.lineItems.size} items detected)."
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Unable to scan receipt image."
            }
        }
    }

    fun parseReceiptTextInput(rawText: String) {
        if (rawText.isBlank()) {
            _snackbarMessage.value = "Paste receipt text to parse offline."
            return
        }
        val draft = OfflineReceiptParser.parseReceiptText(rawText)
        _scannedDraft.value = draft
        _snackbarMessage.value = "Parsed receipt details offline."
    }

    fun addPersonalExpense(
        title: String,
        merchant: String,
        amountCents: Long,
        category: ExpenseCategory,
        occurredAtMillis: Long,
        notes: String?,
        receiptSummary: String?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.addPersonalExpense(
                uid = currentUserId,
                title = title,
                merchant = merchant,
                amountCents = amountCents,
                category = category,
                occurredAtMillis = occurredAtMillis,
                notes = notes,
                receiptSummary = receiptSummary
            )
            result.onSuccess {
                _snackbarMessage.value = "Personal expense saved."
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to save expense."
            }
        }
    }

    fun updatePersonalExpense(
        expenseId: String,
        title: String,
        merchant: String,
        amountCents: Long,
        category: ExpenseCategory,
        occurredAtMillis: Long,
        notes: String?,
        receiptSummary: String?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.updatePersonalExpense(
                uid = currentUserId,
                expenseId = expenseId,
                title = title,
                merchant = merchant,
                amountCents = amountCents,
                category = category,
                occurredAtMillis = occurredAtMillis,
                notes = notes,
                receiptSummary = receiptSummary
            )
            result.onSuccess {
                _snackbarMessage.value = "Personal expense updated."
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to update expense."
            }
        }
    }

    fun deletePersonalExpense(expenseId: String) {
        viewModelScope.launch {
            repository.deletePersonalExpense(currentUserId, expenseId)
                .onSuccess { _snackbarMessage.value = "Expense deleted." }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Failed to delete expense."
                }
        }
    }

    fun createGroup(
        name: String,
        currency: String,
        tripMode: Boolean,
        creatorName: String,
        buddyNames: List<String>,
        onCreated: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.createGroup(
                name = name,
                currency = currency,
                tripMode = tripMode,
                creatorName = creatorName,
                additionalMemberNames = buddyNames
            )
            result.onSuccess { groupId ->
                _snackbarMessage.value = "Group \"$name\" created."
                _selectedGroupId.value = groupId
                onCreated(groupId)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to create group."
            }
        }
    }

    fun joinGroupByInviteCode(inviteCode: String, displayName: String, onJoined: (String) -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.joinGroupByInviteCode(inviteCode, displayName)
            result.onSuccess { groupId ->
                _snackbarMessage.value = "Joined group!"
                _selectedGroupId.value = groupId
                onJoined(groupId)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not join group."
            }
        }
    }

    fun addLocalMember(
        group: ExpenseGroup,
        memberName: String,
        onAdded: (GroupMember) -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.addLocalMember(group, memberName)
                .onSuccess { newMember ->
                    _snackbarMessage.value = "Added ${newMember.name} to ${group.name}."
                    onAdded(newMember)
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Failed to add member."
                }
        }
    }

    fun leaveGroup(group: ExpenseGroup) {
        if (_selectedGroupId.value == group.id) {
            _selectedGroupId.value = null
        }
        viewModelScope.launch {
            repository.leaveGroup(group)
                .onSuccess { deleted ->
                    _snackbarMessage.value = if (deleted) {
                        "Left and removed \"${group.name}\"."
                    } else {
                        "You left \"${group.name}\"."
                    }
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Failed to leave group."
                }
        }
    }

    fun deleteGroup(group: ExpenseGroup) {
        if (_selectedGroupId.value == group.id) {
            _selectedGroupId.value = null
        }
        viewModelScope.launch {
            repository.deleteGroup(group)
                .onSuccess {
                    _snackbarMessage.value = "Removed group \"${group.name}\"."
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Failed to remove group."
                }
        }
    }

    fun addGroupExpense(
        group: ExpenseGroup,
        title: String,
        merchant: String,
        amountCents: Long,
        category: ExpenseCategory,
        paidByMemberId: String,
        paymentSource: ExpensePaymentSource = ExpensePaymentSource.MEMBER,
        fundPaidCents: Long? = null,
        splitScope: SplitScope,
        splitType: SplitType,
        participantIds: List<String>,
        splits: Map<String, Long>,
        latitude: Double?,
        longitude: Double?,
        locationLabel: String?,
        receiptSummary: String?,
        occurredAtMillis: Long,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.addGroupExpense(
                group = group,
                title = title,
                merchant = merchant,
                amountCents = amountCents,
                category = category,
                paidByMemberId = paidByMemberId,
                paymentSource = paymentSource,
                fundPaidCents = fundPaidCents,
                splitScope = splitScope,
                splitType = splitType,
                participantIds = participantIds,
                splits = splits,
                latitude = latitude,
                longitude = longitude,
                locationLabel = locationLabel,
                receiptSummary = receiptSummary,
                occurredAtMillis = occurredAtMillis
            )
            result.onSuccess {
                _snackbarMessage.value = "Shared expense added."
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to save shared expense."
            }
        }
    }

    fun updateGroupExpense(
        group: ExpenseGroup,
        expenseId: String,
        title: String,
        merchant: String,
        amountCents: Long,
        category: ExpenseCategory,
        paidByMemberId: String,
        paymentSource: ExpensePaymentSource = ExpensePaymentSource.MEMBER,
        fundPaidCents: Long? = null,
        splitScope: SplitScope,
        splitType: SplitType,
        participantIds: List<String>,
        splits: Map<String, Long>,
        latitude: Double?,
        longitude: Double?,
        locationLabel: String?,
        receiptSummary: String?,
        occurredAtMillis: Long,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.updateGroupExpense(
                group = group,
                expenseId = expenseId,
                title = title,
                merchant = merchant,
                amountCents = amountCents,
                category = category,
                paidByMemberId = paidByMemberId,
                paymentSource = paymentSource,
                fundPaidCents = fundPaidCents,
                splitScope = splitScope,
                splitType = splitType,
                participantIds = participantIds,
                splits = splits,
                latitude = latitude,
                longitude = longitude,
                locationLabel = locationLabel,
                receiptSummary = receiptSummary,
                occurredAtMillis = occurredAtMillis
            )
            result.onSuccess {
                _snackbarMessage.value = "Shared expense updated."
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to update shared expense."
            }
        }
    }

    fun deleteGroupExpense(groupId: String, expenseId: String) {
        viewModelScope.launch {
            repository.deleteGroupExpense(groupId, expenseId)
                .onSuccess { _snackbarMessage.value = "Shared expense removed." }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Failed to delete shared expense."
                }
        }
    }

    fun addFundContribution(
        group: ExpenseGroup,
        memberId: String,
        amountCents: Long,
        contributedAtMillis: Long,
        note: String?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.addGroupFundContribution(
                group = group,
                memberId = memberId,
                amountCents = amountCents,
                contributedAtMillis = contributedAtMillis,
                note = note
            ).onSuccess {
                _snackbarMessage.value = "Fund deposit recorded."
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to save fund deposit."
            }
        }
    }

    fun updateFundContribution(
        group: ExpenseGroup,
        contributionId: String,
        memberId: String,
        amountCents: Long,
        contributedAtMillis: Long,
        note: String?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.updateGroupFundContribution(
                group = group,
                contributionId = contributionId,
                memberId = memberId,
                amountCents = amountCents,
                contributedAtMillis = contributedAtMillis,
                note = note
            ).onSuccess {
                _snackbarMessage.value = "Fund deposit updated."
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to update fund deposit."
            }
        }
    }

    fun deleteFundContribution(groupId: String, contributionId: String) {
        viewModelScope.launch {
            repository.deleteGroupFundContribution(groupId, contributionId)
                .onSuccess { _snackbarMessage.value = "Fund deposit deleted." }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Failed to delete fund deposit."
                }
        }
    }

    fun recordSettlement(
        group: ExpenseGroup,
        transfer: SuggestedTransfer,
        note: String? = null
    ) {
        viewModelScope.launch {
            repository.recordSettlement(
                group = group,
                fromMemberId = transfer.fromMember.id,
                toMemberId = transfer.toMember.id,
                amountCents = transfer.amountCents,
                note = note
            ).onSuccess {
                _snackbarMessage.value = "Settled ${transfer.fromMember.name} → ${transfer.toMember.name}."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to record settlement."
            }
        }
    }

    fun syncGroupMembersIfNeeded(detail: GroupDetailUiModel) {
        viewModelScope.launch {
            repository.syncMemberUidsToGroupItems(
                group = detail.group,
                expenses = detail.expenses,
                settlements = detail.settlements,
                contributions = detail.fundContributions
            )
        }
    }

    fun updateProfilePreferences(
        displayName: String,
        defaultCurrency: String,
        monthlyBudgetCents: Long
    ) {
        viewModelScope.launch {
            repository.updateProfilePreferences(
                uid = currentUserId,
                displayName = displayName,
                defaultCurrency = defaultCurrency,
                monthlyBudgetCents = monthlyBudgetCents
            ).onSuccess {
                _snackbarMessage.value = "Account settings saved."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to update profile."
            }
        }
    }

    private suspend fun unwrapFirestoreError(error: Throwable, fallback: String): String {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, fallback, root)
        return root.localizedMessage ?: fallback
    }

    private companion object {
        const val TAG = "MainViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
