package com.shamoil.fairsplit.ui.screens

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
            ) { Text(if (busy) "Signing in…" else "Sign in with Google") }
            ErrorText(error)
        }
    }
}

@Composable
fun OnboardingScreen(vm: AppViewModel, session: Session.NoFlat) {
    var name by rememberSaveable { mutableStateOf(session.name) }
    var flatName by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Text("Set up your home", style = MaterialTheme.typography.headlineSmall)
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
                    if (name.isBlank()) { error = "Enter your name"; return@Button }
                    if (code.length != 6) { error = "The code has 6 characters"; return@Button }
                    busy = true
                    vm.joinFlat(name.trim(), code) { error = it; busy = false }
                },
                enabled = !busy, modifier = Modifier.fillMaxWidth(),
            ) { Text("Join home") }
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
                    if (name.isBlank()) { error = "Enter your name"; return@FilledTonalButton }
                    if (flatName.isBlank()) { error = "Enter a home name"; return@FilledTonalButton }
                    busy = true
                    vm.createFlat(name.trim(), flatName.trim()) { error = it; busy = false }
                },
                enabled = !busy, modifier = Modifier.fillMaxWidth(),
            ) { Text("Create home") }
            Caption("You'll be the admin and get an invite code to share.")
        }
        ErrorText(error)
    }
}
