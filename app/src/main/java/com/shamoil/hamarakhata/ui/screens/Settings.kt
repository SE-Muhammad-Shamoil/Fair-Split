package com.shamoil.hamarakhata.ui.screens

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.shamoil.hamarakhata.auth.GoogleSignIn
import com.shamoil.hamarakhata.ui.AppViewModel
import com.shamoil.hamarakhata.ui.components.AppCard
import com.shamoil.hamarakhata.ui.components.SoftField
import com.shamoil.hamarakhata.ui.components.Caption
import com.shamoil.hamarakhata.ui.components.IconText
import com.shamoil.hamarakhata.ui.components.ChoiceChips
import com.shamoil.hamarakhata.ui.components.ErrorText
import com.shamoil.hamarakhata.ui.components.InviteCode
import com.shamoil.hamarakhata.ui.components.MemberRow
import com.shamoil.hamarakhata.ui.components.Pill
import com.shamoil.hamarakhata.ui.components.Row2
import com.shamoil.hamarakhata.ui.components.ScreenScaffold
import com.shamoil.hamarakhata.ui.components.SectionLabel
import com.shamoil.hamarakhata.ui.components.VSpace
import com.shamoil.hamarakhata.ui.theme.Space
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(vm: AppViewModel, nav: Nav, snackbar: SnackbarHostState, onRequestNearby: () -> Unit) {
    val activity = LocalContext.current as Activity
    val scope = rememberCoroutineScope()
    val uid by vm.uid.collectAsState()
    val flat by vm.flat.collectAsState()
    val members by vm.members.collectAsState()
    val sync by vm.nearby.status.collectAsState()
    val available by vm.localMedia.available.collectAsState()
    val me = uid ?: return
    val f = flat ?: return
    val isAdmin = f.adminId == me
    var editName by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }

    val version = remember {
        try { activity.packageManager.getPackageInfo(activity.packageName, 0).versionName } catch (e: Exception) { "?" }
    }

    ScreenScaffold("Settings", onBack = nav::back, snackbar = snackbar) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            SectionLabel("You")
            AppCard {
                MemberRow(vm.member(me), subtitle = vm.member(me)?.email) { TextButton(onClick = { editName = true }) { Text("Edit name") } }
            }

            SectionLabel("Flat")
            AppCard {
                Row2({ Text(f.name, style = MaterialTheme.typography.titleSmall) }, { if (isAdmin) Pill("You're admin", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer) })
                VSpace()
                Caption("Invite code")
                Row2({ InviteCode(f.inviteCode) }, {
                    FilledTonalButton(onClick = { shareInvite(activity, f) }) { IconText(Icons.Filled.Share, "Share invite code") }
                })
            }
            members.forEach { m ->
                MemberRow(m, subtitle = if (m.uid == f.adminId) "Admin" else "Member")
            }

            SectionLabel("Water duty rules")
            AppCard {
                Caption("Approvals needed for an excuse")
                ChoiceChips(listOf(1, 2, 3, 4), f.excuseApprovals, { "$it" }, { if (isAdmin) vm.updateSettings(mapOf("excuseApprovals" to it)) })
                VSpace()
                Caption("Shortest excuse")
                ChoiceChips(listOf(3, 5, 7, 10), f.minExcuseDays, { "$it days" }, { if (isAdmin) vm.updateSettings(mapOf("minExcuseDays" to it)) })
                VSpace()
                Caption("A duty done alone counts as")
                ChoiceChips(listOf(1, 2), f.soloCredit, { if (it == 1) "1 slot" else "2 slots" }, { if (isAdmin) vm.updateSettings(mapOf("soloCredit" to it)) })
                if (!isAdmin) Caption("Only the admin can change these.")
            }

            SectionLabel("Photo and voice sync")
            AppCard {
                Row2({ Text(if (sync.running) "On" else "Off", style = MaterialTheme.typography.titleSmall) }, {
                    Caption(if (sync.peers.isEmpty()) "No flatmates nearby" else "Connected to ${sync.peers.joinToString { vm.name(it) }}")
                })
                if (sync.receiving > 0) Caption("Receiving ${sync.receiving} file${if (sync.receiving > 1) "s" else ""}…")
                sync.error?.let { Caption(it, color = MaterialTheme.colorScheme.error) }
                Caption("${available.size} files on this phone · ${vm.localMedia.totalBytes() / 1024} KB")
                Caption("Files copy between phones over Bluetooth and Wi-Fi when you're near each other with the app open.")
                if (!sync.running) TextButton(onClick = onRequestNearby) { Text("Turn on") }
            }

            SectionLabel("App")
            AppCard {
                Row2({ Text("Version $version") }, {
                    TextButton(onClick = { vm.checkForUpdate(manual = true) }) { Text("Check for updates") }
                })
                Caption(if (vm.updater.isReleaseBuild) "The app checks for a new version each time it opens." else "This is a test build. Updates are only offered to release builds.")
                TextButton(onClick = vm::replayTour) { Text("Show the walkthrough") }
            }
            FilledTonalButton(onClick = { confirmSignOut = true }, modifier = Modifier.fillMaxWidth().padding(vertical = Space.md)) { Text("Sign out") }
        }
    }

    if (editName) {
        var text by remember { mutableStateOf(vm.member(me)?.name ?: "") }
        var nameError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { editName = false },
            title = { Text("Your name") },
            text = {
                Column {
                    SoftField(text, { text = it; nameError = null }, singleLine = true)
                    ErrorText(nameError)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (text.isBlank()) { nameError = "Enter your name"; return@TextButton }
                    vm.rename(text.trim()); editName = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editName = false }) { Text("Cancel") } },
        )
    }
    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Sign out?") },
            text = { Text("Your data stays in the flat. Photos and voice notes stay on this phone.") },
            confirmButton = { TextButton(onClick = { confirmSignOut = false; vm.stopSync(); scope.launch { GoogleSignIn.signOut(activity) } }) { Text("Sign out") } },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") } },
        )
    }
}
