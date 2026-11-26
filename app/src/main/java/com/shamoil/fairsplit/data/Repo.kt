package com.shamoil.fairsplit.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.WriteBatch
import com.shamoil.fairsplit.domain.Balances
import com.shamoil.fairsplit.domain.Finance
import com.shamoil.fairsplit.domain.CoverPayment
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.delay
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
            if (err != null) { close(err); return@addSnapshotListener }
            trySend(if (snap != null && snap.exists()) safeMap(snap, map) else null)
        }
        awaitClose { reg.remove() }
    }.retryWithBackoff()

    /**
     * Live query. On an error the last good data stays on screen (instead of looking empty), and
     * the listener re-attaches with growing delays, because Firestore listeners stop after an error.
     */
    private fun <T> queryFlow(query: Query, map: (DocumentSnapshot) -> T): Flow<List<T>> = callbackFlow {
        val reg = query.addSnapshotListener { snap, err ->
            if (err != null) { close(err); return@addSnapshotListener }
            trySend(snap?.documents?.mapNotNull { safeMap(it, map) } ?: emptyList())
        }
        awaitClose { reg.remove() }
    }.retryWithBackoff()

    private fun <T> Flow<T>.retryWithBackoff(): Flow<T> = retryWhen { _, attempt ->
        delay(minOf(60_000L, 1_000L shl attempt.toInt().coerceAtMost(6)))
        true
    }

    /** A malformed document is skipped instead of crashing the whole list. */
    private fun <T> safeMap(snap: DocumentSnapshot, map: (DocumentSnapshot) -> T): T? =
        try { map(snap) } catch (e: Exception) { null }

    /** The home document, plus whether we've been refused access (removed from the home). */
    fun flatWatch(flatId: String): Flow<Pair<Flat?, Boolean>> = callbackFlow {
        val reg = db.document("flats/$flatId").addSnapshotListener { snap, err ->
            if (err != null) {
                val denied = (err as? com.google.firebase.firestore.FirebaseFirestoreException)?.code ==
                    com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
                trySend(null to denied)
                // Listeners stop after any error; closing lets retryWithBackoff re-attach, so a brief
                // refusal (the server catching up right after joining) heals by itself.
                close(err)
                return@addSnapshotListener
            }
            trySend((if (snap != null && snap.exists()) safeMap(snap) { it.toFlat() } else null) to false)
        }
        awaitClose { reg.remove() }
    }.retryWithBackoff()

    /** Forget a home we no longer belong to, so the app shows the join/create screen. */
    suspend fun clearMyFlat(uid: String) {
        db.document("users/$uid").set(mapOf("flatId" to null), SetOptions.merge()).done()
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
    /**
     * Joins a home with its invite code. The membership is written and confirmed by the server
     * BEFORE the user's own "flatId" is set, so the app never opens a home it can't read yet.
     * Rejoining a home you're already a member of (e.g. after a failed attempt) just reopens it.
     */
    suspend fun joinFlat(uid: String, name: String, email: String, code: String): String? {
        val c = code.trim().uppercase()
        // The code becomes part of a database path, so only the exact 6-character format is accepted.
        if (!com.shamoil.fairsplit.domain.Validate.inviteCode(c)) return "That code doesn't look right. It's 6 letters and numbers."
        val invite = try { db.document("invites/$c").get(Source.SERVER).await() } catch (e: Exception) {
            return "Couldn't check the code. Check your internet and try again."
        }
        val flatId = invite.getString("flatId") ?: return "That code doesn't match any home"

        // Already a member (only members can read the home): just point the account at it.
        val existing = try { db.document("flats/$flatId").get(Source.SERVER).await() } catch (e: Exception) { null }
        if (existing != null && existing.exists() && uid in existing.toFlat().memberIds) {
            if (!db.document("flats/$flatId/members/$uid").get(Source.SERVER).await().exists()) {
                db.document("flats/$flatId/members/$uid").set(memberDoc(name, email, existing.toFlat().memberIds.size, c)).await()
            }
            db.document("users/$uid").set(mapOf("flatId" to flatId), SetOptions.merge()).await()
            return null
        }

        val batch = db.batch()
        batch.update(
            db.document("flats/$flatId"),
            mapOf("memberIds" to FieldValue.arrayUnion(uid), "joinCode" to c)
        )
        batch.set(db.document("flats/$flatId/members/$uid"), memberDoc(name, email, 0, c))
        try {
            withTimeoutOrNull(20_000) { batch.commit().await() } ?: return "Joining needs internet. Try again when you're online."
        } catch (e: Exception) {
            return "Couldn't join. The code may have changed: ask for the latest one."
        }
        db.document("users/$uid").set(mapOf("flatId" to flatId), SetOptions.merge()).await()
        log(flatId, uid, "joined the home")
        return null
    }

    private fun memberDoc(name: String, email: String, count: Int, code: String) = mapOf(
        "name" to name, "email" to email, "colorIndex" to (count % 6), "role" to "MEMBER", "joinedAt" to now(), "joinCode" to code,
    )

    /**
     * True only if the server really refuses to show this home to us. A single refused listener
     * isn't enough: right after joining or creating, the server can briefly lag behind.
     */
    suspend fun confirmDenied(flatId: String): Boolean = try {
        db.document("flats/$flatId").get(Source.SERVER).await()
        false
    } catch (e: com.google.firebase.firestore.FirebaseFirestoreException) {
        e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
    } catch (e: Exception) { false }

    suspend fun updateFlatSettings(flatId: String, values: Map<String, Any>) {
        db.document("flats/$flatId").update(values).done()
    }

    suspend fun renameMember(flatId: String, uid: String, name: String) {
        db.document("flats/$flatId/members/$uid").update("name", name).done()
        db.document("users/$uid").set(mapOf("name" to name), SetOptions.merge()).done()
    }

    /** Stores a sanitized avatar (or "" to remove it). */
    suspend fun setPhoto(flatId: String, uid: String, photo: String) {
        db.document("flats/$flatId/members/$uid").update("photo", photo).done()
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
                "fundHolderId" to group.fundHolderId, "archived" to group.archived, "simplifyDebts" to group.simplifyDebts,
                "guests" to group.guests,
                "createdAt" to (if (group.createdAt == 0L) now() else group.createdAt),
            )
        ).done()
        if (group.id.isEmpty()) log(flatId, uid, "created the group ${group.name}")
        return ref.id
    }

    /** Adds a person who isn't on FairSplit to a group, and returns their guest key. */
    suspend fun addGuest(flatId: String, groupId: String, name: String, uid: String): String {
        val id = col("ids").document().id.take(12)
        db.document("flats/$flatId/groups/$groupId").update("guests.$id", name).done()
        log(flatId, uid, "added $name (virtual) to a group")
        return Guest.keyOf(id)
    }

    suspend fun removeGuest(flatId: String, groupId: String, guestKey: String) {
        val id = guestKey.removePrefix(Guest.PREFIX)
        db.document("flats/$flatId/groups/$groupId").update("guests.$id", FieldValue.delete()).done()
    }

    fun pairs(flatId: String, uid: String) =
        queryFlow(col("flats/$flatId/pairs").whereArrayContains("memberIds", uid)) { it.toPair() }

    suspend fun ensurePair(flatId: String, a: String, b: String): String {
        val key = PairLedger.keyOf(a, b)
        db.document("flats/$flatId/pairs/$key").set(mapOf("memberIds" to listOf(a, b).sorted()), SetOptions.merge()).done()
        return key
    }

    // ---------- ledgers (paged) ----------
    //
    // Lists only load entries from [since] onwards (newest first). Balances come from the running
    // totals document, so they stay right without loading the whole history.

    fun expensesSince(ref: LedgerRef, since: Long) = queryFlow(
        if (since <= 0) col(ref.expensesPath)
        else col(ref.expensesPath).whereGreaterThanOrEqualTo("date", since).orderBy("date", Query.Direction.DESCENDING)
    ) { it.toExpense() }

    fun settlementsSince(ref: LedgerRef, since: Long) = queryFlow(
        if (since <= 0) col(ref.settlementsPath)
        else col(ref.settlementsPath).whereGreaterThanOrEqualTo("createdAt", since)
    ) { it.toSettlement() }

    fun totals(ref: LedgerRef): Flow<Totals?> = docFlow(totalsPath(ref)) { it.toTotals() }

    /** Whether anything is older than [since]. Costs at most two reads. Assumes yes if offline. */
    suspend fun hasOlder(ref: LedgerRef, since: Long): Boolean {
        if (since <= 0) return false
        return try {
            val e = col(ref.expensesPath).whereLessThan("date", since).limit(1).get().await()
            if (!e.isEmpty) true
            else ref !is LedgerRef.Personal &&
                !col(ref.settlementsPath).whereLessThan("createdAt", since).limit(1).get().await().isEmpty
        } catch (e: Exception) { true }
    }

    /** The full history, read once (for rebuilding totals and CSV export). */
    suspend fun allEntries(ref: LedgerRef): Pair<List<Expense>, List<Settlement>> {
        val e = col(ref.expensesPath).get().await().documents.mapNotNull { d -> safeMap(d) { it.toExpense() } }
        val s = if (ref is LedgerRef.Personal) emptyList()
            else col(ref.settlementsPath).get().await().documents.mapNotNull { d -> safeMap(d) { it.toSettlement() } }
        return e to s
    }

    /**
     * Recomputes totals from the full history and stores them if they differ (or were never built).
     * Fixes any drift from concurrent edits or a tampered totals document. Returns true if fixed.
     */
    suspend fun rebuildTotals(ref: LedgerRef, current: Totals?): Boolean {
        val (e, s) = allEntries(ref)
        val net = Balances.net(e, s).filterValues { it != 0L }
        val accounts = if (ref is LedgerRef.Personal) Finance.accountTotals(e) else emptyMap()
        val fresh = Totals(net, accounts, Totals.VERSION)
        val same = current != null && current.built &&
            current.net.filterValues { it != 0L } == net && current.accounts.filterValues { it != 0L } == accounts
        if (same) return false
        db.document(totalsPath(ref)).set(
            mapOf("net" to net, "accounts" to accounts, "v" to Totals.VERSION, "updatedAt" to now())
        ).done()
        return true
    }

    private fun totalsPath(ref: LedgerRef) = "${ref.basePath}/meta/totals"

    /** Adds increments to the totals document in the same batch as the change that caused them. */
    private fun WriteBatch.bumpTotals(ref: LedgerRef, net: Map<String, Long>, accounts: Map<String, Long> = emptyMap()) {
        val n = net.filterValues { it != 0L }
        val a = accounts.filterValues { it != 0L }
        if (n.isEmpty() && a.isEmpty()) return
        val data = mutableMapOf<String, Any>("updatedAt" to now())
        if (n.isNotEmpty()) data["net"] = n.mapValues { FieldValue.increment(it.value) }
        if (a.isNotEmpty()) data["accounts"] = a.mapValues { FieldValue.increment(it.value) }
        set(db.document(totalsPath(ref)), data, SetOptions.merge())
    }

    /** The stored version of a document, from the offline cache first (works offline). */
    private suspend fun stored(path: String): DocumentSnapshot? {
        val d = db.document(path)
        return try { d.get(Source.CACHE).await().takeIf { it.exists() } } catch (e: Exception) { null }
            ?: withTimeoutOrNull(3_000) { try { d.get().await().takeIf { it.exists() } } catch (e: Exception) { null } }
    }

    fun newExpenseId(ref: LedgerRef): String = col(ref.expensesPath).document().id
    fun newId(): String = col("ids").document().id

    suspend fun saveExpense(ref: LedgerRef, e: Expense) {
        val path = "${ref.expensesPath}/${e.id}"
        val old = stored(path)?.let { d -> safeMap(d) { it.toExpense() } }
        val batch = db.batch()
        batch.set(db.document(path), e.toMap())
        batch.bumpTotals(
            ref,
            Balances.delta(Balances.impact(e), Balances.impact(old)),
            if (ref is LedgerRef.Personal) Balances.delta(Finance.accountImpact(e), Finance.accountImpact(old)) else emptyMap(),
        )
        batch.commit().done()
    }

    suspend fun deleteExpense(ref: LedgerRef, id: String) {
        val path = "${ref.expensesPath}/$id"
        val old = stored(path)?.let { d -> safeMap(d) { it.toExpense() } }
        val batch = db.batch()
        batch.delete(db.document(path))
        batch.bumpTotals(
            ref,
            Balances.delta(emptyMap(), Balances.impact(old)),
            if (ref is LedgerRef.Personal) Balances.delta(emptyMap(), Finance.accountImpact(old)) else emptyMap(),
        )
        batch.commit().done()
    }

    /** Saves a payment and returns its id. */
    suspend fun addSettlement(ref: LedgerRef, s: Settlement): String {
        val id = s.id.ifEmpty { col(ref.settlementsPath).document().id }
        val batch = db.batch()
        batch.set(col(ref.settlementsPath).document(id), s.toMap())
        batch.bumpTotals(ref, Balances.impact(s))
        batch.commit().done()
        return id
    }

    /** Saves an edited payment, moving the running totals by the difference from the stored version. */
    suspend fun updateSettlement(ref: LedgerRef, s: Settlement) {
        val path = "${ref.settlementsPath}/${s.id}"
        val old = stored(path)?.let { d -> safeMap(d) { it.toSettlement() } }
        val batch = db.batch()
        batch.set(db.document(path), s.toMap())
        batch.bumpTotals(ref, Balances.delta(Balances.impact(s), Balances.impact(old)))
        batch.commit().done()
    }

    suspend fun deleteSettlement(ref: LedgerRef, id: String) {
        val path = "${ref.settlementsPath}/$id"
        val old = stored(path)?.let { d -> safeMap(d) { it.toSettlement() } }
        val batch = db.batch()
        batch.delete(db.document(path))
        batch.bumpTotals(ref, Balances.delta(emptyMap(), Balances.impact(old)))
        batch.commit().done()
    }

    // ---------- duties ----------

    fun dutyTypes(flatId: String) = queryFlow(col("flats/$flatId/dutyTypes")) { it.toDutyType() }
    fun dutyLogs(flatId: String) = queryFlow(col("flats/$flatId/dutyLogs")) { it.toDutyLog() }
    fun away(flatId: String) = queryFlow(col("flats/$flatId/away")) { it.toAway() }
    fun excuses(flatId: String) = queryFlow(col("flats/$flatId/excuses")) { it.toExcuse() }
    fun advances(flatId: String) = queryFlow(col("flats/$flatId/advances")) { it.toAdvance() }

    suspend fun saveDutyType(flatId: String, t: DutyType, uid: String) {
        val ref = if (t.id.isEmpty()) col("flats/$flatId/dutyTypes").document() else col("flats/$flatId/dutyTypes").document(t.id)
        ref.set(
            mapOf(
                "name" to t.name, "icon" to t.icon, "perTurn" to t.perTurn, "active" to t.active,
                "createdAt" to (if (t.createdAt == 0L) now() else t.createdAt),
            )
        ).done()
        if (t.id.isEmpty()) log(flatId, uid, "added the duty ${t.name}")
    }

    /**
     * Logs a finished turn: who was expected, who did it, who gets credit. Paid covers use up a
     * buy-out slot and post a ledger entry (the fund holder owes the person who covered).
     */
    suspend fun logDuty(
        flatId: String,
        type: DutyType,
        uid: String,
        expected: List<String>,
        doers: List<String>,
        credits: List<String>,
        payments: List<CoverPayment>,
        advances: List<Advance>,
        groups: List<ExpenseGroup>,
        note: String,
        attachments: List<String>,
    ): String {
        val batch = db.batch()
        val logRef = col("flats/$flatId/dutyLogs").document()
        batch.set(
            logRef, mapOf(
                "typeId" to type.id, "expected" to expected, "doers" to doers, "credits" to credits,
                "at" to now(), "by" to uid, "note" to note, "attachments" to attachments,
            )
        )
        for (p in payments) {
            val adv = advances.firstOrNull { it.id == p.advanceId } ?: continue
            val group = groups.firstOrNull { it.id == adv.groupId } ?: continue
            batch.update(db.document("flats/$flatId/advances/${adv.id}"), "used", FieldValue.increment(1))
            val ref = LedgerRef.Group(flatId, group.id)
            val eRef = col(ref.expensesPath).document()
            val e = Expense(
                id = eRef.id, title = "${type.name} cover", amount = adv.perSlot, category = "Other",
                date = now(), note = "Paid from the duty fund", payers = mapOf(p.coverId to adv.perSlot),
                shares = mapOf(adv.holderId to adv.perSlot), splitType = "EXACT", attachments = emptyList(),
                createdBy = uid, createdAt = now(), kind = ExpenseKind.DUTY_COVER, advanceId = adv.id,
            )
            batch.set(eRef, e.toMap())
            batch.bumpTotals(ref, Balances.impact(e))
        }
        batch.commit().done()
        log(flatId, uid, "marked ${type.name} done")
        return logRef.id
    }

    suspend fun deleteDutyLog(flatId: String, id: String) {
        db.document("flats/$flatId/dutyLogs/$id").delete().done()
    }

    suspend fun setAway(flatId: String, uid: String, from: Long, to: Long) {
        col("flats/$flatId/away").document().set(mapOf("uid" to uid, "from" to from, "to" to to)).done()
        log(flatId, uid, "is away")
    }

    suspend fun deleteAway(flatId: String, id: String) {
        db.document("flats/$flatId/away/$id").delete().done()
    }

    /** Files an excuse request and returns its id. */
    suspend fun requestExcuse(flatId: String, uid: String, from: Long, to: Long, reason: String, attachments: List<String>): String {
        val doc = col("flats/$flatId/excuses").document()
        doc.set(
            mapOf(
                "uid" to uid, "from" to from, "to" to to, "reason" to reason, "status" to ExcuseStatus.PENDING,
                "approvals" to emptyList<String>(), "rejections" to emptyList<String>(),
                "attachments" to attachments, "createdAt" to now(),
            )
        ).done()
        log(flatId, uid, "asked to be excused")
        return doc.id
    }

    /** Records a vote and settles the excuse once enough people agree or disagree. */
    suspend fun voteExcuse(flatId: String, excuse: Excuse, uid: String, approve: Boolean, needed: Int, voters: Int) {
        // A transaction reads the latest votes, so two people voting at once don't overwrite each other.
        val ref = db.document("flats/$flatId/excuses/${excuse.id}")
        val status = db.runTransaction { tx ->
            val cur = tx.get(ref).toExcuse()
            val approvals = if (approve) (cur.approvals + uid).distinct() else cur.approvals - uid
            val rejections = if (!approve) (cur.rejections + uid).distinct() else cur.rejections - uid
            val status = when {
                approvals.size >= needed -> ExcuseStatus.APPROVED
                rejections.size > voters - needed -> ExcuseStatus.REJECTED
                else -> ExcuseStatus.PENDING
            }
            tx.update(ref, mapOf("approvals" to approvals, "rejections" to rejections, "status" to status))
            status
        }.await()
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

    // ---------- categories ----------

    /** Home categories live in the home; personal ones under the user. */
    private fun categoriesPath(flatId: String?, uid: String?) =
        if (flatId != null) "flats/$flatId/categories" else "users/$uid/categories"

    fun categories(flatId: String?, uid: String?) = queryFlow(col(categoriesPath(flatId, uid))) { it.toCategory() }

    suspend fun saveCategory(flatId: String?, uid: String?, c: Category) {
        val path = categoriesPath(flatId, uid)
        val ref = if (c.id.isEmpty()) col(path).document() else col(path).document(c.id)
        ref.set(mapOf("name" to c.name, "icon" to c.icon, "colorIndex" to c.colorIndex, "kind" to c.kind)).done()
    }

    suspend fun deleteCategory(flatId: String?, uid: String?, id: String) {
        col(categoriesPath(flatId, uid)).document(id).delete().done()
    }

    // ---------- personal finance ----------

    private fun safeId(name: String) = name.replace("/", "-").ifBlank { "unnamed" }

    suspend fun setPlannedIncome(uid: String, amount: Long) {
        db.document("users/$uid").set(mapOf("plannedIncome" to amount), SetOptions.merge()).done()
    }

    fun budgets(uid: String) = queryFlow(col("users/$uid/budgets")) { it.toBudget() }
    suspend fun saveBudget(uid: String, b: Budget) {
        col("users/$uid/budgets").document(safeId(b.category)).set(mapOf("limit" to b.limit)).done()
    }
    suspend fun deleteBudget(uid: String, category: String) {
        col("users/$uid/budgets").document(safeId(category)).delete().done()
    }

    fun goals(uid: String) = queryFlow(col("users/$uid/goals")) { it.toGoal() }
    suspend fun saveGoal(uid: String, g: Goal) {
        val ref = if (g.id.isEmpty()) col("users/$uid/goals").document() else col("users/$uid/goals").document(g.id)
        ref.set(
            mapOf(
                "name" to g.name, "icon" to g.icon, "target" to g.target, "saved" to g.saved,
                "createdAt" to (if (g.createdAt == 0L) now() else g.createdAt),
            )
        ).done()
    }
    suspend fun deleteGoal(uid: String, id: String) { col("users/$uid/goals").document(id).delete().done() }

    fun accounts(uid: String) = queryFlow(col("users/$uid/accounts")) { it.toAccount() }
    suspend fun saveAccount(uid: String, a: Account) {
        val ref = if (a.id.isEmpty()) col("users/$uid/accounts").document() else col("users/$uid/accounts").document(a.id)
        ref.set(
            mapOf(
                "name" to a.name, "icon" to a.icon, "opening" to a.opening,
                "createdAt" to (if (a.createdAt == 0L) now() else a.createdAt),
            )
        ).done()
    }
    suspend fun deleteAccount(uid: String, id: String) { col("users/$uid/accounts").document(id).delete().done() }

    // ---------- membership and account deletion ----------

    suspend fun regenerateInvite(flatId: String, oldCode: String): String {
        val code = newInviteCode()
        val batch = db.batch()
        batch.set(db.document("invites/$code"), mapOf("flatId" to flatId))
        batch.update(db.document("flats/$flatId"), "inviteCode", code)
        batch.delete(db.document("invites/$oldCode"))
        batch.commit().done()
        return code
    }

    /** Removes [uid] from the home. If they were admin, the next member becomes admin. */
    suspend fun leaveFlat(flatId: String, uid: String, flat: Flat) {
        log(flatId, uid, "left")
        val batch = db.batch()
        val rest = flat.memberIds - uid
        // Last one out: retire the invite so nobody can join a home with no admin.
        if (rest.isEmpty() && flat.adminId == uid) batch.delete(db.document("invites/${flat.inviteCode}"))
        val updates = mutableMapOf<String, Any>("memberIds" to FieldValue.arrayRemove(uid))
        if (flat.adminId == uid && rest.isNotEmpty()) updates["adminId"] = rest.first()
        batch.update(db.document("flats/$flatId"), updates)
        batch.delete(db.document("flats/$flatId/members/$uid"))
        batch.set(db.document("users/$uid"), mapOf("flatId" to null), SetOptions.merge())
        batch.commit().done()
    }

    /** Admin only: take someone out of the home. */
    suspend fun removeMember(flatId: String, uid: String, by: String) {
        log(flatId, by, "removed a member")
        val batch = db.batch()
        // New sync secret, so the removed person's phone can no longer pair with ours.
        batch.update(db.document("flats/$flatId/private/nearby"), "secret", randomHex(32))
        batch.update(db.document("flats/$flatId"), "memberIds", FieldValue.arrayRemove(uid))
        batch.delete(db.document("flats/$flatId/members/$uid"))
        batch.commit().done()
    }

    /** Deletes everything stored under users/{uid}: personal ledger, budgets, goals, accounts. */
    // ---------- push tokens ----------

    /** Keeps this phone's push token on the user's private document (at most 5 phones). */
    suspend fun saveFcmToken(uid: String, token: String) {
        val doc = db.document("users/$uid")
        db.runTransaction { t ->
            val snap = t.get(doc)
            @Suppress("UNCHECKED_CAST")
            val list = ((snap.get("fcm") as? List<*>)?.filterIsInstance<String>() ?: emptyList())
            val next = (list - token + token).takeLast(5)
            if (next != list) t.set(doc, mapOf("fcm" to next), SetOptions.merge())
            null
        }.done()
    }

    suspend fun removeFcmToken(uid: String, token: String) {
        db.document("users/$uid").update("fcm", FieldValue.arrayRemove(token)).done()
    }

    /** Turns notifications on or off for this account (all phones). */
    suspend fun setNotify(uid: String, on: Boolean) {
        db.document("users/$uid").set(mapOf("notify" to on), SetOptions.merge()).done()
    }

    fun notifyOn(uid: String): Flow<Boolean> = docFlow("users/$uid") { it.getBoolean("notify") ?: true }.let { f ->
        kotlinx.coroutines.flow.flow { f.collect { emit(it ?: true) } }
    }

    // ---------- contacts (people outside the app; private to the user) ----------

    fun contacts(uid: String) = queryFlow(col("users/$uid/contacts")) { it.toContact() }

    /** Adds or renames a contact and returns its id. */
    suspend fun saveContact(uid: String, c: Contact): String {
        val ref = if (c.id.isEmpty()) col("users/$uid/contacts").document() else col("users/$uid/contacts").document(c.id)
        ref.set(mapOf("name" to c.name, "colorIndex" to c.colorIndex, "createdAt" to (if (c.createdAt > 0) c.createdAt else now())), SetOptions.merge()).done()
        return ref.id
    }

    /** Deletes a contact together with its whole ledger. */
    suspend fun deleteContact(uid: String, id: String) {
        val base = "users/$uid/contacts/$id"
        for (sub in listOf("expenses", "settlements", "meta")) {
            val docs = try { col("$base/$sub").get().await().documents } catch (e: Exception) { emptyList() }
            docs.chunked(400).forEach { chunk -> val b = db.batch(); chunk.forEach { b.delete(it.reference) }; b.commit().done() }
        }
        db.document(base).delete().done()
    }

    suspend fun deletePersonalData(uid: String) {
        val contactIds = try { col("users/$uid/contacts").get().await().documents.map { it.id } } catch (e: Exception) { emptyList() }
        contactIds.forEach { deleteContact(uid, it) }
        for (sub in listOf("personal", "budgets", "goals", "accounts", "categories", "meta")) {
            val docs = try { col("users/$uid/$sub").get().await().documents } catch (e: Exception) { emptyList() }
            docs.chunked(400).forEach { chunk ->
                val b = db.batch(); chunk.forEach { b.delete(it.reference) }; b.commit().done()
            }
        }
        db.document("users/$uid").delete().done()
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

    /** Adds to the home's activity feed and returns its id. [people] limits who is notified. */
    fun log(flatId: String, uid: String, text: String, people: List<String> = emptyList()): String {
        val doc = col("flats/$flatId/activity").document()
        val data = mutableMapOf<String, Any>("uid" to uid, "text" to text.take(200), "at" to now())
        if (people.isNotEmpty()) data["people"] = people.distinct().take(50)
        doc.set(data)
        return doc.id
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
