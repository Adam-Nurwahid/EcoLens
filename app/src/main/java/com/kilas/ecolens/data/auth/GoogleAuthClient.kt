package com.kilas.ecolens.data.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.kilas.ecolens.R
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

sealed class GoogleAccountResult {
    /** [name] is only the given name, because names are visible on the public leaderboard. */
    data class Success(val idToken: String, val name: String) : GoogleAccountResult()
    data object Cancelled : GoogleAccountResult()
    data object Unavailable : GoogleAccountResult()
}

/** Shows the system "Sign in with Google" sheet. The token it returns is exchanged at Firebase. */
class GoogleAuthClient(private val appContext: Context) {

    suspend fun chooseAccount(activity: Activity): GoogleAccountResult {
        val option = GetSignInWithGoogleOption.Builder(
            // Generated from google-services.json
            activity.getString(R.string.default_web_client_id)
        ).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()

        return try {
            val credential = CredentialManager.create(activity).getCredential(activity, request).credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val account = GoogleIdTokenCredential.createFrom(credential.data)
                val name = account.givenName ?: account.displayName?.substringBefore(' ')
                GoogleAccountResult.Success(account.idToken, name.orEmpty())
            } else {
                Log.w(TAG, "Unexpected credential type: ${credential.type}")
                GoogleAccountResult.Unavailable
            }
        } catch (e: GetCredentialCancellationException) {
            // Also thrown when the app's SHA-1 is not registered in Firebase, not only when the user cancels
            Log.w(TAG, "Google sign-in cancelled", e)
            GoogleAccountResult.Cancelled
        } catch (e: GetCredentialException) {
            // No Google services on the phone, or the app's SHA-1 is not registered in Firebase
            Log.w(TAG, "Google sign-in unavailable", e)
            GoogleAccountResult.Unavailable
        } catch (e: GoogleIdTokenParsingException) {
            Log.w(TAG, "Invalid Google ID token", e)
            GoogleAccountResult.Unavailable
        }
    }

    suspend fun signOut() {
        try {
            CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest())
        } catch (e: ClearCredentialException) {
            Log.w(TAG, "Could not clear credential state", e)
        }
    }

    private companion object {
        const val TAG = "GoogleAuthClient"
    }
}
