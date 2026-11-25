package com.shamoil.hamarakhata.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import com.shamoil.hamarakhata.ui.components.bob
import com.shamoil.hamarakhata.ui.components.Motion
import com.shamoil.hamarakhata.ui.components.appear
import androidx.compose.ui.unit.dp
import com.shamoil.hamarakhata.data.ExcuseStatus
import com.shamoil.hamarakhata.data.RequestStatus
import com.shamoil.hamarakhata.data.SlotResponse
import com.shamoil.hamarakhata.data.WaterRequest
import com.shamoil.hamarakhata.domain.Duty
import com.shamoil.hamarakhata.domain.Money
import com.shamoil.hamarakhata.ui.AppViewModel
import com.shamoil.hamarakhata.ui.Draft
import com.shamoil.hamarakhata.ui.components.AppCard
import com.shamoil.hamarakhata.ui.components.SoftField
import com.shamoil.hamarakhata.ui.components.AttachmentList
import com.shamoil.hamarakhata.ui.components.AttachmentPicker
import com.shamoil.hamarakhata.ui.components.Avatar
import com.shamoil.hamarakhata.ui.components.Caption
import com.shamoil.hamarakhata.ui.components.IconText
import com.shamoil.hamarakhata.ui.components.FloatingTitle
import com.shamoil.hamarakhata.ui.components.PeopleLine
import com.shamoil.hamarakhata.ui.components.MemberPicker
import com.shamoil.hamarakhata.ui.components.MemberRow
import com.shamoil.hamarakhata.ui.components.CenteredBar
import com.shamoil.hamarakhata.ui.components.ErrorText
import com.shamoil.hamarakhata.ui.components.FormAction
import com.shamoil.hamarakhata.ui.components.Pill
import com.shamoil.hamarakhata.ui.components.Row2
import com.shamoil.hamarakhata.ui.components.ScreenScaffold
import com.shamoil.hamarakhata.ui.components.SectionLabel
import com.shamoil.hamarakhata.ui.components.VSpace
import com.shamoil.hamarakhata.ui.theme.LocalStatus
import com.shamoil.hamarakhata.ui.theme.Space
import java.util.Calendar

/** "Water needed" with a confirmation, so a mis-tap doesn't send two people to the tank. */
@Composable
fun WaterNeededButton(vm: AppViewModel, modifier: Modifier = Modifier) {
    val nextUp by vm.nextUp.collectAsState()
    val haptic = LocalHapticFeedback.current
    var confirm by remember { mutableStateOf(false) }
    Button(onClick = { confirm = true }, modifier = modifier) { IconText(Icons.Filled.WaterDrop, "Water needed") }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            icon = { Icon(Icons.Filled.WaterDrop, null, Modifier.bob(Motion.FLOAT_SMALL)) },
            title = { Text("Ask for water?") },
            text = {
                Text(
                    if (nextUp.isEmpty()) "Nobody is available right now."
                    else "${nextUp.joinToString(" and ") { vm.name(it) }} will be asked to fill the tank."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    vm.waterNeeded(""); confirm = false
                }, enabled = nextUp.isNotEmpty()) { Text("Ask them") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

private fun endOfDay(t: Long) = Calendar.getInstance().apply {
    timeInMillis = t; set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59)
}.timeInMillis

@Composable
fun WaterScreen(vm: AppViewModel, padding: PaddingValues, nav: Nav) {
    val uid by vm.uid.collectAsState()
    val flat by vm.flat.collectAsState()
    val members by vm.members.collectAsState()
    val stats by vm.dutyStats.collectAsState()
    val nextUp by vm.nextUp.collectAsState()
    val open by vm.openRequest.collectAsState()
    val away by vm.away.collectAsState()
    val excuses by vm.excuses.collectAsState()
    val advances by vm.advances.collectAsState()
    val water by vm.water.collectAsState()
    val me = uid ?: return
    val f = flat ?: return
    val status = LocalStatus.current
    val now = System.currentTimeMillis()

    var doneFor by remember { mutableStateOf<WaterRequest?>(null) }
    var showAway by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        item {
            val r = open
            if (r != null) {
                AppCard(container = MaterialTheme.colorScheme.primaryContainer) {
                    Row2({ IconText(Icons.Filled.WaterDrop, "Water needed", color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.titleSmall) }, {
                        Caption("by ${vm.name(r.requestedBy)} · ${agoPhrase(r.createdAt)}", color = MaterialTheme.colorScheme.onPrimaryContainer)
                    })
                    if (r.note.isNotBlank()) Caption(r.note, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    VSpace()
                    r.slots.forEach { slot ->
                        val adv = advances.firstOrNull { it.id == slot.advanceId }
                        MemberRow(
                            vm.member(slot.coverBy ?: slot.assignee),
                            subtitle = if (slot.coverBy != null) "for ${vm.name(slot.assignee)}" else null,
                            textColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            when {
                                slot.coverBy != null -> Pill("Covering", status.positiveBg, status.positive)
                                adv != null -> Pill("Paid cover · ${Money.format(adv.perSlot)}", status.warningBg, status.warning)
                                slot.response == SlotResponse.ACCEPTED -> Pill("Accepted", status.positiveBg, status.positive)
                                else -> Pill("Waiting", MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (slot.assignee == me && slot.response == SlotResponse.PENDING && slot.coverBy == null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                                Button(onClick = { vm.acceptSlot(r) }) { Text("Accept") }
                                FilledTonalButton(onClick = { vm.declineSlot(r) }) { Text("Not available now") }
                            }
                        }
                        if (adv != null && slot.coverBy == null && slot.assignee != me && r.slots.none { it.assignee == me || it.coverBy == me }) {
                            FilledTonalButton(onClick = { vm.takePaidCover(r, slot) }) { Text("Take paid cover · ${Money.format(adv.perSlot)}") }
                        }
                    }
                    VSpace()
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        Button(onClick = { doneFor = r }) { Text("Mark done") }
                        if (r.requestedBy == me || f.adminId == me) TextButton(onClick = { vm.cancelWater(r) }) { Text("Cancel request") }
                    }
                }
            } else {
                AppCard(container = MaterialTheme.colorScheme.primaryContainer) {
                    FloatingTitle(Icons.Filled.WaterDrop, "Next up", MaterialTheme.colorScheme.onPrimaryContainer)
                    VSpace(Space.xs)
                    PeopleLine(nextUp.map { vm.member(it) }, nextUp.joinToString(" and ") { vm.name(it) }, MaterialTheme.colorScheme.onPrimaryContainer)
                    VSpace()
                    WaterNeededButton(vm, Modifier.fillMaxWidth())
                    VSpace(Space.xs)
                    Caption(
                        if (members.size < 2) "Duties are shared once flatmates join. Share the invite code from Home or Settings."
                        else "They'll see it next time they open the app. Tell the WhatsApp group if it's urgent.",
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        item {
            SectionLabel("Who's behind")
            Caption("Each person's fair share of duties minus what they've done.")
        }
        val maxAbs = (stats.backlog.values.maxOfOrNull { kotlin.math.abs(it) } ?: 1.0).coerceAtLeast(1.0)
        items(members.sortedByDescending { stats.backlog[it.uid] ?: 0.0 }, key = { "bl" + it.uid }) { m ->
            val b = stats.backlog[m.uid] ?: 0.0
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = Space.xs).appear(members.indexOf(m) + 1)) {
                Avatar(m, 32.dp)
                Spacer(Modifier.width(Space.sm))
                Column(Modifier.width(96.dp)) {
                    Text(vm.name(m.uid), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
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
        item {
            VSpace()
            SectionLabel("Going somewhere?")
            Caption("Away: you're skipped, but your share keeps growing. Excuse: for long absences, your share pauses once flatmates approve.")
            VSpace()
            FilledTonalButton(onClick = { showAway = true }, modifier = Modifier.fillMaxWidth()) { IconText(Icons.Filled.FlightTakeoff, "I'm away") }
            VSpace()
            FilledTonalButton(onClick = { nav.excuse() }, modifier = Modifier.fillMaxWidth()) { IconText(Icons.Filled.Description, "Request an excuse") }
        }

        val myAway = away.filter { it.uid == me && it.to >= now }
        if (myAway.isNotEmpty()) {
            item { SectionLabel("You're marked away") }
            items(myAway, key = { "aw" + it.id }) { a ->
                AppCard { Row2({ Text("${fmtDay(a.from)} – ${fmtDay(a.to)}") }, { TextButton(onClick = { vm.endAway(a) }) { Text("I'm back") } }) }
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
                            TextButton(onClick = { vm.voteExcuse(e, true) }, enabled = me !in e.approvals) { Text(if (me in e.approvals) "Approved" else "Approve") }
                            TextButton(onClick = { vm.voteExcuse(e, false) }, enabled = me !in e.rejections) { Text(if (me in e.rejections) "Rejected" else "Reject") }
                        }
                    }
                }
            }
        }

        val history = water.filter { it.status == RequestStatus.DONE }.sortedByDescending { it.completedAt }.take(20)
        item { SectionLabel("History") }
        if (history.isEmpty()) item { Caption("No duties done yet.") }
        items(history, key = { "h" + it.id }) { r ->
            AppCard {
                Row2({ Text(r.doers.joinToString(" + ") { vm.name(it) }, style = MaterialTheme.typography.bodyMedium) }, { Caption(fmtDay(r.completedAt)) })
                val notes = mutableListOf<String>()
                val assignees = r.slots.map { it.assignee }
                r.slots.filter { it.coverBy != null && it.coverBy in r.doers }.forEach { notes += "${vm.name(it.coverBy)} paid cover for ${vm.name(it.assignee)}" }
                r.doers.filter { it !in assignees && r.slots.none { s -> s.coverBy == it } }.forEach { notes += "${vm.name(it)} covered" }
                if (r.doers.size == 1) notes += "done alone"
                if (notes.isNotEmpty()) Caption(notes.joinToString(" · "))
                AttachmentList(vm, r.attachments, Modifier.padding(top = Space.xs))
            }
        }
        item { Spacer(Modifier.height(Space.xl)) }
    }

    doneFor?.let { r -> DoneDialog(vm, r) { doneFor = null } }
    if (showAway) AwayDialog(onDismiss = { showAway = false }) { from, to -> vm.setAway(from, to); showAway = false }
}

@Composable
private fun DoneDialog(vm: AppViewModel, r: WaterRequest, onDismiss: () -> Unit) {
    val members by vm.members.collectAsState()
    var doers by remember {
        mutableStateOf(r.slots.map { it.coverBy ?: it.assignee }.toSet())
    }
    val drafts = remember { mutableStateListOf<Draft>() }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Who did it?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                MemberPicker(members, doers, { u -> doers = if (u in doers) doers - u else doers + u })
                VSpace()
                Caption("Add a photo or voice note as proof (optional)")
                AttachmentPicker(vm, drafts)
                ErrorText(error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (doers.isEmpty()) { error = "Pick who did it"; return@TextButton }
                vm.completeWater(r, doers.toList(), drafts.toList(), onDismiss)
            }) { Text("Mark done") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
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
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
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
                "For long absences of ${f.minExcuseDays} days or more. Once ${f.excuseApprovals} flatmates approve, your fair share " +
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
