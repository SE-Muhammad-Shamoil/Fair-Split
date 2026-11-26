package com.shamoil.fairsplit.ui.components

import com.shamoil.fairsplit.ui.components.FitText
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.ButtonDefaults
import com.shamoil.fairsplit.ui.theme.LocalStatus
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.shamoil.fairsplit.data.MediaKind
import com.shamoil.fairsplit.media.PhotoCompressor
import com.shamoil.fairsplit.media.VoicePlayer
import com.shamoil.fairsplit.media.VoiceRecorder
import com.shamoil.fairsplit.ui.AppViewModel
import com.shamoil.fairsplit.ui.Draft
import com.shamoil.fairsplit.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private fun fmtDuration(ms: Long): String {
    val s = (ms / 1000).toInt()
    return "%d:%02d".format(s / 60, s % 60)
}

/** Buttons to add photos (gallery or camera) and voice notes, plus the list of what was added. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttachmentPicker(vm: AppViewModel, drafts: SnapshotStateList<Draft>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val recorder = remember { VoiceRecorder(context) }
    var recording by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    fun addPhoto(uri: Uri) = scope.launch {
        val d = vm.importPhoto(context, uri)
        if (d != null) drafts += d else vm.say("Couldn't read that photo")
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) addPhoto(uri) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = cameraUri
        if (ok && u != null) addPhoto(u)
    }

    fun startRecording() {
        try {
            recorder.start(File.createTempFile("voice", ".m4a", context.cacheDir))
            recording = true
        } catch (e: Exception) {
            vm.say("Couldn't start recording")
        }
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else vm.say("Allow the microphone to record voice notes")
    }

    LaunchedEffect(recording) {
        elapsed = 0
        while (recording) { delay(250); elapsed += 250 }
    }

    Column(modifier) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            FilledTonalButton(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !recording) {
                IconText(Icons.Filled.Photo, "Photo")
            }
            FilledTonalButton(onClick = {
                val dir = File(context.cacheDir, "camera").apply { mkdirs() }
                val f = File.createTempFile("cam", ".jpg", dir)
                val uri = FileProvider.getUriForFile(context, context.packageName + ".files", f)
                cameraUri = uri
                camera.launch(uri)
            }, enabled = !recording) {
                IconText(Icons.Filled.CameraAlt, "Camera")
            }
            FilledTonalButton(onClick = {
                if (recording) {
                    recording = false
                    val r = recorder.stop()
                    if (r != null) drafts += vm.voiceDraft(r.first, r.second) else vm.say("Too short. Hold on a bit longer.")
                } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    startRecording()
                } else {
                    micPermission.launch(Manifest.permission.RECORD_AUDIO)
                }
            }, colors = if (recording) ButtonDefaults.filledTonalButtonColors(
                containerColor = LocalStatus.current.negativeBg, contentColor = LocalStatus.current.negative,
            ) else ButtonDefaults.filledTonalButtonColors()) {
                IconText(if (recording) Icons.Filled.Stop else Icons.Filled.Mic, if (recording) "Stop ${fmtDuration(elapsed)}" else "Voice")
            }
        }
        if (drafts.isNotEmpty()) {
            VSpace()
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                drafts.forEach { d ->
                    Box {
                        if (d.kind == MediaKind.PHOTO) {
                            val bmp = remember(d.id) { BitmapFactory.decodeFile(d.file.absolutePath) }
                            if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                        } else {
                            VoiceChip(d.id, d.file, d.durationMs)
                        }
                        IconButton(onClick = { drafts.remove(d) }, modifier = Modifier.align(Alignment.TopEnd).size(24.dp)) {
                            Icon(Icons.Filled.Close, "Remove", Modifier.size(16.dp).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(50)))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceChip(id: String, file: File?, durationMs: Long) {
    var playing by remember { mutableStateOf(false) }
    Row(
        Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(enabled = file != null) {
                if (playing) { VoicePlayer.stop(); playing = false }
                else if (file != null) { VoicePlayer.play(id, file) { playing = false }; playing = true }
            }
            .padding(horizontal = Space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconText(
            if (file == null) Icons.Filled.HourglassTop else if (playing) Icons.Filled.Stop else Icons.Filled.PlayArrow,
            "Voice ${fmtDuration(durationMs)}",
            color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** Shows attachments: the real file if it's on this phone, otherwise the preview and who has it. */
@Composable
fun AttachmentList(vm: AppViewModel, ids: List<String>, modifier: Modifier = Modifier) {
    if (ids.isEmpty()) return
    val metas by vm.media.collectAsState()
    val available by vm.localMedia.available.collectAsState()
    var viewing by remember { mutableStateOf<Bitmap?>(null) }

    Column(modifier) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            ids.forEach { id ->
                val meta = metas[id]
                val here = id in available
                if (meta?.kind == MediaKind.VOICE) {
                    VoiceChip(id, if (here) vm.localMedia.file(id) else null, meta.durationMs)
                } else {
                    var bmp by remember(id, here) { mutableStateOf<Bitmap?>(null) }
                    LaunchedEffect(id, here) {
                        bmp = withContext(Dispatchers.IO) {
                            if (here) vm.localMedia.file(id)?.let { BitmapFactory.decodeFile(it.absolutePath) }
                            else meta?.thumb?.let { PhotoCompressor.decodeThumb(it) }
                        }
                    }
                    Box(
                        Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable(enabled = here && bmp != null) { viewing = bmp },
                        contentAlignment = Alignment.Center,
                    ) {
                        bmp?.let {
                            Image(
                                it.asImageBitmap(), "Photo",
                                Modifier.size(72.dp).let { m -> if (here) m else m.blur(6.dp) },
                                contentScale = ContentScale.Crop,
                            )
                        }
                        if (!here) Icon(Icons.Filled.HourglassTop, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        val waiting = ids.filter { it !in available }
        if (waiting.isNotEmpty()) {
            val holders = waiting.flatMap { metas[it]?.holders.orEmpty() }.distinct()
            Caption(
                if (holders.isEmpty()) "Waiting for a phone that has it"
                else "Waiting for ${holders.joinToString(" or ") { vm.name(it) }}'s phone",
                Modifier.padding(top = Space.xs),
            )
        }
    }

    viewing?.let { b ->
        AlertDialog(
            onDismissRequest = { viewing = null },
            confirmButton = { TextButton(onClick = { viewing = null }) { FitText("Close") } },
            text = { Image(b.asImageBitmap(), "Photo", Modifier.fillMaxWidth(), contentScale = ContentScale.Fit) },
        )
    }
}
