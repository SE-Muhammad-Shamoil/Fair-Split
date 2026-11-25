package com.shamoil.hamarakhata.data

/**
 * Money is always stored as paisa (Long). Rs 1 = 100.
 * Firestore documents are mapped by hand (see Mapping.kt) so nothing depends on reflection.
 */

data class UserProfile(
    val uid: String,
    val name: String,
    val email: String,
    val flatId: String?,
)

data class Flat(
    val id: String,
    val name: String,
    val adminId: String,
    val inviteCode: String,
    val memberIds: List<String>,
    val excuseApprovals: Int = 2,
    val minExcuseDays: Int = 5,
    val soloCredit: Int = 1,
)

data class Member(
    val uid: String,
    val name: String,
    val email: String,
    val colorIndex: Int,
    val role: String, // ADMIN | MEMBER
    val joinedAt: Long,
) {
    val initials: String
        get() = name.split(" ").filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
}

data class ExpenseGroup(
    val id: String,
    val name: String,
    val icon: String,
    val memberIds: List<String>,
    val allMembers: Boolean,
    val buyoutEnabled: Boolean,
    val fundHolderId: String?,
    val archived: Boolean,
    val createdAt: Long,
) {
    fun members(flat: Flat): List<String> = if (allMembers) flat.memberIds else memberIds
}

/** A 1-on-1 ledger between two members. key = sorted uids joined by "_". */
data class PairLedger(val key: String, val memberIds: List<String>) {
    fun other(me: String) = memberIds.firstOrNull { it != me } ?: me

    companion object {
        fun keyOf(a: String, b: String) = listOf(a, b).sorted().joinToString("_")
    }
}

/** Where a set of expenses and settlements lives. */
sealed class LedgerRef {
    abstract val routeType: String
    abstract val routeId: String

    data class Group(val flatId: String, val groupId: String) : LedgerRef() {
        override val routeType = "group"
        override val routeId = groupId
    }

    data class Pair(val flatId: String, val pairKey: String) : LedgerRef() {
        override val routeType = "pair"
        override val routeId = pairKey
    }

    data class Personal(val uid: String) : LedgerRef() {
        override val routeType = "personal"
        override val routeId = uid
    }

    val basePath: String
        get() = when (this) {
            is Group -> "flats/$flatId/groups/$groupId"
            is Pair -> "flats/$flatId/pairs/$pairKey"
            is Personal -> "users/$uid"
        }
    val expensesPath: String
        get() = if (this is Personal) "$basePath/personal" else "$basePath/expenses"
    val settlementsPath: String get() = "$basePath/settlements"
}

object ExpenseKind {
    const val EXPENSE = "EXPENSE"
    const val DUTY_COVER = "DUTY_COVER"
}

data class Expense(
    val id: String,
    val title: String,
    val amount: Long,
    val category: String,
    val date: Long,
    val note: String,
    val payers: Map<String, Long>,
    val shares: Map<String, Long>,
    val splitType: String,
    val attachments: List<String>,
    val createdBy: String,
    val createdAt: Long,
    val kind: String = ExpenseKind.EXPENSE,
)

object SettlementStatus {
    const val PENDING = "PENDING"
    const val CONFIRMED = "CONFIRMED"
}

data class Settlement(
    val id: String,
    val from: String,
    val to: String,
    val amount: Long,
    val method: String,
    val status: String,
    val note: String,
    val attachments: List<String>,
    val createdAt: Long,
)

object SlotResponse {
    const val PENDING = "PENDING"
    const val ACCEPTED = "ACCEPTED"
}

/** One of the two places in a water duty. */
data class Slot(
    val assignee: String,
    val response: String = SlotResponse.PENDING,
    /** Set when the assignee has a buy-out advance: the slot is offered as paid cover. */
    val advanceId: String? = null,
    /** Who took the paid cover, if anyone. */
    val coverBy: String? = null,
)

object RequestStatus {
    const val OPEN = "OPEN"
    const val DONE = "DONE"
    const val CANCELLED = "CANCELLED"
}

data class WaterRequest(
    val id: String,
    val requestedBy: String,
    val createdAt: Long,
    val status: String,
    val slots: List<Slot>,
    val declined: List<String>,
    val doers: List<String>,
    val credits: List<String>,
    val completedAt: Long,
    val completedBy: String?,
    val note: String,
    val attachments: List<String>,
)

data class Away(val id: String, val uid: String, val from: Long, val to: Long)

object ExcuseStatus {
    const val PENDING = "PENDING"
    const val APPROVED = "APPROVED"
    const val REJECTED = "REJECTED"
}

data class Excuse(
    val id: String,
    val uid: String,
    val from: Long,
    val to: Long,
    val reason: String,
    val status: String,
    val approvals: List<String>,
    val rejections: List<String>,
    val attachments: List<String>,
    val createdAt: Long,
)

/** A duty buy-out paid in advance. Unused slots carry forward forever. */
data class Advance(
    val id: String,
    val groupId: String,
    val buyerId: String,
    val holderId: String,
    val amount: Long,
    val slots: Int,
    val used: Int,
    val createdAt: Long,
) {
    val remaining: Int get() = (slots - used).coerceAtLeast(0)
    val perSlot: Long get() = if (slots == 0) 0 else amount / slots
}

object MediaKind {
    const val PHOTO = "PHOTO"
    const val VOICE = "VOICE"
}

/** What Firestore knows about a photo or voice note. The file itself stays on phones. */
data class MediaMeta(
    val id: String,
    val kind: String,
    val sha256: String,
    val size: Long,
    val ownerId: String,
    val audience: List<String>,
    val holders: List<String>,
    val thumb: String,
    val durationMs: Long,
    val createdAt: Long,
)

data class Activity(val id: String, val uid: String, val text: String, val at: Long)

val CATEGORIES = listOf(
    "Rent", "Electricity", "Gas", "Internet", "Groceries", "Food",
    "Water", "Maintenance", "Household", "Other",
)

val GROUP_ICONS = listOf("home", "kitchen", "trip", "food", "party", "bolt", "cart", "star")
