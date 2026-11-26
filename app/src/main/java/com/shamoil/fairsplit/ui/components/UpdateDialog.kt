package com.shamoil.fairsplit.ui.components

import com.shamoil.fairsplit.ui.components.FitText
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import com.shamoil.fairsplit.update.UpdateInfo
import com.shamoil.fairsplit.ui.theme.Space

sealed class UpdateState {
    data object Idle : UpdateState()
    data class Available(val info: UpdateInfo) : UpdateState()
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState()
    /** Downloaded; waiting for Android's one-time "allow installs from this app" switch. */
    data class NeedsPermission(val info: UpdateInfo) : UpdateState()
    data class Failed(val info: UpdateInfo, val message: String) : UpdateState()
}

/** The popup shown when a newer version is published. */
@Composable
fun UpdateDialog(state: UpdateState, onUpdate: () -> Unit, onAllow: () -> Unit, onLater: () -> Unit) {
    val info = when (state) {
        is UpdateState.Available -> state.info
        is UpdateState.Downloading -> state.info
        is UpdateState.NeedsPermission -> state.info
        is UpdateState.Failed -> state.info
        UpdateState.Idle -> return
    }
    AlertDialog(
        onDismissRequest = { if (state !is UpdateState.Downloading) onLater() },
        icon = { Icon(Icons.Filled.SystemUpdate, null, Modifier.bob(Motion.FLOAT_SMALL)) },
        title = { Text("New version available") },
        text = {
            Column {
                Text("Version ${info.versionName}")
                if (info.notes.isNotBlank()) {
                    VSpace()
                    Caption(info.notes)
                }
                when (state) {
                    is UpdateState.Downloading -> {
                        VSpace(Space.lg)
                        LinearProgressIndicator(
                            progress = { state.progress },
                            modifier = Modifier.fillMaxWidth().clip(CircleShape),
                        )
                        VSpace(Space.xs)
                        Caption("Downloading… ${(state.progress * 100).toInt()}%")
                    }
                    is UpdateState.NeedsPermission -> {
                        VSpace(Space.lg)
                        Caption("Android needs your OK once to let FairSplit install its own updates. Tap Allow, switch it on, then come back.")
                    }
                    is UpdateState.Failed -> {
                        VSpace(Space.lg)
                        ErrorText(state.message)
                    }
                    else -> Unit
                }
            }
        },
        confirmButton = {
            when (state) {
                is UpdateState.Downloading -> Unit
                is UpdateState.NeedsPermission -> TextButton(onClick = onAllow) { FitText("Allow") }
                is UpdateState.Failed -> TextButton(onClick = onUpdate) { FitText("Try again") }
                else -> TextButton(onClick = onUpdate) { FitText("Update") }
            }
        },
        dismissButton = {
            if (state !is UpdateState.Downloading) TextButton(onClick = onLater) { FitText("Later") }
        },
    )
}
