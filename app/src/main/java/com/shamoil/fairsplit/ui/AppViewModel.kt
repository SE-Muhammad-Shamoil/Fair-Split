package com.shamoil.fairsplit.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.shamoil.fairsplit.FairSplitApp
import com.shamoil.fairsplit.data.Activity
import com.shamoil.fairsplit.data.Totals
import com.shamoil.fairsplit.data.Contact
import com.shamoil.fairsplit.data.Guest
import com.shamoil.fairsplit.push.Push
import com.shamoil.fairsplit.data.Advance
import com.shamoil.fairsplit.data.Away
import com.shamoil.fairsplit.data.Excuse
import com.shamoil.fairsplit.data.ExcuseStatus
import com.shamoil.fairsplit.data.Expense
import com.shamoil.fairsplit.data.ExpenseGroup
import com.shamoil.fairsplit.data.Flat
import com.shamoil.fairsplit.data.LedgerRef
import com.shamoil.fairsplit.data.MediaKind
import com.shamoil.fairsplit.data.MediaMeta
import com.shamoil.fairsplit.data.Member
import com.shamoil.fairsplit.data.PairLedger
import com.shamoil.fairsplit.data.Settlement
import com.shamoil.fairsplit.data.SettlementStatus
import com.shamoil.fairsplit.data.UserProfile
import com.shamoil.fairsplit.data.DutyLog
import com.shamoil.fairsplit.data.CURRENCIES
import com.shamoil.fairsplit.data.Category
import com.shamoil.fairsplit.data.DEFAULT_CATEGORIES
import com.shamoil.fairsplit.data.DEFAULT_INCOME_CATEGORIES
import com.shamoil.fairsplit.data.DEFAULT_ACCOUNTS
import com.shamoil.fairsplit.data.EntryType
import com.shamoil.fairsplit.data.Budget
import com.shamoil.fairsplit.data.Goal
import com.shamoil.fairsplit.data.Account
import com.shamoil.fairsplit.domain.Validate
import com.shamoil.fairsplit.domain.Money
import com.shamoil.fairsplit.media.ImageSanitizer
import kotlinx.coroutines.tasks.await
import com.shamoil.fairsplit.data.DutyType
import com.shamoil.fairsplit.domain.Balances
import com.shamoil.fairsplit.domain.Duty
import com.shamoil.fairsplit.domain.DutyStats
import com.shamoil.fairsplit.media.LocalMedia
import com.shamoil.fairsplit.media.PhotoCompressor
import com.shamoil.fairsplit.media.VoiceRecorder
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * One ledger as screens see it: entries from [since] onwards (0 = everything), plus running
 * [totals]. Balances come from the totals once they're built, so they cover the whole history even
 * though only recent entries are loaded.
 */
data class LedgerData(
    val expenses: List<Expense> = emptyList(),
    val settlements: List<Settlement> = emptyList(),
    val totals: Totals? = null,
    val since: Long = 0L,
    val hasOlder: Boolean = false,
    val loading: Boolean = false,
) {
    val net: Map<String, Long> get() = if (totals?.built == true) totals.net else Balances.net(expenses, settlements)
    /** True when every entry is loaded (needed for exact pairwise debts). */
    val complete: Boolean get() = since <= 0L || !hasOlder
}

data class DutyBoard(val type: DutyType, val stats: DutyStats, val nextUp: List<String>, val lastAt: Long)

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
    private val hApp = app as FairSplitApp
    val repo = hApp.repo
    val localMedia: LocalMedia = hApp.localMedia
    val nearby = hApp.nearby

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    private fun <T> Flow<T>.state(initial: T): StateFlow<T> = stateIn(viewModelScope, SharingStarted.Eagerly, initial)

    companion object {
        /** Months of history each ledger loads at first, and per "Load older". */
        const val HISTORY_MONTHS = 6
        const val TOTALS_CHECK_MS = 7L * 24 * 60 * 60 * 1000

        /** Start of the month [months] before the month containing [from]. */
        fun monthsBack(months: Int, from: Long = System.currentTimeMillis()): Long =
            java.util.Calendar.getInstance().apply {
                timeInMillis = from
                set(java.util.Calendar.DAY_OF_MONTH, 1); set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
                add(java.util.Calendar.MONTH, -months)
            }.timeInMillis
    }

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

    val updater = com.shamoil.fairsplit.update.Updater(app)
    private val _update = MutableStateFlow<com.shamoil.fairsplit.ui.components.UpdateState>(com.shamoil.fairsplit.ui.components.UpdateState.Idle)
    val update: StateFlow<com.shamoil.fairsplit.ui.components.UpdateState> = _update
    private var downloaded: File? = null

    /** Looks for a newer release. [manual] = the user asked, so say when there's nothing new. */
    fun checkForUpdate(manual: Boolean) {
        viewModelScope.launch {
            try {
                val info = updater.check()
                if (info != null) _update.value = com.shamoil.fairsplit.ui.components.UpdateState.Available(info)
                else if (manual) say("You're on the latest version")
            } catch (e: Exception) {
                if (manual) say(e.message ?: "Couldn't check for updates")
            }
        }
    }

    fun startUpdate() {
        val info = when (val s = _update.value) {
            is com.shamoil.fairsplit.ui.components.UpdateState.Available -> s.info
            is com.shamoil.fairsplit.ui.components.UpdateState.Failed -> s.info
            else -> return
        }
        viewModelScope.launch {
            try {
                _update.value = com.shamoil.fairsplit.ui.components.UpdateState.Downloading(info, 0f)
                val apk = updater.download(info) { p ->
                    _update.value = com.shamoil.fairsplit.ui.components.UpdateState.Downloading(info, p)
                }
                downloaded = apk
                installIfAllowed(info)
            } catch (e: Exception) {
                _update.value = com.shamoil.fairsplit.ui.components.UpdateState.Failed(info, e.message ?: "Download failed. Check your internet.")
            }
        }
    }

    private fun installIfAllowed(info: com.shamoil.fairsplit.update.UpdateInfo) {
        val apk = downloaded ?: return
        if (updater.canInstall()) {
            _update.value = com.shamoil.fairsplit.ui.components.UpdateState.Idle
            updater.install(apk)
        } else {
            _update.value = com.shamoil.fairsplit.ui.components.UpdateState.NeedsPermission(info)
        }
    }

    fun allowInstalls() = updater.openInstallPermissionSettings()

    /** Called when the app comes back to the front, e.g. after the user switched the permission on. */
    fun resumeUpdate() {
        val s = _update.value
        if (s is com.shamoil.fairsplit.ui.components.UpdateState.NeedsPermission) installIfAllowed(s.info)
    }

    fun dismissUpdate() { _update.value = com.shamoil.fairsplit.ui.components.UpdateState.Idle }

    /** Which kind of ledger the Money tab shows; Home's tiles jump straight to one. */
    val moneyTab = MutableStateFlow(com.shamoil.fairsplit.ui.components.LedgerKind.GROUP)

    private val profile: StateFlow<UserProfile?> =
        uid.flatMapLatest { if (it == null) flowOf(null) else repo.user(it) }.state(null)

    private val flatId: StateFlow<String?> = profile.map { it?.flatId }.distinctUntilChanged().state(null)

    private val flatState: StateFlow<Pair<Flat?, Boolean>> =
        flatId.flatMapLatest { if (it == null) flowOf(null to false) else repo.flatWatch(it) }.state(null to false)
    val flat: StateFlow<Flat?> = flatState.map { it.first }.state(null)

    init {
        // Removed from the home (or it's gone): forget it so the join/create screen shows instead
        // of an endless loading spinner.
        viewModelScope.launch {
            flatState.collect { (_, denied) ->
                val u = uid.value
                val f = flatId.value
                if (!denied || u == null || f == null) return@collect
                // Re-check a few seconds later straight from the server before forgetting the home.
                kotlinx.coroutines.delay(4_000)
                if (flatId.value == f && repo.confirmDenied(f)) try { repo.clearMyFlat(u) } catch (_: Exception) {}
            }
        }
    }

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
    val dutyTypes: StateFlow<List<DutyType>> = perFlat(emptyList()) { repo.dutyTypes(it) }
        .let { s -> s.map { l -> l.sortedBy { it.createdAt } }.state(emptyList()) }
    val dutyLogs: StateFlow<List<DutyLog>> = perFlat(emptyList()) { repo.dutyLogs(it) }
    val away: StateFlow<List<Away>> = perFlat(emptyList()) { repo.away(it) }
    val excuses: StateFlow<List<Excuse>> = perFlat(emptyList()) { repo.excuses(it) }
    val advances: StateFlow<List<Advance>> = perFlat(emptyList()) { repo.advances(it) }
    val activity: StateFlow<List<Activity>> = perFlat(emptyList()) { repo.activity(it) }

    /** Home categories: built-ins plus the home's own. */
    private val homeCustom: StateFlow<List<Category>> = perFlat(emptyList()) { repo.categories(it, null) }
    val homeCategories: StateFlow<List<Category>> = homeCustom.map { custom ->
        DEFAULT_CATEGORIES + custom.filter { c -> DEFAULT_CATEGORIES.none { it.name.equals(c.name, true) } }
    }.state(DEFAULT_CATEGORIES)

    init {
        // Money shows in the home's currency everywhere.
        viewModelScope.launch {
            flat.collect { f -> Money.symbol = CURRENCIES.firstOrNull { it.first == f?.currency }?.second ?: "Rs" }
        }
        // First time in a home without a profile picture: copy the Google account photo, if any.
        viewModelScope.launch {
            combine(session, members) { s, m -> s to m }.collect { (s, m) ->
                if (s is Session.Ready && !googlePhotoTried) {
                    val mine = m.firstOrNull { it.uid == s.uid } ?: return@collect
                    googlePhotoTried = true
                    if (mine.photo.isEmpty()) copyGooglePhoto(s)
                }
            }
        }
    }
    private var googlePhotoTried = false

    // ---------- notifications ----------

    /** Whether this account wants notifications (on by default; a switch in Settings). */
    val notifyOn: StateFlow<Boolean> = perUser(true) { repo.notifyOn(it) }
    val pushAvailable: Boolean get() = Push.enabled(getApplication())
    private var pushRegisteredFor: String? = null

    init {
        // Once signed in to a home, store this phone's push token so others' updates can reach it.
        viewModelScope.launch {
            session.collect { s ->
                if (s is Session.Ready && pushAvailable && pushRegisteredFor != s.uid) {
                    pushRegisteredFor = s.uid
                    Push.token()?.let { t -> try { repo.saveFcmToken(s.uid, t) } catch (_: Exception) { pushRegisteredFor = null } }
                }
            }
        }
    }

    /** The one-time "turn on notifications" card on Home. */
    private val _notifyPromptSeen = MutableStateFlow(prefs.getBoolean("notify_prompt_seen", false))
    val notifyPromptSeen: StateFlow<Boolean> = _notifyPromptSeen
    fun dismissNotifyPrompt() { prefs.edit().putBoolean("notify_prompt_seen", true).apply(); _notifyPromptSeen.value = true }

    fun setNotifications(on: Boolean) {
        val u = uid.value ?: return
        launchAction(if (on) "Notifications on" else "Notifications off") {
            repo.setNotify(u, on)
            if (on) Push.token()?.let { repo.saveFcmToken(u, it) }
        }
    }

    /** Fire-and-forget: asks the push Worker to tell the others. Never affects the save itself. */
    private fun pushAbout(event: Push.Event, path: String, to: List<String> = emptyList()) {
        if (!pushAvailable) return
        viewModelScope.launch { Push.notify(getApplication(), event, path, to) }
    }

    private suspend fun copyGooglePhoto(s: Session.Ready) {
        val url = FirebaseAuth.getInstance().currentUser?.photoUrl?.toString() ?: return
        val b64 = withContext(Dispatchers.IO) {
            try { ImageSanitizer.fetchGooglePhoto(url)?.let { ImageSanitizer.toAvatar(it) } } catch (e: Exception) { null }
        } ?: return
        try { repo.setPhoto(s.flat.id, s.uid, b64) } catch (_: Exception) {}
    }

    val media: StateFlow<Map<String, MediaMeta>> = combine(flatId, uid) { f, u -> f to u }
        .flatMapLatest { (f, u) -> if (f == null || u == null) flowOf(emptyList()) else repo.media(f, u) }
        .map { l -> l.associateBy { it.id } }.state(emptyMap())

    init {
        viewModelScope.launch { media.collect { nearby.updateMetas(it.values.toList()) } }
    }

    val pairs: StateFlow<List<PairLedger>> = combine(flatId, uid) { f, u -> f to u }
        .flatMapLatest { (f, u) -> if (f == null || u == null) flowOf(emptyList()) else repo.pairs(f, u) }.state(emptyList())

    /**
     * A home member, or a contact shown like one (so names, avatars and rows work the same in a
     * contact's ledger).
     */
    fun member(id: String?): Member? {
        if (Contact.isKey(id)) {
            val c = contacts.value.firstOrNull { it.key == id } ?: return null
            return Member(c.key, c.name, "", c.colorIndex, "CONTACT", c.createdAt, virtual = true)
        }
        if (Guest.isKey(id)) {
            val gid = id!!.removePrefix(Guest.PREFIX)
            val name = groups.value.firstNotNullOfOrNull { it.guests[gid] } ?: return null
            return Member(id, name, "", (gid.hashCode() and 0x7fffffff) % 6, "GUEST", 0, virtual = true)
        }
        return members.value.firstOrNull { it.uid == id }
    }
    /** How a person is named on screen. Virtual people always read "Zara (virtual)". */
    fun name(id: String?): String = if (id == uid.value) "You" else member(id)?.displayName ?: "Someone"

    /** Groups this user belongs to. */
    val myGroups: StateFlow<List<ExpenseGroup>> = combine(groups, flat, uid) { gs, f, u ->
        if (f == null || u == null) emptyList() else gs.filter { u in it.members(f) }.sortedBy { it.createdAt }
    }.state(emptyList())

    // ---------- ledgers (paged) ----------

    /** How far back each ledger loads, keyed by ledger path. Starts at [HISTORY_MONTHS] months. */
    private val windows = mutableMapOf<String, MutableStateFlow<Long>>()
    private fun window(ref: LedgerRef) = windows.getOrPut(ref.basePath) { MutableStateFlow(monthsBack(HISTORY_MONTHS - 1)) }

    private fun ledgerFlow(ref: LedgerRef): Flow<LedgerData> = window(ref).flatMapLatest { since ->
        val older = kotlinx.coroutines.flow.flow { emit(false); emit(repo.hasOlder(ref, since)) }
        combine(repo.expensesSince(ref, since), repo.settlementsSince(ref, since), repo.totals(ref), older) { e, s, t, o ->
            checkTotals(ref, t)
            LedgerData(e.sortedByDescending { it.date }, s.sortedByDescending { it.createdAt }, t, since, o)
        }
    }

    private val ledgerCache = mutableMapOf<String, StateFlow<LedgerData>>()

    /**
     * Live data for one ledger, shared by every screen that shows it. The listener stops 5 s after
     * nothing is watching, so ledgers you've closed don't keep reading from the database.
     */
    fun ledger(ref: LedgerRef): StateFlow<LedgerData> =
        ledgerCache.getOrPut(ref.basePath) {
            ledgerFlow(ref).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LedgerData(since = window(ref).value, loading = true))
        }

    /** Loads [HISTORY_MONTHS] more months of this ledger. */
    fun loadOlder(ref: LedgerRef) {
        val w = window(ref)
        if (w.value <= 0L) return
        w.value = monthsBack(HISTORY_MONTHS, from = w.value)
    }

    /** Loads the whole history of this ledger (for exact pairwise debts). */
    fun loadAll(ref: LedgerRef) { window(ref).value = 0L }

    /** Makes sure every open ledger reaches back to [since] (for month-by-month screens). */
    fun ensureHistory(since: Long) {
        windows.values.forEach { if (it.value > since) it.value = since }
    }

    private val totalsChecked = mutableSetOf<String>()

    /**
     * Builds totals the first time a ledger is seen, and re-checks them against the full history
     * once a week per phone. That costs one full read a week instead of one every time the app opens,
     * and repairs any drift (two people editing the same expense offline, or a tampered document).
     */
    private fun checkTotals(ref: LedgerRef, t: Totals?) {
        val key = ref.basePath
        val stamp = "totals_checked_$key"
        val due = t?.built != true || System.currentTimeMillis() - prefs.getLong(stamp, 0L) > TOTALS_CHECK_MS
        if (!due || !totalsChecked.add(key)) return
        viewModelScope.launch {
            try {
                repo.rebuildTotals(ref, t)
                prefs.edit().putLong(stamp, System.currentTimeMillis()).apply()
            } catch (e: Exception) {
                totalsChecked.remove(key) // offline or denied: try again next time it's opened
            }
        }
    }

    val groupLedgers: StateFlow<Map<String, LedgerData>> = combine(myGroups.map { l -> l.filter { !it.archived } }, flatId) { g, f -> g to f }
        .flatMapLatest { (gs, f) ->
            if (f == null || gs.isEmpty()) flowOf(emptyMap())
            else combine(gs.map { g -> ledger(LedgerRef.Group(f, g.id)).map { g.id to it } }) { it.toMap() }
        }.state(emptyMap())

    // ---------- contacts (1-on-1 ledgers with people outside the app) ----------

    val contacts: StateFlow<List<Contact>> = uid.flatMapLatest { u -> if (u == null) flowOf(emptyList()) else repo.contacts(u) }
        .map { l -> l.sortedBy { it.name.lowercase() } }.state(emptyList())

    private val contactLedgers: Flow<Map<String, LedgerData>> = combine(contacts, uid) { c, u -> c to u }
        .flatMapLatest { (cs, u) ->
            if (u == null || cs.isEmpty()) flowOf(emptyMap())
            else combine(cs.map { c -> ledger(LedgerRef.WithContact(u, c.id)).map { c.key to it } }) { it.toMap() }
        }

    fun saveContact(c: Contact, onDone: (String) -> Unit = {}) {
        val u = uid.value ?: return
        val err = Validate.name(c.name)
        if (err != null) { say(err); return }
        launchAction(if (c.id.isEmpty()) "${c.name.trim()} added" else "Saved") {
            val color = if (c.id.isEmpty()) contacts.value.size % 6 else c.colorIndex
            onDone(repo.saveContact(u, c.copy(name = Validate.clean(c.name), colorIndex = color)))
        }
    }

    /** Adds someone who isn't on FairSplit to a group, so expenses can be split with them. */
    fun addGuest(groupId: String, name: String, onDone: (String) -> Unit = {}) {
        val s = ready() ?: return
        val err = Validate.name(name)
        if (err != null) { say(err); return }
        val g = groups.value.firstOrNull { it.id == groupId } ?: return
        if (g.guests.size >= Guest.MAX) { say("A group can have up to ${Guest.MAX} people who aren't on FairSplit"); return }
        launchAction("${Validate.clean(name)} added to ${g.name} as a virtual person") { onDone(repo.addGuest(s.flat.id, groupId, Validate.clean(name), s.uid)) }
    }

    /** Removes a guest, only once they're settled up (so nobody's balance silently changes meaning). */
    fun removeGuest(groupId: String, guestKey: String) {
        val s = ready() ?: return
        val owed = ledger(LedgerRef.Group(s.flat.id, groupId)).value.net[guestKey] ?: 0L
        if (owed != 0L) { say("Settle up with ${name(guestKey)} first"); return }
        launchAction("${name(guestKey)} removed") { repo.removeGuest(s.flat.id, groupId, guestKey) }
    }

    fun deleteContact(c: Contact, onDone: () -> Unit = {}) {
        val u = uid.value ?: return
        launchAction("${c.name} removed") { repo.deleteContact(u, c.id); onDone() }
    }

    /** 1-on-1 ledgers: with each home member, and with each of your contacts (keyed by contact key). */
    val pairLedgers: StateFlow<Map<String, LedgerData>> = combine(
        combine(pairs, flatId) { p, f -> p to f }.flatMapLatest { (ps, f) ->
            if (f == null || ps.isEmpty()) flowOf(emptyMap())
            else combine(ps.map { p -> ledger(LedgerRef.Pair(f, p.key)).map { p.key to it } }) { it.toMap() }
        },
        contactLedgers,
    ) { a, b -> a + b }.state(emptyMap())

    val personal: StateFlow<LedgerData> =
        uid.flatMapLatest { if (it == null) flowOf(LedgerData()) else ledger(LedgerRef.Personal(it)) }.state(LedgerData())

    // ---------- personal finance ----------

    private fun <T> perUser(empty: T, f: (String) -> Flow<T>): StateFlow<T> =
        uid.flatMapLatest { if (it == null) flowOf(empty) else f(it) }.state(empty)

    private val personalCustom: StateFlow<List<Category>> = perUser(emptyList()) { repo.categories(null, it) }
    val personalExpenseCategories: StateFlow<List<Category>> = personalCustom.map { c ->
        DEFAULT_CATEGORIES + listOf(Category("", "Savings", "savings", 1)) +
            c.filter { it.kind == EntryType.EXPENSE && DEFAULT_CATEGORIES.none { d -> d.name.equals(it.name, true) } }
    }.state(DEFAULT_CATEGORIES)
    val personalIncomeCategories: StateFlow<List<Category>> = personalCustom.map { c ->
        DEFAULT_INCOME_CATEGORIES + c.filter { it.kind == EntryType.INCOME && DEFAULT_INCOME_CATEGORIES.none { d -> d.name.equals(it.name, true) } }
    }.state(DEFAULT_INCOME_CATEGORIES)
    val budgets: StateFlow<List<Budget>> = perUser(emptyList()) { repo.budgets(it) }
    val goals: StateFlow<List<Goal>> = perUser(emptyList()) { repo.goals(it) }.let { s -> s.map { l -> l.sortedBy { it.createdAt } }.state(emptyList()) }
    val accounts: StateFlow<List<Account>> = perUser(emptyList()) { repo.accounts(it) }.let { s -> s.map { l -> l.sortedBy { it.createdAt } }.state(emptyList()) }
    val plannedIncome: StateFlow<Long> = profile.map { it?.plannedIncome ?: 0L }.state(0L)

    /** Account names to pick from: the user's own, or sensible defaults until they add some. */
    fun accountNames(): List<String> = accounts.value.map { it.name }.ifEmpty { DEFAULT_ACCOUNTS.map { it.first } }

    fun savePersonal(e: Expense, drafts: List<Draft>, onDone: () -> Unit) {
        val u = uid.value ?: return
        val f = flatId.value
        if (!rateLimit("personal-save", 800)) return
        launchAction("Saved") {
            val ids = if (f != null && drafts.isNotEmpty()) publishDrafts(session.value as Session.Ready, drafts, listOf(u)) else emptyList()
            repo.saveExpense(LedgerRef.Personal(u), e.copy(attachments = e.attachments + ids))
            onDone()
        }
    }

    fun savePersonalCategory(c: Category, onDone: () -> Unit = {}) {
        val u = uid.value ?: return
        launchAction("Category saved") { repo.saveCategory(null, u, c); onDone() }
    }

    fun deletePersonalCategory(c: Category) {
        val u = uid.value ?: return
        launchAction("Category removed") { repo.deleteCategory(null, u, c.id) }
    }

    /** Saves the budget split: planned income plus a monthly limit per category (0 removes it). */
    fun saveBudgetPlan(income: Long, limits: Map<String, Long>, onDone: () -> Unit = {}) {
        val u = uid.value ?: return
        val existing = budgets.value.map { it.category }.toSet()
        launchAction("Budget saved") {
            repo.setPlannedIncome(u, income)
            limits.forEach { (cat, limit) ->
                if (limit > 0) repo.saveBudget(u, Budget(cat, limit)) else if (cat in existing) repo.deleteBudget(u, cat)
            }
            onDone()
        }
    }

    fun saveGoal(g: Goal, onDone: () -> Unit = {}) {
        val u = uid.value ?: return
        launchAction(if (g.id.isEmpty()) "Goal added" else "Goal saved") { repo.saveGoal(u, g); onDone() }
    }

    fun deleteGoal(g: Goal) {
        val u = uid.value ?: return
        launchAction("Goal removed") { repo.deleteGoal(u, g.id) }
    }

    /** Puts money towards a goal. Also records it as "Savings" spending so budgets stay honest. */
    fun addToGoal(g: Goal, amount: Long, account: String) {
        val u = uid.value ?: return
        launchAction("Added ${Money.format(amount)} to ${g.name}") {
            repo.saveGoal(u, g.copy(saved = g.saved + amount))
            val ref = LedgerRef.Personal(u)
            repo.saveExpense(
                ref, Expense(
                    repo.newExpenseId(ref), "Saved for ${g.name}", amount, "Savings", System.currentTimeMillis(), "",
                    mapOf(u to amount), mapOf(u to amount), "PERSONAL", emptyList(), u, System.currentTimeMillis(),
                    entryType = EntryType.EXPENSE, account = account,
                )
            )
        }
    }

    fun saveAccount(a: Account, onDone: () -> Unit = {}) {
        val u = uid.value ?: return
        launchAction(if (a.id.isEmpty()) "Account added" else "Account saved") { repo.saveAccount(u, a); onDone() }
    }

    fun deleteAccount(a: Account) {
        val u = uid.value ?: return
        launchAction("Account removed") { repo.deleteAccount(u, a.id) }
    }

    /** Writes personal entries to a CSV file and opens the share sheet. Cells are formula-safe. */
    fun exportPersonalCsv(context: Context) {
        val u = uid.value ?: return
        viewModelScope.launch {
            try {
                val rows = repo.allEntries(LedgerRef.Personal(u)).first.sortedBy { it.date }
                if (rows.isEmpty()) { say("Nothing to export yet"); return@launch }
                val file = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                    val f = File(dir, "fairsplit-personal.csv")
                    val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                    f.bufferedWriter().use { w ->
                        w.write("Date,Type,Title,Category,Account,Amount,Note\n")
                        rows.forEach { e ->
                            w.write(listOf(
                                day.format(java.util.Date(e.date)), e.entryType.lowercase(), e.title, e.category, e.account,
                                Money.toInput(e.amount), e.note,
                            ).joinToString(",") { Validate.csvCell(it) })
                            w.write("\n")
                        }
                    }
                    f
                }
                val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", file)
                context.startActivity(android.content.Intent.createChooser(
                    android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/csv")
                        .putExtra(android.content.Intent.EXTRA_STREAM, uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    "Export personal ledger",
                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) { say("Couldn't export: ${e.message}") }
        }
    }

    /** My net across every shared ledger: positive = I'm owed. */
    val myNet: StateFlow<Long> = combine(groupLedgers, pairLedgers, uid) { g, p, u ->
        if (u == null) 0L else (g.values + p.values).sumOf { it.net[u] ?: 0L }
    }.state(0L)

    /** Each active duty: its rotation stats, who's up next and when it was last done. */
    val dutyBoards: StateFlow<List<DutyBoard>> = combine(dutyTypes, members, dutyLogs, away, excuses) { types, m, logs, a, e ->
        types.map { t ->
            val st = Duty.stats(t, m, logs, e)
            val mine = logs.filter { it.typeId == t.id }
            val last = mine.maxByOrNull { it.at }
            DutyBoard(t, st, Duty.nextUp(m, st, System.currentTimeMillis(), a, e, t.perTurn, last?.doers?.toSet() ?: emptySet()), last?.at ?: 0L)
        }
    }.state(emptyList())

    // ---------- actions ----------

    // Actions currently running, so a double tap can't submit the same thing twice.
    private val inFlight = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    private fun launchAction(success: String? = null, block: suspend () -> Unit) {
        val key = success ?: block.javaClass.name
        if (!inFlight.add(key)) return
        viewModelScope.launch {
            try {
                block()
                if (success != null) _messages.emit(success)
            } catch (e: Exception) {
                _messages.emit(friendlyError(e))
            } finally {
                inFlight.remove(key)
            }
        }
    }

    fun say(text: String) { _messages.tryEmit(text) }

    /** Plain words for errors; never show raw exception text to people. */
    private fun friendlyError(e: Exception): String {
        val m = e.message.orEmpty()
        return when {
            "PERMISSION_DENIED" in m -> "You don't have permission to do that here."
            "UNAVAILABLE" in m || "network" in m.lowercase() -> "You're offline. It'll sync when you're back online."
            "RESOURCE_EXHAUSTED" in m -> "Too many changes at once. Wait a moment and try again."
            m.isNotBlank() && m.length < 120 && !m.contains("Exception") -> m
            else -> "Something went wrong. Try again."
        }
    }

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

    /**
     * Adds or edits an expense. Anyone in a shared ledger can edit any expense; an edit is stamped
     * with who made it, and the people in the expense are notified either way.
     */
    fun saveExpense(ref: LedgerRef, e: Expense, drafts: List<Draft>, audience: List<String>, onDone: () -> Unit) {
        val s = ready() ?: return
        launchAction("Saved") {
            val ids = publishDrafts(s, drafts, audience)
            val isNew = ledger(ref).value.expenses.none { it.id == e.id }
            val saved = e.copy(
                attachments = e.attachments + ids,
                updatedBy = if (isNew) "" else s.uid,
                updatedAt = if (isNew) 0 else System.currentTimeMillis(),
            )
            repo.saveExpense(ref, saved)
            if (ref.isShared) {
                repo.log(s.flat.id, s.uid, if (isNew) "added ${e.title}" else "edited ${e.title}")
                pushAbout(Push.Event.EXPENSE, "${ref.expensesPath}/${e.id}")
            }
            onDone()
        }
    }

    fun deleteExpense(ref: LedgerRef, e: Expense, onDone: () -> Unit) {
        val s = ready() ?: return
        launchAction("Deleted") {
            repo.deleteExpense(ref, e.id)
            if (ref.isShared) {
                val people = (e.payers.keys + e.shares.keys).toList()
                val logId = repo.log(s.flat.id, s.uid, "deleted ${e.title} (${Money.format(e.amount)})", people)
                pushAbout(Push.Event.ACTIVITY, "flats/${s.flat.id}/activity/$logId")
            }
            onDone()
        }
    }

    /** Anyone in the ledger can record a payment between any two of its people. It counts at once. */
    fun addSettlement(ref: LedgerRef, from: String, to: String, amount: Long, method: String, note: String, drafts: List<Draft>, audience: List<String>, onDone: () -> Unit) {
        val s = ready() ?: return
        launchAction("Payment recorded") {
            val ids = publishDrafts(s, drafts, audience)
            val now = System.currentTimeMillis()
            val id = repo.addSettlement(ref, Settlement("", from, to, amount, method, SettlementStatus.CONFIRMED, note, ids, now, s.uid))
            if (ref.isShared) {
                repo.log(s.flat.id, s.uid, "recorded ${member(from)?.displayName ?: "someone"} paying ${member(to)?.displayName ?: "someone"} ${Money.format(amount)}")
                pushAbout(Push.Event.PAYMENT, "${ref.settlementsPath}/$id")
            }
            onDone()
        }
    }

    /** Saves changes to a payment. Anyone in the ledger can; it's stamped "edited by" them and the people in it are told. */
    fun editSettlement(ref: LedgerRef, old: Settlement, from: String, to: String, amount: Long, method: String, note: String, drafts: List<Draft>, audience: List<String>, onDone: () -> Unit) {
        val s = ready() ?: return
        launchAction("Payment updated") {
            val ids = publishDrafts(s, drafts, audience)
            val updated = old.copy(
                from = from, to = to, amount = amount, method = method, note = note,
                attachments = old.attachments + ids, status = SettlementStatus.CONFIRMED,
                updatedBy = s.uid, updatedAt = System.currentTimeMillis(),
            )
            repo.updateSettlement(ref, updated)
            if (ref.isShared) {
                repo.log(s.flat.id, s.uid, "edited the payment from ${member(from)?.displayName ?: "someone"} to ${member(to)?.displayName ?: "someone"} (${Money.format(amount)})")
                pushAbout(Push.Event.PAYMENT, "${ref.settlementsPath}/${old.id}")
            }
            onDone()
        }
    }

    fun deleteSettlement(ref: LedgerRef, p: Settlement) {
        val s = ready() ?: return
        launchAction("Payment removed") {
            repo.deleteSettlement(ref, p.id)
            if (!ref.isShared) return@launchAction
            val logId = repo.log(
                s.flat.id, s.uid,
                "removed the payment from ${member(p.from)?.displayName ?: "someone"} to ${member(p.to)?.displayName ?: "someone"} (${Money.format(p.amount)})",
                listOf(p.from, p.to),
            )
            pushAbout(Push.Event.ACTIVITY, "flats/${s.flat.id}/activity/$logId")
        }
    }

    fun saveGroup(g: ExpenseGroup, onDone: (String) -> Unit) {
        val s = ready() ?: return
        launchAction("Group saved") { val id = repo.saveGroup(s.flat.id, g, s.uid); onDone(id) }
    }

    fun openPair(other: String, onDone: (String) -> Unit) {
        val s = ready() ?: return
        launchAction { onDone(repo.ensurePair(s.flat.id, s.uid, other)) }
    }

    // duties

    private fun buyoutGroups() = groups.value.filter { it.buyoutEnabled && !it.archived }.map { it.id }.toSet()

    /** Marks a turn done. [doers] may differ from who was expected; credit follows the rules in Duty.complete. */
    fun markDuty(board: DutyBoard, doers: List<String>, note: String, drafts: List<Draft>, onDone: () -> Unit) {
        val s = ready() ?: return
        val expected = Duty.slotsFor(board.nextUp, advances.value, buyoutGroups())
        val c = Duty.complete(expected, doers, s.flat.soloCredit)
        launchAction("${board.type.name} marked done") {
            val ids = publishDrafts(s, drafts, s.flat.memberIds)
            val logId = repo.logDuty(
                s.flat.id, board.type, s.uid, board.nextUp, doers, c.credits, c.payments,
                advances.value, groups.value, note, ids,
            )
            onDone()
            // Tell whoever is up next. The board updates from the local cache right away.
            viewModelScope.launch {
                val next = kotlinx.coroutines.withTimeoutOrNull(5_000) {
                    dutyBoards.first { b -> b.any { it.type.id == board.type.id && it.lastAt > board.lastAt } }
                }?.firstOrNull { it.type.id == board.type.id }?.nextUp ?: return@launch
                pushAbout(Push.Event.DUTY, "flats/${s.flat.id}/dutyLogs/$logId", next.take(4))
            }
        }
    }

    fun saveDutyType(t: DutyType, onDone: () -> Unit = {}) {
        val s = ready() ?: return
        launchAction(if (t.id.isEmpty()) "${t.name} added" else "Saved") { repo.saveDutyType(s.flat.id, t, s.uid); onDone() }
    }

    fun deleteDutyLog(log: DutyLog) {
        val s = ready() ?: return
        launchAction("Removed") { repo.deleteDutyLog(s.flat.id, log.id) }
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
            val id = repo.requestExcuse(s.flat.id, s.uid, from, to, reason, ids)
            pushAbout(Push.Event.EXCUSE, "flats/${s.flat.id}/excuses/$id")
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

    /** Picks a new profile picture: decoded, checked and re-encoded before it's stored. */
    fun setPhoto(context: Context, uri: Uri) {
        val s = ready() ?: return
        if (!rateLimit("photo", 5_000)) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { ImageSanitizer.readCapped(it) }
                        ?: throw ImageSanitizer.RejectedImage("Couldn't open that picture.")
                    Result.success(ImageSanitizer.toAvatar(bytes))
                } catch (e: Exception) { Result.failure(e) }
            }
            result.fold(
                onSuccess = { b64 -> try { repo.setPhoto(s.flat.id, s.uid, b64); say("Profile picture updated") } catch (e: Exception) { say("Couldn't save the picture") } },
                onFailure = { say(it.message ?: "Couldn't use that picture") },
            )
        }
    }

    fun removePhoto() {
        val s = ready() ?: return
        launchAction("Profile picture removed") { repo.setPhoto(s.flat.id, s.uid, "") }
    }

    fun useGooglePhoto() {
        val s = ready() ?: return
        viewModelScope.launch {
            copyGooglePhoto(s)
            say(if (FirebaseAuth.getInstance().currentUser?.photoUrl != null) "Using your Google photo" else "Your Google account has no photo")
        }
    }

    fun setCurrency(code: String) = updateSettings(mapOf("currency" to code))

    fun saveHomeCategory(c: Category, onDone: () -> Unit = {}) {
        val s = ready() ?: return
        launchAction("Category saved") { repo.saveCategory(s.flat.id, null, c); onDone() }
    }

    fun deleteHomeCategory(c: Category) {
        val s = ready() ?: return
        launchAction("Category removed") { repo.deleteCategory(s.flat.id, null, c.id) }
    }

    fun regenerateInvite() {
        val s = ready() ?: return
        if (!rateLimit("invite", 10_000)) return
        launchAction("New invite code made. The old one no longer works.") { repo.regenerateInvite(s.flat.id, s.flat.inviteCode) }
    }

    fun removeMember(uid: String) {
        val s = ready() ?: return
        if (s.flat.adminId != s.uid || uid == s.uid) return
        launchAction("${name(uid)} removed") { repo.removeMember(s.flat.id, uid, s.uid) }
    }

    fun leaveHome() {
        val s = ready() ?: return
        stopSync()
        launchAction("You left ${s.flat.name}") { repo.leaveFlat(s.flat.id, s.uid, s.flat) }
    }

    /**
     * Deletes the account: leaves the home, erases personal data, then deletes the sign-in.
     * Shared expenses stay in the home, because other people's balances depend on them.
     */
    fun deleteAccount(onDone: () -> Unit) {
        val u = uid.value ?: return
        val s = ready()
        stopSync()
        viewModelScope.launch {
            try {
                if (s != null) repo.leaveFlat(s.flat.id, s.uid, s.flat)
                repo.deletePersonalData(u)
                localMedia.clearAll()
                FirebaseAuth.getInstance().currentUser?.delete()?.await()
                onDone()
            } catch (e: Exception) {
                say("Your data was removed. To finish deleting the sign-in, sign out, sign in again and retry.")
                FirebaseAuth.getInstance().signOut()
            }
        }
    }

    // Simple per-action throttle so repeated taps can't flood the database.
    private val lastAction = mutableMapOf<String, Long>()
    private fun rateLimit(key: String, gapMs: Long): Boolean {
        val now = System.currentTimeMillis()
        val last = lastAction[key] ?: 0L
        if (now - last < gapMs) { say("Please wait a moment and try again"); return false }
        lastAction[key] = now
        return true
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
                // Contacts aren't app users, so they're never in a file's audience.
                MediaMeta(d.id, d.kind, sha, size, s.uid, (audience.filterNot { Contact.isKey(it) } + s.uid).distinct(), listOf(s.uid), d.thumb, d.durationMs, System.currentTimeMillis()),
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
