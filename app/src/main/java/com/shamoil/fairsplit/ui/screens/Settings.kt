package com.shamoil.fairsplit.ui.screens

import androidx.compose.ui.text.style.TextOverflow
import com.shamoil.fairsplit.ui.components.FitText
import android.app.Activity
import com.shamoil.fairsplit.ui.components.softChipColors
import com.shamoil.fairsplit.ui.components.categoryIcon
import com.shamoil.fairsplit.ui.components.Avatar
import com.shamoil.fairsplit.domain.Validate
import com.shamoil.fairsplit.domain.Limits
import com.shamoil.fairsplit.data.Category
import com.shamoil.fairsplit.data.CURRENCIES
import com.shamoil.fairsplit.data.CATEGORY_ICONS
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.material3.FilterChip
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Add
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.horizontalScroll
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.compose.rememberLauncherForActivityResult
import android.net.Uri
import android.content.Intent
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
import com.shamoil.fairsplit.auth.GoogleSignIn
import com.shamoil.fairsplit.ui.AppViewModel
import com.shamoil.fairsplit.ui.components.AppCard
import com.shamoil.fairsplit.ui.components.SoftField
import com.shamoil.fairsplit.ui.components.Caption
import com.shamoil.fairsplit.ui.components.IconText
import com.shamoil.fairsplit.ui.components.ChoiceChips
import com.shamoil.fairsplit.ui.components.ErrorText
import com.shamoil.fairsplit.ui.components.InviteCode
import com.shamoil.fairsplit.ui.components.MemberRow
import com.shamoil.fairsplit.ui.components.Pill
import com.shamoil.fairsplit.ui.components.Row2
import com.shamoil.fairsplit.ui.components.ScreenScaffold
import com.shamoil.fairsplit.ui.components.SectionLabel
import com.shamoil.fairsplit.ui.components.VSpace
import com.shamoil.fairsplit.ui.theme.Space
import kotlinx.coroutines.launch

const val PRIVACY_URL = "https://github.com/SE-Muhammad-Shamoil/fairsplit-releases/blob/main/PRIVACY.md"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: AppViewModel, nav: Nav, snackbar: SnackbarHostState, onRequestNearby: () -> Unit) {
    val activity = LocalContext.current as Activity
    val scope = rememberCoroutineScope()
    val uid by vm.uid.collectAsState()
    val flat by vm.flat.collectAsState()
    val members by vm.members.collectAsState()
    val categories by vm.homeCategories.collectAsState()
    val sync by vm.nearby.status.collectAsState()
    val available by vm.localMedia.available.collectAsState()
    val me = uid ?: return
    val f = flat ?: return
    val isAdmin = f.adminId == me
    var editName by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<String?>(null) }
    var editingCategory by remember { mutableStateOf<Category?>(null) }
    val notifyOn by vm.notifyOn.collectAsState()
    var canPost by remember { mutableStateOf(com.shamoil.fairsplit.push.Push.canPost(activity)) }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        canPost = granted
        if (granted) vm.setNotifications(true)
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) vm.setPhoto(activity, uri) }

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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(vm.member(me), 64.dp)
                    Spacer(Modifier.width(Space.lg))
                    Column(Modifier.weight(1f)) {
                        Text(vm.member(me)?.name ?: "", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Caption(vm.member(me)?.email ?: "")
                    }
                }
                VSpace()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    FilledTonalButton(onClick = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { IconText(Icons.Filled.Photo, "Change photo") }
                    TextButton(onClick = vm::useGooglePhoto) { FitText("Use Google photo") }
                    if (vm.member(me)?.photo?.isNotEmpty() == true) TextButton(onClick = vm::removePhoto) { FitText("Remove") }
                    TextButton(onClick = { editName = true }) { FitText("Edit name") }
                }
            }

            SectionLabel("Home")
            AppCard {
                Row2({ Text(f.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }, { if (isAdmin) Pill("You're admin", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer) })
                VSpace()
                Caption("Invite code")
                Row2({ InviteCode(f.inviteCode) }, {
                    FilledTonalButton(onClick = { shareInvite(activity, f) }) { IconText(Icons.Filled.Share, "Share invite code") }
                })
                if (isAdmin) TextButton(onClick = vm::regenerateInvite) { FitText("Make a new code") }
            }
            members.forEach { m ->
                MemberRow(m, subtitle = if (m.uid == f.adminId) "Admin" else "Member") {
                    if (isAdmin && m.uid != me) TextButton(onClick = { removing = m.uid }) { FitText("Remove") }
                }
            }

            SectionLabel("Currency")
            AppCard {
                ChoiceChips(CURRENCIES.map { it.first }, f.currency, { code -> "${CURRENCIES.first { it.first == code }.second} $code" }, { if (isAdmin) vm.setCurrency(it) })
                if (!isAdmin) Caption("Only the admin can change the home's currency.")
            }

            SectionLabel("Categories")
            AppCard {
                Caption("Used for shared expenses in this home. Add your own; the built-in ones can't be removed.")
                VSpace(Space.sm)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    categories.forEach { c ->
                        FilterChip(
                            selected = false, onClick = { if (c.id.isNotEmpty()) editingCategory = c },
                            label = { Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }, leadingIcon = { Icon(categoryIcon(c.icon), null, Modifier.size(18.dp)) },
                            shape = CircleShape, border = null, colors = softChipColors(),
                        )
                    }
                }
                TextButton(onClick = { editingCategory = Category("", "", "other", 0) }) { IconText(Icons.Filled.Add, "Add category") }
            }

            SectionLabel("Duty rules")
            AppCard {
                Caption("Approvals needed for an excuse")
                ChoiceChips(listOf(1, 2, 3, 4), f.excuseApprovals, { "$it" }, { if (isAdmin) vm.updateSettings(mapOf("excuseApprovals" to it)) })
                VSpace()
                Caption("Shortest excuse")
                ChoiceChips(listOf(3, 5, 7, 10), f.minExcuseDays, { "$it days" }, { if (isAdmin) vm.updateSettings(mapOf("minExcuseDays" to it)) })
                VSpace()
                Caption("A turn done alone counts as")
                ChoiceChips(listOf(1, 2), f.soloCredit, { if (it == 1) "1 turn" else "2 turns" }, { if (isAdmin) vm.updateSettings(mapOf("soloCredit" to it)) })
                if (!isAdmin) Caption("Only the admin can change these.")
            }

            if (vm.pushAvailable) {
                SectionLabel("Notifications")
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Home activity", style = MaterialTheme.typography.titleSmall)
                            Caption("Expenses and payments added, edited or removed, excuse requests and your duty turns")
                        }
                        androidx.compose.material3.Switch(
                            checked = notifyOn && canPost,
                            onCheckedChange = { on ->
                                if (on && !canPost && android.os.Build.VERSION.SDK_INT >= 33) askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                else vm.setNotifications(on)
                            },
                        )
                    }
                    if (notifyOn && !canPost) {
                        Caption("Android is blocking FairSplit's notifications.")
                        TextButton(onClick = {
                            activity.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, activity.packageName))
                        }) { FitText("Open Android settings") }
                    }
                }
            }

            SectionLabel("Photo and voice sync")
            AppCard {
                // The status word stays whole; the list of names on the right takes what's left and ends in "…".
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (sync.running) "On" else "Off", style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Spacer(Modifier.width(Space.md))
                    Text(
                        if (sync.peers.isEmpty()) "Nobody nearby" else "Connected to ${sync.peers.joinToString { vm.name(it) }}",
                        Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (sync.receiving > 0) Caption("Receiving ${sync.receiving} file${if (sync.receiving > 1) "s" else ""}…")
                sync.error?.let { Caption(it, color = MaterialTheme.colorScheme.error) }
                Caption("${available.size} files on this phone · ${vm.localMedia.totalBytes() / 1024} KB")
                Caption("Files copy between phones over Bluetooth and Wi-Fi when you're near each other with the app open.")
                if (!sync.running) TextButton(onClick = onRequestNearby) { FitText("Turn on") }
            }

            SectionLabel("App")
            AppCard {
                Row2({ FitText("FairSplit $version") }, {
                    TextButton(onClick = { vm.checkForUpdate(manual = true) }) { FitText("Check for updates") }
                })
                Caption(if (vm.updater.isReleaseBuild) "The app checks for a new version each time it opens." else "This is a test build. Updates are only offered to release builds.")
                TextButton(onClick = vm::replayTour) { FitText("Show the walkthrough") }
                TextButton(onClick = { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL))) }) { FitText("Privacy policy") }
            }
            FilledTonalButton(onClick = { confirmSignOut = true }, modifier = Modifier.fillMaxWidth().padding(top = Space.md)) { FitText("Sign out") }
            TextButton(onClick = { confirmLeave = true }, modifier = Modifier.fillMaxWidth()) { Text("Leave ${f.name}", textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth().padding(bottom = Space.xl)) {
                FitText("Delete my account", color = MaterialTheme.colorScheme.error)
            }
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
                    SoftField(text, { text = it.take(Limits.NAME); nameError = null }, singleLine = true)
                    ErrorText(nameError)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val err = Validate.name(text)
                    if (err != null) { nameError = err; return@TextButton }
                    vm.rename(text.trim()); editName = false
                }) { FitText("Save") }
            },
            dismissButton = { TextButton(onClick = { editName = false }) { FitText("Cancel") } },
        )
    }
    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Sign out?") },
            text = { Text("Your data stays in your home. Photos and voice notes stay on this phone.") },
            confirmButton = { TextButton(onClick = { confirmSignOut = false; vm.stopSync(); scope.launch { GoogleSignIn.signOut(activity) } }) { FitText("Sign out") } },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { FitText("Cancel") } },
        )
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Leave ${f.name}?") },
            text = { Text("You'll stop seeing this home's expenses and duties. Settle up first: your balances stay with the others. You can rejoin with an invite code.") },
            confirmButton = { TextButton(onClick = { confirmLeave = false; vm.leaveHome() }) { FitText("Leave", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { FitText("Cancel") } },
        )
    }
    if (confirmDelete) {
        var typed by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete your account?") },
            text = {
                Column {
                    Text("This removes you from ${f.name} and permanently deletes your personal ledger, budgets, goals and accounts. Shared expenses stay, because others' balances depend on them. This can't be undone.")
                    VSpace()
                    SoftField(typed, { typed = it }, label = { Text("Type DELETE to confirm") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.deleteAccount { scope.launch { GoogleSignIn.signOut(activity) } } }, enabled = typed.trim() == "DELETE") {
                    FitText("Delete forever", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { FitText("Cancel") } },
        )
    }
    removing?.let { u ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove ${vm.name(u)}?") },
            text = { Text("They'll lose access to this home. Their past expenses and balances stay.") },
            confirmButton = { TextButton(onClick = { vm.removeMember(u); removing = null }) { FitText("Remove", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { removing = null }) { FitText("Cancel") } },
        )
    }
    editingCategory?.let { c -> CategoryDialog(c, onSave = { vm.saveHomeCategory(it) { editingCategory = null } }, onDelete = { vm.deleteHomeCategory(c); editingCategory = null }, onDismiss = { editingCategory = null }) }
}

/** Add or edit a category: name and icon. Shared by home and personal categories. */
@Composable
fun CategoryDialog(c: Category, onSave: (Category) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(c.name) }
    var icon by remember { mutableStateOf(c.icon) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (c.id.isEmpty()) "Add category" else "Edit ${c.name}") },
        text = {
            Column {
                SoftField(name, { name = it.take(Limits.CATEGORY); error = null }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                VSpace()
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    CATEGORY_ICONS.forEach { ic ->
                        FilterChip(
                            selected = ic == icon, onClick = { icon = ic }, label = { Icon(categoryIcon(ic), ic, Modifier.size(20.dp)) },
                            shape = CircleShape, border = null, colors = softChipColors(),
                        )
                    }
                }
                ErrorText(error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val err = Validate.name(name, "category")
                if (err != null) { error = err; return@TextButton }
                onSave(c.copy(name = name.trim(), icon = icon))
            }) { FitText("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null && c.id.isNotEmpty()) TextButton(onClick = onDelete) { FitText("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { FitText("Cancel") }
            }
        },
    )
}
