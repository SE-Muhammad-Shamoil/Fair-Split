package com.shamoil.fairsplit.update

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.shamoil.fairsplit.R
import com.shamoil.fairsplit.media.LocalMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val notes: String,
    val apkUrl: String,
    val sha256: String,
)

/**
 * Self-hosted updates, no tester sign-in.
 *
 * Each release on GitHub (repo in res/values/config.xml) carries two files:
 *   fairsplit.apk  the signed release
 *   version.json      {"versionCode": 3, "versionName": "0.1.3", "notes": "...", "sha256": "..."}
 *
 * GitHub's ".../releases/latest/download/<file>" link always points at the newest release, so the
 * app only needs that one URL. Android itself refuses an update signed with a different key, so a
 * tampered APK can't replace the app; the sha256 check also catches a broken download.
 */
class Updater(private val context: Context) {
    companion object { const val MAX_APK_BYTES = 80L * 1024 * 1024 }

    private val repo get() = context.getString(R.string.update_repo)
    private val latestBase get() = "https://github.com/$repo/releases/latest/download"

    val isReleaseBuild: Boolean
        get() = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0

    fun currentVersionCode(): Long {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        @Suppress("DEPRECATION")
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }

    /** Returns the newer release, or null when this is already the latest. Throws on network errors. */
    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        val json = JSONObject(httpGet("$latestBase/version.json").bufferedReader().use { it.readText() })
        val sha = json.optString("sha256").lowercase()
        if (!Regex("^[0-9a-f]{64}$").matches(sha)) error("This update isn't signed with a fingerprint. Skipping it.")
        val info = UpdateInfo(
            versionCode = json.getLong("versionCode"),
            versionName = json.optString("versionName"),
            notes = json.optString("notes"),
            apkUrl = json.optString("apkUrl").ifEmpty { "$latestBase/fairsplit.apk" },
            sha256 = sha,
        )
        if (info.versionCode > currentVersionCode()) info else null
    }

    /** Downloads the APK into app cache, reporting progress 0..1, and checks its fingerprint. */
    suspend fun download(info: UpdateInfo, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "fairsplit-${info.versionCode}.apk")
        val conn = open(info.apkUrl)
        val total = conn.contentLengthLong.takeIf { it > 0 } ?: -1L
        if (total > MAX_APK_BYTES) error("That update is too large.")
        conn.inputStream.use { input ->
            out.outputStream().use { output ->
                val buf = ByteArray(64 * 1024)
                var read = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    read += n
                    if (read > MAX_APK_BYTES) error("That update is too large.")
                    if (total > 0) onProgress((read.toFloat() / total).coerceIn(0f, 1f))
                }
            }
        }
        if (LocalMedia.sha256(out) != info.sha256) {
            out.delete()
            throw IllegalStateException("The download was damaged. Try again.")
        }
        out
    }

    /** Android 8+ asks once per app before it may install other APKs. */
    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= 26) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** Hands the APK to Android's installer, which shows its own "Update" button. */
    fun install(apk: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun open(url: String): HttpURLConnection {
        var current = url
        fun allowed(u: String) = try {
            val x = URL(u)
            x.protocol == "https" && (x.host == "github.com" || x.host.endsWith(".githubusercontent.com"))
        } catch (e: Exception) { false }
        // Follow GitHub's redirects to its download host ourselves, a few hops at most.
        repeat(5) {
            // Only GitHub over https, at every hop, so a tampered version.json can't point elsewhere.
            if (!allowed(current)) error("Update link isn't from GitHub. Skipping it.")
            val c = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "FairSplit-Android")
            }
            when (c.responseCode) {
                in 200..299 -> return c
                in 300..399 -> { current = c.getHeaderField("Location") ?: error("Bad redirect"); c.disconnect() }
                404 -> error("No release has been published yet.")
                else -> error("Update server answered ${c.responseCode}.")
            }
        }
        error("Too many redirects.")
    }

    private fun httpGet(url: String) = open(url).inputStream
}
