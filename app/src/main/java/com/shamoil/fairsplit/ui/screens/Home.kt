package com.shamoil.fairsplit.ui.screens

import com.shamoil.fairsplit.ui.components.edge
import androidx.compose.ui.text.style.TextOverflow
import com.shamoil.fairsplit.ui.components.FitText
import androidx.compose.foundation.layout.Arrangement
import com.shamoil.fairsplit.ui.components.bob
import com.shamoil.fairsplit.ui.components.appear
import com.shamoil.fairsplit.ui.components.colors
import com.shamoil.fairsplit.ui.components.LedgerKind
import com.shamoil.fairsplit.ui.components.HeroCard
import com.shamoil.fairsplit.ui.components.ShareBar
import com.shamoil.fairsplit.ui.components.FloatingTitle
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import com.shamoil.fairsplit.ui.theme.LocalStatus
import com.shamoil.fairsplit.ui.components.EmptyState
import com.shamoil.fairsplit.domain.Money
import com.shamoil.fairsplit.data.LedgerRef
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shamoil.fairsplit.ui.AppViewModel
import com.shamoil.fairsplit.ui.components.AppCard
import com.shamoil.fairsplit.ui.components.Avatar
import com.shamoil.fairsplit.ui.components.Caption
import com.shamoil.fairsplit.ui.components.IconText
import com.shamoil.fairsplit.ui.components.InviteCode
import com.shamoil.fairsplit.ui.components.PeopleLine
import com.shamoil.fairsplit.ui.components.MoneyText
import com.shamoil.fairsplit.ui.components.Row2
import com.shamoil.fairsplit.ui.components.SectionLabel
import com.shamoil.fairsplit.ui.components.VSpace
import com.shamoil.fairsplit.ui.theme.Space

@Composable
fun HomeScreen(vm: AppViewModel, padding: PaddingValues, nav: Nav) {
    val context = LocalContext.current
    val flat by vm.flat.collectAsState()
    val uid by vm.uid.collectAsState()
    val net by vm.myNet.collectAsState()
    val groupLedgers by vm.groupLedgers.collectAsState()
    val pairLedgers by vm.pairLedgers.collectAsState()
    val personal by vm.personal.collectAsState()
    val budgets by vm.budgets.collectAsState()
    val myGroups by vm.myGroups.collectAsState()
    val boards by vm.dutyBoards.collectAsState()
    val activity by vm.activity.collectAsState()
    vm.excuses.collectAsState().value
    vm.members.collectAsState().value

    val promptSeen by vm.notifyPromptSeen.collectAsState()
    val tourSeen by vm.tourSeen.collectAsState()
    val askNotify = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted -> vm.dismissNotifyPrompt(); if (granted) vm.setNotifications(true) }
    val showNotifyPrompt = vm.pushAvailable && tourSeen && !promptSeen &&
        android.os.Build.VERSION.SDK_INT >= 33 && !com.shamoil.fairsplit.push.Push.canPost(context)

    val me = uid ?: return
    val f = flat ?: return
    val ledgers = groupLedgers.values + pairLedgers.values
    val owed = ledgers.sumOf { (it.net[me] ?: 0L).coerceAtLeast(0) }
    val owe = ledgers.sumOf { (it.net[me] ?: 0L).coerceAtMost(0) }
    val votes = vm.pendingVotes()
    val mainGroup = myGroups.firstOrNull { it.allMembers && !it.archived } ?: myGroups.firstOrNull { !it.archived }
    val groupsNet = groupLedgers.values.sumOf { it.net[me] ?: 0L }
    val pairsNet = pairLedgers.values.sumOf { it.net[me] ?: 0L }
    val mineMonth = personal.expenses.filter { it.date >= monthStart() && it.entryType != com.shamoil.fairsplit.data.EntryType.INCOME }.sumOf { it.amount }
    fun openMoney(k: LedgerKind) { vm.moneyTab.value = k; nav.go(Routes.MONEY) }

    LazyColumn(
        Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(start = Space.lg, top = Space.sm, end = Space.lg, bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        item {
            Column(Modifier.appear(0)) {
                Caption(f.name)
                val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                val hello = when { hour < 12 -> "Good morning"; hour < 17 -> "Good afternoon"; else -> "Good evening" }
                Row {
                    FitText("$hello, ", style = MaterialTheme.typography.headlineMedium)
                    // Your name in Dusk's warm highlight (plain in light mode).
                    FitText(vm.member(me)?.name?.substringBefore(' ') ?: "", style = MaterialTheme.typography.headlineMedium, color = LocalStatus.current.spark)
                }
                Caption("Here's your home today", style = MaterialTheme.typography.bodyLarge)
            }
        }

        if (showNotifyPrompt) item(key = "notify") {
            AppCard(Modifier.appear(1).animateItem(), container = MaterialTheme.colorScheme.secondaryContainer) {
                Text("Know when it's your turn", style = MaterialTheme.typography.titleSmall)
                Caption("Get a notification when someone adds an expense, sends you a payment to confirm, or it's your turn for a duty.")
                Row {
                    TextButton(onClick = { askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS) }) { FitText("Turn on") }
                    TextButton(onClick = vm::dismissNotifyPrompt) { FitText("Not now") }
                }
            }
        }

        item {
            HeroCard(Modifier.appear(1), onClick = { openMoney(LedgerKind.GROUP) }) {
                Text("Your net balance", style = MaterialTheme.typography.labelLarge)
                MoneyText(net, signed = true, style = MaterialTheme.typography.displaySmall, animate = true)
                Text(
                    when {
                        net > 0 -> "Others owe you overall"
                        net < 0 -> "You owe others overall"
                        else -> "You're all settled"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                VSpace(Space.lg)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
                    Column { Text("Owed to you", style = MaterialTheme.typography.labelMedium); MoneyText(owed, style = MaterialTheme.typography.titleMedium, animate = true) }
                    Column { Text("You owe", style = MaterialTheme.typography.labelMedium); MoneyText(-owe, style = MaterialTheme.typography.titleMedium, animate = true) }
                }
            }
        }

        item {
            Row(Modifier.appear(2), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                KindTile(LedgerKind.GROUP, groupsNet, Modifier.weight(1f)) { openMoney(LedgerKind.GROUP) }
                KindTile(LedgerKind.PAIR, pairsNet, Modifier.weight(1f)) { openMoney(LedgerKind.PAIR) }
                KindTile(LedgerKind.MINE, mineMonth, Modifier.weight(1f), signed = false) { nav.ledger(LedgerRef.Personal(me)) }
            }
        }

        item {
            Row(Modifier.appear(3), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Button(
                    onClick = { mainGroup?.let { nav.addExpense(LedgerRef.Group(f.id, it.id)) } ?: nav.go(Routes.MONEY) },
                    modifier = Modifier.weight(1f),
                ) { IconText(Icons.Filled.Add, "Add expense") }
                FilledTonalButton(onClick = { nav.addExpense(LedgerRef.Personal(me)) }, modifier = Modifier.weight(1f)) {
                    IconText(Icons.Filled.Add, "Add personal")
                }
            }
        }

        item {
            // Your month at a glance: personal money left and how the budget is holding up.
            val (from, until) = monthStart() to Long.MAX_VALUE
            val sum = com.shamoil.fairsplit.domain.Finance.summary(personal.expenses, from, until)
            val lines = com.shamoil.fairsplit.domain.Finance.budgetLines(budgets, personal.expenses, from, until)
            val allotted = lines.sumOf { it.limit }
            val used = lines.sumOf { minOf(it.spent, it.limit) }
            val (bg, fg) = LedgerKind.MINE.colors()
            AppCard(Modifier.appear(4), container = bg, onClick = { nav.ledger(LedgerRef.Personal(me)) }) {
                Row2({ IconText(Icons.Filled.Lock, "Your month", color = fg, style = MaterialTheme.typography.titleSmall) }, {
                    Caption(if (sum.income > 0) "${(sum.savingsRate * 100).toInt()}% kept" else "", color = fg)
                })
                VSpace(Space.sm)
                Row2({
                    Column {
                        Caption("Left", color = fg)
                        MoneyText(sum.left, signed = true, style = MaterialTheme.typography.titleLarge, plainColor = fg, animate = true)
                    }
                }, {
                    Column(horizontalAlignment = Alignment.End) {
                        Caption("Spent", color = fg)
                        MoneyText(sum.spent, style = MaterialTheme.typography.titleMedium, plainColor = fg, animate = true)
                    }
                })
                if (allotted > 0) {
                    VSpace(Space.sm)
                    ShareBar(used.toFloat() / allotted, color = if (lines.any { it.over }) LocalStatus.current.negative else fg)
                    Caption(
                        if (lines.any { it.over }) "Over budget in ${lines.filter { it.over }.joinToString { it.category }}"
                        else "${Money.format(allotted - used)} of your budget left",
                        color = fg,
                    )
                } else {
                    Caption("Add income and plan a budget to see what you can spend.", color = fg)
                }
            }
        }

        if (f.memberIds.size <= 1) item {
            AppCard(Modifier.appear(4), container = MaterialTheme.colorScheme.surfaceContainerHigh) {
                IconText(Icons.Filled.GroupAdd, "Invite people", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                VSpace(Space.xs)
                Caption("Splitting and duties start working once they join.")
                VSpace()
                Row2(
                    { InviteCode(f.inviteCode) },
                    { Button(onClick = { shareInvite(context, f) }) { IconText(Icons.Filled.Share, "Share invite code") } },
                )
            }
        }

        item {
            val onCard = MaterialTheme.colorScheme.onPrimaryContainer
            val active = boards.filter { it.type.active }
            AppCard(Modifier.appear(5), container = MaterialTheme.colorScheme.primaryContainer, onClick = { nav.go(Routes.DUTIES) }) {
                FloatingTitle(Icons.Filled.Checklist, "Duties", onCard)
                VSpace(Space.md)
                if (active.isEmpty()) {
                    Caption("Set up the chores you share, like trash or dishes, and FairSplit keeps the turns fair.", color = onCard)
                } else {
                    active.take(3).forEach { b ->
                        Row(Modifier.padding(vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) {
                            Icon(dutyIcon(b.type.icon), null, Modifier.size(20.dp), tint = onCard)
                            Spacer(Modifier.width(Space.sm))
                            Text(b.type.name, style = MaterialTheme.typography.titleSmall, color = onCard, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Caption(
                                if (b.nextUp.isEmpty()) "nobody free" else b.nextUp.joinToString(" & ") { vm.name(it) },
                                Modifier.weight(1f, fill = false), color = onCard, maxLines = 1,
                            )
                        }
                    }
                    if (active.any { me in it.nextUp }) {
                        VSpace(Space.sm)
                        Caption("You're up next for ${active.filter { me in it.nextUp }.joinToString(", ") { it.type.name }}.", color = onCard)
                    }
                }
                VSpace(Space.md)
                Button(onClick = { nav.go(Routes.DUTIES) }, modifier = Modifier.fillMaxWidth()) {
                    FitText(if (active.isEmpty()) "Set up duties" else "Open duties")
                }
            }
        }

        if (votes.isNotEmpty()) {
            item { SectionLabel("Needs you") }
            item {
                AppCard(container = LocalStatus.current.warningBg, onClick = { nav.go(Routes.DUTIES) }) {
                    Text("${votes.size} excuse request${if (votes.size > 1) "s" else ""} to approve or reject", color = LocalStatus.current.warning)
                }
            }
        }

        item { SectionLabel("Recent") }
        if (activity.isEmpty()) item {
            EmptyState("Nothing here yet", "Expenses, payments and duties will show up here as they happen.")
        }
        itemsIndexed(activity, key = { _, a -> a.id }) { i, a ->
            Row(Modifier.appear(6 + i).animateItem(), verticalAlignment = Alignment.CenterVertically) {
                Avatar(vm.member(a.uid), 36.dp)
                Spacer(Modifier.width(Space.md))
                Text("${vm.name(a.uid)} ${a.text}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                FitText(agoPhrase(a.at), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** One of the three coloured tiles on Home: a kind of ledger and my number in it. */
@Composable
private fun KindTile(kind: LedgerKind, amount: Long, modifier: Modifier, signed: Boolean = true, onClick: () -> Unit) {
    val (bg, fg) = kind.colors()
    AppCard(modifier, container = bg, edge = kind.edge(), onClick = onClick) {
        Icon(kind.icon, null, Modifier.size(22.dp), tint = fg)
        VSpace(Space.sm)
        FitText(kind.title, style = MaterialTheme.typography.labelLarge, color = fg)
        MoneyText(amount, signed = signed, style = MaterialTheme.typography.titleSmall, plainColor = fg, animate = true)
    }
}

/** "just now" or "5m ago". */
fun agoPhrase(at: Long): String = ago(at).let { if (it == "now") "just now" else "$it ago" }

fun ago(at: Long): String {
    val m = (System.currentTimeMillis() - at) / 60_000
    return when {
        m < 1 -> "now"
        m < 60 -> "${m}m"
        m < 1440 -> "${m / 60}h"
        else -> "${m / 1440}d"
    }
}
