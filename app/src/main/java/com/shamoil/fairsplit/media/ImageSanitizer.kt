package com.shamoil.fairsplit.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.max
import kotlin.math.min

/**
 * Turns any untrusted image into a small, clean profile picture.
 *
 * Defences against hostile image files:
 * - The bytes are read with a hard size cap, so a huge file can't exhaust memory.
 * - Dimensions are read first without decoding; absurd sizes (decompression bombs) are refused.
 * - The image is decoded by Android's own decoder and then RE-ENCODED from raw pixels. Nothing of
 *   the original file survives: no EXIF (location), no embedded scripts, no polyglot payloads.
 * - The type is decided by actually decoding, never by file name or claimed MIME type.
 * - Output is capped (about 48 KB of base64) so it fits safely in a Firestore document.
 */
object ImageSanitizer {
    const val MAX_INPUT_BYTES = 15 * 1024 * 1024
    const val MAX_PIXELS = 40_000_000L
    const val MAX_SIDE = 12_000
    const val AVATAR_SIDE = 256
    const val MAX_OUTPUT_CHARS = 48_000

    class RejectedImage(message: String) : Exception(message)

    /** Reads at most [limit] bytes; throws if the stream is longer. */
    fun readCapped(input: InputStream, limit: Int = MAX_INPUT_BYTES): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(32 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > limit) throw RejectedImage("That image is too large. Pick one under ${limit / (1024 * 1024)} MB.")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    /** Checks dimensions without decoding pixels. Returns (width, height) or throws. */
    fun checkBounds(bytes: ByteArray): Pair<Int, Int> {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        val w = o.outWidth; val h = o.outHeight
        if (w <= 0 || h <= 0) throw RejectedImage("That file isn't a picture we can read.")
        if (w > MAX_SIDE || h > MAX_SIDE || w.toLong() * h > MAX_PIXELS) throw RejectedImage("That picture is too big to use.")
        return w to h
    }

    /** Full pipeline: bytes in, base64 WebP avatar out. */
    fun toAvatar(bytes: ByteArray): String {
        val (w, h) = checkBounds(bytes)
        var sample = 1
        while (min(w, h) / (sample * 2) >= AVATAR_SIDE) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw RejectedImage("That file isn't a picture we can read.")
        // Centre-crop to a square, then scale to the avatar size.
        val side = min(decoded.width, decoded.height)
        val cropped = Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
        val scaled = Bitmap.createScaledBitmap(cropped, AVATAR_SIDE, AVATAR_SIDE, true)
        var quality = 82
        while (true) {
            val baos = ByteArrayOutputStream()
            scaled.compress(webp(), quality, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            if (b64.length <= MAX_OUTPUT_CHARS || quality <= 30) {
                if (b64.length > MAX_OUTPUT_CHARS) throw RejectedImage("Couldn't make that picture small enough.")
                return b64
            }
            quality -= 12
        }
    }

    /**
     * Downloads a Google account photo. Only https URLs on Google's photo hosts are accepted, and
     * the download is size-capped, so a crafted URL can't point us somewhere else.
     */
    fun fetchGooglePhoto(url: String): ByteArray? {
        val u = try { URL(url.replace("=s96-c", "=s256-c")) } catch (e: Exception) { return null }
        if (u.protocol != "https") return null
        if (!u.host.endsWith(".googleusercontent.com") && u.host != "googleusercontent.com") return null
        val c = (u.openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 15_000; instanceFollowRedirects = false
        }
        return try {
            if (c.responseCode != 200) null else c.inputStream.use { readCapped(it, 2 * 1024 * 1024) }
        } catch (e: Exception) { null } finally { c.disconnect() }
    }

    /**
     * Decodes a stored avatar or preview safely. Someone could store a tiny file that claims to be
     * 20000×20000 pixels; decoding that would run every viewer out of memory. So the size is read
     * first and anything larger than [maxSide] is refused before a single pixel is decoded.
     */
    fun decodeAvatar(b64: String, maxSide: Int = 1024): Bitmap? = try {
        if (b64.isEmpty() || b64.length > MAX_OUTPUT_CHARS + 100) null
        else {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            if (o.outWidth !in 1..maxSide || o.outHeight !in 1..maxSide) null
            else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
    } catch (t: Throwable) { null }

    @Suppress("DEPRECATION")
    private fun webp() = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
}
