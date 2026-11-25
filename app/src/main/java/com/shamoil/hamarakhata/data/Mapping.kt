package com.shamoil.hamarakhata.data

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

fun DocumentSnapshot.toUser() = UserProfile(id, str("name"), str("email"), getString("flatId"))

fun DocumentSnapshot.toFlat() = Flat(
    id = id,
    name = str("name"),
    adminId = str("adminId"),
    inviteCode = str("inviteCode"),
    memberIds = strList("memberIds"),
    excuseApprovals = int("excuseApprovals", 2),
    minExcuseDays = int("minExcuseDays", 5),
    soloCredit = int("soloCredit", 1),
)

fun DocumentSnapshot.toMember() = Member(id, str("name"), str("email"), int("colorIndex"), str("role"), long("joinedAt"))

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
)

fun Expense.toMap() = mapOf(
    "title" to title, "amount" to amount, "category" to category, "date" to date, "note" to note,
    "payers" to payers, "shares" to shares, "splitType" to splitType, "attachments" to attachments,
    "createdBy" to createdBy, "createdAt" to createdAt, "kind" to kind,
    "people" to (payers.keys + shares.keys).distinct(),
)

fun DocumentSnapshot.toSettlement() = Settlement(
    id, str("from"), str("to"), long("amount"), str("method"), str("status"), str("note"),
    strList("attachments"), long("createdAt"),
)

fun Settlement.toMap() = mapOf(
    "from" to from, "to" to to, "amount" to amount, "method" to method, "status" to status,
    "note" to note, "attachments" to attachments, "createdAt" to createdAt,
)

@Suppress("UNCHECKED_CAST")
fun DocumentSnapshot.toWater(): WaterRequest {
    val slots = (get("slots") as? List<Map<String, Any?>>).orEmpty().map {
        Slot(
            assignee = it["assignee"] as? String ?: "",
            response = it["response"] as? String ?: SlotResponse.PENDING,
            advanceId = it["advanceId"] as? String,
            coverBy = it["coverBy"] as? String,
        )
    }
    return WaterRequest(
        id = id,
        requestedBy = str("requestedBy"),
        createdAt = long("createdAt"),
        status = str("status"),
        slots = slots,
        declined = strList("declined"),
        doers = strList("doers"),
        credits = strList("credits"),
        completedAt = long("completedAt"),
        completedBy = getString("completedBy"),
        note = str("note"),
        attachments = strList("attachments"),
    )
}

fun Slot.toMap() = mapOf("assignee" to assignee, "response" to response, "advanceId" to advanceId, "coverBy" to coverBy)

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

fun DocumentSnapshot.toActivity() = Activity(id, str("uid"), str("text"), long("at"))
