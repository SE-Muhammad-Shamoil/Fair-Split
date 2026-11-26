package com.shamoil.fairsplit.ui.screens

import com.shamoil.fairsplit.ui.components.FitText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.shamoil.fairsplit.data.Expense
import com.shamoil.fairsplit.domain.Money
import com.shamoil.fairsplit.ui.AppViewModel
import com.shamoil.fairsplit.ui.components.AppCard
import com.shamoil.fairsplit.ui.components.Caption
import com.shamoil.fairsplit.ui.components.EmptyState
import com.shamoil.fairsplit.ui.components.appear
import com.shamoil.fairsplit.ui.components.MemberRow
import com.shamoil.fairsplit.ui.components.MoneyText
import com.shamoil.fairsplit.ui.components.Row2
import com.shamoil.fairsplit.ui.components.SectionLabel
import com.shamoil.fairsplit.ui.components.ShareBar
import com.shamoil.fairsplit.ui.theme.LocalStatus
import com.shamoil.fairsplit.ui.theme.Space
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun monthBounds(offset: Int): Pair<Long, Long> {
    val c = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); add(Calendar.MONTH, offset)
    }
    val start = c.timeInMillis
    c.add(Calendar.MONTH, 1)
    return start to c.timeInMillis
}

private val monthFmt = SimpleDateFormat("MMMM yyyy", Locale.US)
private val shortMonth = SimpleDateFormat("MMM", Locale.US)

@Composable
fun InsightsScreen(vm: AppViewModel, padding: PaddingValues) {
    val uid by vm.uid.collectAsState()
    val groupLedgers by vm.groupLedgers.collectAsState()
    val pairLedgers by vm.pairLedgers.collectAsState()
    val personal by vm.personal.collectAsState()
    val members by vm.members.collectAsState()
    val boards by vm.dutyBoards.collectAsState()
    fun dutyTotal(pick: (com.shamoil.fairsplit.domain.DutyStats) -> Map<String, Int>, uid: String) = boards.sumOf { pick(it.stats)[uid] ?: 0 }
    val me = uid ?: return
    var offset by rememberSaveable { mutableIntStateOf(0) }
    // The chart shows six months ending at [offset]; make sure they're loaded.
    LaunchedEffect(offset) { vm.ensureHistory(monthBounds(offset - 5).first) }

    val groupExp: List<Expense> = groupLedgers.values.flatMap { it.expenses }
    // Duty covers are paid from someone else's advance, so they aren't anyone's own spending.
    val sharedExp: List<Expense> = (groupExp + pairLedgers.values.flatMap { it.expenses }).filter { it.kind != com.shamoil.fairsplit.data.ExpenseKind.DUTY_COVER }
    fun inMonth(list: List<Expense>, off: Int): List<Expense> { val (s, e) = monthBounds(off); return list.filter { it.date in s until e } }
    // Personal income isn't spending, so it's left out of cost totals.
    val personalSpend = personal.expenses.filter { it.entryType != com.shamoil.fairsplit.data.EntryType.INCOME }
    fun myCost(off: Int) = inMonth(sharedExp, off).sumOf { it.shares[me] ?: 0L } + inMonth(personalSpend, off).sumOf { it.amount }

    val (start, _) = monthBounds(offset)
    val flatSpend = inMonth(groupExp, offset).sumOf { it.amount }
    val lastFlatSpend = inMonth(groupExp, offset - 1).sumOf { it.amount }
    val myShare = inMonth(sharedExp, offset).sumOf { it.shares[me] ?: 0L }
    val mySolo = inMonth(personalSpend, offset).sumOf { it.amount }

    val byCategory = (inMonth(sharedExp, offset).map { it.category to (it.shares[me] ?: 0L) } +
        inMonth(personalSpend, offset).map { it.category to it.amount })
        .groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }.filterValues { it > 0 }
        .entries.sortedByDescending { it.value }
    val catMax = byCategory.maxOfOrNull { it.value } ?: 1L

    val months = (-5..0).map { it + offset }
    val monthly = months.map { myCost(it) }
    val monthlyMax = (monthly.maxOrNull() ?: 0L).coerceAtLeast(1L)

    val paid = members.associate { m -> m.uid to inMonth(groupExp, offset).sumOf { it.payers[m.uid] ?: 0L } }
    val owedShare = members.associate { m -> m.uid to inMonth(groupExp, offset).sumOf { it.shares[m.uid] ?: 0L } }
    val paidMax = (paid.values.maxOrNull() ?: 0L).coerceAtLeast(1L)

    LazyColumn(
        Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { offset-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month") }
                Text(monthFmt.format(Date(start)), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { offset++ }, enabled = offset < 0) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month") }
            }
        }
        if (sharedExp.isEmpty() && personal.expenses.isEmpty()) {
            item { EmptyState("Insights appear after your first expense", "Add an expense on the Money tab and come back here to see where the money goes.") }
            return@LazyColumn
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                AppCard(Modifier.weight(1f).appear(0)) {
                    FitText("Home spend", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MoneyText(flatSpend, style = MaterialTheme.typography.titleMedium, animate = true)
                    if (lastFlatSpend > 0) {
                        val pct = ((flatSpend - lastFlatSpend) * 100 / lastFlatSpend).toInt()
                        Caption("${if (pct >= 0) "+" else ""}$pct% vs last month", color = if (pct > 0) LocalStatus.current.negative else LocalStatus.current.positive)
                    }
                }
                AppCard(Modifier.weight(1f).appear(1)) {
                    FitText("Your real cost", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MoneyText(myShare + mySolo, style = MaterialTheme.typography.titleMedium, animate = true)
                    Caption("${Money.format(myShare)} shared + ${Money.format(mySolo)} personal")
                }
            }
        }

        item { SectionLabel("Your last 6 months") }
        item {
            AppCard {
                Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.Bottom) {
                    months.forEachIndexed { i, off ->
                        Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                            Box(
                                Modifier.fillMaxWidth().fillMaxHeight(monthly[i].toFloat() / monthlyMax * 0.8f + 0.02f)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(if (off == offset) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                            )
                            FitText(shortMonth.format(Date(monthBounds(off).first)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item { SectionLabel("Where your money went") }
        if (byCategory.isEmpty()) item { Caption("Nothing spent this month.") }
        byCategory.forEach { (cat, amt) ->
            item(key = "cat$cat") {
                Column {
                    Row2({ Text(cat, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }, { MoneyText(amt, style = MaterialTheme.typography.bodyMedium) })
                    ShareBar(amt.toFloat() / catMax)
                }
            }
        }

        item { SectionLabel("Who pays first (groups)") }
        item { Caption("Bar = paid up front this month. Right = their share.") }
        members.forEach { m ->
            item(key = "pay${m.uid}") {
                Column {
                    MemberRow(m) {
                        FitText("${Money.format(paid[m.uid] ?: 0)} / ${Money.format(owedShare[m.uid] ?: 0)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ShareBar((paid[m.uid] ?: 0).toFloat() / paidMax, color = MaterialTheme.colorScheme.secondary)
                }
            }
        }

        item { SectionLabel("Duties, all time") }
        item {
            AppCard {
                Row(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.weight(1f))
                    listOf("Done", "Covered", "Got cover", "Bought").forEach { FitText(it, Modifier.width(56.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                members.forEach { m ->
                    MemberRow(m) {
                        listOf(dutyTotal({ it.done }, m.uid), dutyTotal({ it.coversGiven }, m.uid), dutyTotal({ it.coversReceived }, m.uid), dutyTotal({ it.boughtOut }, m.uid)).forEach {
                            Text("${it ?: 0}", Modifier.width(56.dp), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(Space.xl)) }
    }
}
