package com.shamoil.fairsplit.ui.screens

import androidx.compose.material.icons.filled.DeleteOutline
import com.shamoil.fairsplit.ui.components.edge
import com.shamoil.fairsplit.ui.components.categoryColors
import androidx.compose.ui.text.style.TextOverflow
import com.shamoil.fairsplit.ui.components.FitText
import androidx.compose.foundation.layout.Arrangement
import com.shamoil.fairsplit.ui.components.softChipColors
import com.shamoil.fairsplit.ui.components.SoftField
import com.shamoil.fairsplit.domain.Limits
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import com.shamoil.fairsplit.data.Expense
import com.shamoil.fairsplit.data.PairLedger
import com.shamoil.fairsplit.ui.components.LedgerKind
import com.shamoil.fairsplit.ui.components.LedgerTag
import com.shamoil.fairsplit.ui.components.Motion
import com.shamoil.fairsplit.ui.components.appear
import com.shamoil.fairsplit.ui.components.bob
import com.shamoil.fairsplit.ui.components.categoryIcon
import com.shamoil.fairsplit.ui.components.colors
import com.shamoil.fairsplit.ui.components.IconText
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import com.shamoil.fairsplit.domain.Validate
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shamoil.fairsplit.data.ExpenseKind
import com.shamoil.fairsplit.data.LedgerRef
import com.shamoil.fairsplit.domain.Balances
import com.shamoil.fairsplit.domain.Money
import com.shamoil.fairsplit.ui.AppViewModel
import com.shamoil.fairsplit.ui.LedgerData
import com.shamoil.fairsplit.ui.components.AppCard
import com.shamoil.fairsplit.ui.components.Avatar
import com.shamoil.fairsplit.ui.components.AttachmentList
import com.shamoil.fairsplit.ui.components.Caption
import com.shamoil.fairsplit.ui.components.IconText
import com.shamoil.fairsplit.ui.components.EmptyState
import com.shamoil.fairsplit.ui.components.IconBadge
import com.shamoil.fairsplit.ui.components.MemberRow
import com.shamoil.fairsplit.ui.components.MoneyText
import com.shamoil.fairsplit.ui.components.Pill
import com.shamoil.fairsplit.ui.components.Row2
import com.shamoil.fairsplit.ui.components.ScreenScaffold
import com.shamoil.fairsplit.ui.components.SectionLabel
import com.shamoil.fairsplit.ui.components.VSpace
import com.shamoil.fairsplit.ui.components.groupIcon
import com.shamoil.fairsplit.ui.theme.LocalStatus
import com.shamoil.fairsplit.ui.theme.Space
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val dayFmt = SimpleDateFormat("d MMM", Locale.US)
fun fmtDay(t: Long): String = dayFmt.format(Date(t))

fun monthStart(t: Long = System.currentTimeMillis()): Long = Calendar.getInstance().apply {
    timeInMillis = t; set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

fun balanceLabel(n: Long) = when {
    n > 0 -> "You're owed"
    n < 0 -> "You owe"
    else -> "Settled"
}

fun plural(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"

/** Money tab: a switcher for the three kinds of ledger, each explained in its own colour. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneyScreen(vm: AppViewModel, padding: PaddingValues, nav: Nav) {
    val uid by vm.uid.collectAsState()
    val flat by vm.flat.collectAsState()
    val groups by vm.myGroups.collectAsState()
    val groupLedgers by vm.groupLedgers.collectAsState()
    val pairLedgers by vm.pairLedgers.collectAsState()
    val members by vm.members.collectAsState()
    val personal by vm.personal.collectAsState()
    val contacts by vm.contacts.collectAsState()
    var addingContact by remember { mutableStateOf(false) }
    val me = uid ?: return
    val f = flat ?: return
    val tab by vm.moneyTab.collectAsState()
    if (addingContact) {
        PersonNameDialog(
            title = "Add virtual person",
            body = "A virtual person is someone who isn't on FairSplit or isn't in your home. Only you can see them and your ledger with them, and they're always marked as virtual.",
            onDismiss = { addingContact = false },
        ) { name ->
            addingContact = false
            vm.saveContact(com.shamoil.fairsplit.data.Contact("", name, 0, 0)) { id -> nav.ledger(LedgerRef.WithContact(me, id)) }
        }
    }

    Column(Modifier.fillMaxSize().padding(padding)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.sm)) {
            LedgerKind.entries.forEachIndexed { i, k ->
                SegmentedButton(
                    selected = tab == k,
                    onClick = { vm.moneyTab.value = k },
                    shape = SegmentedButtonDefaults.itemShape(i, LedgerKind.entries.size),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = k.colors().first, activeContentColor = k.colors().second,
                        activeBorderColor = k.colors().first, inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    // No icon or tick: three labels share the width, so each keeps its whole word.
                    icon = {},
                    label = { FitText(k.title) },
                )
            }
        }
        AnimatedContent(
            tab,
            transitionSpec = {
                val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                (fadeIn(tween(Motion.MEDIUM)) + slideInHorizontally(tween(Motion.MEDIUM)) { it / 6 * dir }) togetherWith
                    (fadeOut(tween(Motion.SHORT)) + slideOutHorizontally(tween(Motion.MEDIUM)) { -it / 6 * dir })
            },
            label = "ledgerKind",
        ) { kind ->
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Space.lg, top = Space.sm, end = Space.lg, bottom = Space.fabClearance),
                verticalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                item { KindIntro(kind) }
                when (kind) {
                    LedgerKind.GROUP -> {
                        val active = groups.filter { !it.archived }
                        itemsIndexed(active, key = { _, g -> g.id }) { i, g ->
                            val bal = groupLedgers[g.id]?.net?.get(me) ?: 0L
                            val (bg, fg) = LedgerKind.GROUP.colors()
                            AppCard(Modifier.appear(i), onClick = { nav.ledger(LedgerRef.Group(f.id, g.id)) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconBadge(groupIcon(g.icon), size = 48.dp, container = bg, tint = fg)
                                    Spacer(Modifier.width(Space.md))
                                    Column(Modifier.weight(1f)) {
                                        Text(g.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Caption(plural(g.members(f).size, "member") + if (g.buyoutEnabled) " · buy-out on" else "")
                                    }
                                    BalanceColumn(bal)
                                }
                            }
                        }
                        item {
                            FilledTonalButton(onClick = { nav.groupEdit() }, modifier = Modifier.fillMaxWidth()) { IconText(Icons.Filled.Add, "New group") }
                        }
                        val archived = groups.count { it.archived }
                        if (archived > 0) item { Caption("${plural(archived, "archived group")} hidden") }
                    }
                    LedgerKind.PAIR -> {
                        val others = members.filter { it.uid != me }
                        if (others.isEmpty() && contacts.isEmpty()) item {
                            EmptyState("No 1-on-1 ledgers yet", "Everyone who joins your home gets a 1-on-1 ledger with you here. For anyone else, add them below.")
                        }
                        if (others.isNotEmpty()) item { SectionLabel("In your home") }
                        itemsIndexed(others, key = { _, m -> "p" + m.uid }) { i, m ->
                            val bal = pairLedgers[PairLedger.keyOf(me, m.uid)]?.net?.get(me) ?: 0L
                            AppCard(Modifier.appear(i), onClick = { vm.openPair(m.uid) { nav.ledger(LedgerRef.Pair(f.id, it)) } }) {
                                MemberRow(m, subtitle = "You and ${m.name.substringBefore(' ')}") { BalanceColumn(bal) }
                            }
                        }
                        // Virtual people (not on FairSplit): a private ledger only you keep.
                        item { SectionLabel("Virtual people") }
                        itemsIndexed(contacts, key = { _, c -> "c" + c.id }) { i, c ->
                            val bal = pairLedgers[c.key]?.net?.get(me) ?: 0L
                            AppCard(Modifier.appear(others.size + i), onClick = { nav.ledger(LedgerRef.WithContact(me, c.id)) }) {
                                MemberRow(vm.member(c.key), subtitle = "Only you see this ledger") { BalanceColumn(bal) }
                            }
                        }
                        item {
                            FilledTonalButton(onClick = { addingContact = true }, modifier = Modifier.fillMaxWidth()) { IconText(Icons.Filled.PersonAdd, "Add virtual person") }
                        }
                    }
                    LedgerKind.MINE -> {
                        val thisMonth = personal.expenses.filter { it.date >= monthStart() && it.entryType != com.shamoil.fairsplit.data.EntryType.INCOME }
                        item {
                            AppCard(Modifier.appear(0), onClick = { nav.ledger(LedgerRef.Personal(me)) }) {
                                Caption("Spent this month")
                                MoneyText(thisMonth.sumOf { it.amount }, style = MaterialTheme.typography.headlineMedium, animate = true)
                                Caption(plural(thisMonth.size, "entry", "entries") + " · tap to see all")
                            }
                        }
                        if (personal.expenses.isNotEmpty()) item { SectionLabel("Latest") }
                        itemsIndexed(personal.expenses.take(5), key = { _, e -> "m" + e.id }) { i, e ->
                            ExpenseRow(vm, e, LedgerRef.Personal(me), me, Modifier.appear(i + 1)) { nav.expense(LedgerRef.Personal(me), e.id) }
                        }
                    }
                }
            }
        }
    }
}

/** The coloured card at the top of each Money tab that says what this kind of ledger is for. */
@Composable
private fun KindIntro(kind: LedgerKind) {
    val (bg, fg) = kind.colors()
    AppCard(container = bg) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(kind.icon, null, Modifier.size(36.dp).bob(Motion.FLOAT_SMALL), tint = fg)
            Spacer(Modifier.width(Space.md))
            Column {
                Text(
                    when (kind) {
                        LedgerKind.GROUP -> "Group ledgers"
                        LedgerKind.PAIR -> "1-on-1 ledgers"
                        LedgerKind.MINE -> "Personal ledger"
                    },
                    style = MaterialTheme.typography.titleMedium, color = fg,
                )
                Caption(
                    when (kind) {
                        LedgerKind.GROUP -> "Shared costs like rent, bills or the kitchen, split between the group's members."
                        LedgerKind.PAIR -> "Loans and favours between you and one person. Nobody else can see these."
                        LedgerKind.MINE -> "Your own spending, for your records. Nobody else can see it."
                    },
                    color = fg,
                )
            }
        }
    }
}

@Composable
private fun BalanceColumn(bal: Long) {
    Column(horizontalAlignment = Alignment.End) {
        MoneyText(bal, signed = true, colored = true, style = MaterialTheme.typography.titleSmall, animate = true)
        Caption(balanceLabel(bal))
    }
}

private val monthHeader = java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.US)
private val dayNum = java.text.SimpleDateFormat("d", java.util.Locale.US)
private val monShort = java.text.SimpleDateFormat("MMM", java.util.Locale.US)

/**
 * One expense, Splitwise-style: date block, category icon, title, who paid, and on the right what
 * it means for you ("you lent" / "you borrowed" / "not involved").
 */
@Composable
fun ExpenseRow(vm: AppViewModel, e: Expense, ref: LedgerRef, me: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val status = LocalStatus.current
    AppCard(modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                FitText(monShort.format(java.util.Date(e.date)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FitText(dayNum.format(java.util.Date(e.date)), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.width(Space.sm))
            val (catBg, catFg) = categoryColors(e.category)
            IconBadge(
                if (e.kind == ExpenseKind.DUTY_COVER) Icons.Filled.Wallet else categoryIcon(e.category),
                container = catBg, tint = catFg,
            )
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text(e.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val payer = e.payers.keys.singleOrNull()
                Caption(
                    if (ref is LedgerRef.Personal) e.category
                    else (if (payer != null) "${vm.name(payer)} paid ${Money.format(e.amount)}" else "${e.payers.size} people paid ${Money.format(e.amount)}")
                )
            }
            if (e.attachments.isNotEmpty()) {
                Icon(Icons.Filled.AttachFile, "Has attachments", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(Space.xs))
            }
            Column(horizontalAlignment = Alignment.End) {
                if (ref is LedgerRef.Personal) {
                    MoneyText(e.amount, style = MaterialTheme.typography.titleSmall)
                } else {
                    val impact = Balances.myImpact(e, me)
                    when {
                        impact > 0 -> { Caption("you lent", color = status.positive); MoneyText(impact, style = MaterialTheme.typography.titleSmall, plainColor = status.positive) }
                        impact < 0 -> { Caption("you borrowed", color = status.warning); MoneyText(-impact, style = MaterialTheme.typography.titleSmall, plainColor = status.warning) }
                        else -> Caption("not involved")
                    }
                }
            }
        }
    }
}

/** A friendly reminder to share in WhatsApp or anywhere: no pressure, just the number. */
fun remind(context: android.content.Context, name: String, amount: Long, where: String) {
    val text = "Hi $name, a gentle reminder from FairSplit: you owe me ${Money.format(amount)} for $where. Thanks!"
    context.startActivity(android.content.Intent.createChooser(
        android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text),
        "Send a reminder",
    ))
}

/** One ledger: group, 1-on-1 or personal. Opens with a header in that kind's colour. */
@Composable
fun LedgerScreen(vm: AppViewModel, ref: LedgerRef, nav: Nav, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val uid by vm.uid.collectAsState()
    val flat by vm.flat.collectAsState()
    val groups by vm.groups.collectAsState()
    val advances by vm.advances.collectAsState()
    vm.members.collectAsState().value
    val data by vm.ledger(ref).collectAsState()
    val me = uid ?: return
    val f = flat ?: return
    val status = LocalStatus.current

    val group = (ref as? LedgerRef.Group)?.let { r -> groups.firstOrNull { it.id == r.groupId } }
    val kind = when (ref) {
        is LedgerRef.Group -> LedgerKind.GROUP
        is LedgerRef.Pair -> LedgerKind.PAIR
        is LedgerRef.Personal -> LedgerKind.MINE
        is LedgerRef.WithContact -> LedgerKind.PAIR
    }
    val title = when (ref) {
        is LedgerRef.Group -> group?.name ?: "Group"
        is LedgerRef.Pair -> "You and ${vm.name(ref.pairKey.split("_").firstOrNull { it != me })}"
        is LedgerRef.Personal -> "Personal"
        is LedgerRef.WithContact -> "You and ${vm.name(ref.key)}"
    }
    val people: List<String> = when (ref) {
        is LedgerRef.Group -> group?.everyone(f) ?: emptyList()
        is LedgerRef.Pair -> ref.pairKey.split("_")
        is LedgerRef.Personal -> listOf(me)
        is LedgerRef.WithContact -> listOf(me, ref.key)
    }
    val net = data.net
    val simplify = group?.simplifyDebts ?: true
    // Exact pairwise debts need every entry, so that view loads the full history first.
    LaunchedEffect(simplify, ref) { if (!simplify) vm.loadAll(ref) }
    val showPairwise = !simplify && data.complete
    val debts = if (showPairwise) Balances.pairwise(data.expenses, data.settlements) else Balances.simplify(net)
    val mine = debts.filter { it.from == me || it.to == me }
    val others = debts.filter { it.from != me && it.to != me }
    val (kindBg, kindFg) = kind.colors()

    var query by rememberSaveable { mutableStateOf("") }
    var categoryFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var showOthers by rememberSaveable { mutableStateOf(false) }
    var removingPayment by remember { mutableStateOf<com.shamoil.fairsplit.data.Settlement?>(null) }
    var addingPerson by remember { mutableStateOf(false) }
    var editingContact by remember { mutableStateOf(false) }
    vm.contacts.collectAsState().value
    val usedCategories = data.expenses.map { it.category }.distinct().sorted()
    val filtered = data.expenses.filter { e ->
        (categoryFilter == null || e.category == categoryFilter) &&
            (query.isBlank() || e.title.contains(query, true) || e.note.contains(query, true) || e.category.contains(query, true))
    }
    val byMonth = filtered.groupBy { monthHeader.format(java.util.Date(it.date)) }
    val month = data.expenses.filter { it.date >= monthStart() }

    ScreenScaffold(
        title = title, onBack = nav::back, snackbar = snackbar,
        actions = {
            if (ref is LedgerRef.Group) IconButton(onClick = { nav.groupEdit(ref.groupId) }) { Icon(Icons.Filled.Edit, "Edit group") }
            if (ref is LedgerRef.WithContact) IconButton(onClick = { editingContact = true }) { Icon(Icons.Filled.Edit, "Edit contact") }
        },
        floatingActionButton = {
            if (ref is LedgerRef.Personal) {
                ExtendedFloatingActionButton(onClick = { nav.addExpense(ref) }, icon = { Icon(Icons.Filled.Add, null) }, text = { FitText("Add expense") }, containerColor = LocalStatus.current.fab, contentColor = LocalStatus.current.onFab)
            } else {
                val actions = buildList {
                    add(FabAction("Add expense", Icons.AutoMirrored.Filled.ReceiptLong) { nav.addExpense(ref) })
                    add(FabAction("Record a payment", Icons.Filled.Payments) { nav.settle(ref) })
                    if (ref is LedgerRef.Group) add(FabAction("Add virtual person", Icons.Filled.PersonAdd) { addingPerson = true })
                }
                PlusMenu(actions)
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Space.lg, end = Space.lg, bottom = Space.fabClearance),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            item {
                AppCard(Modifier.appear(0), container = kindBg, edge = kind.edge()) {
                    LedgerTag(
                        onKindColour = true,
                        kind = kind,
                        text = when (ref) {
                            is LedgerRef.Group -> "Group ledger · ${plural(people.size, "person", "people")}"
                            is LedgerRef.Pair -> "1-on-1 ledger · only you two"
                            is LedgerRef.Personal -> "Private · only you"
                            is LedgerRef.WithContact -> "1-on-1 · virtual person · only you see this"
                        },
                    )
                    VSpace(Space.md)
                    if (ref is LedgerRef.Personal) {
                        Caption("This month", color = kindFg)
                        MoneyText(month.sumOf { it.amount }, style = MaterialTheme.typography.headlineMedium, plainColor = kindFg, animate = true)
                    } else {
                        val myNet = net[me] ?: 0L
                        Caption(when { myNet > 0 -> "You are owed"; myNet < 0 -> "You owe"; else -> "You're all settled" }, color = kindFg)
                        MoneyText(kotlin.math.abs(myNet), style = MaterialTheme.typography.headlineMedium, plainColor = kindFg, animate = true)
                        VSpace(Space.xs)
                        Caption("${Money.format(month.sumOf { it.amount })} spent this month · your share ${Money.format(Balances.myShare(month, me))}", color = kindFg)
                    }
                    if (ref is LedgerRef.Group && people.size > 1) {
                        VSpace(Space.md)
                        Row { people.take(6).forEach { Avatar(vm.member(it), 28.dp); Spacer(Modifier.width(Space.xs)) } }
                    }
                }
            }

            if (ref !is LedgerRef.Personal) {
                // One balances card, always in the same place, with the same "Record a payment"
                // button whether or not anyone owes anything.
                item {
                    AppCard {
                        Row2({ Text("Balances", style = MaterialTheme.typography.titleSmall) }, {
                            if (debts.isNotEmpty()) Caption(if (simplify) "simplified" else if (showPairwise) "every debt" else "loading every debt…")
                        })
                        if (debts.isEmpty()) {
                            VSpace(Space.xs)
                            IconText(Icons.Filled.CheckCircle, "All settled", color = status.positive, style = MaterialTheme.typography.labelLarge)
                        }
                        mine.forEach { t ->
                            val owesMe = t.to == me
                            val other = if (owesMe) t.from else t.to
                            Row(Modifier.fillMaxWidth().padding(top = Space.sm), verticalAlignment = Alignment.Top) {
                                Avatar(vm.member(other), 32.dp)
                                Spacer(Modifier.width(Space.md))
                                Column(Modifier.weight(1f)) {
                                    Text(if (owesMe) "${vm.name(other)} owes you" else "You owe ${vm.name(other)}", style = MaterialTheme.typography.bodyMedium)
                                    VSpace(Space.xs)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        SettleUpButton(t.amount, if (owesMe) status.positive else status.warning) { nav.settle(ref, t.from, t.to, t.amount) }
                                        if (owesMe) {
                                            Spacer(Modifier.width(Space.sm))
                                            TextButton(onClick = { remind(context, vm.member(other)?.name ?: vm.name(other), t.amount, title) }) { FitText("Remind") }
                                        }
                                    }
                                }
                            }
                        }
                        if (others.isNotEmpty()) {
                            TextButton(onClick = { showOthers = !showOthers }) { FitText(if (showOthers) "Hide others' balances" else "Show others' balances (${others.size})") }
                            AnimatedVisibility(showOthers) {
                                Column {
                                    others.forEach { t ->
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Caption("${vm.name(t.from)} owes ${vm.name(t.to)}", Modifier.weight(1f))
                                            SettleUpButton(t.amount, MaterialTheme.colorScheme.onSurface, small = true) { nav.settle(ref, t.from, t.to, t.amount) }
                                        }
                                    }
                                }
                            }
                        }
                        VSpace(Space.sm)
                        FilledTonalButton(onClick = { nav.settle(ref) }, modifier = Modifier.fillMaxWidth()) {
                            IconText(Icons.Filled.Add, "Record a payment")
                        }
                    }
                }
            }

            if (data.expenses.size > 3) {
                item {
                    SoftField(
                        query, { query = it.take(Limits.TITLE) }, placeholder = { Text("Search expenses") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (usedCategories.size > 1) {
                        VSpace(Space.sm)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                            item {
                                FilterChip(selected = categoryFilter == null, onClick = { categoryFilter = null }, label = { Text("All") }, shape = CircleShape, border = null, colors = softChipColors())
                            }
                            items(usedCategories) { c ->
                                FilterChip(
                                    selected = categoryFilter == c, onClick = { categoryFilter = if (categoryFilter == c) null else c },
                                    label = { Text(c) }, leadingIcon = { Icon(categoryIcon(c), null, Modifier.size(16.dp)) },
                                    shape = CircleShape, border = null, colors = softChipColors(),
                                )
                            }
                        }
                    }
                }
            }

            if (data.expenses.isEmpty()) item {
                EmptyState("Add the first expense", "Tap Add expense to record a bill, a grocery run or anything else.")
            } else if (filtered.isEmpty()) item {
                EmptyState("No matches", "Try another word or category.")
            }
            byMonth.forEach { (monthName, list) ->
                item(key = "m$monthName") {
                    Row2({ SectionLabel(monthName) }, { MoneyText(list.sumOf { it.amount }, style = MaterialTheme.typography.bodySmall, plainColor = MaterialTheme.colorScheme.onSurfaceVariant) })
                }
                itemsIndexed(list, key = { _, e -> "e" + e.id }) { i, e ->
                    ExpenseRow(vm, e, ref, me, Modifier.appear(i + 1).animateItem()) { nav.expense(ref, e.id) }
                }
            }
            if (data.since > 0L && data.hasOlder) item(key = "older") {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Caption("Showing since ${monthHeader.format(java.util.Date(data.since))}")
                    TextButton(onClick = { vm.loadOlder(ref) }) { FitText("Load older") }
                }
            }

            if (group != null && group.buyoutEnabled) {
                val fund = advances.filter { it.groupId == group.id }
                item {
                    AppCard {
                        Row2({ IconText(Icons.Filled.Wallet, "Duty fund", style = MaterialTheme.typography.titleSmall) }, {
                            Pill("Held by ${vm.name(group.fundHolderId)}", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                        })
                        if (fund.isEmpty()) Caption("No advances yet.")
                        fund.sortedByDescending { it.createdAt }.forEach { a ->
                            Row2({ Text("${vm.name(a.buyerId)}'s advance", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }, { FitText("${a.remaining} of ${a.slots} turns left", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) })
                            Caption("${Money.format(a.amount)} · ${Money.format(a.perSlot)} per turn · carried forward")
                        }
                        TextButton(onClick = { nav.buyout(group.id) }) { FitText("Pay an advance") }
                    }
                }
            }

            if (ref !is LedgerRef.Personal && data.settlements.isNotEmpty()) {
                item { SectionLabel("Payments") }
                items(data.settlements, key = { "c" + it.id }) { p ->
                    Row(Modifier.fillMaxWidth().animateItem(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${vm.name(p.from)} paid ${vm.name(p.to)}", Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (p.edited) {
                                    Spacer(Modifier.width(Space.xs))
                                    Pill("Edited", MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            val by = if (p.createdBy.isNotEmpty() && p.createdBy != p.from) " · recorded by ${vm.name(p.createdBy)}" else ""
                            val editedBy = if (p.edited) " · edited by ${vm.name(p.updatedBy)} ${fmtDay(p.updatedAt)}" else ""
                            Caption("${p.method} · ${fmtDay(p.createdAt)}$by$editedBy" + if (p.note.isNotBlank()) " · ${p.note}" else "")
                        }
                        MoneyText(p.amount)
                        IconButton(onClick = { nav.settle(ref, editId = p.id) }) { Icon(Icons.Filled.Edit, "Edit payment") }
                        IconButton(onClick = { removingPayment = p }) { Icon(Icons.Filled.DeleteOutline, "Remove payment") }
                    }
                }
            }
        }
    }
    removingPayment?.let { p ->
        AlertDialog(
            onDismissRequest = { removingPayment = null },
            title = { Text("Remove this payment?") },
            text = { Text("${vm.name(p.from)} paid ${vm.name(p.to)} ${Money.format(p.amount)}. Balances go back to how they were before it, and the people in it are told.") },
            confirmButton = { TextButton(onClick = { vm.deleteSettlement(ref, p); removingPayment = null }) { FitText("Remove", color = LocalStatus.current.negative) } },
            dismissButton = { TextButton(onClick = { removingPayment = null }) { FitText("Cancel") } },
        )
    }
    if (addingPerson && ref is LedgerRef.Group) {
        PersonNameDialog(
            title = "Add virtual person",
            body = "A virtual person is someone who isn't on FairSplit. Everyone in ${group?.name ?: "this group"} can split expenses with them, and they're always marked as virtual.",
            onDismiss = { addingPerson = false },
        ) { name -> vm.addGuest(ref.groupId, name); addingPerson = false }
    }
    if (editingContact && ref is LedgerRef.WithContact) {
        val c = vm.contacts.collectAsState().value.firstOrNull { it.id == ref.contactId }
        if (c != null) ContactDialog(vm, c, net[ref.key] ?: 0L, onDismiss = { editingContact = false }, onDeleted = { editingContact = false; nav.back() })
    }
}

/**
 * "Settle up Rs 500": the words in front of the amount, as one button that opens the payment form
 * filled in with the people and the amount.
 */
@Composable
private fun SettleUpButton(amount: Long, amountColor: Color, small: Boolean = false, onClick: () -> Unit) {
    androidx.compose.material3.FilledTonalButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = if (small) Space.md else Space.lg, vertical = Space.xs),
        modifier = if (small) Modifier.padding(vertical = Space.xs) else Modifier,
    ) {
        FitText("Settle up ", style = if (small) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge)
        // Light mode's green is too pale on this button (4.3:1), so it takes the button's own dark green there.
        val s = LocalStatus.current
        val shown = if (!s.vivid && amountColor == s.positive) MaterialTheme.colorScheme.onSecondaryContainer else amountColor
        MoneyText(amount, style = if (small) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall, plainColor = shown)
    }
}

/** One entry in a ledger's + menu. */
data class FabAction(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val onClick: () -> Unit)

/**
 * The ledger's + button. Tapping it reveals the actions above it (Add expense, Record a payment,
 * and Add virtual person in groups); tapping again, or picking one, closes it.
 */
@Composable
fun PlusMenu(actions: List<FabAction>) {
    var open by rememberSaveable { mutableStateOf(false) }
    val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 45f else 0f, label = "plus")
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        AnimatedVisibility(
            open,
            enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.expandVertically(expandFrom = Alignment.Bottom),
            exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.shrinkVertically(shrinkTowards = Alignment.Bottom),
        ) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                actions.forEach { a ->
                    ExtendedFloatingActionButton(
                        onClick = { open = false; a.onClick() },
                        icon = { Icon(a.icon, null) },
                        text = { FitText(a.label) },
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
        androidx.compose.material3.FloatingActionButton(onClick = { open = !open }, containerColor = LocalStatus.current.fab, contentColor = LocalStatus.current.onFab) {
            Icon(Icons.Filled.Add, if (open) "Close menu" else "Add", Modifier.graphicsLayer { rotationZ = turn })
        }
    }
}

/** Asks for a name (adding a virtual person, who isn't on FairSplit). */
@Composable
fun PersonNameDialog(title: String, body: String, initial: String = "", confirm: String = "Add", onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    val error = if (name.isBlank()) null else Validate.name(name)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Caption(body)
                SoftField(name, { name = it.take(Limits.NAME + 5) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                error?.let { Caption(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank() && error == null) { FitText(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { FitText("Cancel") } },
    )
}

/** Rename or delete a contact. Deleting removes their whole ledger, so it warns about any balance. */
@Composable
private fun ContactDialog(vm: AppViewModel, c: com.shamoil.fairsplit.data.Contact, balance: Long, onDismiss: () -> Unit, onDeleted: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(c.name) }
    var confirmDelete by remember { mutableStateOf(false) }
    val error = if (name.isBlank()) "Enter a name" else Validate.name(name)
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${c.name} (virtual)?") },
            text = {
                Text(
                    (if (balance != 0L) "You're not settled: ${if (balance < 0) "they owe you" else "you owe them"} ${Money.format(kotlin.math.abs(balance))}. " else "") +
                        "Their whole ledger is deleted. This can't be undone."
                )
            },
            confirmButton = { TextButton(onClick = { vm.deleteContact(c, onDeleted) }) { FitText("Delete", color = LocalStatus.current.negative) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { FitText("Cancel") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit ${c.name} (virtual)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Caption("A virtual person: not on FairSplit. Only you can see them and their ledger.")
                SoftField(name, { name = it.take(Limits.NAME + 5) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                error?.let { Caption(it, color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = { confirmDelete = true }, contentPadding = PaddingValues(0.dp)) {
                    FitText("Delete ${c.name}", color = LocalStatus.current.negative)
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.saveContact(c.copy(name = name)); onDismiss() }, enabled = error == null) { FitText("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { FitText("Cancel") } },
    )
}

@Composable
fun ExpenseDetailScreen(vm: AppViewModel, ref: LedgerRef, expenseId: String, nav: Nav, snackbar: SnackbarHostState) {
    val data by vm.ledger(ref).collectAsState()
    val uid by vm.uid.collectAsState()
    vm.members.collectAsState().value
    val e = data.expenses.firstOrNull { it.id == expenseId }
    var confirmDelete by remember { mutableStateOf(false) }

    ScreenScaffold(
        title = e?.title ?: "Expense", onBack = nav::back, snackbar = snackbar,
        actions = {
            if (e != null && e.kind == ExpenseKind.EXPENSE) {
                IconButton(onClick = { nav.addExpense(ref, e.id) }) { Icon(Icons.Filled.Edit, "Edit") }
            }
        },
    ) { padding ->
        if (e == null) { EmptyState("This expense was removed", "Go back to the ledger.", Modifier.padding(padding)); return@ScreenScaffold }
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            MoneyText(e.amount, style = MaterialTheme.typography.headlineMedium)
            Caption("${fmtDay(e.date)} · ${e.category} · added by ${vm.name(e.createdBy)}" +
                if (e.updatedBy.isNotEmpty()) " · edited by ${vm.name(e.updatedBy)}" else "")
            if (e.note.isNotBlank()) Text(e.note)
            AttachmentList(vm, e.attachments)
            if (ref !is LedgerRef.Personal) {
                SectionLabel("Paid by")
                e.payers.forEach { (u, a) -> MemberRow(vm.member(u)) { MoneyText(a) } }
                HorizontalDivider()
                SectionLabel("Split (${e.splitType.lowercase()})")
                e.shares.forEach { (u, a) -> MemberRow(vm.member(u)) { MoneyText(a) } }
            }
            // Anyone in the ledger can delete a normal expense; duty covers stay with whoever posted them.
            if (e.kind == ExpenseKind.EXPENSE || e.createdBy == uid) {
                VSpace(Space.lg)
                FilledTonalButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) { FitText("Delete expense") }
            }
        }
    }
    if (confirmDelete && e != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${e.title}?") },
            text = { Text("Balances will be recalculated and the people in it are told. This can't be undone.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteExpense(ref, e) { nav.back() } }) { FitText("Delete", color = LocalStatus.current.negative) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { FitText("Cancel") } },
        )
    }
}

