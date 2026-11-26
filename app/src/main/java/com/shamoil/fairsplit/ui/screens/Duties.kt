package com.shamoil.fairsplit.ui.screens

import com.shamoil.fairsplit.ui.components.FitText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import com.shamoil.fairsplit.ui.components.softChipColors
import com.shamoil.fairsplit.ui.components.IconBadge
import com.shamoil.fairsplit.ui.components.ChoiceChips
import com.shamoil.fairsplit.ui.DutyBoard
import com.shamoil.fairsplit.data.DutyType
import com.shamoil.fairsplit.data.DUTY_TEMPLATES
import com.shamoil.fairsplit.data.DUTY_ICONS
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material.icons.filled.Yard
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SoupKitchen
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.LocalLaundryService
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Add
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.shamoil.fairsplit.ui.components.bob
import com.shamoil.fairsplit.ui.components.Motion
import com.shamoil.fairsplit.ui.components.appear
import androidx.compose.ui.unit.dp
import com.shamoil.fairsplit.data.ExcuseStatus
import com.shamoil.fairsplit.domain.Duty
import com.shamoil.fairsplit.domain.Money
import com.shamoil.fairsplit.ui.AppViewModel
import com.shamoil.fairsplit.ui.Draft
import com.shamoil.fairsplit.ui.components.AppCard
import com.shamoil.fairsplit.ui.components.SoftField
import com.shamoil.fairsplit.ui.components.AttachmentList
import com.shamoil.fairsplit.ui.components.AttachmentPicker
import com.shamoil.fairsplit.ui.components.Avatar
import com.shamoil.fairsplit.ui.components.Caption
import com.shamoil.fairsplit.ui.components.IconText
import com.shamoil.fairsplit.ui.components.FloatingTitle
import com.shamoil.fairsplit.ui.components.PeopleLine
import com.shamoil.fairsplit.ui.components.MemberPicker
import com.shamoil.fairsplit.ui.components.MemberRow
import com.shamoil.fairsplit.ui.components.CenteredBar
import com.shamoil.fairsplit.ui.components.ErrorText
import com.shamoil.fairsplit.ui.components.FormAction
import com.shamoil.fairsplit.ui.components.Pill
import com.shamoil.fairsplit.ui.components.Row2
import com.shamoil.fairsplit.ui.components.ScreenScaffold
import com.shamoil.fairsplit.ui.components.SectionLabel
import com.shamoil.fairsplit.ui.components.VSpace
import com.shamoil.fairsplit.ui.theme.LocalStatus
import com.shamoil.fairsplit.ui.theme.Space
import java.util.Calendar

private fun endOfDay(t: Long) = Calendar.getInstance().apply {
    timeInMillis = t; set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59)
}.timeInMillis

fun dutyIcon(name: String): ImageVector = when (name) {
    "water" -> Icons.Filled.WaterDrop
    "trash" -> Icons.Filled.Delete
    "dishes" -> Icons.Filled.Restaurant
    "clean" -> Icons.Filled.CleaningServices
    "cart" -> Icons.Filled.ShoppingCart
    "cook" -> Icons.Filled.SoupKitchen
    "laundry" -> Icons.Filled.LocalLaundryService
    "plant" -> Icons.Filled.Yard
    else -> Icons.Filled.Star
}

/** Duties tab: every duty the home shares, who's next, and a plain "Mark done". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DutiesScreen(vm: AppViewModel, padding: PaddingValues, nav: Nav) {
    val uid by vm.uid.collectAsState()
    val flat by vm.flat.collectAsState()
    val members by vm.members.collectAsState()
    val boards by vm.dutyBoards.collectAsState()
    val logs by vm.dutyLogs.collectAsState()
    val types by vm.dutyTypes.collectAsState()
    val away by vm.away.collectAsState()
    val excuses by vm.excuses.collectAsState()
    val me = uid ?: return
    val f = flat ?: return
    val status = LocalStatus.current
    val now = System.currentTimeMillis()

    var marking by remember { mutableStateOf<DutyBoard?>(null) }
    var editing by remember { mutableStateOf<DutyType?>(null) }
    var showAway by remember { mutableStateOf(false) }
    val active = boards.filter { it.type.active }
    var statsFor by remember { mutableStateOf<String?>(null) }
    val shown = active.firstOrNull { it.type.id == statsFor } ?: active.firstOrNull()

    LazyColumn(
        Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(start = Space.lg, top = Space.sm, end = Space.lg, bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        if (active.isEmpty()) {
            item {
                AppCard(Modifier.appear(0), container = MaterialTheme.colorScheme.primaryContainer) {
                    FloatingTitle(Icons.Filled.Checklist, "Set up your home's duties", MaterialTheme.colorScheme.onPrimaryContainer)
                    VSpace()
                    Caption(
                        "Add the chores you share. FairSplit keeps a fair rotation for each one and shows who's up next.",
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    VSpace(Space.md)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                        DUTY_TEMPLATES.filter { t -> types.none { it.name.equals(t.first, true) } }.forEach { (n, icon) ->
                            FilledTonalButton(onClick = { vm.saveDutyType(DutyType("", n, icon, 1, true, 0)) }) { IconText(dutyIcon(icon), n) }
                        }
                    }
                }
            }
        }

        itemsIndexed(active, key = { _, b -> "d" + b.type.id }) { i, b ->
            AppCard(Modifier.appear(i)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(dutyIcon(b.type.icon), size = 44.dp)
                    Spacer(Modifier.width(Space.md))
                    Column(Modifier.weight(1f)) {
                        Text(b.type.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Caption(
                            (if (b.type.perTurn == 1) "1 person a turn" else "${b.type.perTurn} people a turn") +
                                if (b.lastAt > 0) " · last done ${agoPhrase(b.lastAt)}" else " · not done yet"
                        )
                    }
                    IconButton(onClick = { editing = b.type }) { Icon(Icons.Filled.Edit, "Edit ${b.type.name}") }
                }
                VSpace(Space.md)
                Caption("Up next")
                VSpace(Space.xs)
                if (b.nextUp.isEmpty()) Caption("Nobody is available right now")
                else PeopleLine(b.nextUp.map { vm.member(it) }, b.nextUp.joinToString(" and ") { vm.name(it) })
                VSpace(Space.md)
                Button(onClick = { marking = b }, modifier = Modifier.fillMaxWidth()) { IconText(Icons.Filled.Check, "Mark done") }
            }
        }

        item {
            FilledTonalButton(onClick = { editing = DutyType("", "", "star", 1, true, 0) }, modifier = Modifier.fillMaxWidth()) {
                IconText(Icons.Filled.Add, "Add a duty")
            }
            if (members.size < 2) {
                VSpace()
                Caption("Turns are shared once others join. Share the invite code from Home or Settings.")
            }
        }

        if (shown != null) {
            item {
                SectionLabel("Who's behind")
                Caption("Each person's fair share of turns minus what they've done.")
                if (active.size > 1) {
                    VSpace(Space.sm)
                    ChoiceChips(active.map { it.type.id }, shown.type.id, { id -> active.first { it.type.id == id }.type.name }, { statsFor = it })
                }
            }
            val stats = shown.stats
            val maxAbs = (stats.backlog.values.maxOfOrNull { kotlin.math.abs(it) } ?: 1.0).coerceAtLeast(1.0)
            items(members.sortedByDescending { stats.backlog[it.uid] ?: 0.0 }, key = { "bl" + shown.type.id + it.uid }) { m ->
                val b = stats.backlog[m.uid] ?: 0.0
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = Space.xs)) {
                    Avatar(m, 32.dp)
                    Spacer(Modifier.width(Space.sm))
                    Column(Modifier.width(96.dp)) {
                        Text(vm.name(m.uid), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        when {
                            Duty.isExcused(m.uid, now, excuses) -> Caption("Excused")
                            Duty.isAway(m.uid, now, away) -> Caption("Away")
                        }
                    }
                    CenteredBar(b, maxAbs, Modifier.weight(1f))
                    Column(Modifier.width(72.dp).padding(start = Space.sm), horizontalAlignment = Alignment.End) {
                        Text(
                            (if (b > 0) "+" else "") + "%.1f".format(b),
                            color = if (b > 0.05) status.negative else if (b < -0.05) status.positive else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Caption(if (b > 0.05) "behind" else if (b < -0.05) "ahead" else "even")
                    }
                }
            }
        }

        item {
            VSpace()
            SectionLabel("Going somewhere?")
            Caption("Away: you're skipped, but your share keeps growing. Excuse: for long absences, your share pauses once others approve.")
            VSpace()
            FilledTonalButton(onClick = { showAway = true }, modifier = Modifier.fillMaxWidth()) { IconText(Icons.Filled.FlightTakeoff, "I'm away") }
            VSpace()
            FilledTonalButton(onClick = { nav.excuse() }, modifier = Modifier.fillMaxWidth()) { IconText(Icons.Filled.Description, "Request an excuse") }
        }

        val myAway = away.filter { it.uid == me && it.to >= now }
        if (myAway.isNotEmpty()) {
            item { SectionLabel("You're marked away") }
            items(myAway, key = { "aw" + it.id }) { a ->
                AppCard { Row2({ Text("${fmtDay(a.from)} – ${fmtDay(a.to)}", maxLines = 1, overflow = TextOverflow.Ellipsis) }, { TextButton(onClick = { vm.endAway(a) }) { FitText("I'm back") } }) }
            }
        }

        val relevantExcuses = excuses.filter { it.status == ExcuseStatus.PENDING || (it.to >= now && it.status == ExcuseStatus.APPROVED) || (it.uid == me && it.createdAt > now - 14 * 86_400_000L) }
            .sortedByDescending { it.createdAt }
        if (relevantExcuses.isNotEmpty()) {
            item { SectionLabel("Excuses") }
            items(relevantExcuses, key = { "ex" + it.id }) { e ->
                AppCard {
                    MemberRow(vm.member(e.uid)) {
                        val (bg, fg) = when (e.status) {
                            ExcuseStatus.APPROVED -> status.positiveBg to status.positive
                            ExcuseStatus.REJECTED -> status.negativeBg to status.negative
                            else -> status.warningBg to status.warning
                        }
                        Pill(e.status.lowercase().replaceFirstChar { it.uppercase() }, bg, fg)
                    }
                    Caption("${fmtDay(e.from)} – ${fmtDay(e.to)} · ${e.approvals.size} of ${f.excuseApprovals} approvals")
                    if (e.reason.isNotBlank()) Text(e.reason, style = MaterialTheme.typography.bodyMedium)
                    AttachmentList(vm, e.attachments, Modifier.padding(top = Space.xs))
                    if (e.status == ExcuseStatus.PENDING && e.uid != me) {
                        Row {
                            TextButton(onClick = { vm.voteExcuse(e, true) }, enabled = me !in e.approvals) { FitText(if (me in e.approvals) "Approved" else "Approve") }
                            TextButton(onClick = { vm.voteExcuse(e, false) }, enabled = me !in e.rejections) { FitText(if (me in e.rejections) "Rejected" else "Reject") }
                        }
                    }
                }
            }
        }

        val history = logs.sortedByDescending { it.at }.take(30)
        item { SectionLabel("History") }
        if (history.isEmpty()) item { Caption("No duties done yet.") }
        items(history, key = { "h" + it.id }) { log ->
            val type = types.firstOrNull { it.id == log.typeId }
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(dutyIcon(type?.icon ?: "star"), size = 32.dp, container = MaterialTheme.colorScheme.surfaceContainerHigh, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(Space.md))
                    Column(Modifier.weight(1f)) {
                        Text("${type?.name ?: "Duty"} · ${log.doers.joinToString(" + ") { vm.name(it) }}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val notes = mutableListOf<String>()
                        val paidFor = log.credits.filter { it !in log.doers }
                        paidFor.forEach { notes += "paid cover for ${vm.name(it)}" }
                        val missed = log.expected.filter { it !in log.doers && it !in paidFor }
                        if (missed.isNotEmpty()) notes += "instead of ${missed.joinToString(" and ") { vm.name(it) }}"
                        if (log.doers.size == 1) notes += "done alone"
                        if (log.note.isNotBlank()) notes += log.note
                        Caption((listOf(agoPhrase(log.at)) + notes).joinToString(" · "))
                    }
                }
                AttachmentList(vm, log.attachments, Modifier.padding(top = Space.xs))
            }
        }
    }

    marking?.let { b -> MarkDoneDialog(vm, b) { marking = null } }
    editing?.let { t -> DutyTypeDialog(vm, t) { editing = null } }
    if (showAway) AwayDialog(onDismiss = { showAway = false }) { from, to -> vm.setAway(from, to); showAway = false }
}

/** "Mark done": who did it, pre-filled with who was supposed to. */
@Composable
private fun MarkDoneDialog(vm: AppViewModel, board: DutyBoard, onDismiss: () -> Unit) {
    val members by vm.members.collectAsState()
    var doers by remember { mutableStateOf(board.nextUp.toSet()) }
    var note by remember { mutableStateOf("") }
    val drafts = remember { mutableStateListOf<Draft>() }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(dutyIcon(board.type.icon), null, Modifier.bob(Motion.FLOAT_SMALL)) },
        title = { Text("Mark ${board.type.name} done") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (board.nextUp.isNotEmpty()) {
                    Caption("Supposed to: ${board.nextUp.joinToString(" and ") { vm.name(it) }}")
                    VSpace()
                }
                Text("Who did it?", style = MaterialTheme.typography.titleSmall)
                VSpace(Space.xs)
                MemberPicker(members, doers, { u -> doers = if (u in doers) doers - u else doers + u })
                VSpace()
                SoftField(note, { note = it }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth())
                VSpace()
                AttachmentPicker(vm, drafts)
                ErrorText(error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (doers.isEmpty()) { error = "Pick who did it"; return@TextButton }
                vm.markDuty(board, doers.toList(), note.trim(), drafts.toList(), onDismiss)
            }) { FitText("Mark done") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { FitText("Cancel") } },
    )
}

/** Add or edit a duty: name, icon, how many people a turn, and whether it's in use. */
@Composable
private fun DutyTypeDialog(vm: AppViewModel, t: DutyType, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(t.name) }
    var icon by remember { mutableStateOf(t.icon) }
    var perTurn by remember { mutableStateOf(t.perTurn) }
    var active by remember { mutableStateOf(t.active) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (t.id.isEmpty()) "Add a duty" else "Edit ${t.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SoftField(name, { name = it; error = null }, label = { Text("Name") }, placeholder = { Text("Trash") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                VSpace()
                Caption("Icon")
                VSpace(Space.xs)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    DUTY_ICONS.forEach { ic ->
                        FilterChip(
                            selected = ic == icon, onClick = { icon = ic }, label = { Icon(dutyIcon(ic), ic, Modifier.size(20.dp)) },
                            shape = CircleShape, border = null, colors = softChipColors(),
                        )
                    }
                }
                VSpace()
                Caption("People each turn")
                ChoiceChips(listOf(1, 2, 3, 4), perTurn, { "$it" }, { perTurn = it })
                if (t.id.isNotEmpty()) {
                    VSpace()
                    SwitchRow("In use", "Turn off to hide it. Its history is kept.", active) { active = it }
                }
                ErrorText(error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.isBlank()) { error = "Give the duty a name"; return@TextButton }
                vm.saveDutyType(t.copy(name = name.trim(), icon = icon, perTurn = perTurn, active = active), onDismiss)
            }) { FitText("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { FitText("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AwayDialog(onDismiss: () -> Unit, onPick: (Long, Long) -> Unit) {
    val state = rememberDateRangePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val s = state.selectedStartDateMillis; val e = state.selectedEndDateMillis ?: s
                    if (s != null && e != null) onPick(s, endOfDay(e))
                },
                enabled = state.selectedStartDateMillis != null,
            ) { FitText("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { FitText("Cancel") } },
    ) {
        DateRangePicker(state, Modifier.height(480.dp), title = { Text("When are you away?", Modifier.padding(Space.lg)) })
    }
}

@Composable
fun ExcuseScreen(vm: AppViewModel, nav: Nav, snackbar: SnackbarHostState) {
    val flat by vm.flat.collectAsState()
    val f = flat ?: return
    var from by rememberSaveable { mutableStateOf<Long?>(null) }
    var to by rememberSaveable { mutableStateOf<Long?>(null) }
    var reason by rememberSaveable { mutableStateOf("") }
    var pick by remember { mutableStateOf(false) }
    val drafts = remember { mutableStateListOf<Draft>() }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit() {
        val s = from; val e = to
        error = when {
            s == null || e == null -> "Pick the dates"
            (e - s) / 86_400_000L + 1 < f.minExcuseDays -> "An excuse needs at least ${f.minExcuseDays} days. For shorter trips, mark yourself away."
            reason.isBlank() -> "Give a reason"
            else -> null
        }
        if (error == null) vm.requestExcuse(s!!, e!!, reason.trim(), drafts.toList()) { nav.back() }
    }

    ScreenScaffold("Request an excuse", onBack = nav::back, snackbar = snackbar, action = FormAction("Send request", error, onClick = ::submit)) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Caption(
                "For long absences of ${f.minExcuseDays} days or more. Once ${f.excuseApprovals} others approve, your fair share " +
                    "stops growing for those dates. For short trips, mark yourself away instead."
            )
            FilledTonalButton(onClick = { pick = true }) {
                IconText(Icons.Filled.DateRange, if (from != null && to != null) "${fmtDay(from!!)} – ${fmtDay(to!!)}" else "Pick dates")
            }
            SoftField(reason, { reason = it }, label = { Text("Reason") }, placeholder = { Text("Exams at home") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            SectionLabel("Photo or voice note (optional)")
            AttachmentPicker(vm, drafts)
        }
    }
    if (pick) AwayDialog(onDismiss = { pick = false }) { s, e -> from = s; to = e; pick = false }
}
