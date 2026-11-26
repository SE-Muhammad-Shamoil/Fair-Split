package com.shamoil.fairsplit.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.shamoil.fairsplit.FairSplitApp
import com.shamoil.fairsplit.MainActivity
import com.shamoil.fairsplit.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Push notifications without a paid Firebase plan.
 *
 * The phone's FCM token is kept on the user's own private document. After saving something other
 * people should hear about, the app asks the FairSplit push Worker (Cloudflare, free) to notify
 * them, sending only the user's ID token and the path of what was saved. The Worker checks
 * everything and writes the text itself, so nothing here is trusted for content.
 */
object Push {
    const val CHANNEL = "activity"

    enum class Event(val wire: String) { EXPENSE("expense"), PAYMENT("payment"), EXCUSE("excuse"), DUTY("duty"), ACTIVITY("activity") }

    fun url(context: Context): String = context.getString(R.string.push_url).trimEnd('/')
    fun enabled(context: Context) = url(context).startsWith("https://")

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val ch = NotificationChannel(CHANNEL, "Home activity", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Expenses and payments added, edited or removed, excuse requests and your duty turns"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** The current FCM token, or null if Play services can't give one right now. */
    suspend fun token(): String? = try {
        withTimeoutOrNull(10_000) { FirebaseMessaging.getInstance().token.await() }
    } catch (e: Exception) { null }

    /** Invalidates this phone's token, so a stale copy in the database can't reach it. */
    suspend fun forgetToken() {
        try { withTimeoutOrNull(5_000) { FirebaseMessaging.getInstance().deleteToken().await() } } catch (_: Exception) {}
    }

    /**
     * Asks the Worker to notify the right people. Fire and forget: a failure only means no
     * notification, never a failed save. [to] is used for duty turns only.
     */
    suspend fun notify(context: Context, event: Event, path: String, to: List<String> = emptyList()) {
        if (!enabled(context)) return
        withContext(Dispatchers.IO) {
            try {
                val user = FirebaseAuth.getInstance().currentUser ?: return@withContext
                val idToken = withTimeoutOrNull(10_000) { user.getIdToken(false).await().token } ?: return@withContext
                val body = JSONObject().put("event", event.wire).put("path", path)
                if (to.isNotEmpty()) body.put("to", JSONArray(to.take(4)))
                // The saved item may still be on its way to Firestore; retry once if the Worker can't see it yet.
                repeat(2) { attempt ->
                    val code = post("${url(context)}/notify", idToken, body.toString())
                    if (code != 404) return@withContext
                    if (attempt == 0) kotlinx.coroutines.delay(5_000)
                }
            } catch (_: Exception) {}
        }
    }

    private fun post(url: String, idToken: String, body: String): Int {
        val u = URL(url)
        if (u.protocol != "https") return -1
        val c = (u.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 10_000; readTimeout = 15_000; doOutput = true
            instanceFollowRedirects = false
            setRequestProperty("content-type", "application/json")
            setRequestProperty("authorization", "Bearer $idToken")
        }
        return try {
            c.outputStream.use { it.write(body.toByteArray()) }
            c.responseCode
        } finally { c.disconnect() }
    }

    /** Shows a notification (used when one arrives while the app is open). */
    fun show(context: Context, title: String, body: String, tag: String?) {
        if (!canPost(context)) return
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title.take(80))
            .setContentText(body.take(200))
            .setStyle(NotificationCompat.BigTextStyle().bigText(body.take(300)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(context).notify(tag, 1, n) } catch (_: SecurityException) {}
    }
}

/** Receives pushes. When the app is closed, Android shows them itself from the notification part. */
class PushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        val app = application as FairSplitApp
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        app.scope.launch { try { app.repo.saveFcmToken(uid, token) } catch (_: Exception) {} }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val n = message.notification ?: return
        Push.show(this, n.title ?: "FairSplit", n.body ?: "", n.tag)
    }
}
