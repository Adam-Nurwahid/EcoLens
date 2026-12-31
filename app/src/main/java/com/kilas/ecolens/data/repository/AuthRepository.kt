package com.kilas.ecolens.data.repository

import android.util.Log
import androidx.annotation.StringRes
import com.kilas.ecolens.R
import com.kilas.ecolens.data.auth.GoogleAuthClient
import com.kilas.ecolens.data.local.SessionManager
import com.kilas.ecolens.data.model.UserProfile
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

sealed class AuthResult {
    data class Success(val displayName: String, val needsOnboarding: Boolean) : AuthResult()
    data class Error(@StringRes val messageResId: Int) : AuthResult()
}

/**
 * Accounts are Firebase Authentication users (Google, or email and password). The Firebase UID
 * is the document ID in Firestore, so two people with the same name have separate accounts.
 */
class AuthRepository(
    private val sessionManager: SessionManager,
    private val firestoreRepository: FirestoreRepository,
    private val googleAuthClient: GoogleAuthClient,
    private val languageProvider: () -> String
) {

    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    private val migrationMutex = Mutex()

    /** True if the saved session belongs to the user who is really signed in at Firebase. */
    fun isLoggedIn(): Boolean {
        val user = auth.currentUser ?: return false
        return !user.isAnonymous && sessionManager.isLoggedIn() && sessionManager.getUid() == user.uid
    }

    /** Returns the Firebase UID of the current session, or null if not signed in. */
    fun getUid(): String? = sessionManager.getUid()

    /** Fetches the Firestore user profile. Returns null if it cannot be loaded. */
    suspend fun getUserProfile(uid: String): UserProfile? {
        val profile = firestoreRepository.getUserProfile(uid) ?: return null
        return if (profile.name.isBlank()) profile.copy(name = sessionManager.getUsername().orEmpty()) else profile
    }

    // ------------------------------------------------------------------
    // Sign in / register
    // ------------------------------------------------------------------

    suspend fun signInWithGoogle(idToken: String, name: String): AuthResult = authenticate(name) {
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
    }

    suspend fun signInWithEmail(email: String, password: String): AuthResult = authenticate {
        auth.signInWithEmailAndPassword(email, password).await()
    }

    suspend fun registerWithEmail(name: String, email: String, password: String): AuthResult =
        authenticate(name) {
            val user = auth.createUserWithEmailAndPassword(email, password).await().user
            // Also stored at Firebase, so the name is still known if creating the profile fails
            user?.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build())?.await()
        }

    private suspend fun authenticate(name: String = "", signIn: suspend () -> Unit): AuthResult =
        withContext(Dispatchers.IO) {
            try {
                withTimeout(LOGIN_TIMEOUT_MS) {
                    signIn()
                    val user = checkNotNull(auth.currentUser) { "No user after sign-in" }
                    val displayName = name.ifBlank { user.displayName.orEmpty() }
                        .ifBlank { user.email.orEmpty().substringBefore('@') }

                    val surveyDone = firestoreRepository.ensureUser(user.uid, displayName)
                    // Only remember the session once everything above has succeeded
                    sessionManager.createSession(user.uid, displayName)
                    // Users of the old name-only login have already done the survey
                    val needsOnboarding = !surveyDone && sessionManager.getLegacyId() == null
                    if (!needsOnboarding) sessionManager.setOnboardingCompleted()
                    AuthResult.Success(displayName, needsOnboarding)
                }
            } catch (e: TimeoutCancellationException) {
                auth.signOut()
                AuthResult.Error(R.string.error_no_internet)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Sign-in failed", e)
                auth.signOut()
                AuthResult.Error(messageFor(e))
            }
        }

    /** @return null if the request was sent, otherwise the error to show. */
    @StringRes
    suspend fun sendPasswordReset(email: String): Int? = withContext(Dispatchers.IO) {
        try {
            auth.setLanguageCode(languageProvider())
            withTimeout(LOGIN_TIMEOUT_MS) { auth.sendPasswordResetEmail(email).await() }
            null
        } catch (e: TimeoutCancellationException) {
            R.string.error_no_internet
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthInvalidUserException) {
            null // Do not reveal which emails have an account
        } catch (e: Exception) {
            Log.w(TAG, "Password reset failed", e)
            messageFor(e)
        }
    }

    /** Order matters: the weak-password exception is a subclass of the invalid-credentials one. */
    @StringRes
    private fun messageFor(e: Exception): Int = when {
        e is FirebaseNetworkException -> R.string.error_no_internet
        e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.UNAVAILABLE ->
            R.string.error_no_internet
        e is FirebaseTooManyRequestsException -> R.string.error_too_many_requests
        e is FirebaseAuthWeakPasswordException -> R.string.error_password_short
        e is FirebaseAuthUserCollisionException -> R.string.error_email_in_use
        e is FirebaseAuthInvalidCredentialsException || e is FirebaseAuthInvalidUserException ->
            R.string.error_wrong_credentials
        else -> R.string.error_login_failed
    }

    // ------------------------------------------------------------------
    // Data of the old name-only login
    // ------------------------------------------------------------------

    /**
     * Moves the progress saved under the old name-only account on this phone to the signed-in
     * account. If it fails, the old ID is kept and this is retried the next time Home opens.
     *
     * @return true if progress was moved.
     */
    suspend fun migrateLegacyAccount(): Boolean = migrationMutex.withLock {
        val legacyId = sessionManager.getLegacyId() ?: return@withLock false
        val uid = getUid() ?: return@withLock false
        val moved = firestoreRepository.migrateLegacyUser(legacyId, uid)
        sessionManager.clearLegacyId()
        moved
    }

    // ------------------------------------------------------------------

    suspend fun saveOnboardingResult(answers: List<String>, bonusPoints: Int) {
        val uid = getUid() ?: return
        firestoreRepository.saveOnboardingResult(uid, answers, bonusPoints)
    }

    suspend fun logout() {
        auth.signOut()
        sessionManager.logout()
        // Best effort; must finish even though the profile screen is closing
        withContext(NonCancellable) { googleAuthClient.signOut() }
    }

    // ------------------------------------------------------------------
    // Delete account
    // ------------------------------------------------------------------

    /** True if deleting is confirmed with the password, false if with the Google account. */
    fun hasPassword(): Boolean =
        auth.currentUser?.providerData.orEmpty().any { it.providerId == EmailAuthProvider.PROVIDER_ID }

    /** @return null if the account was deleted, otherwise the error to show. */
    @StringRes
    suspend fun deleteAccountWithPassword(password: String): Int? =
        deleteAccount(EmailAuthProvider.getCredential(auth.currentUser?.email.orEmpty(), password))

    /** @return null if the account was deleted, otherwise the error to show. */
    @StringRes
    suspend fun deleteAccountWithGoogle(idToken: String): Int? =
        deleteAccount(GoogleAuthProvider.getCredential(idToken, null))

    /**
     * Signs in again first: Firebase only deletes accounts with a recent login, and finding that
     * out after the data is gone would leave an empty account. The data goes before the account,
     * because the security rules only let the signed-in owner delete it.
     */
    @StringRes
    private suspend fun deleteAccount(credential: AuthCredential): Int? =
        // Must not stop halfway if the screen closes
        withContext(NonCancellable + Dispatchers.IO) {
            try {
                withTimeout(LOGIN_TIMEOUT_MS) {
                    val user = checkNotNull(auth.currentUser) { "Not signed in" }
                    user.reauthenticate(credential).await()
                    firestoreRepository.deleteUserData(user.uid)
                    user.delete().await()
                }
                logout()
                null
            } catch (e: TimeoutCancellationException) {
                R.string.error_no_internet
            } catch (e: Exception) {
                Log.w(TAG, "Account deletion failed", e)
                when (val message = messageFor(e)) {
                    R.string.error_wrong_credentials -> R.string.error_delete_verification
                    R.string.error_login_failed -> R.string.error_delete_failed
                    else -> message
                }
            }
        }

    private companion object {
        const val TAG = "AuthRepository"
        const val LOGIN_TIMEOUT_MS = 30_000L
    }
}
