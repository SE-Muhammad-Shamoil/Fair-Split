package com.shamoil.fairsplit.ui.screens

import androidx.compose.foundation.layout.Arrangement
import com.shamoil.fairsplit.ui.components.bob
import com.shamoil.fairsplit.ui.components.appear
import com.shamoil.fairsplit.ui.components.colors
import com.shamoil.fairsplit.ui.components.LedgerKind
import com.shamoil.fairsplit.ui.components.HeroCard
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shamoil.fairsplit.data.SettlementStatus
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
    val myGroups by vm.myGroups.collectAsState()
    val boards by vm.dutyBoards.collectAsState()
    val activity by vm.activity.collectAsState()
    vm.excuses.collectAsState().value
    vm.members.collectAsState().value

    val me = uid ?: return
    val f = flat ?: return
    val ledgers = groupLedgers.values + pairLedgers.values
    val owed = ledgers.sumOf { (it.net[me] ?: 0L).coerceAtLeast(0) }
    val owe = ledgers.sumOf { (it.net[me] ?: 0L).coerceAtMost(0) }
    val toConfirm = ledgers.sumOf { l -> l.settlements.count { it.to == me && it.status == SettlementStatus.PENDING } }
    val votes = vm.pendingVotes()
    val mainGroup = myGroups.firstOrNull { it.allMembers && !it.archived } ?: myGroups.firstOrNull { !it.archived }
    val groupsNet = groupLedgers.values.sumOf { it.net[me] ?: 0L }
    val pairsNet = pairLedgers.values.sumOf { it.net[me] ?: 0L }
    val mineMonth = personal.expenses.filter { it.date >= monthStart() }.sumOf { it.amount }
    fun openMoney(k: LedgerKind) { vm.moneyTab.value = k; nav.go(Routes.MONEY) }

    LazyColumn(
        Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(start = Space.lg, top = Space.sm, end = Space.lg, bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        item {
            Column(Modifier.appear(0)) {
                Caption(f.name)
                Text("Salam, ${vm.member(me)?.name?.substringBefore(' ') ?: ""}", style = MaterialTheme.typography.headlineMedium)
                Caption("Here's your flat today", style = MaterialTheme.typography.bodyLarge)
            }
        }

        item {
            HeroCard(Modifier.appear(1), onClick = { openMoney(LedgerKind.GROUP) }) {
                Text("Your net balance", style = MaterialTheme.typography.labelLarge)
                MoneyText(net, signed = true, style = MaterialTheme.typography.displaySmall, animate = true)
                Text(
                    when {
                        net > 0 -> "Flatmates owe you overall"
                        net < 0 -> "You owe flatmates overall"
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
                KindTile(LedgerKind.MINE, mineMonth, Modifier.weight(1f), signed = false) { openMoney(LedgerKind.MINE) }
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

        if (f.memberIds.size <= 1) item {
            AppCard(Modifier.appear(4), container = MaterialTheme.colorScheme.surfaceContainerHigh) {
                IconText(Icons.Filled.GroupAdd, "Invite your flatmates", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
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
                            Text(b.type.name, style = MaterialTheme.typography.titleSmall, color = onCard, modifier = Modifier.weight(1f))
                            Caption(if (b.nextUp.isEmpty()) "nobody free" else b.nextUp.joinToString(" & ") { vm.name(it) }, color = onCard)
                        }
                    }
                    if (active.any { me in it.nextUp }) {
                        VSpace(Space.sm)
                        Caption("You're up next for ${active.filter { me in it.nextUp }.joinToString(", ") { it.type.name }}.", color = onCard)
                    }
                }
                VSpace(Space.md)
                Button(onClick = { nav.go(Routes.DUTIES) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (active.isEmpty()) "Set up duties" else "Open duties")
                }
            }
        }

        if (toConfirm > 0 || votes.isNotEmpty()) {
            item { SectionLabel("Needs you") }
            if (toConfirm > 0) item {
                AppCard(container = LocalStatus.current.warningBg, onClick = { nav.go(Routes.MONEY) }) {
                    Text("$toConfirm payment${if (toConfirm > 1) "s" else ""} to confirm you received", color = LocalStatus.current.warning)
                }
            }
            if (votes.isNotEmpty()) item {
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
                Caption(agoPhrase(a.at))
            }
        }
    }
}

/** One of the three coloured tiles on Home: a kind of ledger and my number in it. */
@Composable
private fun KindTile(kind: LedgerKind, amount: Long, modifier: Modifier, signed: Boolean = true, onClick: () -> Unit) {
    val (bg, fg) = kind.colors()
    AppCard(modifier, container = bg, onClick = onClick) {
        Icon(kind.icon, null, Modifier.size(22.dp), tint = fg)
        VSpace(Space.sm)
        Text(kind.title, style = MaterialTheme.typography.labelLarge, color = fg)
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
