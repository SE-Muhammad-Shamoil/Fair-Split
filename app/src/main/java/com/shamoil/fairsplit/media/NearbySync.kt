package com.shamoil.fairsplit.media

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import com.shamoil.fairsplit.data.MediaMeta
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class SyncStatus(
    val running: Boolean = false,
    val peers: List<String> = emptyList(),
    val receiving: Int = 0,
    val lastReceivedAt: Long = 0L,
    val error: String? = null,
)

/**
 * Phone-to-phone sync for photos and voice notes using Nearby Connections (Bluetooth / Wi-Fi,
 * no internet needed).
 *
 * 1. Every phone advertises and discovers at once, named by its user id.
 * 2. The phone with the smaller id asks to connect, so two phones don't both dial.
 * 3. Both send HELLO with a random nonce and answer with an HMAC of the other's nonce using the
 *    flat's secret (only flat members can read it from Firestore). Unproven peers get nothing.
 * 4. Each side sends HAVE: the ids it holds that the other person is allowed to see.
 * 5. The other side replies WANT with what it's missing, and files are sent one by one.
 * 6. A received file is checked against its sha256 before it is kept.
 */
class NearbySync(
    private val context: Context,
    private val local: LocalMedia,
    private val onReceived: (mediaId: String) -> Unit,
) {
    private val tag = "NearbySync"
    private val client by lazy { Nearby.getConnectionsClient(context) }
    private val serviceId = "com.shamoil.fairsplit.media"
    private val rnd = SecureRandom()

    private var myUid: String = ""
    private var secret: String = ""
    private var members: Set<String> = emptySet()
    @Volatile private var metas: Map<String, MediaMeta> = emptyMap()

    private val nonces = mutableMapOf<String, String>()       // endpoint -> nonce I sent
    private val peerUid = mutableMapOf<String, String>()      // endpoint -> claimed uid
    private val trusted = mutableSetOf<String>()               // endpoints that proved membership
    private val incoming = mutableMapOf<Long, String>()        // payloadId -> mediaId
    private val incomingFiles = mutableMapOf<Long, Payload>()

    companion object {
        /** Largest file accepted from another phone. */
        const val MAX_FILE_BYTES = 20L * 1024 * 1024
        /** Largest id list accepted in one HAVE/WANT message. */
        const val MAX_IDS = 500
        /** Largest control message accepted. */
        const val MAX_MESSAGE_BYTES = 64 * 1024
    }

    private val _status = MutableStateFlow(SyncStatus())
    val status: StateFlow<SyncStatus> = _status

    fun updateMetas(all: List<MediaMeta>) {
        val before = metas.keys
        metas = all.associateBy { it.id }
        // New items we hold may be wanted by peers already connected.
        if (all.any { it.id !in before }) trusted.toList().forEach { sendHave(it) }
    }

    /** Tell connected peers about something just added on this phone. */
    fun announce() = trusted.toList().forEach { sendHave(it) }

    fun start(uid: String, flatSecret: String, flatMembers: Set<String>) {
        if (_status.value.running && uid == myUid) { members = flatMembers; return }
        myUid = uid; secret = flatSecret; members = flatMembers
        val strategy = Strategy.P2P_CLUSTER
        client.startAdvertising(uid, serviceId, lifecycle, AdvertisingOptions.Builder().setStrategy(strategy).build())
            .addOnFailureListener { fail("advertise", it) }
        client.startDiscovery(serviceId, discovery, DiscoveryOptions.Builder().setStrategy(strategy).build())
            .addOnFailureListener { fail("discover", it) }
        _status.value = _status.value.copy(running = true, error = null)
    }

    fun stop() {
        try {
            client.stopAdvertising(); client.stopDiscovery(); client.stopAllEndpoints()
        } catch (_: Exception) {}
        trusted.clear(); peerUid.clear(); nonces.clear(); incoming.clear(); incomingFiles.clear()
        _status.value = SyncStatus()
    }

    private fun fail(what: String, e: Exception) {
        Log.w(tag, "$what failed", e)
        _status.value = _status.value.copy(error = e.message ?: "Nearby $what failed")
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            val uid = info.endpointName
            if (uid !in members || uid == myUid) return
            if (myUid < uid) {
                client.requestConnection(myUid, endpointId, lifecycle).addOnFailureListener { Log.d(tag, "request", it) }
            }
        }

        override fun onEndpointLost(endpointId: String) = Unit
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            if (info.endpointName in members) {
                peerUid[endpointId] = info.endpointName
                client.acceptConnection(endpointId, payloads)
            } else {
                client.rejectConnection(endpointId)
            }
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (result.status.isSuccess) {
                val nonce = (1..16).map { "%02x".format(rnd.nextInt(256)) }.joinToString("")
                nonces[endpointId] = nonce
                send(endpointId, JSONObject().put("t", "hello").put("uid", myUid).put("nonce", nonce))
            }
        }

        override fun onDisconnected(endpointId: String) {
            trusted.remove(endpointId); peerUid.remove(endpointId); nonces.remove(endpointId)
            publishPeers()
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            when (payload.type) {
                Payload.Type.BYTES -> payload.asBytes()?.let { bytes ->
                    if (bytes.size > MAX_MESSAGE_BYTES) return
                    try { handle(endpointId, JSONObject(String(bytes))) } catch (e: Exception) { Log.d(tag, "bad message", e) }
                }
                Payload.Type.FILE -> incomingFiles[payload.id] = payload
                else -> Unit
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            if (update.status == PayloadTransferUpdate.Status.SUCCESS) {
                val p = incomingFiles.remove(update.payloadId) ?: return
                val mediaId = incoming.remove(update.payloadId) ?: return
                saveIncoming(mediaId, p)
            } else if (update.status == PayloadTransferUpdate.Status.FAILURE || update.status == PayloadTransferUpdate.Status.CANCELED) {
                incomingFiles.remove(update.payloadId); incoming.remove(update.payloadId)
                _status.value = _status.value.copy(receiving = incoming.size)
            }
        }
    }

    private fun handle(ep: String, msg: JSONObject) {
        when (msg.optString("t")) {
            "hello" -> {
                val uid = msg.optString("uid")
                if (uid != peerUid[ep] || uid !in members) { client.disconnectFromEndpoint(ep); return }
                send(ep, JSONObject().put("t", "proof").put("mac", mac(msg.optString("nonce") + ":" + myUid)))
            }
            "proof" -> {
                val uid = peerUid[ep] ?: return
                val expected = mac((nonces[ep] ?: return) + ":" + uid)
                if (expected == msg.optString("mac")) {
                    trusted += ep
                    publishPeers()
                    sendHave(ep)
                } else {
                    client.disconnectFromEndpoint(ep)
                }
            }
            "have" -> {
                if (ep !in trusted) return
                val ids = msg.optJSONArray("ids").toList()
                val want = ids.filter { id -> !local.has(id) && metas[id]?.audience?.contains(myUid) == true }
                if (want.isNotEmpty()) send(ep, JSONObject().put("t", "want").put("ids", JSONArray(want)))
            }
            "want" -> {
                if (ep !in trusted) return
                val peer = peerUid[ep] ?: return
                msg.optJSONArray("ids").toList().forEach { id -> sendFile(ep, peer, id) }
            }
            "file" -> {
                if (ep !in trusted) return
                val mid = msg.optString("mid")
                val meta = metas[mid]
                // Only accept files we asked for, that we're allowed to see, within the size limit.
                if (meta == null || myUid !in meta.audience || local.has(mid) || meta.size > MAX_FILE_BYTES) return
                if (incoming.size > 50) return
                incoming[msg.optLong("pid")] = mid
                _status.value = _status.value.copy(receiving = incoming.size)
            }
        }
    }

    /**
     * Phones prove they belong to the home, not which person they are. So only media meant for the
     * whole home is offered to other phones; personal and 1-on-1 attachments stay put.
     */
    private fun wholeHome(m: MediaMeta?) = m != null && members.isNotEmpty() && m.audience.containsAll(members)

    private fun sendHave(ep: String) {
        val peer = peerUid[ep] ?: return
        val ids = local.available.value.filter { wholeHome(metas[it]) && metas[it]?.audience?.contains(peer) == true }
        send(ep, JSONObject().put("t", "have").put("ids", JSONArray(ids)))
    }

    private fun sendFile(ep: String, peer: String, id: String) {
        val meta = metas[id] ?: return
        if (peer !in meta.audience || !wholeHome(meta)) return
        val f = local.file(id) ?: return
        val payload = Payload.fromFile(f)
        send(ep, JSONObject().put("t", "file").put("pid", payload.id).put("mid", id))
        client.sendPayload(ep, payload)
    }

    @Suppress("DEPRECATION")
    private fun saveIncoming(mediaId: String, p: Payload) {
        val meta = metas[mediaId]
        val tmp = local.tempFile(".part")
        try {
            val pf = p.asFile() ?: return
            if (Build.VERSION.SDK_INT >= 29) {
                val uri = pf.asUri() ?: return
                context.contentResolver.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                context.contentResolver.delete(uri, null, null)
            } else {
                val jf: File = pf.asJavaFile() ?: return
                jf.copyTo(tmp, overwrite = true); jf.delete()
            }
            if (meta == null || tmp.length() > MAX_FILE_BYTES || tmp.length() != meta.size && meta.size > 0) { tmp.delete(); return }
            if (!looksValid(meta.kind, tmp)) { tmp.delete(); return }
            val ok = local.put(mediaId, meta.kind, tmp, meta.sha256)
            if (ok) {
                onReceived(mediaId)
                _status.value = _status.value.copy(lastReceivedAt = System.currentTimeMillis())
            }
        } catch (e: Exception) {
            Log.w(tag, "save failed", e)
            tmp.delete()
        } finally {
            _status.value = _status.value.copy(receiving = incoming.size)
        }
    }

    /** Content check on received files: photos must decode with sane size, voice must be MP4 audio. */
    private fun looksValid(kind: String, f: File): Boolean = try {
        if (kind == "VOICE") {
            val head = ByteArray(12); f.inputStream().use { it.read(head) }
            String(head, 4, 4, Charsets.US_ASCII) == "ftyp"
        } else {
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(f.absolutePath, o)
            o.outWidth in 1..4096 && o.outHeight in 1..4096
        }
    } catch (e: Exception) { false }

    private fun publishPeers() {
        _status.value = _status.value.copy(peers = trusted.mapNotNull { peerUid[it] })
    }

    private fun send(ep: String, json: JSONObject) {
        client.sendPayload(ep, Payload.fromBytes(json.toString().toByteArray()))
    }

    private fun mac(text: String): String {
        val m = Mac.getInstance("HmacSHA256")
        m.init(SecretKeySpec(secret.toByteArray(), "HmacSHA256"))
        return m.doFinal(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun JSONArray?.toList(): List<String> =
        if (this == null) emptyList() else (0 until minOf(length(), MAX_IDS)).map { getString(it) }.filter { it.length <= 40 }
}
