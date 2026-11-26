package com.shamoil.fairsplit.ui.screens

import com.shamoil.fairsplit.ui.components.categoryColors
import androidx.compose.ui.text.style.TextOverflow
import com.shamoil.fairsplit.ui.components.FitText
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.shamoil.fairsplit.data.Account
import com.shamoil.fairsplit.data.Category
import com.shamoil.fairsplit.data.EntryType
import com.shamoil.fairsplit.data.Expense
import com.shamoil.fairsplit.data.Goal
import com.shamoil.fairsplit.data.LedgerRef
import com.shamoil.fairsplit.domain.Finance
import com.shamoil.fairsplit.domain.Limits
import com.shamoil.fairsplit.domain.Money
import com.shamoil.fairsplit.domain.Validate
import com.shamoil.fairsplit.ui.AppViewModel
import com.shamoil.fairsplit.ui.Draft
import com.shamoil.fairsplit.ui.components.AmountField
import com.shamoil.fairsplit.ui.components.AppCard
import com.shamoil.fairsplit.ui.components.AttachmentPicker
import com.shamoil.fairsplit.ui.components.Caption
import com.shamoil.fairsplit.ui.components.ChoiceChips
import com.shamoil.fairsplit.ui.components.EmptyState
import com.shamoil.fairsplit.ui.components.ErrorText
import com.shamoil.fairsplit.ui.components.FormAction
import com.shamoil.fairsplit.ui.components.HeroCard
import com.shamoil.fairsplit.ui.components.IconBadge
import com.shamoil.fairsplit.ui.components.IconText
import com.shamoil.fairsplit.ui.components.LedgerKind
import com.shamoil.fairsplit.ui.components.LedgerTag
import com.shamoil.fairsplit.ui.components.MoneyText
import com.shamoil.fairsplit.ui.components.Row2
import com.shamoil.fairsplit.ui.components.ScreenScaffold
import com.shamoil.fairsplit.ui.components.SectionLabel
import com.shamoil.fairsplit.ui.components.ShareBar
import com.shamoil.fairsplit.ui.components.SoftField
import com.shamoil.fairsplit.ui.components.VSpace
import com.shamoil.fairsplit.ui.components.appear
import com.shamoil.fairsplit.ui.components.categoryIcon
import com.shamoil.fairsplit.ui.components.softChipColors
import com.shamoil.fairsplit.ui.theme.LocalStatus
import com.shamoil.fairsplit.ui.theme.Space
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class PersonalTab(val label: String) { OVERVIEW("Overview"), ACTIVITY("Activity"), BUDGET("Budget"), GOALS("Goals") }

private fun monthRange(offset: Int): Pair<Long, Long> {
    val c = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); add(Calendar.MONTH, offset)
    }
    val start = c.timeInMillis
    c.add(Calendar.MONTH, 1)
    return start to c.timeInMillis
}

private val monthTitle = SimpleDateFormat("MMMM yyyy", Locale.US)
private val dayTitle = SimpleDateFormat("EEE, d MMM", Locale.US)

/** Personal finance: everything you need to track and budget your own money. Only you see it. */
@Composable
fun PersonalScreen(vm: AppViewModel, nav: Nav, snackbar: SnackbarHostState) {
    val uid by vm.uid.collectAsState()
    val me = uid ?: return
    var tab by rememberSaveable { mutableStateOf(PersonalTab.OVERVIEW) }
    var offset by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(offset) { vm.ensureHistory(monthRange(offset).first) }
    val context = LocalContext.current

    ScreenScaffold(
        "Personal", onBack = nav::back, snackbar = snackbar,
        actions = { IconButton(onClick = { vm.exportPersonalCsv(context) }) { Icon(Icons.Filled.FileDownload, "Export to CSV") } },
        floatingActionButton = {
            if (tab != PersonalTab.GOALS) ExtendedFloatingActionButton(
                onClick = { nav.addExpense(LedgerRef.Personal(me)) }, icon = { Icon(Icons.Filled.Add, null) }, text = { FitText("Add") },
                containerColor = com.shamoil.fairsplit.ui.theme.LocalStatus.current.fab, contentColor = com.shamoil.fairsplit.ui.theme.LocalStatus.current.onFab,
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.sm)) {
                PersonalTab.entries.forEachIndexed { i, t ->
                    SegmentedButton(
                        selected = tab == t, onClick = { tab = t },
                        shape = SegmentedButtonDefaults.itemShape(i, PersonalTab.entries.size),
                        icon = {},
                        label = { FitText(t.label) },
                    )
                }
            }
            if (tab != PersonalTab.GOALS) {
                Row(Modifier.padding(horizontal = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { offset-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month") }
                    Text(monthTitle.format(Date(monthRange(offset).first)), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = { offset++ }, enabled = offset < 0) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month") }
                }
            }
            AnimatedContent(tab, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "personalTab") { t ->
                when (t) {
                    PersonalTab.OVERVIEW -> Overview(vm, nav, offset)
                    PersonalTab.ACTIVITY -> Activity(vm, nav, offset)
                    PersonalTab.BUDGET -> BudgetTab(vm, offset)
                    PersonalTab.GOALS -> GoalsTab(vm)
                }
            }
        }
    }
}

@Composable
private fun Overview(vm: AppViewModel, nav: Nav, offset: Int) {
    val personal by vm.personal.collectAsState()
    val budgets by vm.budgets.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val groupLedgers by vm.groupLedgers.collectAsState()
    val pairLedgers by vm.pairLedgers.collectAsState()
    val uid by vm.uid.collectAsState()
    val me = uid ?: return
    val (from, until) = monthRange(offset)
    val sum = Finance.summary(personal.expenses, from, until)
    val lines = Finance.budgetLines(budgets, personal.expenses, from, until)
    val byCat = Finance.spentByCategory(personal.expenses, from, until)
    val sharedShare = (groupLedgers.values + pairLedgers.values).flatMap { it.expenses }
        .filter { it.date in from until until && it.kind != com.shamoil.fairsplit.data.ExpenseKind.DUTY_COVER }.sumOf { it.shares[me] ?: 0L }
    // Running totals cover the whole history; fall back to loaded entries until they're built.
    val balances = personal.totals?.takeIf { it.built }?.let { Finance.accountBalances(accounts, it.accounts) }
        ?: Finance.accountBalances(accounts, personal.expenses)
    val status = LocalStatus.current
    var addingAccount by remember { mutableStateOf<Account?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Space.lg, top = Space.sm, end = Space.lg, bottom = Space.fabClearance),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        item {
            HeroCard(Modifier.appear(0)) {
                Text("Left this month", style = MaterialTheme.typography.labelLarge)
                MoneyText(sum.left, signed = true, style = MaterialTheme.typography.displaySmall, animate = true)
                Text(
                    if (sum.income > 0) "You've kept ${(sum.savingsRate * 100).toInt()}% of your income" else "Add your income to see what's left",
                    style = MaterialTheme.typography.bodyMedium,
                )
                VSpace(Space.lg)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.xl)) {
                    Column { Text("Income", style = MaterialTheme.typography.labelMedium); MoneyText(sum.income, style = MaterialTheme.typography.titleMedium, animate = true) }
                    Column { Text("Spent", style = MaterialTheme.typography.labelMedium); MoneyText(sum.spent, style = MaterialTheme.typography.titleMedium, animate = true) }
                }
            }
        }
        if (sharedShare > 0) item {
            Caption("Plus ${Money.format(sharedShare)} as your share of shared expenses this month.")
        }

        item { SectionLabel("Budgets") }
        if (lines.isEmpty()) item {
            AppCard { Caption("No budgets yet. Open Budget to split your income across categories.") }
        }
        itemsIndexed(lines.take(5), key = { _, l -> "b" + l.category }) { i, l ->
            Column(Modifier.appear(i + 1)) {
                Row2({ Icon(categoryIcon(l.category), null, Modifier.size(18.dp)); Spacer(Modifier.width(Space.sm)); Text(l.category, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }, {
                    FitText("${Money.format(l.spent)} of ${Money.format(l.limit)}", style = MaterialTheme.typography.bodySmall, color = if (l.over) status.negative else MaterialTheme.colorScheme.onSurfaceVariant)
                })
                VSpace(Space.xs)
                ShareBar(l.fraction.coerceAtMost(1f), color = when {
                    l.over -> status.negative
                    l.fraction > 0.85f -> status.warning
                    else -> MaterialTheme.colorScheme.primary
                })
                if (l.over) Caption("${Money.format(-l.left)} over budget", color = status.negative)
            }
        }

        if (byCat.isNotEmpty()) {
            item { SectionLabel("Where it went") }
            val maxCat = byCat.first().second.coerceAtLeast(1L)
            items(byCat.take(6), key = { "c" + it.first }) { (cat, amt) ->
                Column {
                    Row2({ Icon(categoryIcon(cat), null, Modifier.size(18.dp)); Spacer(Modifier.width(Space.sm)); Text(cat, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }, {
                        MoneyText(amt, style = MaterialTheme.typography.bodyMedium)
                    })
                    ShareBar(amt.toFloat() / maxCat, color = MaterialTheme.colorScheme.secondary)
                }
            }
        }

        item {
            Row2({ SectionLabel("Accounts") }, { TextButton(onClick = { addingAccount = Account("", "", "cash", 0, 0) }) { IconText(Icons.Filled.Add, "Add") } })
        }
        if (accounts.isEmpty()) item {
            AppCard { Caption("Add accounts like Cash, Bank or a mobile wallet to see a balance for each.") }
        }
        items(accounts, key = { "a" + it.id }) { a ->
            AppCard(onClick = { addingAccount = a }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(categoryIcon(a.icon), size = 36.dp)
                    Spacer(Modifier.width(Space.md))
                    Text(a.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    MoneyText(balances[a.name] ?: a.opening, style = MaterialTheme.typography.titleSmall, colored = (balances[a.name] ?: 0) < 0)
                }
            }
        }
    }
    addingAccount?.let { a -> AccountDialog(vm, a) { addingAccount = null } }
}

@Composable
private fun AccountDialog(vm: AppViewModel, a: Account, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(a.name) }
    var icon by remember { mutableStateOf(a.icon) }
    var opening by remember { mutableStateOf(if (a.opening > 0) Money.toInput(a.opening) else "") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (a.id.isEmpty()) "Add account" else "Edit ${a.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SoftField(name, { name = it.take(Limits.NAME); error = null }, label = { Text("Name") }, placeholder = { Text("Meezan Bank") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                VSpace()
                ChoiceChips(listOf("cash", "bank", "phone", "savings"), icon, { mapOf("cash" to "Cash", "bank" to "Bank", "phone" to "Wallet", "savings" to "Savings")[it]!! }, { icon = it })
                VSpace()
                AmountField(opening, { opening = it }, label = "Starting balance")
                ErrorText(error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Validate.name(name, "account name")?.let { error = it; return@TextButton }
                val o = if (opening.isBlank()) 0L else Money.parse(opening) ?: run { error = "Check the starting balance"; return@TextButton }
                vm.saveAccount(a.copy(name = Validate.clean(name), icon = icon, opening = o), onDismiss)
            }) { FitText("Save") }
        },
        dismissButton = {
            Row {
                if (a.id.isNotEmpty()) TextButton(onClick = { vm.deleteAccount(a); onDismiss() }) { FitText("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { FitText("Cancel") }
            }
        },
    )
}

@Composable
private fun Activity(vm: AppViewModel, nav: Nav, offset: Int) {
    val personal by vm.personal.collectAsState()
    val uid by vm.uid.collectAsState()
    val me = uid ?: return
    val status = LocalStatus.current
    var filter by rememberSaveable { mutableStateOf("All") }
    var query by rememberSaveable { mutableStateOf("") }
    val (from, until) = monthRange(offset)
    val rows = personal.expenses.filter { Finance.inRange(it, from, until) }
        .filter { filter == "All" || (filter == "Income") == (it.entryType == EntryType.INCOME) }
        .filter { query.isBlank() || it.title.contains(query, true) || it.category.contains(query, true) || it.note.contains(query, true) }
        .sortedByDescending { it.date }
    val byDay = rows.groupBy { dayTitle.format(Date(it.date)) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Space.lg, top = Space.sm, end = Space.lg, bottom = Space.fabClearance),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        item {
            SoftField(query, { query = it.take(Limits.TITLE) }, placeholder = { Text("Search") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            VSpace(Space.sm)
            ChoiceChips(listOf("All", "Spending", "Income"), filter, { it }, { filter = it })
        }
        if (rows.isEmpty()) item { EmptyState("Nothing here", "Tap Add to record spending or income.") }
        byDay.forEach { (day, list) ->
            item(key = "d$day") { SectionLabel(day) }
            itemsIndexed(list, key = { _, e -> e.id }) { i, e ->
                val income = e.entryType == EntryType.INCOME
                AppCard(Modifier.appear(i).animateItem(), onClick = { nav.expense(LedgerRef.Personal(me), e.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(
                            categoryIcon(e.category),
                            container = if (income) status.positiveBg else MaterialTheme.colorScheme.surfaceContainerHigh,
                            tint = if (income) status.positive else MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(Space.md))
                        Column(Modifier.weight(1f)) {
                            Text(e.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Caption(listOf(e.category, e.account).filter { it.isNotBlank() }.joinToString(" · "))
                        }
                        MoneyText(if (income) e.amount else -e.amount, signed = true, colored = true, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
    }
}

/**
 * Budget split: set your monthly income, then allot it across categories by amount or %.
 * Shows what's left to allot, and below it, this month's spending against each allotment.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BudgetTab(vm: AppViewModel, offset: Int) {
    val personal by vm.personal.collectAsState()
    val budgets by vm.budgets.collectAsState()
    val planned by vm.plannedIncome.collectAsState()
    val categories by vm.personalExpenseCategories.collectAsState()
    val status = LocalStatus.current
    val (from, until) = monthRange(offset)
    val lines = Finance.budgetLines(budgets, personal.expenses, from, until)
    val spent = Finance.spentByCategory(personal.expenses, from, until).toMap()

    var editing by rememberSaveable { mutableStateOf(false) }
    var byPercent by rememberSaveable { mutableStateOf(false) }
    var incomeText by remember(planned) { mutableStateOf(if (planned > 0) Money.toInput(planned) else "") }
    val inputs = remember { mutableStateMapOf<String, String>() }
    var error by remember { mutableStateOf<String?>(null) }
    var newCategory by remember { mutableStateOf<Category?>(null) }

    LaunchedEffect(budgets, editing) {
        if (editing && inputs.isEmpty()) budgets.forEach { inputs[it.category] = Money.toInput(it.limit) }
    }
    val income = Money.parse(incomeText) ?: 0L
    fun allotted(): Map<String, Long> = inputs.mapValues { (_, v) ->
        if (byPercent) Finance.percentOf(income, v.toDoubleOrNull() ?: 0.0) else (Money.parse(v) ?: 0L)
    }
    val left = Finance.unallotted(income, allotted())

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Space.lg, top = Space.sm, end = Space.lg, bottom = Space.fabClearance),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        if (!editing) {
            item {
                AppCard(Modifier.appear(0), container = MaterialTheme.colorScheme.primaryContainer) {
                    Text("Monthly plan", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    if (planned > 0) {
                        Caption("Income ${Money.format(planned)} · allotted ${Money.format(budgets.sumOf { it.limit })}", color = MaterialTheme.colorScheme.onPrimaryContainer)
                        val free = planned - budgets.sumOf { it.limit }
                        if (free != 0L) Caption(if (free > 0) "${Money.format(free)} not allotted yet" else "${Money.format(-free)} more allotted than you earn", color = MaterialTheme.colorScheme.onPrimaryContainer)
                    } else {
                        Caption("Split your monthly income across categories so you know what you can spend.", color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    VSpace()
                    FilledTonalButton(onClick = { inputs.clear(); editing = true }) { FitText(if (budgets.isEmpty()) "Plan my budget" else "Edit the split") }
                }
            }
            if (lines.isEmpty()) item { EmptyState("No budgets yet", "Plan your budget to see spending against each category.") }
            itemsIndexed(lines, key = { _, l -> "l" + l.category }) { i, l ->
                AppCard(Modifier.appear(i + 1)) {
                    Row2({ categoryColors(l.category).let { (cb, cf) -> IconBadge(categoryIcon(l.category), size = 32.dp, container = cb, tint = cf) }; Spacer(Modifier.width(Space.md)); Text(l.category, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }, {
                        Column(horizontalAlignment = Alignment.End) {
                            MoneyText(l.left, style = MaterialTheme.typography.titleSmall, plainColor = if (l.over) status.negative else MaterialTheme.colorScheme.onSurface)
                            Caption(if (l.over) "over" else "left")
                        }
                    })
                    VSpace(Space.sm)
                    ShareBar(l.fraction.coerceAtMost(1f), color = if (l.over) status.negative else if (l.fraction > 0.85f) status.warning else MaterialTheme.colorScheme.primary)
                    Caption("${Money.format(l.spent)} spent of ${Money.format(l.limit)}")
                }
            }
        } else {
            item {
                AppCard {
                    Text("Your monthly income", style = MaterialTheme.typography.titleSmall)
                    AmountField(incomeText, { incomeText = it }, label = "Income")
                    VSpace()
                    Row2({ ChoiceChips(listOf(false, true), byPercent, { if (it) "By %" else "By amount" }, { byPercent = it; inputs.clear() }) }, {})
                    VSpace(Space.sm)
                    FilledTonalButton(onClick = {
                        if (income <= 0) { error = "Enter your income first"; return@FilledTonalButton }
                        val plan = Finance.split503020(income, categories.map { it.name }.filter { it != "Other" })
                        inputs.clear()
                        plan.forEach { (k, v) -> inputs[k] = if (byPercent) "%.1f".format(Locale.US, v * 100.0 / income) else Money.toInput(v) }
                        error = null
                    }) { FitText("Start from 50/30/20") }
                    Caption("50% needs, 30% wants, 20% savings. Adjust anything after.")
                }
            }
            item {
                AppCard(container = if (left < 0) status.negativeBg else MaterialTheme.colorScheme.secondaryContainer) {
                    Row2({ FitText(if (left >= 0) "Left to allot" else "Over-allotted", style = MaterialTheme.typography.titleSmall) }, {
                        MoneyText(kotlin.math.abs(left), style = MaterialTheme.typography.titleMedium, animate = true)
                    })
                }
            }
            items(categories, key = { "e" + it.name }) { c ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    categoryColors(c.name).let { (cb, cf) -> IconBadge(categoryIcon(c.icon), size = 32.dp, container = cb, tint = cf) }
                    Spacer(Modifier.width(Space.md))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val s = spent[c.name] ?: 0L
                        if (s > 0) Caption("${Money.format(s)} spent")
                    }
                    SoftField(
                        inputs[c.name] ?: "", { v -> inputs[c.name] = v.filter { ch -> ch.isDigit() || ch == '.' }.take(12) },
                        singleLine = true, modifier = Modifier.width(130.dp),
                        suffix = { Text(if (byPercent) "%" else Money.symbol) },
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                    )
                }
            }
            item {
                TextButton(onClick = { newCategory = Category("", "", "other", 0, EntryType.EXPENSE) }) { IconText(Icons.Filled.Add, "Add a category") }
                ErrorText(error)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    TextButton(onClick = { editing = false; inputs.clear() }) { FitText("Cancel") }
                    FilledTonalButton(onClick = {
                        if (income <= 0) { error = "Enter your monthly income"; return@FilledTonalButton }
                        val limits = categories.associate { it.name to (allotted()[it.name] ?: 0L) } + budgets.filter { b -> categories.none { it.name == b.category } }.associate { it.category to 0L }
                        vm.saveBudgetPlan(income, limits) { editing = false; inputs.clear() }
                    }) { FitText("Save budget") }
                }
            }
        }
    }
    newCategory?.let { c -> CategoryDialog(c, onSave = { vm.savePersonalCategory(it) { newCategory = null } }, onDelete = null, onDismiss = { newCategory = null }) }
}

@Composable
private fun GoalsTab(vm: AppViewModel) {
    val goals by vm.goals.collectAsState()
    val status = LocalStatus.current
    var editing by remember { mutableStateOf<Goal?>(null) }
    var adding by remember { mutableStateOf<Goal?>(null) }
    // Celebrate when a goal crosses its target.
    var celebrate by remember { mutableIntStateOf(0) }
    var reached by remember { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(goals) {
        val now = goals.filter { it.target > 0 && it.saved >= it.target }.map { it.id }.toSet()
        val before = reached
        if (before != null && (now - before).isNotEmpty()) celebrate++
        reached = now
    }

    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Space.lg, top = Space.sm, end = Space.lg, bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        if (goals.isEmpty()) item {
            EmptyState("Save for something", "A phone, an emergency fund, a trip home. Add a goal and put money towards it.")
        }
        itemsIndexed(goals, key = { _, g -> g.id }) { i, g ->
            val frac = if (g.target <= 0) 0f else (g.saved.toFloat() / g.target).coerceIn(0f, 1f)
            AppCard(Modifier.appear(i), onClick = { editing = g }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Filled.Savings, size = 44.dp, container = status.positiveBg, tint = status.positive)
                    Spacer(Modifier.width(Space.md))
                    Column(Modifier.weight(1f)) {
                        Text(g.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Caption("${Money.format(g.saved)} of ${Money.format(g.target)}" + if (frac >= 1f) " · reached!" else "")
                    }
                    Text("${(frac * 100).toInt()}%", style = MaterialTheme.typography.titleMedium, color = status.positive)
                }
                VSpace(Space.sm)
                ShareBar(frac, color = status.positive)
                if (frac < 1f) TextButton(onClick = { adding = g }) { IconText(Icons.Filled.Add, "Add money") }
            }
        }
        item {
            FilledTonalButton(onClick = { editing = Goal("", "", "savings", 0, 0, 0) }, modifier = Modifier.fillMaxWidth()) { IconText(Icons.Filled.Add, "New goal") }
        }
    }
    com.shamoil.fairsplit.ui.components.ConfettiBurst(celebrate, Modifier.fillMaxSize())
    }
    editing?.let { g -> GoalDialog(vm, g) { editing = null } }
    adding?.let { g -> AddToGoalDialog(vm, g) { adding = null } }
}

@Composable
private fun GoalDialog(vm: AppViewModel, g: Goal, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(g.name) }
    var target by remember { mutableStateOf(if (g.target > 0) Money.toInput(g.target) else "") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (g.id.isEmpty()) "New goal" else "Edit ${g.name}") },
        text = {
            Column {
                SoftField(name, { name = it.take(Limits.NAME); error = null }, label = { Text("What are you saving for?") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                VSpace()
                AmountField(target, { target = it }, label = "Target")
                ErrorText(error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Validate.name(name, "goal name")?.let { error = it; return@TextButton }
                val t = Money.parse(target)
                Validate.amount(t)?.let { error = it; return@TextButton }
                vm.saveGoal(g.copy(name = Validate.clean(name), target = t!!), onDismiss)
            }) { FitText("Save") }
        },
        dismissButton = {
            Row {
                if (g.id.isNotEmpty()) TextButton(onClick = { vm.deleteGoal(g); onDismiss() }) { FitText("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { FitText("Cancel") }
            }
        },
    )
}

@Composable
private fun AddToGoalDialog(vm: AppViewModel, g: Goal, onDismiss: () -> Unit) {
    var amount by remember { mutableStateOf("") }
    val accounts = vm.accountNames()
    var account by remember { mutableStateOf(accounts.first()) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to ${g.name}") },
        text = {
            Column {
                AmountField(amount, { amount = it; error = null }, label = "Amount")
                VSpace()
                Caption("From")
                ChoiceChips(accounts, account, { it }, { account = it })
                ErrorText(error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val a = Money.parse(amount)
                Validate.amount(a)?.let { error = it; return@TextButton }
                vm.addToGoal(g, a!!, account); onDismiss()
            }) { FitText("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { FitText("Cancel") } },
    )
}

/** Add or edit a personal entry: spending or income, with category, account, date, note and media. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddPersonalScreen(vm: AppViewModel, editId: String?, nav: Nav, snackbar: SnackbarHostState) {
    val uid by vm.uid.collectAsState()
    val personal by vm.personal.collectAsState()
    val expenseCats by vm.personalExpenseCategories.collectAsState()
    val incomeCats by vm.personalIncomeCategories.collectAsState()
    vm.accounts.collectAsState().value
    val me = uid ?: return
    val existing = editId?.let { id -> personal.expenses.firstOrNull { it.id == id } }

    var type by rememberSaveable { mutableStateOf(EntryType.EXPENSE) }
    var amountText by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("Groceries") }
    val accounts = vm.accountNames()
    var account by rememberSaveable { mutableStateOf(accounts.first()) }
    var date by rememberSaveable { mutableStateOf(System.currentTimeMillis()) }
    var note by rememberSaveable { mutableStateOf("") }
    val drafts = remember { mutableStateListOf<Draft>() }
    var error by remember { mutableStateOf<String?>(null) }
    var showDate by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(editId == null) }
    var saving by remember { mutableStateOf(false) }
    var newCategory by remember { mutableStateOf<Category?>(null) }

    LaunchedEffect(existing) {
        if (!loaded && existing != null) {
            type = existing.entryType; amountText = Money.toInput(existing.amount); title = existing.title
            category = existing.category; account = existing.account.ifBlank { accounts.first() }; date = existing.date; note = existing.note
            loaded = true
        }
    }
    val cats = if (type == EntryType.INCOME) incomeCats else expenseCats
    LaunchedEffect(type) { if (cats.none { it.name == category }) category = cats.first().name }

    fun save() {
        val total = Money.parse(amountText)
        Validate.amount(total)?.let { error = it; return }
        Validate.title(title)?.let { error = it; return }
        saving = true
        val ref = LedgerRef.Personal(me)
        vm.savePersonal(
            Expense(
                id = existing?.id ?: vm.repo.newExpenseId(ref), title = Validate.clean(title), amount = total!!, category = category,
                date = date, note = Validate.clean(note, keepNewlines = true).take(Limits.NOTE), payers = mapOf(me to total), shares = mapOf(me to total),
                splitType = "PERSONAL", attachments = existing?.attachments ?: emptyList(), createdBy = me,
                createdAt = existing?.createdAt ?: System.currentTimeMillis(), entryType = type, account = account,
            ),
            drafts.toList(),
        ) { nav.back() }
        saving = false
    }

    ScreenScaffold(
        if (editId != null) "Edit entry" else "Add to personal", onBack = nav::back, snackbar = snackbar,
        action = FormAction(if (type == EntryType.INCOME) "Save income" else "Save spending", error, enabled = !saving, onClick = ::save),
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            LedgerTag(LedgerKind.MINE, "Private · only you see this")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(EntryType.EXPENSE to "Spending", EntryType.INCOME to "Income").forEachIndexed { i, (t, l) ->
                    SegmentedButton(selected = type == t, onClick = { type = t }, shape = SegmentedButtonDefaults.itemShape(i, 2), icon = {}, label = { FitText(l) })
                }
            }
            Caption("Amount", modifier = Modifier.fillMaxWidth())
            AmountField(amountText, { amountText = it }, big = true)
            SoftField(
                title, { title = it.take(Limits.TITLE) }, label = { Text(if (type == EntryType.INCOME) "From" else "What was it for?") },
                placeholder = { Text(if (type == EntryType.INCOME) "November salary" else "Lunch with friends") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            val chips = rememberLazyListState(initialFirstVisibleItemIndex = cats.indexOfFirst { it.name == category }.coerceAtLeast(0))
            LazyRow(state = chips, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                items(cats, key = { it.name }) { c ->
                    FilterChip(
                        selected = c.name == category, onClick = { category = c.name }, label = { Text(c.name) },
                        leadingIcon = { Icon(categoryIcon(c.icon), null, Modifier.size(18.dp)) },
                        shape = CircleShape, border = null, colors = softChipColors(),
                    )
                }
                item {
                    FilterChip(selected = false, onClick = { newCategory = Category("", "", "other", 0, type) }, label = { Text("New") },
                        leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(18.dp)) }, shape = CircleShape, border = null, colors = softChipColors())
                }
            }
            Caption(if (type == EntryType.INCOME) "Into" else "Paid from")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                accounts.forEach { a ->
                    FilterChip(selected = a == account, onClick = { account = a }, label = { Text(a) }, shape = CircleShape, border = null, colors = softChipColors())
                }
                FilterChip(selected = false, onClick = { showDate = true }, label = { Text(fmtDay(date)) },
                    leadingIcon = { Icon(Icons.Filled.CalendarMonth, null, Modifier.size(18.dp)) }, shape = CircleShape, border = null, colors = softChipColors())
            }
            SoftField(note, { note = it.take(Limits.NOTE) }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth())
            AttachmentPicker(vm, drafts)
            VSpace(Space.lg)
        }
    }

    if (showDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date)
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { date = it }; showDate = false }) { FitText("OK") } },
            dismissButton = { TextButton(onClick = { showDate = false }) { FitText("Cancel") } },
        ) { DatePicker(state) }
    }
    newCategory?.let { c -> CategoryDialog(c, onSave = { vm.savePersonalCategory(it) { category = it.name; newCategory = null } }, onDelete = null, onDismiss = { newCategory = null }) }
}

