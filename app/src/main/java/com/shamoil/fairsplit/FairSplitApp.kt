package com.shamoil.fairsplit

import android.app.Application
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.shamoil.fairsplit.data.Repo
import com.shamoil.fairsplit.media.LocalMedia
import com.shamoil.fairsplit.media.NearbySync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** App-wide singletons. Small app, so no DI framework. */
class FairSplitApp : Application() {
    lateinit var repo: Repo
        private set
    lateinit var localMedia: LocalMedia
        private set
    lateinit var nearby: NearbySync
        private set

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Set by the view model once the flat is known, so received files can be recorded. */
    @Volatile var currentFlatId: String? = null
    @Volatile var currentUid: String? = null

    override fun onCreate() {
        super.onCreate()
        val fs = FirebaseFirestore.getInstance()
        fs.firestoreSettings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
            .build()
        repo = Repo(fs)
        com.shamoil.fairsplit.push.Push.createChannel(this)
        localMedia = LocalMedia(this)
        nearby = NearbySync(this, localMedia) { mediaId ->
            val flat = currentFlatId; val uid = currentUid
            if (flat != null && uid != null) scope.launch {
                try { repo.addHolder(flat, mediaId, uid) } catch (_: Exception) {}
            }
        }
    }
}
