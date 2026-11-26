package com.shamoil.fairsplit.ui.screens

import com.shamoil.fairsplit.ui.components.FitText
import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.shamoil.fairsplit.auth.GoogleSignIn
import com.shamoil.fairsplit.ui.AppViewModel
import com.shamoil.fairsplit.domain.Validate
import com.shamoil.fairsplit.ui.Session
import com.shamoil.fairsplit.ui.components.AppCard
import com.shamoil.fairsplit.ui.components.SoftField
import com.shamoil.fairsplit.ui.components.Caption
import com.shamoil.fairsplit.ui.components.AppLogo
import com.shamoil.fairsplit.ui.components.bob
import com.shamoil.fairsplit.ui.components.Motion
import androidx.compose.foundation.shape.CircleShape
import com.shamoil.fairsplit.ui.components.ErrorText
import com.shamoil.fairsplit.ui.components.SectionLabel
import com.shamoil.fairsplit.ui.components.VSpace
import com.shamoil.fairsplit.ui.theme.Space
import kotlinx.coroutines.launch

@Composable
fun SignInScreen() {
    val activity = LocalContext.current as Activity
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(Space.xl), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.md)) {
            AppLogo(Modifier.bob(Motion.FLOAT_LARGE))
            Text("FairSplit", style = MaterialTheme.typography.headlineMedium)
            Caption("Split expenses, share chores and budget your own money.")
            VSpace(Space.lg)
            Button(
                onClick = {
                    busy = true; error = null
                    scope.launch { error = GoogleSignIn.signIn(activity); busy = false }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { FitText(if (busy) "Signing in…" else "Sign in with Google") }
            ErrorText(error)
        }
    }
}

@Composable
fun OnboardingScreen(vm: AppViewModel, session: Session.NoFlat) {
    var name by rememberSaveable { mutableStateOf(Validate.clean(session.name).take(40)) }
    var flatName by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        FitText("Set up your home", style = MaterialTheme.typography.headlineSmall)
        Caption("Signed in as ${session.email}")
        SoftField(
            name, { name = it }, label = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        )

        SectionLabel("Join someone's home")
        AppCard {
            Caption("Ask whoever set it up for the 6-letter invite code. It's in their Settings.")
            VSpace()
            SoftField(
                code, { code = it.uppercase().take(6) }, label = { Text("Invite code") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            )
            VSpace()
            Button(
                onClick = {
                    error = null
                    Validate.name(name)?.let { error = it; return@Button }
                    if (code.length != 6) { error = "The code has 6 characters"; return@Button }
                    busy = true
                    vm.joinFlat(Validate.clean(name), code) { error = it; busy = false }
                },
                enabled = !busy, modifier = Modifier.fillMaxWidth(),
            ) { FitText("Join home") }
        }

        SectionLabel("Or start a new home")
        AppCard {
            SoftField(
                flatName, { flatName = it }, label = { Text("Home name") }, placeholder = { Text("Flat 4B, The Khans, Goa trip") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            VSpace()
            FilledTonalButton(
                onClick = {
                    error = null
                    Validate.name(name)?.let { error = it; return@FilledTonalButton }
                    Validate.name(flatName, "home name")?.let { error = it; return@FilledTonalButton }
                    busy = true
                    vm.createFlat(Validate.clean(name), Validate.clean(flatName)) { error = it; busy = false }
                },
                enabled = !busy, modifier = Modifier.fillMaxWidth(),
            ) { FitText("Create home") }
            Caption("You'll be the admin and get an invite code to share.")
        }
        ErrorText(error)
        VSpace(Space.xl)
        val activity = LocalContext.current as Activity
        val scope = rememberCoroutineScope()
        var confirmDelete by remember { mutableStateOf(false) }
        TextButton(onClick = { scope.launch { GoogleSignIn.signOut(activity) } }, modifier = Modifier.fillMaxWidth()) { FitText("Sign out") }
        TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
            FitText("Delete my account", color = MaterialTheme.colorScheme.error)
        }
        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("Delete your account?") },
                text = { Text("This permanently deletes your personal ledger, budgets, goals, accounts and sign-in. It can't be undone.") },
                confirmButton = {
                    TextButton(onClick = { confirmDelete = false; vm.deleteAccount { scope.launch { GoogleSignIn.signOut(activity) } } }) {
                        FitText("Delete forever", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { FitText("Cancel") } },
            )
        }
    }
}
