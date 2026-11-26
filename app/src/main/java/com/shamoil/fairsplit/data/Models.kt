package com.shamoil.fairsplit.data

/**
 * Money is always stored as paisa (Long). Rs 1 = 100.
 * Firestore documents are mapped by hand (see Mapping.kt) so nothing depends on reflection.
 */

data class UserProfile(
    val uid: String,
    val name: String,
    val email: String,
    val flatId: String?,
    /** Monthly income the budget split is planned against (paisa). */
    val plannedIncome: Long = 0,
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
    /** Currency code for everything in this home, e.g. "PKR". */
    val currency: String = "PKR",
)

data class Member(
    val uid: String,
    val name: String,
    val email: String,
    val colorIndex: Int,
    val role: String, // ADMIN | MEMBER
    val joinedAt: Long,
    /** Profile picture: a small sanitized WebP, base64. Empty = show initials. */
    val photo: String = "",
    /** A virtual person: someone who isn't on FairSplit (a group guest or a private contact). */
    val virtual: Boolean = false,
) {
    /** The name as shown in sentences: virtual people always carry "(virtual)". */
    val displayName: String get() = if (virtual) "$name (virtual)" else name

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
    /** Splitwise-style: show the fewest payments instead of every pairwise debt. */
    val simplifyDebts: Boolean = true,
    /** People in this group who aren't on FairSplit: guest id to name. Everyone in the group sees them. */
    val guests: Map<String, String> = emptyMap(),
) {
    /** Current people in this group. Anyone who left the home is dropped, so they're never billed. */
    fun members(flat: Flat): List<String> = if (allMembers) flat.memberIds else memberIds.filter { it in flat.memberIds }

    /** Members plus guests (as guest keys): everyone an expense here can be split with. */
    fun everyone(flat: Flat): List<String> = members(flat) + guests.keys.sorted().map { Guest.keyOf(it) }
}

/** Ids for group guests inside payers and shares, so they never clash with user ids. */
object Guest {
    const val PREFIX = "g_"
    const val MAX = 30
    fun keyOf(id: String) = PREFIX + id
    fun isKey(id: String?) = id?.startsWith(PREFIX) == true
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

    /** A 1-on-1 ledger with someone outside the app (a contact). Private to [uid]. */
    data class WithContact(val uid: String, val contactId: String) : LedgerRef() {
        override val routeType = "contact"
        override val routeId = contactId
        /** The id the contact has inside this ledger's payers and shares. */
        val key: String get() = Contact.keyOf(contactId)
    }

    /** Shared with other app users (so it's notified and logged in the home's feed). */
    val isShared: Boolean get() = this is Group || this is Pair

    val basePath: String
        get() = when (this) {
            is Group -> "flats/$flatId/groups/$groupId"
            is Pair -> "flats/$flatId/pairs/$pairKey"
            is Personal -> "users/$uid"
            is WithContact -> "users/$uid/contacts/$contactId"
        }
    val expensesPath: String
        get() = if (this is Personal) "$basePath/personal" else "$basePath/expenses"
    val settlementsPath: String get() = "$basePath/settlements"
}

/**
 * Running totals for one ledger, kept in `{ledger}/meta/totals` and bumped in the same batch as
 * every expense or payment change. Balances come from here, so screens only need to load recent
 * history. [v] marks totals that were built from the full history at least once.
 */
data class Totals(
    val net: Map<String, Long> = emptyMap(),
    val accounts: Map<String, Long> = emptyMap(),
    val v: Int = 0,
) {
    val built: Boolean get() = v >= VERSION
    companion object { const val VERSION = 2 }
}

/**
 * Someone you keep a 1-on-1 ledger with who isn't on FairSplit (or isn't in your home).
 * Contacts are private: only you see them and their ledger.
 */
data class Contact(val id: String, val name: String, val colorIndex: Int, val createdAt: Long) {
    val key: String get() = keyOf(id)
    companion object {
        const val PREFIX = "c_"
        fun keyOf(id: String) = PREFIX + id
        fun isKey(id: String?) = id?.startsWith(PREFIX) == true
    }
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
    /** Personal ledger only: EXPENSE or INCOME. */
    val entryType: String = EntryType.EXPENSE,
    /** Personal ledger only: which account the money moved through. */
    val account: String = "",
    /** Duty covers only: the advance this payment came from (checked by the security rules). */
    val advanceId: String = "",
    /** Who last edited it, and when (anyone in the ledger can edit; others are notified). */
    val updatedBy: String = "",
    val updatedAt: Long = 0,
)

object EntryType {
    const val EXPENSE = "EXPENSE"
    const val INCOME = "INCOME"
}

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
    /** Who recorded it (anyone in the ledger can record a payment between any two people). */
    val createdBy: String = "",
    /** Who last edited it, and when; shown as an "Edited" tag. Empty if never edited. */
    val updatedBy: String = "",
    val updatedAt: Long = 0,
) {
    val edited: Boolean get() = updatedBy.isNotEmpty()
}

/** One place in a duty turn, used to work out paid cover from a buy-out advance. */
data class Slot(
    val assignee: String,
    /** Set when the assignee has a buy-out advance: someone else may cover them for pay. */
    val advanceId: String? = null,
    /** Who covered the slot for pay, if anyone. */
    val coverBy: String? = null,
)

/** A kind of duty the home shares, e.g. "Water", "Trash", "Dishes". Each has its own rotation. */
data class DutyType(
    val id: String,
    val name: String,
    val icon: String,
    /** How many people do it each time. */
    val perTurn: Int,
    val active: Boolean,
    val createdAt: Long,
)

/** A duty that was done: who was supposed to, who actually did it, and who got credit. */
data class DutyLog(
    val id: String,
    val typeId: String,
    val expected: List<String>,
    val doers: List<String>,
    val credits: List<String>,
    val at: Long,
    val by: String,
    val note: String,
    val attachments: List<String>,
)

val DUTY_ICONS = listOf("water", "trash", "dishes", "clean", "cart", "cook", "laundry", "plant", "star")

/** Suggestions shown when a home has no duties yet. */
val DUTY_TEMPLATES = listOf("Water" to "water", "Trash" to "trash", "Dishes" to "dishes", "Cleaning" to "clean", "Groceries run" to "cart")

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

data class Activity(val id: String, val uid: String, val text: String, val at: Long, val people: List<String> = emptyList())

/** A spending or income category. Built-ins have id "" and can't be edited. */
data class Category(
    val id: String,
    val name: String,
    val icon: String,
    val colorIndex: Int,
    val kind: String = EntryType.EXPENSE,
)

val DEFAULT_CATEGORIES = listOf(
    Category("", "Rent", "home", 4), Category("", "Electricity", "bolt", 3), Category("", "Gas", "fire", 2),
    Category("", "Internet", "wifi", 4), Category("", "Groceries", "cart", 1), Category("", "Food", "food", 2),
    Category("", "Water", "water", 4), Category("", "Maintenance", "build", 0), Category("", "Household", "chair", 5),
    Category("", "Transport", "car", 0), Category("", "Health", "health", 5), Category("", "Shopping", "shirt", 3),
    Category("", "Fun", "fun", 0), Category("", "Other", "other", 0),
)

val DEFAULT_INCOME_CATEGORIES = listOf(
    Category("", "Salary", "salary", 1, EntryType.INCOME), Category("", "Freelance", "laptop", 4, EntryType.INCOME),
    Category("", "Gift", "gift", 5, EntryType.INCOME), Category("", "Investment", "invest", 3, EntryType.INCOME),
    Category("", "Other income", "other", 0, EntryType.INCOME),
)

/** Names only, kept for older screens and the shared ledgers. */
val CATEGORIES = DEFAULT_CATEGORIES.map { it.name }

val CATEGORY_ICONS = listOf(
    "home", "bolt", "fire", "wifi", "cart", "food", "water", "build", "chair", "car", "health",
    "shirt", "fun", "gift", "travel", "phone", "edu", "pet", "salary", "laptop", "invest", "other",
)

/** A monthly spending limit for one personal category. */
data class Budget(val category: String, val limit: Long)

/** Something you're saving towards. */
data class Goal(val id: String, val name: String, val icon: String, val target: Long, val saved: Long, val createdAt: Long)

/** Where personal money sits: cash, a bank, a wallet. */
data class Account(val id: String, val name: String, val icon: String, val opening: Long, val createdAt: Long)

val DEFAULT_ACCOUNTS = listOf("Cash" to "cash", "Bank" to "bank", "Mobile wallet" to "phone")

/** Currencies a home can use: code to symbol. */
val CURRENCIES = listOf(
    "PKR" to "Rs", "INR" to "₹", "USD" to "$", "EUR" to "€", "GBP" to "£", "AED" to "AED",
    "SAR" to "SAR", "BDT" to "৳", "CAD" to "CA$", "AUD" to "A$", "TRY" to "₺", "MYR" to "RM",
)

val GROUP_ICONS = listOf("home", "kitchen", "trip", "food", "party", "bolt", "cart", "star")
