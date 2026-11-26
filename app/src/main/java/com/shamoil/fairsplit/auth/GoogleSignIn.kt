package com.shamoil.fairsplit.auth

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.shamoil.fairsplit.R
import kotlinx.coroutines.tasks.await

object GoogleSignIn {

    /** Shows the Google account picker and signs in to Firebase. Returns an error message or null. */
    suspend fun signIn(activity: Activity): String? {
        return try {
            val option = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(activity.getString(R.string.default_web_client_id))
                .setAutoSelectEnabled(false)
                .build()
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            val result = CredentialManager.create(activity).getCredential(activity, request)
            val cred = result.credential
            if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val google = GoogleIdTokenCredential.createFrom(cred.data)
                FirebaseAuth.getInstance()
                    .signInWithCredential(GoogleAuthProvider.getCredential(google.idToken, null)).await()
                null
            } else {
                "That account type isn't supported. Pick a Google account."
            }
        } catch (e: GetCredentialCancellationException) {
            null
        } catch (e: NoCredentialException) {
            "No Google account on this phone. Add one in Settings, then try again."
        } catch (e: Exception) {
            "Couldn't sign in: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    suspend fun signOut(activity: Activity) {
        // Stop this phone getting the account's notifications before the sign-in goes away.
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        val token = com.shamoil.fairsplit.push.Push.token()
        if (uid != null && token != null) {
            try { (activity.application as com.shamoil.fairsplit.FairSplitApp).repo.removeFcmToken(uid, token) } catch (_: Exception) {}
        }
        com.shamoil.fairsplit.push.Push.forgetToken()
        FirebaseAuth.getInstance().signOut()
        try {
            CredentialManager.create(activity).clearCredentialState(androidx.credentials.ClearCredentialStateRequest())
        } catch (_: Exception) {}
    }
}
