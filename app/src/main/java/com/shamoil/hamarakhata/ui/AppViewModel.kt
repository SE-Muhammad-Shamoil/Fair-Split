package com.shamoil.hamarakhata.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.shamoil.hamarakhata.HamaraApp
import com.shamoil.hamarakhata.data.Activity
import com.shamoil.hamarakhata.data.Advance
import com.shamoil.hamarakhata.data.Away
import com.shamoil.hamarakhata.data.Excuse
import com.shamoil.hamarakhata.data.ExcuseStatus
import com.shamoil.hamarakhata.data.Expense
import com.shamoil.hamarakhata.data.ExpenseGroup
import com.shamoil.hamarakhata.data.Flat
import com.shamoil.hamarakhata.data.LedgerRef
import com.shamoil.hamarakhata.data.MediaKind
import com.shamoil.hamarakhata.data.MediaMeta
import com.shamoil.hamarakhata.data.Member
import com.shamoil.hamarakhata.data.PairLedger
import com.shamoil.hamarakhata.data.RequestStatus
import com.shamoil.hamarakhata.data.Settlement
import com.shamoil.hamarakhata.data.SettlementStatus
import com.shamoil.hamarakhata.data.Slot
import com.shamoil.hamarakhata.data.SlotResponse
import com.shamoil.hamarakhata.data.UserProfile
import com.shamoil.hamarakhata.data.WaterRequest
import com.shamoil.hamarakhata.domain.Balances
import com.shamoil.hamarakhata.domain.Duty
import com.shamoil.hamarakhata.domain.DutyStats
import com.shamoil.hamarakhata.media.LocalMedia
import com.shamoil.hamarakhata.media.PhotoCompressor
import com.shamoil.hamarakhata.media.VoiceRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class LedgerData(val expenses: List<Expense> = emptyList(), val settlements: List<Settlement> = emptyList()) {
    val net: Map<String, Long> get() = Balances.net(expenses, settlements)
}

sealed class Session {
    data object Loading : Session()
    data object SignedOut : Session()
    data class NoFlat(val uid: String, val name: String, val email: String) : Session()
    data class Ready(val uid: String, val flat: Flat) : Session()
}

/** A photo or voice note captured on this phone but not yet attached to anything. */
data class Draft(val id: String, val kind: String, val file: File, val thumb: String, val durationMs: Long)

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val hApp = app as HamaraApp
    val repo = hApp.repo
    val localMedia: LocalMedia = hApp.localMedia
    val nearby = hApp.nearby

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    private fun <T> Flow<T>.state(initial: T): StateFlow<T> = stateIn(viewModelScope, SharingStarted.Eagerly, initial)

    // ---------- session ----------

    private val authUser = callbackFlow {
        val auth = FirebaseAuth.getInstance()
        val l = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(l)
        awaitClose { auth.removeAuthStateListener(l) }
    }.state(FirebaseAuth.getInstance().currentUser)

    val uid: StateFlow<String?> = authUser.map { it?.uid }.distinctUntilChanged().state(authUser.value?.uid)

    // ---------- walkthrough (remembered per account on this phone) ----------

    private val prefs = app.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    private val _tourSeen = MutableStateFlow(true)
    val tourSeen: StateFlow<Boolean> = _tourSeen

    init {
        viewModelScope.launch {
            uid.collect { u -> _tourSeen.value = u == null || prefs.getBoolean("tour_$u", false) }
        }
    }

    fun finishTour() {
        uid.value?.let { prefs.edit().putBoolean("tour_$it", true).apply() }
        _tourSeen.value = true
    }

    fun replayTour() { _tourSeen.value = false }

    // ---------- app updates (self-hosted on GitHub Releases) ----------

    val updater = com.shamoil.hamarakhata.update.Updater(app)
    private val _update = MutableStateFlow<com.shamoil.hamarakhata.ui.components.UpdateState>(com.shamoil.hamarakhata.ui.components.UpdateState.Idle)
    val update: StateFlow<com.shamoil.hamarakhata.ui.components.UpdateState> = _update
    private var downloaded: File? = null

    /** Looks for a newer release. [manual] = the user asked, so say when there's nothing new. */
    fun checkForUpdate(manual: Boolean) {
        viewModelScope.launch {
            try {
                val info = updater.check()
                if (info != null) _update.value = com.shamoil.hamarakhata.ui.components.UpdateState.Available(info)
                else if (manual) say("You're on the latest version")
            } catch (e: Exception) {
                if (manual) say(e.message ?: "Couldn't check for updates")
            }
        }
    }

    fun startUpdate() {
        val info = when (val s = _update.value) {
            is com.shamoil.hamarakhata.ui.components.UpdateState.Available -> s.info
            is com.shamoil.hamarakhata.ui.components.UpdateState.Failed -> s.info
            else -> return
        }
        viewModelScope.launch {
            try {
                _update.value = com.shamoil.hamarakhata.ui.components.UpdateState.Downloading(info, 0f)
                val apk = updater.download(info) { p ->
                    _update.value = com.shamoil.hamarakhata.ui.components.UpdateState.Downloading(info, p)
                }
                downloaded = apk
                installIfAllowed(info)
            } catch (e: Exception) {
                _update.value = com.shamoil.hamarakhata.ui.components.UpdateState.Failed(info, e.message ?: "Download failed. Check your internet.")
            }
        }
    }

    private fun installIfAllowed(info: com.shamoil.hamarakhata.update.UpdateInfo) {
        val apk = downloaded ?: return
        if (updater.canInstall()) {
            _update.value = com.shamoil.hamarakhata.ui.components.UpdateState.Idle
            updater.install(apk)
        } else {
            _update.value = com.shamoil.hamarakhata.ui.components.UpdateState.NeedsPermission(info)
        }
    }

    fun allowInstalls() = updater.openInstallPermissionSettings()

    /** Called when the app comes back to the front, e.g. after the user switched the permission on. */
    fun resumeUpdate() {
        val s = _update.value
        if (s is com.shamoil.hamarakhata.ui.components.UpdateState.NeedsPermission) installIfAllowed(s.info)
    }

    fun dismissUpdate() { _update.value = com.shamoil.hamarakhata.ui.components.UpdateState.Idle }

    /** Which kind of ledger the Money tab shows; Home's tiles jump straight to one. */
    val moneyTab = MutableStateFlow(com.shamoil.hamarakhata.ui.components.LedgerKind.GROUP)

    private val profile: StateFlow<UserProfile?> =
        uid.flatMapLatest { if (it == null) flowOf(null) else repo.user(it) }.state(null)

    private val flatId: StateFlow<String?> = profile.map { it?.flatId }.distinctUntilChanged().state(null)

    val flat: StateFlow<Flat?> = flatId.flatMapLatest { if (it == null) flowOf(null) else repo.flat(it) }.state(null)

    private var profileLoaded = false
    val session: StateFlow<Session> = combine(authUser, profile, flat) { user, p, f ->
        when {
            user == null -> Session.SignedOut
            p == null && !profileLoaded -> Session.Loading
            p?.flatId == null -> Session.NoFlat(user.uid, user.displayName ?: "", user.email ?: "")
            f == null -> Session.Loading
            user.uid !in f.memberIds -> Session.NoFlat(user.uid, user.displayName ?: "", user.email ?: "")
            else -> Session.Ready(user.uid, f)
        }
    }.state(Session.Loading)

    init {
        viewModelScope.launch {
            authUser.collect { user ->
                if (user != null) {
                    try { repo.ensureUser(user.uid, user.displayName ?: "", user.email ?: "") } catch (_: Exception) {}
                    profileLoaded = true
                }
            }
        }
        viewModelScope.launch {
            combine(uid, flatId) { u, f -> u to f }.collect { (u, f) -> hApp.currentUid = u; hApp.currentFlatId = f }
        }
    }

    private fun <T> perFlat(empty: T, f: (String) -> Flow<T>): StateFlow<T> =
        flatId.flatMapLatest { if (it == null) flowOf(empty) else f(it) }.state(empty)

    val members: StateFlow<List<Member>> = perFlat(emptyList()) { repo.members(it) }
        .let { s -> s.map { l -> l.sortedBy { it.joinedAt } }.state(emptyList()) }
    val groups: StateFlow<List<ExpenseGroup>> = perFlat(emptyList()) { repo.groups(it) }
    val water: StateFlow<List<WaterRequest>> = perFlat(emptyList()) { repo.water(it) }
    val away: StateFlow<List<Away>> = perFlat(emptyList()) { repo.away(it) }
    val excuses: StateFlow<List<Excuse>> = perFlat(emptyList()) { repo.excuses(it) }
    val advances: StateFlow<List<Advance>> = perFlat(emptyList()) { repo.advances(it) }
    val activity: StateFlow<List<Activity>> = perFlat(emptyList()) { repo.activity(it) }

    val media: StateFlow<Map<String, MediaMeta>> = combine(flatId, uid) { f, u -> f to u }
        .flatMapLatest { (f, u) -> if (f == null || u == null) flowOf(emptyList()) else repo.media(f, u) }
        .map { l -> l.associateBy { it.id } }.state(emptyMap())

    init {
        viewModelScope.launch { media.collect { nearby.updateMetas(it.values.toList()) } }
    }

    val pairs: StateFlow<List<PairLedger>> = combine(flatId, uid) { f, u -> f to u }
        .flatMapLatest { (f, u) -> if (f == null || u == null) flowOf(emptyList()) else repo.pairs(f, u) }.state(emptyList())

    fun member(id: String?): Member? = members.value.firstOrNull { it.uid == id }
    fun name(id: String?): String = if (id == uid.value) "You" else member(id)?.name ?: "Someone"

    /** Groups this user belongs to. */
    val myGroups: StateFlow<List<ExpenseGroup>> = combine(groups, flat, uid) { gs, f, u ->
        if (f == null || u == null) emptyList() else gs.filter { u in it.members(f) }.sortedBy { it.createdAt }
    }.state(emptyList())

    private fun ledgerFlow(ref: LedgerRef): Flow<LedgerData> =
        combine(repo.expenses(ref), repo.settlements(ref)) { e, s ->
            LedgerData(e.sortedByDescending { it.date }, s.sortedByDescending { it.createdAt })
        }

    private val ledgerCache = mutableMapOf<String, StateFlow<LedgerData>>()

    /** Live data for one ledger, shared by every screen that shows it. */
    fun ledger(ref: LedgerRef): StateFlow<LedgerData> =
        ledgerCache.getOrPut(ref.basePath) { ledgerFlow(ref).state(LedgerData()) }

    val groupLedgers: StateFlow<Map<String, LedgerData>> = combine(myGroups, flatId) { g, f -> g to f }
        .flatMapLatest { (gs, f) ->
            if (f == null || gs.isEmpty()) flowOf(emptyMap())
            else combine(gs.map { g -> ledger(LedgerRef.Group(f, g.id)).map { g.id to it } }) { it.toMap() }
        }.state(emptyMap())

    val pairLedgers: StateFlow<Map<String, LedgerData>> = combine(pairs, flatId) { p, f -> p to f }
        .flatMapLatest { (ps, f) ->
            if (f == null || ps.isEmpty()) flowOf(emptyMap())
            else combine(ps.map { p -> ledger(LedgerRef.Pair(f, p.key)).map { p.key to it } }) { it.toMap() }
        }.state(emptyMap())

    val personal: StateFlow<LedgerData> =
        uid.flatMapLatest { if (it == null) flowOf(LedgerData()) else ledger(LedgerRef.Personal(it)) }.state(LedgerData())

    /** My net across every shared ledger: positive = I'm owed. */
    val myNet: StateFlow<Long> = combine(groupLedgers, pairLedgers, uid) { g, p, u ->
        if (u == null) 0L else (g.values + p.values).sumOf { it.net[u] ?: 0L }
    }.state(0L)

    val dutyStats: StateFlow<DutyStats> = combine(members, water, excuses) { m, w, e -> Duty.stats(m, w, e) }
        .state(Duty.stats(emptyList(), emptyList(), emptyList()))

    val openRequest: StateFlow<WaterRequest?> = water.map { l ->
        l.filter { it.status == RequestStatus.OPEN }.maxByOrNull { it.createdAt }
    }.state(null)

    /** Who would be picked if someone tapped "Water needed" now. */
    val nextUp: StateFlow<List<String>> = combine(members, dutyStats, away, excuses, water) { m, s, a, e, w ->
        val last = w.filter { it.status == RequestStatus.DONE }.maxByOrNull { it.completedAt }?.doers?.toSet() ?: emptySet()
        Duty.nextUp(m, s, System.currentTimeMillis(), a, e, lastPair = last)
    }.state(emptyList())

    // ---------- actions ----------

    private fun launchAction(success: String? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                if (success != null) _messages.emit(success)
            } catch (e: Exception) {
                _messages.emit(e.message ?: "Something went wrong. Try again.")
            }
        }
    }

    fun say(text: String) { _messages.tryEmit(text) }

    /** Calls [onResult] with null on success, or the error to show. */
    fun createFlat(name: String, flatName: String, onResult: (String?) -> Unit) {
        val s = session.value as? Session.NoFlat ?: return
        viewModelScope.launch {
            val err = try { repo.createFlat(s.uid, name, s.email, flatName); null } catch (e: Exception) { "Couldn't create the flat: ${e.message}" }
            onResult(err)
        }
    }

    fun joinFlat(name: String, code: String, onError: (String) -> Unit) {
        val s = session.value as? Session.NoFlat ?: return
        viewModelScope.launch {
            val err = try { repo.joinFlat(s.uid, name, s.email, code) } catch (e: Exception) { "Couldn't join: ${e.message}" }
            if (err != null) onError(err)
        }
    }

    private fun ready(): Session.Ready? = session.value as? Session.Ready

    fun saveExpense(ref: LedgerRef, e: Expense, drafts: List<Draft>, audience: List<String>, onDone: () -> Unit) {
        val s = ready() ?: return
        launchAction("Saved") {
            val ids = publishDrafts(s, drafts, audience)
            repo.saveExpense(ref, e.copy(attachments = e.attachments + ids))
            if (ref !is LedgerRef.Personal) repo.log(s.flat.id, s.uid, "added ${e.title}")
            onDone()
        }
    }

    fun deleteExpense(ref: LedgerRef, e: Expense, onDone: () -> Unit) {
        val s = ready() ?: return
        launchAction("Deleted") {
            repo.deleteExpense(ref, e.id)
            if (ref !is LedgerRef.Personal) repo.log(s.flat.id, s.uid, "deleted ${e.title}")
            onDone()
        }
    }

    fun addSettlement(ref: LedgerRef, from: String, to: String, amount: Long, method: String, note: String, drafts: List<Draft>, audience: List<String>, onDone: () -> Unit) {
        val s = ready() ?: return
        launchAction("Payment recorded") {
            val ids = publishDrafts(s, drafts, audience)
            val status = if (s.uid == to) SettlementStatus.CONFIRMED else SettlementStatus.PENDING
            repo.addSettlement(ref, Settlement("", from, to, amount, method, status, note, ids, System.currentTimeMillis()))
            repo.log(s.flat.id, s.uid, "recorded a payment from ${name(from)} to ${name(to)}")
            onDone()
        }
    }

    fun confirmSettlement(ref: LedgerRef, id: String) = launchAction("Confirmed") { repo.confirmSettlement(ref, id) }
    fun deleteSettlement(ref: LedgerRef, id: String) = launchAction("Removed") { repo.deleteSettlement(ref, id) }

    fun saveGroup(g: ExpenseGroup, onDone: (String) -> Unit) {
        val s = ready() ?: return
        launchAction("Group saved") { val id = repo.saveGroup(s.flat.id, g, s.uid); onDone(id) }
    }

    fun openPair(other: String, onDone: (String) -> Unit) {
        val s = ready() ?: return
        launchAction { onDone(repo.ensurePair(s.flat.id, s.uid, other)) }
    }

    // water

    private fun buyoutGroups() = groups.value.filter { it.buyoutEnabled && !it.archived }.map { it.id }.toSet()

    fun waterNeeded(note: String) {
        val s = ready() ?: return
        if (openRequest.value != null) { say("There's already an open water request"); return }
        val picks = nextUp.value
        if (picks.isEmpty()) { say("Nobody is available right now"); return }
        launchAction("Water request sent to ${picks.joinToString(" and ") { name(it) }}") {
            repo.createWaterRequest(s.flat.id, s.uid, Duty.slotsFor(picks, advances.value, buyoutGroups()), note)
        }
    }

    fun acceptSlot(r: WaterRequest) {
        val s = ready() ?: return
        val slots = r.slots.map { if (it.assignee == s.uid) it.copy(response = SlotResponse.ACCEPTED) else it }
        launchAction { repo.updateSlots(s.flat.id, r.id, slots) }
    }

    /** "Not available now": swap in the next person in line. */
    fun declineSlot(r: WaterRequest) {
        val s = ready() ?: return
        val declined = (r.declined + s.uid).distinct()
        val stay = r.slots.filter { it.assignee != s.uid }
        val exclude = declined.toSet() + stay.map { it.assignee }
        val replacement = Duty.nextUp(
            members.value, dutyStats.value, System.currentTimeMillis(), away.value, excuses.value,
            exclude = exclude, count = 1,
        )
        val newSlots = stay + Duty.slotsFor(replacement, advances.value, buyoutGroups())
        launchAction(if (replacement.isEmpty()) "Nobody else is free. The request stays open." else "${name(replacement[0])} has been asked instead") {
            repo.updateSlots(s.flat.id, r.id, newSlots, declined)
        }
    }

    fun takePaidCover(r: WaterRequest, slot: Slot) {
        val s = ready() ?: return
        val slots = r.slots.map { if (it === slot || (it.assignee == slot.assignee && it.advanceId == slot.advanceId)) it.copy(coverBy = s.uid, response = SlotResponse.ACCEPTED) else it }
        launchAction("You're covering ${name(slot.assignee)}'s slot") { repo.updateSlots(s.flat.id, r.id, slots) }
    }

    fun completeWater(r: WaterRequest, doers: List<String>, drafts: List<Draft>, onDone: () -> Unit) {
        val s = ready() ?: return
        val c = Duty.complete(r.slots, doers, s.flat.soloCredit)
        launchAction("Marked done") {
            val ids = publishDrafts(s, drafts, s.flat.memberIds)
            repo.completeWater(s.flat.id, r, s.uid, doers, c.credits, c.payments, advances.value, groups.value, r.attachments + ids)
            onDone()
        }
    }

    fun cancelWater(r: WaterRequest) {
        val s = ready() ?: return
        launchAction("Request cancelled") { repo.cancelWater(s.flat.id, r.id, s.uid) }
    }

    fun setAway(from: Long, to: Long) {
        val s = ready() ?: return
        launchAction("Marked away") { repo.setAway(s.flat.id, s.uid, from, to) }
    }

    fun endAway(a: Away) {
        val s = ready() ?: return
        launchAction("Welcome back") { repo.deleteAway(s.flat.id, a.id) }
    }

    fun requestExcuse(from: Long, to: Long, reason: String, drafts: List<Draft>, onDone: () -> Unit) {
        val s = ready() ?: return
        val days = ((to - from) / 86_400_000L) + 1
        if (days < s.flat.minExcuseDays) { say("An excuse needs at least ${s.flat.minExcuseDays} days. For shorter trips, mark yourself away."); return }
        launchAction("Excuse requested") {
            val ids = publishDrafts(s, drafts, s.flat.memberIds)
            repo.requestExcuse(s.flat.id, s.uid, from, to, reason, ids)
            onDone()
        }
    }

    fun voteExcuse(e: Excuse, approve: Boolean) {
        val s = ready() ?: return
        val needed = s.flat.excuseApprovals.coerceAtMost((s.flat.memberIds.size - 1).coerceAtLeast(1))
        launchAction(if (approve) "Approved" else "Rejected") {
            repo.voteExcuse(s.flat.id, e, s.uid, approve, needed, s.flat.memberIds.size - 1)
        }
    }

    fun pendingVotes(): List<Excuse> {
        val me = uid.value ?: return emptyList()
        return excuses.value.filter { it.status == ExcuseStatus.PENDING && it.uid != me && me !in it.approvals && me !in it.rejections }
    }

    fun addAdvance(groupId: String, amount: Long, slots: Int, onDone: () -> Unit) {
        val s = ready() ?: return
        val g = groups.value.firstOrNull { it.id == groupId } ?: return
        val holder = g.fundHolderId ?: s.flat.adminId
        launchAction("Advance recorded. Pay ${name(holder)} in cash or by transfer.") {
            repo.addAdvance(s.flat.id, Advance("", groupId, s.uid, holder, amount, slots, 0, 0), s.uid)
            onDone()
        }
    }

    fun updateSettings(values: Map<String, Any>) {
        val s = ready() ?: return
        launchAction("Settings saved") { repo.updateFlatSettings(s.flat.id, values) }
    }

    fun rename(newName: String) {
        val s = ready() ?: return
        launchAction("Name updated") { repo.renameMember(s.flat.id, s.uid, newName) }
    }

    // ---------- media ----------

    suspend fun importPhoto(context: Context, uri: Uri): Draft? = withContext(Dispatchers.IO) {
        val tmp = localMedia.tempFile(".webp")
        val r = PhotoCompressor.compress(context, uri, tmp) ?: return@withContext null
        Draft(repo.newId(), MediaKind.PHOTO, r.first, r.second, 0)
    }

    fun voiceDraft(file: File, durationMs: Long): Draft =
        Draft(repo.newId(), MediaKind.VOICE, file, "", durationMs.takeIf { it > 0 } ?: VoiceRecorder.durationOf(file))

    /** Keeps drafts on this phone and writes their details to Firestore so others can fetch them. */
    private suspend fun publishDrafts(s: Session.Ready, drafts: List<Draft>, audience: List<String>): List<String> {
        val ids = mutableListOf<String>()
        for (d in drafts) {
            val sha = withContext(Dispatchers.IO) { LocalMedia.sha256(d.file) }
            val size = d.file.length()
            withContext(Dispatchers.IO) { localMedia.put(d.id, d.kind, d.file) }
            repo.addMedia(
                s.flat.id,
                MediaMeta(d.id, d.kind, sha, size, s.uid, (audience + s.uid).distinct(), listOf(s.uid), d.thumb, d.durationMs, System.currentTimeMillis()),
            )
            ids += d.id
        }
        if (ids.isNotEmpty()) nearby.announce()
        return ids
    }

    fun startSync() {
        val s = ready() ?: return
        viewModelScope.launch {
            val secret = repo.nearbySecret(s.flat.id) ?: return@launch
            try { nearby.start(s.uid, secret, s.flat.memberIds.toSet()) } catch (e: Exception) { say("Media sync couldn't start: ${e.message}") }
        }
    }

    fun stopSync() = nearby.stop()
}
