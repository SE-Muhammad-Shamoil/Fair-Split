package com.shamoil.fairsplit.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import com.shamoil.fairsplit.ui.components.LedgerKind
import com.shamoil.fairsplit.ui.components.LedgerTag
import com.shamoil.fairsplit.ui.components.MoneyText
import com.shamoil.fairsplit.ui.components.categoryIcon
import com.shamoil.fairsplit.ui.components.softChipColors
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.shamoil.fairsplit.domain.Limits
import com.shamoil.fairsplit.domain.Validate
import com.shamoil.fairsplit.data.Expense
import com.shamoil.fairsplit.data.LedgerRef
import com.shamoil.fairsplit.domain.ItemLine
import com.shamoil.fairsplit.domain.Money
import com.shamoil.fairsplit.domain.SplitResult
import com.shamoil.fairsplit.domain.SplitType
import com.shamoil.fairsplit.domain.Splits
import com.shamoil.fairsplit.ui.AppViewModel
import com.shamoil.fairsplit.ui.Draft
import com.shamoil.fairsplit.ui.components.AppCard
import com.shamoil.fairsplit.ui.components.SoftField
import com.shamoil.fairsplit.ui.components.AttachmentPicker
import com.shamoil.fairsplit.ui.components.Avatar
import com.shamoil.fairsplit.ui.components.Caption
import com.shamoil.fairsplit.ui.components.IconText
import com.shamoil.fairsplit.ui.components.ChoiceChips
import com.shamoil.fairsplit.ui.components.ErrorText
import com.shamoil.fairsplit.ui.components.FormAction
import com.shamoil.fairsplit.ui.components.MemberPicker
import com.shamoil.fairsplit.ui.components.MemberRow
import com.shamoil.fairsplit.ui.components.ScreenScaffold
import com.shamoil.fairsplit.ui.components.SectionLabel
import com.shamoil.fairsplit.ui.components.VSpace
import com.shamoil.fairsplit.ui.theme.Space

private class ItemRow(name: String = "", amount: String = "", members: Set<String> = emptySet()) {
    var name by mutableStateOf(name)
    var amount by mutableStateOf(amount)
    var members by mutableStateOf(members)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExpenseScreen(vm: AppViewModel, ref: LedgerRef, editId: String?, nav: Nav, snackbar: SnackbarHostState) {
    val uid by vm.uid.collectAsState()
    val flat by vm.flat.collectAsState()
    val groups by vm.groups.collectAsState()
    val members by vm.members.collectAsState()
    val ledger by vm.ledger(ref).collectAsState()
    val homeCats by vm.homeCategories.collectAsState()
    val categoryNames = homeCats.map { it.name }
    val me = uid ?: return
    val f = flat ?: return

    val people: List<String> = when (ref) {
        is LedgerRef.Group -> groups.firstOrNull { it.id == ref.groupId }?.members(f) ?: listOf(me)
        is LedgerRef.Pair -> ref.pairKey.split("_")
        is LedgerRef.Personal -> listOf(me)
    }
    val peopleMembers = members.filter { it.uid in people }
    val shared = ref !is LedgerRef.Personal

    var title by rememberSaveable { mutableStateOf("") }
    var amountText by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("Groceries") }
    var date by rememberSaveable { mutableStateOf(System.currentTimeMillis()) }
    var note by rememberSaveable { mutableStateOf("") }
    var multiPayer by rememberSaveable { mutableStateOf(false) }
    var payer by rememberSaveable { mutableStateOf(me) }
    val payerAmounts = remember { mutableStateMapOf<String, String>() }
    var splitType by rememberSaveable { mutableStateOf(SplitType.EQUAL) }
    var included by remember(people) { mutableStateOf(people.toSet()) }
    val splitInputs = remember { mutableStateMapOf<String, String>() }
    val items = remember { mutableStateListOf(ItemRow()) }
    val drafts = remember { mutableStateListOf<Draft>() }
    var error by remember { mutableStateOf<String?>(null) }
    var showDate by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(editId == null) }
    var saving by remember { mutableStateOf(false) }

    val existing = editId?.let { id -> ledger.expenses.firstOrNull { it.id == id } }
    LaunchedEffect(existing) {
        if (!loaded && existing != null) {
            title = existing.title; amountText = Money.toInput(existing.amount); category = existing.category
            date = existing.date; note = existing.note
            if (existing.payers.size == 1) payer = existing.payers.keys.first()
            else { multiPayer = true; existing.payers.forEach { (k, v) -> payerAmounts[k] = Money.toInput(v) } }
            splitType = SplitType.EXACT
            existing.shares.forEach { (k, v) -> splitInputs[k] = Money.toInput(v) }
            loaded = true
        }
    }

    fun itemsTotal() = items.sumOf { Money.parse(it.amount) ?: 0L }

    fun save() {
        error = null
        val total = if (splitType == SplitType.ITEMS && shared) itemsTotal() else Money.parse(amountText)
        Validate.amount(total)?.let { error = it; return }
        Validate.title(title)?.let { error = it; return }
        if (total == null) return

        val payers: Map<String, Long> = when {
            !shared -> mapOf(me to total)
            !multiPayer -> mapOf(payer to total)
            else -> {
                val m = payerAmounts.mapNotNull { (k, v) -> Money.parse(v)?.takeIf { it > 0 }?.let { k to it } }.toMap()
                if (m.values.sum() != total) { error = "Payers add up to ${Money.format(m.values.sum())}, not ${Money.format(total)}"; return }
                m
            }
        }
        val split: SplitResult = if (!shared) SplitResult.Ok(mapOf(me to total)) else when (splitType) {
            SplitType.EQUAL -> Splits.equal(total, people.filter { it in included })
            SplitType.EXACT -> Splits.exact(total, splitInputs.mapNotNull { (k, v) -> Money.parse(v)?.let { k to it } }.toMap())
            SplitType.PERCENT -> Splits.percent(total, splitInputs.mapNotNull { (k, v) -> v.toDoubleOrNull()?.let { k to it } }.toMap())
            SplitType.SHARES -> Splits.shares(total, splitInputs.mapNotNull { (k, v) -> v.toIntOrNull()?.let { k to it } }.toMap())
            SplitType.ITEMS -> Splits.items(items.map { ItemLine(it.name, Money.parse(it.amount) ?: 0, it.members.toList()) })
        }
        val shares = when (split) {
            is SplitResult.Error -> { error = split.message; return }
            is SplitResult.Ok -> split.shares
        }
        saving = true
        val e = Expense(
            id = existing?.id ?: vm.repo.newExpenseId(ref),
            title = Validate.clean(title), amount = total, category = category, date = date, note = Validate.clean(note, keepNewlines = true).take(Limits.NOTE),
            payers = payers, shares = shares, splitType = if (shared) splitType.name else "PERSONAL",
            attachments = existing?.attachments ?: emptyList(), createdBy = existing?.createdBy ?: me,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
        )
        vm.saveExpense(ref, e, drafts.toList(), people) { nav.back() }
    }

    val kind = when (ref) {
        is LedgerRef.Group -> LedgerKind.GROUP
        is LedgerRef.Pair -> LedgerKind.PAIR
        is LedgerRef.Personal -> LedgerKind.MINE
    }
    val ledgerName = when (ref) {
        is LedgerRef.Group -> groups.firstOrNull { it.id == ref.groupId }?.name ?: "Group"
        is LedgerRef.Pair -> "You and ${vm.name(ref.pairKey.split("_").firstOrNull { it != me })}"
        is LedgerRef.Personal -> "Personal"
    }
    // Most expenses are "I paid, split equally", so those details start folded away.
    var detailsOpen by rememberSaveable { mutableStateOf(editId != null) }
    val arrow by animateFloatAsState(if (detailsOpen) 180f else 0f, label = "arrow")
    val summary = buildString {
        append(if (multiPayer) "Paid by several people" else "Paid by ${vm.name(payer)}")
        append(" · ")
        append(
            when (splitType) {
                SplitType.EQUAL -> "split equally between ${included.size}"
                SplitType.EXACT -> "split by amount"
                SplitType.PERCENT -> "split by %"
                SplitType.SHARES -> "split by shares"
                SplitType.ITEMS -> "split item by item"
            }
        )
    }

    ScreenScaffold(
        title = if (editId != null) "Edit expense" else "Add expense",
        onBack = nav::back, snackbar = snackbar,
        action = FormAction(if (saving) "Saving…" else "Save expense", error, enabled = !saving, onClick = ::save),
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            LedgerTag(kind, "Adding to $ledgerName")

            if (!(splitType == SplitType.ITEMS && shared)) {
                Caption("Amount in rupees", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                SoftField(
                    amountText, { amountText = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                    placeholder = { Text("0", style = MaterialTheme.typography.displayMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                    singleLine = true, container = Color.Transparent,
                    textStyle = MaterialTheme.typography.displayMedium.copy(textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            } else {
                Caption("Total from items", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                MoneyText(itemsTotal(), style = MaterialTheme.typography.displaySmall, modifier = Modifier.fillMaxWidth().wrapContentWidth())
            }
            SoftField(
                title, { title = it }, label = { Text("What was it for?") }, placeholder = { Text("Groceries from Imtiaz") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            // Start scrolled to the chosen category so the selection is always in view.
            val chips = rememberLazyListState(initialFirstVisibleItemIndex = categoryNames.indexOf(category).coerceAtLeast(0))
            LazyRow(state = chips, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                item {
                    FilterChip(
                        selected = false, onClick = { showDate = true }, label = { Text(fmtDay(date)) },
                        leadingIcon = { Icon(Icons.Filled.CalendarMonth, null, Modifier.size(18.dp)) },
                        shape = CircleShape, border = null, colors = softChipColors(),
                    )
                }
                items(categoryNames) { c ->
                    FilterChip(
                        selected = c == category, onClick = { category = c }, label = { Text(c) },
                        leadingIcon = { Icon(categoryIcon(c), null, Modifier.size(18.dp)) },
                        shape = CircleShape, border = null, colors = softChipColors(),
                    )
                }
            }

            if (shared) {
                AppCard(onClick = { detailsOpen = !detailsOpen }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f)) { included.take(4).forEach { Avatar(vm.member(it), 28.dp); Spacer(Modifier.width(Space.xs)) } }
                        Icon(Icons.Filled.ExpandMore, if (detailsOpen) "Hide split options" else "Show split options", Modifier.rotate(arrow))
                    }
                    VSpace(Space.sm)
                    Text(summary, style = MaterialTheme.typography.titleSmall)
                    val t = Money.parse(amountText)
                    if (splitType == SplitType.EQUAL && t != null && included.isNotEmpty()) Caption("${Money.format(t / included.size)} each")
                }
                AnimatedVisibility(detailsOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                        SectionLabel("Paid by")
                        ChoiceChips(listOf(false, true), multiPayer, { if (it) "Several people" else "One person" }, { multiPayer = it })
                        if (!multiPayer) {
                            ChoiceChips(people, payer, { vm.name(it) }, { payer = it })
                        } else {
                            peopleMembers.forEach { m ->
                                PersonAmountRow(vm, m.uid, payerAmounts[m.uid] ?: "", "Rs") { payerAmounts[m.uid] = it }
                            }
                        }

                        SectionLabel("Split")
                        ChoiceChips(SplitType.entries.toList(), splitType, { it.label }, { splitType = it; splitInputs.clear() })
                        when (splitType) {
                            SplitType.EQUAL -> MemberPicker(peopleMembers, included, { u -> included = if (u in included) included - u else included + u })
                            SplitType.EXACT -> peopleMembers.forEach { m -> PersonAmountRow(vm, m.uid, splitInputs[m.uid] ?: "", "Rs") { splitInputs[m.uid] = it } }
                            SplitType.PERCENT -> peopleMembers.forEach { m -> PersonAmountRow(vm, m.uid, splitInputs[m.uid] ?: "", "%") { splitInputs[m.uid] = it } }
                            SplitType.SHARES -> peopleMembers.forEach { m -> PersonAmountRow(vm, m.uid, splitInputs[m.uid] ?: "", "shares", KeyboardType.Number) { splitInputs[m.uid] = it } }
                            SplitType.ITEMS -> {
                                items.forEachIndexed { i, row ->
                                    AppCard(container = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            SoftField(row.name, { row.name = it }, label = { Text("Item ${i + 1}") }, singleLine = true, modifier = Modifier.weight(1f), container = MaterialTheme.colorScheme.surfaceContainer)
                                            Spacer(Modifier.width(Space.sm))
                                            SoftField(
                                                row.amount, { row.amount = it }, label = { Text("Rs") }, singleLine = true, modifier = Modifier.width(110.dp),
                                                container = MaterialTheme.colorScheme.surfaceContainer,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            )
                                            if (items.size > 1) IconButton(onClick = { items.removeAt(i) }) { Icon(Icons.Filled.Close, "Remove item") }
                                        }
                                        VSpace(Space.xs)
                                        MemberPicker(peopleMembers, row.members, { u -> row.members = if (u in row.members) row.members - u else row.members + u })
                                    }
                                }
                                TextButton(onClick = { items += ItemRow(members = people.toSet()) }) { IconText(Icons.Filled.Add, "Add item") }
                            }
                        }
                    }
                }
            }

            SoftField(note, { note = it }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth())
            AttachmentPicker(vm, drafts)
            if (shared) Caption("Photos and voice notes stay on phones and reach others when they're near you with the app open.")
            VSpace(Space.lg)
        }
    }

    if (showDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date)
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { date = it }; showDate = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}

@Composable
private fun PersonAmountRow(vm: AppViewModel, uid: String, value: String, suffix: String, type: KeyboardType = KeyboardType.Decimal, onChange: (String) -> Unit) {
    MemberRow(vm.member(uid)) {
        SoftField(
            value, onChange, singleLine = true, suffix = { Text(suffix) }, modifier = Modifier.width(140.dp),
            keyboardOptions = KeyboardOptions(keyboardType = type),
        )
    }
}

