package com.shamoil.fairsplit.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max

/** Compresses photos to WebP and makes the tiny preview stored in Firestore. */
object PhotoCompressor {
    private const val MAX_SIDE = 1280
    private const val QUALITY = 70

    /** Returns the compressed file and a base64 thumbnail (~1–2 KB). */
    fun compress(context: Context, uri: Uri, out: File): Pair<File, String>? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null

        val rotation = try {
            context.contentResolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (e: Exception) { 0f }
        if (rotation != 0f) {
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation) }, true)
        }
        val scale = MAX_SIDE.toFloat() / max(bmp.width, bmp.height)
        if (scale < 1f) bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)

        out.outputStream().use { bmp.compress(webp(), QUALITY, it) }

        val ts = 32f / max(bmp.width, bmp.height)
        val tiny = Bitmap.createScaledBitmap(bmp, max(1, (bmp.width * ts).toInt()), max(1, (bmp.height * ts).toInt()), true)
        val baos = ByteArrayOutputStream()
        tiny.compress(Bitmap.CompressFormat.JPEG, 50, baos)
        return out to Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    @Suppress("DEPRECATION")
    private fun webp() = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP

    /** Previews are tiny; anything claiming to be bigger than 128 px is refused (see ImageSanitizer). */
    fun decodeThumb(b64: String): Bitmap? =
        if (b64.length > 8000) null else ImageSanitizer.decodeAvatar(b64, maxSide = 128)
}

/** Records AAC voice notes at a low bitrate (about 60 KB for 30 seconds). */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    fun start(out: File) {
        stopQuietly()
        file = out
        @Suppress("DEPRECATION")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioEncodingBitRate(24_000)
        r.setAudioSamplingRate(22_050)
        r.setAudioChannels(1)
        r.setOutputFile(out.absolutePath)
        r.prepare()
        r.start()
        recorder = r
        startedAt = System.currentTimeMillis()
    }

    /** Returns the file and its length, or null if it was too short to keep. */
    fun stop(): Pair<File, Long>? {
        val r = recorder ?: return null
        val f = file
        val dur = System.currentTimeMillis() - startedAt
        recorder = null
        return try {
            r.stop(); r.release()
            if (f != null && dur >= 700) f to dur else { f?.delete(); null }
        } catch (e: Exception) {
            r.release(); f?.delete(); null
        }
    }

    fun stopQuietly() {
        try { recorder?.stop() } catch (_: Exception) {}
        recorder?.release(); recorder = null
    }

    companion object {
        fun durationOf(file: File): Long = try {
            MediaMetadataRetriever().run {
                setDataSource(file.absolutePath)
                val d = extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                release(); d
            }
        } catch (e: Exception) { 0L }
    }
}

/** One shared player so only one voice note plays at a time. */
object VoicePlayer {
    private var player: MediaPlayer? = null
    var playingId: String? = null
        private set

    fun play(id: String, file: File, onDone: () -> Unit) {
        stop()
        player = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            setOnCompletionListener { stop(); onDone() }
            prepare(); start()
        }
        playingId = id
    }

    fun stop() {
        try { player?.stop() } catch (_: Exception) {}
        player?.release(); player = null; playingId = null
    }
}
