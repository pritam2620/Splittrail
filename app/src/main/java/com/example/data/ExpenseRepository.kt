package com.example.data

import android.content.Context
import com.example.R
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
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ExpenseRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        createConfiguredFirestore(context.applicationContext)
    )

    companion object {
        private const val INVITE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

        fun createConfiguredFirestore(context: Context): FirebaseFirestore {
            val dbId = context.getString(R.string.firestore_database_id)
            val instance = FirebaseFirestore.getInstance(dbId)
            try {
                instance.firestoreSettings = firestoreSettings {
                    setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                }
            } catch (_: IllegalStateException) {
                // Settings already frozen after first Firestore operation; safe to ignore.
            }
            return instance
        }
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val displayName = user.displayName?.takeIf { it.isNotBlank() }
                    ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                    ?: "Traveler"
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName.take(60),
                    "email" to (user.email ?: "").take(120),
                    "defaultCurrency" to "USD",
                    "monthlyBudgetCents" to 150000L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun updateProfilePreferences(
        uid: String,
        displayName: String,
        defaultCurrency: String,
        monthlyBudgetCents: Long
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            val signedInUid = requireUserId()
            check(signedInUid == uid) { "Signed-in user mismatch." }
            val cleanName = displayName.trim().take(60)
            require(cleanName.isNotEmpty()) { "Display name is required." }
            require(monthlyBudgetCents >= 0L) { "Budget must be non-negative." }
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "defaultCurrency" to defaultCurrency.uppercase().take(5),
                    "monthlyBudgetCents" to monthlyBudgetCents,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observePersonalExpenses(uid: String): Flow<List<PersonalExpense>> = flow {
        val path = "users/$uid/personal_expenses"
        emitAll(
            db.collection("users").document(uid)
                .collection("personal_expenses")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        mapPersonalExpense(doc)
                    }.sortedByDescending { it.occurredAtMillis }
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun addPersonalExpense(
        uid: String,
        title: String,
        merchant: String,
        amountCents: Long,
        category: ExpenseCategory,
        occurredAtMillis: Long,
        notes: String?,
        receiptSummary: String?
    ): Result<Unit> {
        var path = "users/$uid/personal_expenses"
        return try {
            val signedInUid = requireUserId()
            check(signedInUid == uid) { "Signed-in user mismatch." }
            val cleanTitle = title.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "Title cannot be empty." }
            require(amountCents > 0L) { "Amount must be greater than zero." }
            val docRef = db.collection("users").document(uid)
                .collection("personal_expenses").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "merchant" to merchant.trim().take(80),
                "amountCents" to amountCents,
                "category" to category.name,
                "occurredAtMillis" to occurredAtMillis.coerceAtLeast(1L),
                "notes" to notes?.trim()?.take(300)?.takeIf { it.isNotEmpty() },
                "receiptSummary" to receiptSummary?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePersonalExpense(
        uid: String,
        expenseId: String,
        title: String,
        merchant: String,
        amountCents: Long,
        category: ExpenseCategory,
        occurredAtMillis: Long,
        notes: String?,
        receiptSummary: String?
    ): Result<Unit> {
        val path = "users/$uid/personal_expenses/$expenseId"
        return try {
            val signedInUid = requireUserId()
            check(signedInUid == uid) { "Signed-in user mismatch." }
            require(expenseId.isNotBlank()) { "Expense ID required." }
            val cleanTitle = title.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "Title cannot be empty." }
            require(amountCents > 0L) { "Amount must be greater than zero." }

            val cleanNotes = notes?.trim()?.take(300)?.takeIf { it.isNotEmpty() }
            val cleanReceipt = receiptSummary?.trim()?.take(500)?.takeIf { it.isNotEmpty() }
            val updates = mapOf<String, Any>(
                "title" to cleanTitle,
                "merchant" to merchant.trim().take(80),
                "amountCents" to amountCents,
                "category" to category.name,
                "occurredAtMillis" to occurredAtMillis.coerceAtLeast(1L),
                "notes" to (cleanNotes ?: FieldValue.delete()),
                "receiptSummary" to (cleanReceipt ?: FieldValue.delete()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid)
                .collection("personal_expenses").document(expenseId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePersonalExpense(uid: String, expenseId: String): Result<Unit> {
        val path = "users/$uid/personal_expenses/$expenseId"
        return try {
            val signedInUid = requireUserId()
            check(signedInUid == uid) { "Signed-in user mismatch." }
            require(expenseId.isNotBlank()) { "Expense ID required." }
            db.collection("users").document(uid)
                .collection("personal_expenses").document(expenseId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeGroups(uid: String): Flow<List<ExpenseGroup>> = flow {
        val path = "groups"
        emitAll(
            db.collection("groups")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        mapExpenseGroup(doc)
                    }.sortedByDescending {
                        it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L
                    }
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeGroup(groupId: String, uid: String): Flow<ExpenseGroup?> = flow {
        val path = "groups/$groupId"
        emitAll(
            db.collection("groups").document(groupId)
                .snapshots()
                .map { doc -> if (doc.exists()) mapExpenseGroup(doc) else null }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeGroupExpenses(groupId: String, uid: String): Flow<List<GroupExpense>> = flow {
        val path = "groups/$groupId/expenses"
        emitAll(
            db.collection("groups").document(groupId)
                .collection("expenses")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        mapGroupExpense(doc)
                    }.sortedByDescending { it.occurredAtMillis }
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAllGroupExpenses(uid: String): Flow<List<GroupExpense>> =
        observeGroups(uid).flatMapLatest { groups ->
            if (groups.isEmpty()) {
                flowOf(emptyList())
            } else {
                val flows = groups.map { group ->
                    observeGroupExpenses(group.id, uid).catch { emit(emptyList()) }
                }
                combine(flows) { lists ->
                    lists.flatMap { it }.sortedByDescending { it.occurredAtMillis }
                }
            }
        }

    fun observeGroupSettlements(groupId: String, uid: String): Flow<List<SettlementRecord>> = flow {
        val path = "groups/$groupId/settlements"
        emitAll(
            db.collection("groups").document(groupId)
                .collection("settlements")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        mapSettlementRecord(doc)
                    }.sortedByDescending { it.settledAtMillis }
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeGroupFundContributions(groupId: String, uid: String): Flow<List<GroupFundContribution>> = flow {
        val path = "groups/$groupId/fund_contributions"
        emitAll(
            db.collection("groups").document(groupId)
                .collection("fund_contributions")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        mapGroupFundContribution(doc)
                    }.sortedByDescending { it.contributedAtMillis }
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun createGroup(
        name: String,
        currency: String,
        tripMode: Boolean,
        creatorName: String,
        additionalMemberNames: List<String>
    ): Result<String> {
        var path = "groups"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Group name is required." }

            val groupRef = db.collection("groups").document()
            path = groupRef.path
            val inviteCode = generateInviteCode()

            val members = buildList {
                add(
                    mapOf(
                        "id" to uid,
                        "name" to creatorName.trim().ifEmpty { "Me" }.take(40),
                        "linkedUid" to uid
                    )
                )
                additionalMemberNames
                    .map { it.trim().take(40) }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(19)
                    .forEach { buddyName ->
                        add(
                            mapOf(
                                "id" to "m_${UUID.randomUUID().toString().take(8)}",
                                "name" to buddyName,
                                "linkedUid" to ""
                            )
                        )
                    }
            }

            val groupPayload = mapOf(
                "name" to cleanName,
                "currency" to currency.uppercase().take(5),
                "tripMode" to tripMode,
                "inviteCode" to inviteCode,
                "createdBy" to uid,
                "memberUids" to listOf(uid),
                "members" to members,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val inviteRef = db.collection("group_invites").document(inviteCode)
            val invitePayload = mapOf(
                "groupId" to groupRef.id,
                "groupName" to cleanName,
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )

            // Create group first so invite rule's exists(/groups/groupId) passes
            groupRef.set(groupPayload).await()
            inviteRef.set(invitePayload).await()
            Result.success(groupRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addLocalMember(group: ExpenseGroup, memberName: String): Result<GroupMember> {
        val path = "groups/${group.id}"
        return try {
            requireUserId()
            val cleanName = memberName.trim().take(40)
            require(cleanName.isNotEmpty()) { "Member name cannot be empty." }
            require(group.members.size < 20) { "Groups support up to 20 members." }

            val newMember = GroupMember(
                id = "m_${UUID.randomUUID().toString().take(8)}",
                name = cleanName,
                linkedUid = ""
            )
            val updatedMembers = (group.members + newMember)
                .map { mapOf("id" to it.id, "name" to it.name, "linkedUid" to it.linkedUid) }

            db.collection("groups").document(group.id).update(
                mapOf(
                    "members" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(newMember)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinGroupByInviteCode(
        inviteCodeRaw: String,
        displayName: String
    ): Result<String> {
        val code = inviteCodeRaw.trim().uppercase()
        var path = "group_invites/$code"
        return try {
            val uid = requireUserId()
            require(code.matches(Regex("^[A-Z0-9]{6,12}$"))) {
                "Enter a valid 6-character invite code."
            }
            val inviteSnap = db.collection("group_invites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("No group found for invite code $code."))
            }
            val groupId = inviteSnap.getString("groupId")
                ?: return Result.failure(IllegalStateException("Invite is missing group reference."))
            path = "groups/$groupId"
            val groupRef = db.collection("groups").document(groupId)

            // If user isn't already in memberUids, read failed if we try get() before joining,
            // so read existing invite metadata or let rules allow join update cleanly.
            // Wait: because rules allow get on /groups/{groupId} only for existing members,
            // when a new user joins, let's check if they are already a member first or catch PERMISSION_DENIED.
            val existingSnap = try {
                groupRef.get().await()
            } catch (_: FirebaseFirestoreException) {
                null
            }
            if (existingSnap != null && existingSnap.exists()) {
                return Result.success(groupId)
            }

            // Use FieldValue.arrayUnion to join cleanly without needing prior read access
            val newMemberMap = mapOf(
                "id" to uid,
                "name" to displayName.trim().ifEmpty { "Member" }.take(40),
                "linkedUid" to uid
            )
            groupRef.update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "members" to FieldValue.arrayUnion(newMemberMap),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(groupId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveGroup(group: ExpenseGroup): Result<Boolean> {
        val path = "groups/${group.id}"
        return try {
            val uid = requireUserId()
            val remainingUids = group.memberUids.filter { it != uid }
            if (remainingUids.isEmpty()) {
                require(group.createdBy == uid) {
                    "Only the group owner can remove the last member."
                }
                val deleted = deleteGroup(group)
                return deleted.map { true }
            }

            val groupRef = db.collection("groups").document(group.id)
            val expensesSnap = groupRef.collection("expenses")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val settlementsSnap = groupRef.collection("settlements")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val contributionsSnap = groupRef.collection("fund_contributions")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()

            val referencedMemberIds = buildSet {
                expensesSnap.documents.forEach { doc ->
                    mapGroupExpense(doc)?.let { exp ->
                        add(exp.paidByMemberId)
                        addAll(exp.participantIds)
                        addAll(exp.splits.keys)
                    }
                }
                settlementsSnap.documents.forEach { doc ->
                    mapSettlementRecord(doc)?.let { rec ->
                        add(rec.fromMemberId)
                        add(rec.toMemberId)
                    }
                }
                contributionsSnap.documents.forEach { doc ->
                    mapGroupFundContribution(doc)?.let { c ->
                        add(c.memberId)
                    }
                }
            }

            val mappedMembers = group.members.mapNotNull { member ->
                val isCurrentUser = member.linkedUid == uid || member.id == uid
                when {
                    !isCurrentUser -> member
                    member.id in referencedMemberIds -> member.copy(linkedUid = "")
                    else -> null
                }
            }
            val finalMembers = mappedMembers.ifEmpty {
                group.members.map { member ->
                    if (member.linkedUid == uid || member.id == uid) member.copy(linkedUid = "")
                    else member
                }
            }

            val groupUpdates = mutableMapOf<String, Any>(
                "memberUids" to remainingUids,
                "members" to finalMembers.map {
                    mapOf("id" to it.id, "name" to it.name, "linkedUid" to it.linkedUid)
                },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (group.createdBy == uid) {
                groupUpdates["createdBy"] = remainingUids.first()
            }

            // Update parent group first so user's active group stream stops listening cleanly
            groupRef.update(groupUpdates).await()

            val subUpdates = buildList {
                expensesSnap.documents.forEach { doc ->
                    val currentUids = (doc.get("memberUids") as? List<*>)
                        ?.mapNotNull { it as? String }
                        .orEmpty()
                    val nextUids = currentUids.filter { it != uid }.ifEmpty { remainingUids }
                    add(
                        doc.reference to mapOf<String, Any>(
                            "memberUids" to nextUids,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                contributionsSnap.documents.forEach { doc ->
                    val currentUids = (doc.get("memberUids") as? List<*>)
                        ?.mapNotNull { it as? String }
                        .orEmpty()
                    val nextUids = currentUids.filter { it != uid }.ifEmpty { remainingUids }
                    add(
                        doc.reference to mapOf<String, Any>(
                            "memberUids" to nextUids,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                settlementsSnap.documents.forEach { doc ->
                    val currentUids = (doc.get("memberUids") as? List<*>)
                        ?.mapNotNull { it as? String }
                        .orEmpty()
                    val nextUids = currentUids.filter { it != uid }.ifEmpty { remainingUids }
                    add(doc.reference to mapOf<String, Any>("memberUids" to nextUids))
                }
            }

            subUpdates.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (ref, updateMap) -> batch.update(ref, updateMap) }
                batch.commit().await()
            }

            Result.success(false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGroup(group: ExpenseGroup): Result<Unit> {
        val path = "groups/${group.id}"
        return try {
            val uid = requireUserId()
            val groupRef = db.collection("groups").document(group.id)

            val expensesSnap = groupRef.collection("expenses")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val settlementsSnap = groupRef.collection("settlements")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val contributionsSnap = groupRef.collection("fund_contributions")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()

            val refsToDelete = buildList {
                expensesSnap.documents.forEach { add(it.reference) }
                settlementsSnap.documents.forEach { add(it.reference) }
                contributionsSnap.documents.forEach { add(it.reference) }
            }

            refsToDelete.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }

            if (group.inviteCode.isNotBlank()) {
                val inviteRef = db.collection("group_invites").document(group.inviteCode)
                val inviteSnap = try {
                    inviteRef.get().await()
                } catch (_: Exception) {
                    null
                }
                if (inviteSnap != null && inviteSnap.exists()) {
                    try {
                        inviteRef.delete().await()
                    } catch (_: Exception) {
                        // Safe if invite was already removed
                    }
                }
            }

            groupRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncMemberUidsToGroupItems(
        group: ExpenseGroup,
        expenses: List<GroupExpense>,
        settlements: List<SettlementRecord>,
        contributions: List<GroupFundContribution> = emptyList()
    ) {
        val targetUids = group.memberUids
        if (targetUids.isEmpty()) return
        val uidSet = targetUids.toSet()

        try {
            val batch = db.batch()
            var hasChanges = false
            expenses.forEach { expense ->
                if (!expense.memberUids.toSet().containsAll(uidSet)) {
                    val ref = db.collection("groups").document(group.id)
                        .collection("expenses").document(expense.id)
                    batch.update(
                        ref,
                        mapOf(
                            "memberUids" to targetUids,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    hasChanges = true
                }
            }
            settlements.forEach { settlement ->
                if (!settlement.memberUids.toSet().containsAll(uidSet)) {
                    val ref = db.collection("groups").document(group.id)
                        .collection("settlements").document(settlement.id)
                    batch.update(ref, mapOf("memberUids" to targetUids))
                    hasChanges = true
                }
            }
            contributions.forEach { contribution ->
                if (!contribution.memberUids.toSet().containsAll(uidSet)) {
                    val ref = db.collection("groups").document(group.id)
                        .collection("fund_contributions").document(contribution.id)
                    batch.update(
                        ref,
                        mapOf(
                            "memberUids" to targetUids,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    hasChanges = true
                }
            }
            if (hasChanges) {
                batch.commit().await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "groups/${group.id}")
        }
    }

    suspend fun addGroupExpense(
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
        occurredAtMillis: Long
    ): Result<Unit> {
        var path = "groups/${group.id}/expenses"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "Title cannot be empty." }
            require(amountCents > 0L) { "Amount must be positive." }
            require(participantIds.isNotEmpty()) { "Select at least one participant." }
            require(splits.values.sum() == amountCents) { "Splits must equal total amount." }

            val resolvedFundPaid = when (paymentSource) {
                ExpensePaymentSource.MEMBER -> 0L
                ExpensePaymentSource.FUND -> amountCents
                ExpensePaymentSource.FUND_PLUS_MEMBER -> (fundPaidCents ?: 0L).coerceIn(0L, amountCents)
            }

            val docRef = db.collection("groups").document(group.id)
                .collection("expenses").document()
            path = docRef.path

            val memberUids = if (group.memberUids.contains(uid)) {
                group.memberUids
            } else {
                group.memberUids + uid
            }

            val payload = mapOf(
                "groupId" to group.id,
                "memberUids" to memberUids,
                "createdBy" to uid,
                "title" to cleanTitle,
                "merchant" to merchant.trim().take(80),
                "amountCents" to amountCents,
                "category" to category.name,
                "paidByMemberId" to paidByMemberId,
                "paymentSource" to paymentSource.name,
                "fundPaidCents" to resolvedFundPaid,
                "splitScope" to splitScope.name,
                "splitType" to splitType.name,
                "participantIds" to participantIds,
                "splits" to splits,
                "latitude" to latitude,
                "longitude" to longitude,
                "locationLabel" to locationLabel?.trim()?.take(100)?.takeIf { it.isNotEmpty() },
                "receiptSummary" to receiptSummary?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "occurredAtMillis" to occurredAtMillis.coerceAtLeast(1L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateGroupExpense(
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
        occurredAtMillis: Long
    ): Result<Unit> {
        val path = "groups/${group.id}/expenses/$expenseId"
        return try {
            val uid = requireUserId()
            require(expenseId.isNotBlank()) { "Expense ID required." }
            val cleanTitle = title.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "Title cannot be empty." }
            require(amountCents > 0L) { "Amount must be positive." }
            require(participantIds.isNotEmpty()) { "Select at least one participant." }
            require(splits.values.sum() == amountCents) { "Splits must equal total amount." }

            val resolvedFundPaid = when (paymentSource) {
                ExpensePaymentSource.MEMBER -> 0L
                ExpensePaymentSource.FUND -> amountCents
                ExpensePaymentSource.FUND_PLUS_MEMBER -> (fundPaidCents ?: 0L).coerceIn(0L, amountCents)
            }

            val memberUids = if (group.memberUids.contains(uid)) {
                group.memberUids
            } else {
                group.memberUids + uid
            }
            val cleanLocation = locationLabel?.trim()?.take(100)?.takeIf { it.isNotEmpty() }
            val cleanReceipt = receiptSummary?.trim()?.take(500)?.takeIf { it.isNotEmpty() }

            val updates = mapOf<String, Any>(
                "memberUids" to memberUids,
                "title" to cleanTitle,
                "merchant" to merchant.trim().take(80),
                "amountCents" to amountCents,
                "category" to category.name,
                "paidByMemberId" to paidByMemberId,
                "paymentSource" to paymentSource.name,
                "fundPaidCents" to resolvedFundPaid,
                "splitScope" to splitScope.name,
                "splitType" to splitType.name,
                "participantIds" to participantIds,
                "splits" to splits,
                "latitude" to (latitude ?: FieldValue.delete()),
                "longitude" to (longitude ?: FieldValue.delete()),
                "locationLabel" to (cleanLocation ?: FieldValue.delete()),
                "receiptSummary" to (cleanReceipt ?: FieldValue.delete()),
                "occurredAtMillis" to occurredAtMillis.coerceAtLeast(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            db.collection("groups").document(group.id)
                .collection("expenses").document(expenseId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGroupExpense(groupId: String, expenseId: String): Result<Unit> {
        val path = "groups/$groupId/expenses/$expenseId"
        return try {
            requireUserId()
            db.collection("groups").document(groupId)
                .collection("expenses").document(expenseId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addGroupFundContribution(
        group: ExpenseGroup,
        memberId: String,
        amountCents: Long,
        contributedAtMillis: Long,
        note: String?
    ): Result<Unit> {
        var path = "groups/${group.id}/fund_contributions"
        return try {
            val uid = requireUserId()
            require(memberId.isNotBlank()) { "Select who paid into the fund." }
            require(amountCents > 0L) { "Fund amount must be greater than zero." }

            val docRef = db.collection("groups").document(group.id)
                .collection("fund_contributions").document()
            path = docRef.path

            val memberUids = if (group.memberUids.contains(uid)) {
                group.memberUids
            } else {
                group.memberUids + uid
            }

            val payload = mapOf(
                "groupId" to group.id,
                "memberUids" to memberUids,
                "createdBy" to uid,
                "memberId" to memberId,
                "amountCents" to amountCents,
                "note" to note?.trim()?.take(120)?.takeIf { it.isNotEmpty() },
                "contributedAtMillis" to contributedAtMillis.coerceAtLeast(1L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateGroupFundContribution(
        group: ExpenseGroup,
        contributionId: String,
        memberId: String,
        amountCents: Long,
        contributedAtMillis: Long,
        note: String?
    ): Result<Unit> {
        val path = "groups/${group.id}/fund_contributions/$contributionId"
        return try {
            val uid = requireUserId()
            require(contributionId.isNotBlank()) { "Contribution ID required." }
            require(memberId.isNotBlank()) { "Select who paid into the fund." }
            require(amountCents > 0L) { "Fund amount must be greater than zero." }

            val memberUids = if (group.memberUids.contains(uid)) {
                group.memberUids
            } else {
                group.memberUids + uid
            }
            val cleanNote = note?.trim()?.take(120)?.takeIf { it.isNotEmpty() }

            val updates = mapOf<String, Any>(
                "memberUids" to memberUids,
                "memberId" to memberId,
                "amountCents" to amountCents,
                "note" to (cleanNote ?: FieldValue.delete()),
                "contributedAtMillis" to contributedAtMillis.coerceAtLeast(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            db.collection("groups").document(group.id)
                .collection("fund_contributions").document(contributionId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGroupFundContribution(groupId: String, contributionId: String): Result<Unit> {
        val path = "groups/$groupId/fund_contributions/$contributionId"
        return try {
            requireUserId()
            require(contributionId.isNotBlank()) { "Contribution ID required." }
            db.collection("groups").document(groupId)
                .collection("fund_contributions").document(contributionId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun recordSettlement(
        group: ExpenseGroup,
        fromMemberId: String,
        toMemberId: String,
        amountCents: Long,
        note: String?
    ): Result<Unit> {
        var path = "groups/${group.id}/settlements"
        return try {
            val uid = requireUserId()
            require(fromMemberId != toMemberId) { "Payer and recipient must differ." }
            require(amountCents > 0L) { "Settlement amount must be positive." }

            val docRef = db.collection("groups").document(group.id)
                .collection("settlements").document()
            path = docRef.path

            val memberUids = if (group.memberUids.contains(uid)) {
                group.memberUids
            } else {
                group.memberUids + uid
            }

            val payload = mapOf(
                "groupId" to group.id,
                "memberUids" to memberUids,
                "createdBy" to uid,
                "fromMemberId" to fromMemberId,
                "toMemberId" to toMemberId,
                "amountCents" to amountCents,
                "note" to note?.trim()?.take(120)?.takeIf { it.isNotEmpty() },
                "settledAtMillis" to System.currentTimeMillis(),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private fun generateInviteCode(): String =
        (1..6).map { INVITE_CHARS.random() }.joinToString("")

    private fun logStreamErrorIfAuthenticated(
        error: Throwable,
        operationType: OperationType,
        path: String,
        uid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    private fun mapPersonalExpense(doc: DocumentSnapshot): PersonalExpense? {
        val data = doc.data ?: return null
        return PersonalExpense(
            id = doc.id,
            userId = data["userId"] as? String ?: "",
            title = data["title"] as? String ?: "",
            merchant = data["merchant"] as? String ?: "",
            amountCents = (data["amountCents"] as? Number)?.toLong() ?: 0L,
            category = data["category"] as? String ?: ExpenseCategory.OTHER.name,
            occurredAtMillis = (data["occurredAtMillis"] as? Number)?.toLong()
                ?: System.currentTimeMillis(),
            notes = data["notes"] as? String,
            receiptSummary = data["receiptSummary"] as? String,
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    private fun mapExpenseGroup(doc: DocumentSnapshot): ExpenseGroup? {
        val data = doc.data ?: return null
        val rawMembers = data["members"] as? List<*> ?: emptyList<Any>()
        val members = rawMembers.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            GroupMember(
                id = map["id"] as? String ?: "",
                name = map["name"] as? String ?: "",
                linkedUid = map["linkedUid"] as? String ?: ""
            )
        }
            .filter { it.id.isNotEmpty() && it.name.isNotEmpty() }
            .groupBy { it.id }
            .values
            .map { entries -> entries.firstOrNull { it.linkedUid.isNotBlank() } ?: entries.first() }

        val memberUids = (data["memberUids"] as? List<*>)
            ?.mapNotNull { it as? String }
            ?: emptyList()

        return ExpenseGroup(
            id = doc.id,
            name = data["name"] as? String ?: "",
            currency = data["currency"] as? String ?: "USD",
            tripMode = data["tripMode"] as? Boolean ?: false,
            inviteCode = data["inviteCode"] as? String ?: "",
            createdBy = data["createdBy"] as? String ?: "",
            memberUids = memberUids,
            members = members,
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    private fun mapGroupExpense(doc: DocumentSnapshot): GroupExpense? {
        val data = doc.data ?: return null
        val rawSplits = data["splits"] as? Map<*, *> ?: emptyMap<Any, Any>()
        val splits = rawSplits.entries.mapNotNull { (k, v) ->
            val key = k as? String ?: return@mapNotNull null
            val value = (v as? Number)?.toLong() ?: return@mapNotNull null
            key to value
        }.toMap()

        val participantIds = (data["participantIds"] as? List<*>)
            ?.mapNotNull { it as? String }
            ?: splits.keys.toList()

        val memberUids = (data["memberUids"] as? List<*>)
            ?.mapNotNull { it as? String }
            ?: emptyList()

        val rawPaymentSource = data["paymentSource"] as? String
        val rawPaidBy = data["paidByMemberId"] as? String ?: ""
        val resolvedPaymentSource = rawPaymentSource
            ?: if (rawPaidBy == com.example.model.GROUP_FUND_PAYER_ID) {
                ExpensePaymentSource.FUND.name
            } else {
                ExpensePaymentSource.MEMBER.name
            }

        return GroupExpense(
            id = doc.id,
            groupId = data["groupId"] as? String ?: "",
            memberUids = memberUids,
            createdBy = data["createdBy"] as? String ?: "",
            title = data["title"] as? String ?: "",
            merchant = data["merchant"] as? String ?: "",
            amountCents = (data["amountCents"] as? Number)?.toLong() ?: 0L,
            category = data["category"] as? String ?: ExpenseCategory.OTHER.name,
            paidByMemberId = rawPaidBy,
            paymentSource = resolvedPaymentSource,
            fundPaidCents = (data["fundPaidCents"] as? Number)?.toLong(),
            splitScope = data["splitScope"] as? String ?: SplitScope.ALL.name,
            splitType = data["splitType"] as? String ?: SplitType.EQUAL.name,
            participantIds = participantIds,
            splits = splits,
            latitude = (data["latitude"] as? Number)?.toDouble(),
            longitude = (data["longitude"] as? Number)?.toDouble(),
            locationLabel = data["locationLabel"] as? String,
            receiptSummary = data["receiptSummary"] as? String,
            occurredAtMillis = (data["occurredAtMillis"] as? Number)?.toLong()
                ?: System.currentTimeMillis(),
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    private fun mapGroupFundContribution(doc: DocumentSnapshot): GroupFundContribution? {
        val data = doc.data ?: return null
        val memberUids = (data["memberUids"] as? List<*>)
            ?.mapNotNull { it as? String }
            ?: emptyList()

        return GroupFundContribution(
            id = doc.id,
            groupId = data["groupId"] as? String ?: "",
            memberUids = memberUids,
            createdBy = data["createdBy"] as? String ?: "",
            memberId = data["memberId"] as? String ?: "",
            amountCents = (data["amountCents"] as? Number)?.toLong() ?: 0L,
            note = data["note"] as? String,
            contributedAtMillis = (data["contributedAtMillis"] as? Number)?.toLong()
                ?: System.currentTimeMillis(),
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    private fun mapSettlementRecord(doc: DocumentSnapshot): SettlementRecord? {
        val data = doc.data ?: return null
        val memberUids = (data["memberUids"] as? List<*>)
            ?.mapNotNull { it as? String }
            ?: emptyList()

        return SettlementRecord(
            id = doc.id,
            groupId = data["groupId"] as? String ?: "",
            memberUids = memberUids,
            createdBy = data["createdBy"] as? String ?: "",
            fromMemberId = data["fromMemberId"] as? String ?: "",
            toMemberId = data["toMemberId"] as? String ?: "",
            amountCents = (data["amountCents"] as? Number)?.toLong() ?: 0L,
            note = data["note"] as? String,
            settledAtMillis = (data["settledAtMillis"] as? Number)?.toLong()
                ?: System.currentTimeMillis(),
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }
}
