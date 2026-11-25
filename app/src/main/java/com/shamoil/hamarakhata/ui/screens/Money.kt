package com.shamoil.hamarakhata.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.saveable.rememberSaveable
import com.shamoil.hamarakhata.data.Expense
import com.shamoil.hamarakhata.data.PairLedger
import com.shamoil.hamarakhata.ui.components.LedgerKind
import com.shamoil.hamarakhata.ui.components.LedgerTag
import com.shamoil.hamarakhata.ui.components.Motion
import com.shamoil.hamarakhata.ui.components.appear
import com.shamoil.hamarakhata.ui.components.bob
import com.shamoil.hamarakhata.ui.components.categoryIcon
import com.shamoil.hamarakhata.ui.components.colors
import com.shamoil.hamarakhata.ui.components.IconText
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
import com.shamoil.hamarakhata.data.ExpenseKind
import com.shamoil.hamarakhata.data.LedgerRef
import com.shamoil.hamarakhata.data.SettlementStatus
import com.shamoil.hamarakhata.domain.Balances
import com.shamoil.hamarakhata.domain.Money
import com.shamoil.hamarakhata.ui.AppViewModel
import com.shamoil.hamarakhata.ui.LedgerData
import com.shamoil.hamarakhata.ui.components.AppCard
import com.shamoil.hamarakhata.ui.components.Avatar
import com.shamoil.hamarakhata.ui.components.AttachmentList
import com.shamoil.hamarakhata.ui.components.Caption
import com.shamoil.hamarakhata.ui.components.IconText
import com.shamoil.hamarakhata.ui.components.EmptyState
import com.shamoil.hamarakhata.ui.components.IconBadge
import com.shamoil.hamarakhata.ui.components.MemberRow
import com.shamoil.hamarakhata.ui.components.MoneyText
import com.shamoil.hamarakhata.ui.components.Pill
import com.shamoil.hamarakhata.ui.components.Row2
import com.shamoil.hamarakhata.ui.components.ScreenScaffold
import com.shamoil.hamarakhata.ui.components.SectionLabel
import com.shamoil.hamarakhata.ui.components.VSpace
import com.shamoil.hamarakhata.ui.components.groupIcon
import com.shamoil.hamarakhata.ui.theme.LocalStatus
import com.shamoil.hamarakhata.ui.theme.Space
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
    val me = uid ?: return
    val f = flat ?: return
    val tab by vm.moneyTab.collectAsState()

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
                    icon = { Icon(k.icon, null, Modifier.size(18.dp)) },
                    label = { Text(k.title, maxLines = 1) },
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
                                        Text(g.name, style = MaterialTheme.typography.titleMedium)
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
                        if (others.isEmpty()) item {
                            EmptyState("No flatmates yet", "Once flatmates join, each one gets a private 1-on-1 ledger with you here.")
                        }
                        itemsIndexed(others, key = { _, m -> "p" + m.uid }) { i, m ->
                            val bal = pairLedgers[PairLedger.keyOf(me, m.uid)]?.net?.get(me) ?: 0L
                            AppCard(Modifier.appear(i), onClick = { vm.openPair(m.uid) { nav.ledger(LedgerRef.Pair(f.id, it)) } }) {
                                MemberRow(m, subtitle = "You and ${m.name.substringBefore(' ')}") { BalanceColumn(bal) }
                            }
                        }
                    }
                    LedgerKind.MINE -> {
                        val thisMonth = personal.expenses.filter { it.date >= monthStart() }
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
                        LedgerKind.PAIR -> "Loans and favours between you and one flatmate. The others can't see these."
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

/** One expense: category badge, title, who paid, amount, and what it means for me. */
@Composable
fun ExpenseRow(vm: AppViewModel, e: Expense, ref: LedgerRef, me: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    AppCard(modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(
                if (e.kind == ExpenseKind.DUTY_COVER) Icons.Filled.Wallet else categoryIcon(e.category),
                container = MaterialTheme.colorScheme.surfaceContainerHigh, tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text(e.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                val payer = e.payers.keys.singleOrNull()
                Caption(
                    fmtDay(e.date) + if (ref is LedgerRef.Personal) " · ${e.category}"
                    else " · " + (if (payer != null) "${vm.name(payer)} paid" else "${e.payers.size} paid")
                )
            }
            if (e.attachments.isNotEmpty()) {
                Icon(Icons.Filled.AttachFile, "Has attachments", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(Space.xs))
            }
            Column(horizontalAlignment = Alignment.End) {
                MoneyText(e.amount, style = MaterialTheme.typography.titleSmall)
                if (ref !is LedgerRef.Personal) {
                    val mineNet = (e.payers[me] ?: 0) - (e.shares[me] ?: 0)
                    if (mineNet != 0L) MoneyText(mineNet, signed = true, colored = true, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** One ledger: group, 1-on-1 or personal. Opens with a header in that kind's colour. */
@Composable
fun LedgerScreen(vm: AppViewModel, ref: LedgerRef, nav: Nav, snackbar: SnackbarHostState) {
    val uid by vm.uid.collectAsState()
    val flat by vm.flat.collectAsState()
    val groups by vm.groups.collectAsState()
    val advances by vm.advances.collectAsState()
    vm.members.collectAsState().value
    val data by vm.ledger(ref).collectAsState()
    val me = uid ?: return
    val f = flat ?: return

    val group = (ref as? LedgerRef.Group)?.let { r -> groups.firstOrNull { it.id == r.groupId } }
    val kind = when (ref) {
        is LedgerRef.Group -> LedgerKind.GROUP
        is LedgerRef.Pair -> LedgerKind.PAIR
        is LedgerRef.Personal -> LedgerKind.MINE
    }
    val title = when (ref) {
        is LedgerRef.Group -> group?.name ?: "Group"
        is LedgerRef.Pair -> "You and ${vm.name(ref.pairKey.split("_").firstOrNull { it != me })}"
        is LedgerRef.Personal -> "Personal"
    }
    val people: List<String> = when (ref) {
        is LedgerRef.Group -> group?.members(f) ?: emptyList()
        is LedgerRef.Pair -> ref.pairKey.split("_")
        is LedgerRef.Personal -> listOf(me)
    }
    val month = data.expenses.filter { it.date >= monthStart() }
    val net = data.net
    val transfers = Balances.simplify(net)
    val (kindBg, kindFg) = kind.colors()

    ScreenScaffold(
        title = title, onBack = nav::back, snackbar = snackbar,
        actions = {
            if (ref is LedgerRef.Group) IconButton(onClick = { nav.groupEdit(ref.groupId) }) { Icon(Icons.Filled.Edit, "Edit group") }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { nav.addExpense(ref) }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Add expense") })
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = Space.lg, end = Space.lg, bottom = Space.fabClearance),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            item {
                AppCard(Modifier.appear(0), container = kindBg) {
                    LedgerTag(
                        onKindColour = true,
                        kind = kind,
                        text =
                        when (ref) {
                            is LedgerRef.Group -> "Group ledger · ${plural(people.size, "person", "people")}"
                            is LedgerRef.Pair -> "1-on-1 ledger · only you two"
                            is LedgerRef.Personal -> "Private · only you"
                        },
                    )
                    VSpace(Space.md)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) {
                            Caption("This month", color = kindFg)
                            MoneyText(month.sumOf { it.amount }, style = MaterialTheme.typography.headlineMedium, plainColor = kindFg, animate = true)
                        }
                        if (ref !is LedgerRef.Personal) Column(horizontalAlignment = Alignment.End) {
                            Caption("Your balance", color = kindFg)
                            MoneyText(net[me] ?: 0, signed = true, style = MaterialTheme.typography.titleMedium, plainColor = kindFg, animate = true)
                        }
                    }
                    if (ref is LedgerRef.Group && people.size > 1) {
                        VSpace(Space.md)
                        Row { people.take(6).forEach { Avatar(vm.member(it), 28.dp); Spacer(Modifier.width(Space.xs)) } }
                    }
                }
            }

            if (ref !is LedgerRef.Personal) {
                item {
                    if (transfers.isEmpty()) {
                        Row2(
                            { IconText(Icons.Filled.CheckCircle, "All settled", color = LocalStatus.current.positive, style = MaterialTheme.typography.labelLarge) },
                            { TextButton(onClick = { nav.settle(ref) }) { Text("Record a payment") } },
                        )
                    } else {
                        AppCard(container = LocalStatus.current.warningBg) {
                            Text("Settle up", style = MaterialTheme.typography.titleSmall, color = LocalStatus.current.warning)
                            Caption("The fewest payments that clear everyone", color = LocalStatus.current.warning)
                            VSpace(Space.xs)
                            transfers.forEach { t ->
                                Row2(
                                    { Text("${vm.name(t.from)} → ${vm.name(t.to)}", style = MaterialTheme.typography.bodyMedium, color = LocalStatus.current.warning) },
                                    {
                                        MoneyText(t.amount, plainColor = LocalStatus.current.warning)
                                        if (t.from == me || t.to == me) TextButton(onClick = { nav.settle(ref, t.from, t.to, t.amount) }) { Text("Record") }
                                    },
                                )
                            }
                        }
                    }
                }
                val pending = data.settlements.filter { it.status == SettlementStatus.PENDING }
                if (pending.isNotEmpty()) {
                    item { SectionLabel("Waiting for confirmation") }
                    items(pending, key = { "s" + it.id }) { s ->
                        AppCard {
                            Row2({ Text("${vm.name(s.from)} paid ${vm.name(s.to)}", style = MaterialTheme.typography.titleSmall) }, { MoneyText(s.amount) })
                            Caption("${s.method} · ${fmtDay(s.createdAt)}" + if (s.note.isNotBlank()) " · ${s.note}" else "")
                            AttachmentList(vm, s.attachments, Modifier.padding(top = Space.xs))
                            Row {
                                if (s.to == me) TextButton(onClick = { vm.confirmSettlement(ref, s.id) }) { Text("I received it") }
                                if (s.from == me || s.to == me) TextButton(onClick = { vm.deleteSettlement(ref, s.id) }) { Text("Remove") }
                            }
                        }
                    }
                }
            }

            item { SectionLabel("Expenses") }
            if (data.expenses.isEmpty()) item {
                EmptyState("Add the first expense", "Tap Add expense to record a bill, a grocery run or anything else.")
            }
            itemsIndexed(data.expenses, key = { _, e -> "e" + e.id }) { i, e ->
                ExpenseRow(vm, e, ref, me, Modifier.appear(i + 1).animateItem()) { nav.expense(ref, e.id) }
            }

            if (group != null && group.buyoutEnabled) {
                val mine = advances.filter { it.groupId == group.id }
                item {
                    AppCard {
                        Row2({ IconText(Icons.Filled.Wallet, "Duty fund", style = MaterialTheme.typography.titleSmall) }, {
                            Pill("Held by ${vm.name(group.fundHolderId)}", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                        })
                        if (mine.isEmpty()) Caption("No advances yet.")
                        mine.sortedByDescending { it.createdAt }.forEach { a ->
                            Row2({ Text("${vm.name(a.buyerId)}'s advance", style = MaterialTheme.typography.bodyMedium) }, { Caption("${a.remaining} of ${a.slots} slots left") })
                            Caption("${Money.format(a.amount)} · ${Money.format(a.perSlot)} per slot · carried forward")
                        }
                        TextButton(onClick = { nav.buyout(group.id) }) { Text("Pay an advance") }
                    }
                }
            }

            if (ref !is LedgerRef.Personal) {
                item { SectionLabel("Balances") }
                items(people, key = { "b$it" }) { p ->
                    MemberRow(vm.member(p), subtitle = balanceLabel(net[p] ?: 0)) { MoneyText(net[p] ?: 0, signed = true, colored = true) }
                }
                val confirmed = data.settlements.filter { it.status == SettlementStatus.CONFIRMED }
                if (confirmed.isNotEmpty()) {
                    item { SectionLabel("Payments") }
                    items(confirmed, key = { "c" + it.id }) { s ->
                        Row2({ Text("${vm.name(s.from)} paid ${vm.name(s.to)}", style = MaterialTheme.typography.bodyMedium) }, {
                            MoneyText(s.amount); Spacer(Modifier.width(Space.sm)); Caption(fmtDay(s.createdAt))
                        })
                    }
                }
            }
        }
    }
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
            if (e != null && e.createdBy == uid && e.kind == ExpenseKind.EXPENSE) {
                IconButton(onClick = { nav.addExpense(ref, e.id) }) { Icon(Icons.Filled.Edit, "Edit") }
            }
        },
    ) { padding ->
        if (e == null) { EmptyState("This expense was removed", "Go back to the ledger.", Modifier.padding(padding)); return@ScreenScaffold }
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            MoneyText(e.amount, style = MaterialTheme.typography.headlineMedium)
            Caption("${fmtDay(e.date)} · ${e.category} · added by ${vm.name(e.createdBy)}")
            if (e.note.isNotBlank()) Text(e.note)
            AttachmentList(vm, e.attachments)
            if (ref !is LedgerRef.Personal) {
                SectionLabel("Paid by")
                e.payers.forEach { (u, a) -> MemberRow(vm.member(u)) { MoneyText(a) } }
                HorizontalDivider()
                SectionLabel("Split (${e.splitType.lowercase()})")
                e.shares.forEach { (u, a) -> MemberRow(vm.member(u)) { MoneyText(a) } }
            }
            if (e.createdBy == uid) {
                VSpace(Space.lg)
                FilledTonalButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) { Text("Delete expense") }
            }
        }
    }
    if (confirmDelete && e != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${e.title}?") },
            text = { Text("Balances will be recalculated. This can't be undone.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteExpense(ref, e) { nav.back() } }) { Text("Delete", color = LocalStatus.current.negative) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

