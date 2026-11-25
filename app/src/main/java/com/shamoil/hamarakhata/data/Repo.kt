package com.shamoil.hamarakhata.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.shamoil.hamarakhata.domain.CoverPayment
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.security.SecureRandom

/** All cloud reads and writes. Firestore keeps an offline cache, so writes work without internet. */
class Repo(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    private fun now() = System.currentTimeMillis()

    /**
     * Waits for a write to reach the server, but at most 3 seconds. Firestore has already applied
     * the write to the local cache, so when offline we carry on and it uploads later.
     */
    private suspend fun <T> Task<T>.done() {
        withTimeoutOrNull(3_000) { await() }
    }

    // ---------- generic listeners ----------

    private fun <T> docFlow(path: String, map: (DocumentSnapshot) -> T): Flow<T?> = callbackFlow {
        val reg = db.document(path).addSnapshotListener { snap, err ->
            if (err != null) { trySend(null); return@addSnapshotListener }
            trySend(if (snap != null && snap.exists()) map(snap) else null)
        }
        awaitClose { reg.remove() }
    }

    private fun <T> queryFlow(query: Query, map: (DocumentSnapshot) -> T): Flow<List<T>> = callbackFlow {
        val reg = query.addSnapshotListener { snap, err ->
            if (err != null) { trySend(emptyList()); return@addSnapshotListener }
            trySend(snap?.documents?.map(map) ?: emptyList())
        }
        awaitClose { reg.remove() }
    }

    private fun col(path: String) = db.collection(path)

    // ---------- user and flat ----------

    fun user(uid: String) = docFlow("users/$uid") { it.toUser() }

    suspend fun ensureUser(uid: String, name: String, email: String) {
        db.document("users/$uid").set(mapOf("name" to name, "email" to email), SetOptions.merge()).done()
    }

    fun flat(flatId: String) = docFlow("flats/$flatId") { it.toFlat() }
    fun members(flatId: String) = queryFlow(col("flats/$flatId/members")) { it.toMember() }

    suspend fun createFlat(uid: String, name: String, email: String, flatName: String): String {
        val flatRef = col("flats").document()
        val code = newInviteCode()
        val batch = db.batch()
        batch.set(
            flatRef, mapOf(
                "name" to flatName, "adminId" to uid, "inviteCode" to code, "memberIds" to listOf(uid),
                "excuseApprovals" to 2, "minExcuseDays" to 5, "soloCredit" to 1, "createdAt" to now(),
            )
        )
        batch.set(db.document("invites/$code"), mapOf("flatId" to flatRef.id))
        batch.set(
            db.document("flats/${flatRef.id}/members/$uid"),
            mapOf("name" to name, "email" to email, "colorIndex" to 0, "role" to "ADMIN", "joinedAt" to now())
        )
        batch.set(db.document("flats/${flatRef.id}/private/nearby"), mapOf("secret" to randomHex(32)))
        batch.set(
            col("flats/${flatRef.id}/groups").document(), mapOf(
                "name" to "Flat Main", "icon" to "home", "memberIds" to emptyList<String>(), "allMembers" to true,
                "buyoutEnabled" to false, "fundHolderId" to uid, "archived" to false, "createdAt" to now(),
            )
        )
        batch.set(db.document("users/$uid"), mapOf("flatId" to flatRef.id), SetOptions.merge())
        batch.commit().done()
        log(flatRef.id, uid, "created the flat")
        return flatRef.id
    }

    /** Join with an invite code. Returns an error message, or null on success. */
    suspend fun joinFlat(uid: String, name: String, email: String, code: String): String? {
        val c = code.trim().uppercase()
        val invite = db.document("invites/$c").get().await()
        val flatId = invite.getString("flatId") ?: return "That code doesn't match any flat"
        val count = try {
            db.document("flats/$flatId").get().await().toFlat().memberIds.size
        } catch (e: Exception) { 0 }
        val batch = db.batch()
        batch.update(
            db.document("flats/$flatId"),
            mapOf("memberIds" to FieldValue.arrayUnion(uid), "joinCode" to c)
        )
        batch.set(
            db.document("flats/$flatId/members/$uid"),
            mapOf("name" to name, "email" to email, "colorIndex" to (count % 6), "role" to "MEMBER", "joinedAt" to now(), "joinCode" to c)
        )
        batch.set(db.document("users/$uid"), mapOf("flatId" to flatId), SetOptions.merge())
        batch.commit().done()
        log(flatId, uid, "joined the flat")
        return null
    }

    suspend fun updateFlatSettings(flatId: String, values: Map<String, Any>) {
        db.document("flats/$flatId").update(values).done()
    }

    suspend fun renameMember(flatId: String, uid: String, name: String) {
        db.document("flats/$flatId/members/$uid").update("name", name).done()
        db.document("users/$uid").set(mapOf("name" to name), SetOptions.merge()).done()
    }

    suspend fun nearbySecret(flatId: String): String? =
        try { db.document("flats/$flatId/private/nearby").get().await().getString("secret") } catch (e: Exception) { null }

    // ---------- groups and ledgers ----------

    fun groups(flatId: String) = queryFlow(col("flats/$flatId/groups")) { it.toGroup() }

    suspend fun saveGroup(flatId: String, group: ExpenseGroup, uid: String): String {
        val ref = if (group.id.isEmpty()) col("flats/$flatId/groups").document() else col("flats/$flatId/groups").document(group.id)
        ref.set(
            mapOf(
                "name" to group.name, "icon" to group.icon, "memberIds" to group.memberIds,
                "allMembers" to group.allMembers, "buyoutEnabled" to group.buyoutEnabled,
                "fundHolderId" to group.fundHolderId, "archived" to group.archived,
                "createdAt" to (if (group.createdAt == 0L) now() else group.createdAt),
            )
        ).done()
        if (group.id.isEmpty()) log(flatId, uid, "created the group ${group.name}")
        return ref.id
    }

    fun pairs(flatId: String, uid: String) =
        queryFlow(col("flats/$flatId/pairs").whereArrayContains("memberIds", uid)) { it.toPair() }

    suspend fun ensurePair(flatId: String, a: String, b: String): String {
        val key = PairLedger.keyOf(a, b)
        db.document("flats/$flatId/pairs/$key").set(mapOf("memberIds" to listOf(a, b).sorted()), SetOptions.merge()).done()
        return key
    }

    fun expenses(ref: LedgerRef) = queryFlow(col(ref.expensesPath)) { it.toExpense() }
    fun settlements(ref: LedgerRef) = queryFlow(col(ref.settlementsPath)) { it.toSettlement() }

    fun newExpenseId(ref: LedgerRef): String = col(ref.expensesPath).document().id
    fun newId(): String = col("ids").document().id

    suspend fun saveExpense(ref: LedgerRef, e: Expense) {
        col(ref.expensesPath).document(e.id).set(e.toMap()).done()
    }

    suspend fun deleteExpense(ref: LedgerRef, id: String) {
        col(ref.expensesPath).document(id).delete().done()
    }

    suspend fun addSettlement(ref: LedgerRef, s: Settlement) {
        col(ref.settlementsPath).document(s.id.ifEmpty { col(ref.settlementsPath).document().id }).set(s.toMap()).done()
    }

    suspend fun confirmSettlement(ref: LedgerRef, id: String) {
        col(ref.settlementsPath).document(id).update("status", SettlementStatus.CONFIRMED).done()
    }

    suspend fun deleteSettlement(ref: LedgerRef, id: String) {
        col(ref.settlementsPath).document(id).delete().done()
    }

    // ---------- water duty ----------

    fun water(flatId: String) = queryFlow(col("flats/$flatId/water")) { it.toWater() }
    fun away(flatId: String) = queryFlow(col("flats/$flatId/away")) { it.toAway() }
    fun excuses(flatId: String) = queryFlow(col("flats/$flatId/excuses")) { it.toExcuse() }
    fun advances(flatId: String) = queryFlow(col("flats/$flatId/advances")) { it.toAdvance() }

    suspend fun createWaterRequest(flatId: String, uid: String, slots: List<Slot>, note: String) {
        col("flats/$flatId/water").document().set(
            mapOf(
                "requestedBy" to uid, "createdAt" to now(), "status" to RequestStatus.OPEN,
                "slots" to slots.map { it.toMap() }, "declined" to emptyList<String>(),
                "doers" to emptyList<String>(), "credits" to emptyList<String>(),
                "completedAt" to 0L, "note" to note, "attachments" to emptyList<String>(),
            )
        ).done()
        log(flatId, uid, "said water is needed")
    }

    suspend fun updateSlots(flatId: String, requestId: String, slots: List<Slot>, declined: List<String>? = null) {
        val m = mutableMapOf<String, Any>("slots" to slots.map { it.toMap() })
        if (declined != null) m["declined"] = declined
        db.document("flats/$flatId/water/$requestId").update(m).done()
    }

    suspend fun cancelWater(flatId: String, requestId: String, uid: String) {
        db.document("flats/$flatId/water/$requestId").update("status", RequestStatus.CANCELLED).done()
        log(flatId, uid, "cancelled a water request")
    }

    /**
     * Marks a duty done: stores who did it and who gets credit, uses up buy-out slots and posts
     * each paid cover as a ledger entry (the fund holder owes the person who covered).
     */
    suspend fun completeWater(
        flatId: String,
        request: WaterRequest,
        uid: String,
        doers: List<String>,
        credits: List<String>,
        payments: List<CoverPayment>,
        advances: List<Advance>,
        groups: List<ExpenseGroup>,
        attachments: List<String>,
    ) {
        val batch = db.batch()
        batch.update(
            db.document("flats/$flatId/water/${request.id}"), mapOf(
                "status" to RequestStatus.DONE, "doers" to doers, "credits" to credits,
                "completedAt" to now(), "completedBy" to uid, "attachments" to attachments,
            )
        )
        for (p in payments) {
            val adv = advances.firstOrNull { it.id == p.advanceId } ?: continue
            val group = groups.firstOrNull { it.id == adv.groupId } ?: continue
            batch.update(db.document("flats/$flatId/advances/${adv.id}"), "used", FieldValue.increment(1))
            val ref = LedgerRef.Group(flatId, group.id)
            val eRef = col(ref.expensesPath).document()
            val e = Expense(
                id = eRef.id, title = "Water duty cover", amount = adv.perSlot, category = "Water",
                date = now(), note = "Paid from the duty fund", payers = mapOf(p.coverId to adv.perSlot),
                shares = mapOf(adv.holderId to adv.perSlot), splitType = "EXACT", attachments = emptyList(),
                createdBy = uid, createdAt = now(), kind = ExpenseKind.DUTY_COVER,
            )
            batch.set(eRef, e.toMap())
        }
        batch.commit().done()
        log(flatId, uid, "marked a water duty done")
    }

    suspend fun setAway(flatId: String, uid: String, from: Long, to: Long) {
        col("flats/$flatId/away").document().set(mapOf("uid" to uid, "from" to from, "to" to to)).done()
        log(flatId, uid, "is away")
    }

    suspend fun deleteAway(flatId: String, id: String) {
        db.document("flats/$flatId/away/$id").delete().done()
    }

    suspend fun requestExcuse(flatId: String, uid: String, from: Long, to: Long, reason: String, attachments: List<String>) {
        col("flats/$flatId/excuses").document().set(
            mapOf(
                "uid" to uid, "from" to from, "to" to to, "reason" to reason, "status" to ExcuseStatus.PENDING,
                "approvals" to emptyList<String>(), "rejections" to emptyList<String>(),
                "attachments" to attachments, "createdAt" to now(),
            )
        ).done()
        log(flatId, uid, "asked to be excused")
    }

    /** Records a vote and settles the excuse once enough people agree or disagree. */
    suspend fun voteExcuse(flatId: String, excuse: Excuse, uid: String, approve: Boolean, needed: Int, voters: Int) {
        val approvals = if (approve) (excuse.approvals + uid).distinct() else excuse.approvals - uid
        val rejections = if (!approve) (excuse.rejections + uid).distinct() else excuse.rejections - uid
        val status = when {
            approvals.size >= needed -> ExcuseStatus.APPROVED
            rejections.size > voters - needed -> ExcuseStatus.REJECTED
            else -> ExcuseStatus.PENDING
        }
        db.document("flats/$flatId/excuses/${excuse.id}")
            .update(mapOf("approvals" to approvals, "rejections" to rejections, "status" to status)).done()
        if (status != ExcuseStatus.PENDING) log(flatId, uid, "excuse ${status.lowercase()}")
    }

    suspend fun addAdvance(flatId: String, a: Advance, uid: String) {
        col("flats/$flatId/advances").document().set(
            mapOf(
                "groupId" to a.groupId, "buyerId" to a.buyerId, "holderId" to a.holderId,
                "amount" to a.amount, "slots" to a.slots, "used" to 0, "createdAt" to now(),
            )
        ).done()
        log(flatId, uid, "paid a duty buy-out advance")
    }

    // ---------- media metadata ----------

    fun media(flatId: String, uid: String) =
        queryFlow(col("flats/$flatId/media").whereArrayContains("audience", uid)) { it.toMedia() }

    suspend fun addMedia(flatId: String, m: MediaMeta) {
        db.document("flats/$flatId/media/${m.id}").set(
            mapOf(
                "kind" to m.kind, "sha256" to m.sha256, "size" to m.size, "ownerId" to m.ownerId,
                "audience" to m.audience, "holders" to m.holders, "thumb" to m.thumb,
                "durationMs" to m.durationMs, "createdAt" to m.createdAt,
            )
        ).done()
    }

    suspend fun addHolder(flatId: String, mediaId: String, uid: String) {
        db.document("flats/$flatId/media/$mediaId").update("holders", FieldValue.arrayUnion(uid)).done()
    }

    // ---------- activity ----------

    fun activity(flatId: String) =
        queryFlow(col("flats/$flatId/activity").orderBy("at", Query.Direction.DESCENDING).limit(30)) { it.toActivity() }

    fun log(flatId: String, uid: String, text: String) {
        col("flats/$flatId/activity").document().set(mapOf("uid" to uid, "text" to text, "at" to now()))
    }

    // ---------- helpers ----------

    private val rnd = SecureRandom()
    private fun newInviteCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { alphabet[rnd.nextInt(alphabet.length)] }.joinToString("")
    }

    private fun randomHex(bytes: Int): String {
        val b = ByteArray(bytes); rnd.nextBytes(b)
        return b.joinToString("") { "%02x".format(it) }
    }
}
