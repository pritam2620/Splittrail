package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

enum class ExpenseCategory(val label: String, val colorHex: Long) {
    FOOD("Dining", 0xFF0F6B52),
    TRANSPORT("Transit", 0xFF2D7FF9),
    LODGING("Lodging", 0xFF7B61FF),
    GROCERIES("Groceries", 0xFF27AE60),
    SHOPPING("Shopping", 0xFFE67E22),
    UTILITIES("Bills", 0xFF00838F),
    ENTERTAINMENT("Fun", 0xFFD94F70),
    OTHER("Other", 0xFF607D8B);

    companion object {
        fun fromRaw(raw: String?): ExpenseCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OTHER
    }
}

enum class SplitScope(val label: String) {
    ALL("All Members"),
    SELECTED("Selected Members");

    companion object {
        fun fromRaw(raw: String?): SplitScope =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ALL
    }
}

enum class SplitType(val label: String) {
    EQUAL("Equal"),
    EXACT("Exact"),
    PERCENT("Percent");

    companion object {
        fun fromRaw(raw: String?): SplitType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EQUAL
    }
}

const val GROUP_FUND_PAYER_ID = "GROUP_FUND"

enum class ExpensePaymentSource(val label: String) {
    MEMBER("Member Paid"),
    FUND("Group Fund"),
    FUND_PLUS_MEMBER("Fund + Member");

    companion object {
        fun fromRaw(raw: String?): ExpensePaymentSource? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val defaultCurrency: String = "USD",
    val monthlyBudgetCents: Long = 150000L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PersonalExpense(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val merchant: String = "",
    val amountCents: Long = 0L,
    val category: String = ExpenseCategory.OTHER.name,
    val occurredAtMillis: Long = System.currentTimeMillis(),
    val notes: String? = null,
    val receiptSummary: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): ExpenseCategory = ExpenseCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class GroupMember(
    val id: String = "",
    val name: String = "",
    val linkedUid: String = ""
)

@Keep
@IgnoreExtraProperties
data class ExpenseGroup(
    @DocumentId val id: String = "",
    val name: String = "",
    val currency: String = "USD",
    val tripMode: Boolean = false,
    val inviteCode: String = "",
    val createdBy: String = "",
    val memberUids: List<String> = emptyList(),
    val members: List<GroupMember> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupExpense(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val memberUids: List<String> = emptyList(),
    val createdBy: String = "",
    val title: String = "",
    val merchant: String = "",
    val amountCents: Long = 0L,
    val category: String = ExpenseCategory.OTHER.name,
    val paidByMemberId: String = "",
    val paymentSource: String = ExpensePaymentSource.MEMBER.name,
    val fundPaidCents: Long? = null,
    val splitScope: String = SplitScope.ALL.name,
    val splitType: String = SplitType.EQUAL.name,
    val participantIds: List<String> = emptyList(),
    val splits: Map<String, Long> = emptyMap(),
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationLabel: String? = null,
    val receiptSummary: String? = null,
    val occurredAtMillis: Long = System.currentTimeMillis(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): ExpenseCategory = ExpenseCategory.fromRaw(category)
    fun splitScopeEnum(): SplitScope = SplitScope.fromRaw(splitScope)
    fun splitTypeEnum(): SplitType = SplitType.fromRaw(splitType)

    fun paymentSourceEnum(): ExpensePaymentSource {
        ExpensePaymentSource.fromRaw(paymentSource)?.let { explicit ->
            if (explicit == ExpensePaymentSource.MEMBER && paidByMemberId == GROUP_FUND_PAYER_ID) {
                return ExpensePaymentSource.FUND
            }
            return explicit
        }
        return if (paidByMemberId == GROUP_FUND_PAYER_ID) {
            ExpensePaymentSource.FUND
        } else {
            ExpensePaymentSource.MEMBER
        }
    }

    fun resolvedFundPaidCents(): Long {
        val clampedTotal = amountCents.coerceAtLeast(0L)
        val explicit = fundPaidCents
        if (explicit != null) {
            return explicit.coerceIn(0L, clampedTotal)
        }
        return if (paymentSourceEnum() == ExpensePaymentSource.FUND) clampedTotal else 0L
    }

    fun resolvedMemberPaidCents(): Long =
        (amountCents.coerceAtLeast(0L) - resolvedFundPaidCents()).coerceAtLeast(0L)
}

@Keep
@IgnoreExtraProperties
data class GroupFundContribution(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val memberUids: List<String> = emptyList(),
    val createdBy: String = "",
    val memberId: String = "",
    val amountCents: Long = 0L,
    val note: String? = null,
    val contributedAtMillis: Long = System.currentTimeMillis(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SettlementRecord(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val memberUids: List<String> = emptyList(),
    val createdBy: String = "",
    val fromMemberId: String = "",
    val toMemberId: String = "",
    val amountCents: Long = 0L,
    val note: String? = null,
    val settledAtMillis: Long = System.currentTimeMillis(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupInvite(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val groupName: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

fun formatCurrency(cents: Long, currencyCode: String = "USD"): String {
    val formatter = NumberFormat.getCurrencyInstance(Locale.getDefault())
    try {
        formatter.currency = Currency.getInstance(currencyCode.uppercase(Locale.ROOT))
    } catch (_: Exception) {
        formatter.currency = Currency.getInstance("USD")
    }
    val sign = if (cents < 0) "-" else ""
    return "$sign${formatter.format(abs(cents) / 100.0)}"
}

fun parseAmountToCents(input: String): Long? {
    val cleaned = input.trim().replace(",", "")
    val value = cleaned.toDoubleOrNull() ?: return null
    if (value <= 0.0) return null
    return (value * 100.0).roundToLong()
}
