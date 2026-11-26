package com.shamoil.fairsplit.data

import com.google.firebase.firestore.DocumentSnapshot

private fun DocumentSnapshot.str(k: String) = getString(k) ?: ""
private fun DocumentSnapshot.long(k: String) = (get(k) as? Number)?.toLong() ?: 0L
private fun DocumentSnapshot.int(k: String, d: Int = 0) = (get(k) as? Number)?.toInt() ?: d
private fun DocumentSnapshot.bool(k: String) = getBoolean(k) ?: false

@Suppress("UNCHECKED_CAST")
private fun DocumentSnapshot.strList(k: String): List<String> = (get(k) as? List<*>)?.filterIsInstance<String>() ?: emptyList()

@Suppress("UNCHECKED_CAST")
private fun DocumentSnapshot.longMap(k: String): Map<String, Long> =
    (get(k) as? Map<String, Any?>)?.mapNotNull { (key, v) -> (v as? Number)?.let { key to it.toLong() } }?.toMap()
        ?: emptyMap()

fun DocumentSnapshot.toUser() = UserProfile(id, str("name"), str("email"), getString("flatId"), long("plannedIncome"))

fun DocumentSnapshot.toFlat() = Flat(
    id = id,
    name = str("name"),
    adminId = str("adminId"),
    inviteCode = str("inviteCode"),
    memberIds = strList("memberIds"),
    excuseApprovals = int("excuseApprovals", 2),
    minExcuseDays = int("minExcuseDays", 5),
    soloCredit = int("soloCredit", 1),
    currency = str("currency").ifEmpty { "PKR" },
)

fun DocumentSnapshot.toMember() = Member(id, str("name"), str("email"), int("colorIndex"), str("role"), long("joinedAt"), str("photo"))

fun DocumentSnapshot.toGroup() = ExpenseGroup(
    id = id,
    name = str("name"),
    icon = str("icon").ifEmpty { "home" },
    memberIds = strList("memberIds"),
    allMembers = bool("allMembers"),
    buyoutEnabled = bool("buyoutEnabled"),
    fundHolderId = getString("fundHolderId"),
    archived = bool("archived"),
    createdAt = long("createdAt"),
    simplifyDebts = getBoolean("simplifyDebts") ?: true,
    guests = (get("guests") as? Map<*, *>)?.mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }?.toMap() ?: emptyMap(),
)

fun DocumentSnapshot.toPair() = PairLedger(id, strList("memberIds"))

fun DocumentSnapshot.toExpense() = Expense(
    id = id,
    title = str("title"),
    amount = long("amount"),
    category = str("category"),
    date = long("date"),
    note = str("note"),
    payers = longMap("payers"),
    shares = longMap("shares"),
    splitType = str("splitType"),
    attachments = strList("attachments"),
    createdBy = str("createdBy"),
    createdAt = long("createdAt"),
    kind = str("kind").ifEmpty { ExpenseKind.EXPENSE },
    entryType = str("entryType").ifEmpty { EntryType.EXPENSE },
    account = str("account"),
    advanceId = str("advanceId"),
    updatedBy = str("updatedBy"),
    updatedAt = long("updatedAt"),
)

fun Expense.toMap(): Map<String, Any> = baseMap() +
    (if (advanceId.isNotEmpty()) mapOf("advanceId" to advanceId) else emptyMap()) +
    (if (updatedBy.isNotEmpty()) mapOf("updatedBy" to updatedBy, "updatedAt" to updatedAt) else emptyMap())

private fun Expense.baseMap() = mapOf<String, Any>(
    "title" to title, "amount" to amount, "category" to category, "date" to date, "note" to note,
    "payers" to payers, "shares" to shares, "splitType" to splitType, "attachments" to attachments,
    "createdBy" to createdBy, "createdAt" to createdAt, "kind" to kind,
    "entryType" to entryType, "account" to account,
    "people" to (payers.keys + shares.keys).distinct(),
)

fun DocumentSnapshot.toSettlement() = Settlement(
    id, str("from"), str("to"), long("amount"), str("method"), str("status"), str("note"),
    strList("attachments"), long("createdAt"), str("createdBy"), str("updatedBy"), long("updatedAt"),
)

fun Settlement.toMap() = mapOf(
    "from" to from, "to" to to, "amount" to amount, "method" to method, "status" to status,
    "note" to note, "attachments" to attachments, "createdAt" to createdAt, "createdBy" to createdBy,
) + (if (updatedBy.isNotEmpty()) mapOf("updatedBy" to updatedBy, "updatedAt" to updatedAt) else emptyMap())

fun DocumentSnapshot.toDutyType() = DutyType(
    id = id,
    name = str("name"),
    icon = str("icon").ifEmpty { "star" },
    perTurn = int("perTurn", 1).coerceIn(1, 4),
    active = getBoolean("active") ?: true,
    createdAt = long("createdAt"),
)

fun DocumentSnapshot.toDutyLog() = DutyLog(
    id = id,
    typeId = str("typeId"),
    expected = strList("expected"),
    doers = strList("doers"),
    credits = strList("credits"),
    at = long("at"),
    by = str("by"),
    note = str("note"),
    attachments = strList("attachments"),
)

fun DocumentSnapshot.toAway() = Away(id, str("uid"), long("from"), long("to"))

fun DocumentSnapshot.toExcuse() = Excuse(
    id, str("uid"), long("from"), long("to"), str("reason"), str("status"),
    strList("approvals"), strList("rejections"), strList("attachments"), long("createdAt"),
)

fun DocumentSnapshot.toAdvance() = Advance(
    id, str("groupId"), str("buyerId"), str("holderId"), long("amount"), int("slots"), int("used"), long("createdAt"),
)

fun DocumentSnapshot.toMedia() = MediaMeta(
    id, str("kind"), str("sha256"), long("size"), str("ownerId"), strList("audience"), strList("holders"),
    str("thumb"), long("durationMs"), long("createdAt"),
)

fun DocumentSnapshot.toActivity() = Activity(id, str("uid"), str("text"), long("at"), strList("people"))

fun DocumentSnapshot.toCategory() = Category(id, str("name"), str("icon").ifEmpty { "other" }, int("colorIndex"), str("kind").ifEmpty { EntryType.EXPENSE })

fun DocumentSnapshot.toBudget() = Budget(id, long("limit"))

fun DocumentSnapshot.toGoal() = Goal(id, str("name"), str("icon").ifEmpty { "star" }, long("target"), long("saved"), long("createdAt"))

fun DocumentSnapshot.toAccount() = Account(id, str("name"), str("icon").ifEmpty { "cash" }, long("opening"), long("createdAt"))

fun DocumentSnapshot.toTotals() = Totals(net = longMap("net"), accounts = longMap("accounts"), v = int("v"))

fun DocumentSnapshot.toContact() = Contact(id, str("name"), int("colorIndex"), long("createdAt"))
