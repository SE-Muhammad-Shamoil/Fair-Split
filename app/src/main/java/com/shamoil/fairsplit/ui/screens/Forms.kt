package com.shamoil.fairsplit.ui.screens

import com.shamoil.fairsplit.ui.components.MoneyText
import androidx.compose.ui.text.style.TextOverflow
import com.shamoil.fairsplit.ui.components.FitText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.shamoil.fairsplit.data.ExpenseGroup
import com.shamoil.fairsplit.data.GROUP_ICONS
import com.shamoil.fairsplit.data.LedgerRef
import com.shamoil.fairsplit.domain.Money
import com.shamoil.fairsplit.ui.AppViewModel
import com.shamoil.fairsplit.ui.Draft
import com.shamoil.fairsplit.ui.components.AppCard
import com.shamoil.fairsplit.ui.components.AmountField
import com.shamoil.fairsplit.ui.components.SoftField
import com.shamoil.fairsplit.ui.components.AttachmentPicker
import com.shamoil.fairsplit.ui.components.AttachmentList
import com.shamoil.fairsplit.ui.components.Caption
import com.shamoil.fairsplit.ui.components.ChoiceChips
import com.shamoil.fairsplit.ui.components.ErrorText
import com.shamoil.fairsplit.domain.Validate
import com.shamoil.fairsplit.ui.components.FormAction
import com.shamoil.fairsplit.ui.components.MemberPicker
import com.shamoil.fairsplit.ui.components.Row2
import com.shamoil.fairsplit.ui.components.IconText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import com.shamoil.fairsplit.ui.components.ScreenScaffold
import com.shamoil.fairsplit.ui.components.SectionLabel
import com.shamoil.fairsplit.ui.theme.Space

private val METHODS = listOf("Cash", "Bank transfer", "JazzCash", "Easypaisa")

@Composable
fun SettleScreen(vm: AppViewModel, ref: LedgerRef, from0: String?, to0: String?, amount0: Long, nav: Nav, snackbar: SnackbarHostState, editId: String? = null) {
    val ledger by vm.ledger(ref).collectAsState()
    val existing = editId?.let { id -> ledger.settlements.firstOrNull { it.id == id } }
    val uid by vm.uid.collectAsState()
    val flat by vm.flat.collectAsState()
    val groups by vm.groups.collectAsState()
    vm.members.collectAsState().value
    vm.contacts.collectAsState().value
    val me = uid ?: return
    val f = flat ?: return
    val people = when (ref) {
        is LedgerRef.Group -> groups.firstOrNull { it.id == ref.groupId }?.everyone(f) ?: listOf(me)
        is LedgerRef.Pair -> ref.pairKey.split("_")
        is LedgerRef.Personal -> listOf(me)
        is LedgerRef.WithContact -> listOf(me, ref.key)
    }

    var from by rememberSaveable { mutableStateOf(from0?.takeIf { it.isNotEmpty() } ?: me) }
    var to by rememberSaveable { mutableStateOf(to0?.takeIf { it.isNotEmpty() } ?: people.firstOrNull { it != me } ?: me) }
    var amount by rememberSaveable { mutableStateOf(if (amount0 > 0) Money.toInput(amount0) else "") }
    var method by rememberSaveable { mutableStateOf(METHODS[0]) }
    var note by rememberSaveable { mutableStateOf("") }
    // Editing: fill the form from the saved payment once it's loaded.
    var loaded by rememberSaveable { mutableStateOf(editId == null) }
    LaunchedEffect(existing) {
        if (!loaded && existing != null) {
            from = existing.from; to = existing.to; amount = Money.toInput(existing.amount)
            method = existing.method.takeIf { it in METHODS } ?: METHODS[0]; note = existing.note; loaded = true
        }
    }
    val drafts = remember { mutableStateListOf<Draft>() }
    var error by remember { mutableStateOf<String?>(null) }

    fun save() {
        val a = Money.parse(amount)
        error = when {
            a == null || a <= 0 -> "Enter an amount"
            from == to -> "Pick two different people"
            else -> null
        }
        if (error != null) return
        if (existing != null) vm.editSettlement(ref, existing, from, to, a!!, method, note.trim(), drafts.toList(), people) { nav.back() }
        else vm.addSettlement(ref, from, to, a!!, method, note.trim(), drafts.toList(), people) { nav.back() }
    }

    ScreenScaffold(
        if (editId != null) "Edit payment" else "Record a payment", onBack = nav::back, snackbar = snackbar,
        action = FormAction(if (editId != null) "Save changes" else "Save payment", error, onClick = ::save),
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            SectionLabel("Who paid")
            ChoiceChips(people, from, { vm.name(it) }, { from = it })
            SectionLabel("Who received")
            ChoiceChips(people, to, { vm.name(it) }, { to = it })
            AmountField(amount, { amount = it }, label = "Amount")
            SectionLabel("How")
            ChoiceChips(METHODS, method, { it }, { method = it })
            SoftField(note, { note = it }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth())
            SectionLabel("Screenshot or voice note")
            AttachmentPicker(vm, drafts)
            if (existing != null) {
                AttachmentList(vm, existing.attachments)
                Caption("Balances update straight away. It shows as edited, and ${if (me == from || me == to) "the other person is" else "${vm.name(from)} and ${vm.name(to)} are"} notified.")
            } else {
                Caption("It counts straight away. ${if (me == from || me == to) "The other person is" else "${vm.name(from)} and ${vm.name(to)} are"} notified, and anyone in this ledger can edit or remove it if it's wrong.")
            }
        }
    }
}

@Composable
fun GroupEditScreen(vm: AppViewModel, groupId: String?, nav: Nav, snackbar: SnackbarHostState) {
    val uid by vm.uid.collectAsState()
    val flat by vm.flat.collectAsState()
    val groups by vm.groups.collectAsState()
    val members by vm.members.collectAsState()
    val me = uid ?: return
    val f = flat ?: return
    val existing = groups.firstOrNull { it.id == groupId }

    var name by rememberSaveable { mutableStateOf("") }
    var icon by rememberSaveable { mutableStateOf("home") }
    var allMembers by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf(me)) }
    var buyout by rememberSaveable { mutableStateOf(false) }
    var simplify by rememberSaveable { mutableStateOf(true) }
    var holder by rememberSaveable { mutableStateOf(me) }
    var archived by rememberSaveable { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(groupId == null) }
    var error by remember { mutableStateOf<String?>(null) }
    var addingGuest by remember { mutableStateOf(false) }
    if (addingGuest && existing != null) {
        PersonNameDialog(
            title = "Add virtual person",
            body = "A virtual person is someone who isn't on FairSplit. Everyone in ${existing.name} can split expenses with them, and they're always marked as virtual.",
            onDismiss = { addingGuest = false },
        ) { n -> vm.addGuest(existing.id, n); addingGuest = false }
    }

    LaunchedEffect(existing) {
        if (!loaded && existing != null) {
            name = existing.name; icon = existing.icon; allMembers = existing.allMembers
            selected = existing.memberIds.toSet(); buyout = existing.buyoutEnabled; simplify = existing.simplifyDebts
            holder = existing.fundHolderId ?: f.adminId; archived = existing.archived; loaded = true
        }
    }

    fun save() {
        Validate.name(name, "group name")?.let { error = it; return }
        val ids = if (allMembers) emptyList() else selected.toList()
        if (!allMembers && ids.size < 2) { error = "A group needs at least 2 people"; return }
        val g = ExpenseGroup(
            id = existing?.id ?: "", name = name.trim(), icon = icon, memberIds = ids, allMembers = allMembers,
            buyoutEnabled = buyout, fundHolderId = holder, archived = archived, createdAt = existing?.createdAt ?: 0, simplifyDebts = simplify,
            guests = existing?.guests ?: emptyMap(),
        )
        vm.saveGroup(g) { nav.back() }
    }

    ScreenScaffold(if (existing == null) "New group" else "Edit group", onBack = nav::back, snackbar = snackbar, action = FormAction("Save group", error, onClick = ::save)) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            SoftField(
                name, { name = it }, label = { Text("Group name") }, placeholder = { Text("Kitchen") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            SectionLabel("Icon")
            ChoiceChips(GROUP_ICONS, icon, { it.replaceFirstChar { c -> c.uppercase() } }, { icon = it })
            SectionLabel("Members")
            SwitchRow("Everyone in the home", "People who join later are added automatically", allMembers) { allMembers = it }
            if (!allMembers) MemberPicker(members, selected, { u -> selected = if (u in selected) selected - u else selected + u })
            if (existing != null) {
                SectionLabel("Virtual people")
                Caption("People in this group who don't use the app. Everyone here can split expenses with them.")
                existing.guests.entries.sortedBy { it.value.lowercase() }.forEach { (id, n) ->
                    val key = com.shamoil.fairsplit.data.Guest.keyOf(id)
                    Row2({ Text(n, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis); Spacer(Modifier.width(Space.xs)); com.shamoil.fairsplit.ui.components.VirtualTag() }, { TextButton(onClick = { vm.removeGuest(existing.id, key) }) { FitText("Remove") } })
                }
                TextButton(onClick = { addingGuest = true }) { IconText(Icons.Filled.Add, "Add virtual person") }
            }
            SectionLabel("Balances")
            SwitchRow("Simplify debts", "Show the fewest payments that settle everyone, instead of every person-to-person debt", simplify) { simplify = it }
            SectionLabel("Duty buy-out")
            SwitchRow("Allow buy-out in this group", "Members can pay in advance for others to cover their duty", buyout) { buyout = it }
            if (buyout) {
                Caption("Who holds the duty fund cash")
                val pool = if (allMembers) f.memberIds else selected.toList()
                ChoiceChips(pool, holder, { vm.name(it) }, { holder = it })
            }
            if (existing != null) {
                SectionLabel("Archive")
                SwitchRow("Archived", "Hide the group once it's settled. Its history is kept.", archived) { archived = it }
            }
        }
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Caption(subtitle)
        }
        Switch(checked, onChange)
    }
}

@Composable
fun BuyoutScreen(vm: AppViewModel, groupId: String, nav: Nav, snackbar: SnackbarHostState) {
    val uid by vm.uid.collectAsState()
    val groups by vm.groups.collectAsState()
    val advances by vm.advances.collectAsState()
    vm.members.collectAsState().value
    val me = uid ?: return
    val g = groups.firstOrNull { it.id == groupId } ?: return

    var amount by rememberSaveable { mutableStateOf("") }
    var slots by rememberSaveable { mutableStateOf("5") }
    var error by remember { mutableStateOf<String?>(null) }
    val mine = advances.filter { it.buyerId == me && it.groupId == groupId }

    fun submit() {
        val a = Money.parse(amount); val s = slots.toIntOrNull()
        error = when {
            a == null || a <= 0 -> "Enter the amount"
            s == null || s <= 0 -> "Enter how many turns"
            s > 999 -> "That's too many turns. Use 999 or fewer."
            a < s -> "Pay at least ${Money.format(s.toLong())} so each turn is worth something"
            else -> null
        }
        if (error == null) vm.addAdvance(groupId, a!!, s!!) { nav.back() }
    }

    ScreenScaffold("Pay an advance", onBack = nav::back, snackbar = snackbar, action = FormAction("Pay advance", error, onClick = ::submit)) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Caption(
                "Pay in advance and when it's your turn, your slot is offered to the others as paid cover. " +
                    "Whoever does it gets paid from the fund and you get the duty credit. Unused slots carry forward."
            )
            AppCard {
                LabelValue("Group", g.name)
                LabelValue("Fund held by", vm.name(g.fundHolderId))
            }
            AmountField(amount, { amount = it }, label = "Amount you're paying")
            SoftField(
                slots, { slots = it.filter(Char::isDigit).take(3) }, label = { Text("Number of duty slots") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            val a = Money.parse(amount); val s = slots.toIntOrNull()
            if (a != null && s != null && s > 0) Caption("${Money.format(a / s)} per slot")
            Caption("Hand the money to ${vm.name(g.fundHolderId)} yourself. The app only keeps the record.")

            if (mine.isNotEmpty()) {
                SectionLabel("Your advances")
                mine.sortedByDescending { it.createdAt }.forEach { adv ->
                    AppCard {
                        Row2({ MoneyText(adv.amount) }, { FitText("${adv.remaining} of ${adv.slots} left") })
                        Caption("${Money.format(adv.perSlot)} per slot · paid ${fmtDay(adv.createdAt)}")
                    }
                }
            }
        }
    }
}

/** A label that stays whole on the left, and a value on the right that takes the rest and ends in "…". */
@Composable
private fun LabelValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, maxLines = 1)
        Spacer(Modifier.width(Space.md))
        Text(value, Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
