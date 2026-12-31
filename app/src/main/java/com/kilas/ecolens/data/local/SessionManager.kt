package com.kilas.ecolens.data.local

import android.content.Context
import android.content.SharedPreferences

class SessionManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREF_NAME = "ecolens_session"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_USERNAME = "username"
        private const val KEY_FULL_NAME = "full_name"
        private const val KEY_UID = "firebase_uid"
        // False/absent for sessions created by the old name-only login
        private const val KEY_IS_FIREBASE_ACCOUNT = "is_firebase_account"
        private const val KEY_LEGACY_ID = "legacy_account_id"
        // Onboarding — set to true once the user completes the baseline-knowledge survey
        private const val KEY_ONBOARDING_DONE = "has_completed_onboarding"
        private const val KEY_ONBOARDING_ANSWERS = "onboarding_answers"
        // Dashboard walkthrough — shown once, right after onboarding completes (or first home visit)
        private const val KEY_TUTORIAL_DONE = "has_completed_tutorial"
    }

    /** Remembers the signed-in Firebase user. */
    fun createSession(uid: String, displayName: String) {
        prefs.edit().apply {
            putBoolean(KEY_IS_LOGGED_IN, true)
            putBoolean(KEY_IS_FIREBASE_ACCOUNT, true)
            putString(KEY_UID, uid)
            putString(KEY_USERNAME, displayName)
            apply()
        }
    }

    // ------------------------------------------------------------------
    // Sessions of the old name-only login, where the "UID" was the typed name
    // ------------------------------------------------------------------

    /**
     * Ends a session left by the old login but remembers its account ID, so its progress can be
     * moved after the user signs in. Does nothing for current sessions.
     */
    fun retireLegacySession() {
        if (!isLoggedIn() || prefs.getBoolean(KEY_IS_FIREBASE_ACCOUNT, false)) return
        prefs.edit().apply {
            getUid()?.let { putString(KEY_LEGACY_ID, it) }
            remove(KEY_IS_LOGGED_IN)
            remove(KEY_UID)
            remove(KEY_USERNAME)
            remove(KEY_FULL_NAME)
            apply()
        }
    }

    fun getLegacyId(): String? = prefs.getString(KEY_LEGACY_ID, null)

    fun clearLegacyId() {
        prefs.edit().remove(KEY_LEGACY_ID).apply()
    }

    fun isLoggedIn(): Boolean = prefs.getBoolean(KEY_IS_LOGGED_IN, false)

    fun getUsername(): String? = prefs.getString(KEY_USERNAME, null)

    /** Returns the Firebase UID, or null if not signed in. */
    fun getUid(): String? = prefs.getString(KEY_UID, null)

    // ------------------------------------------------------------------
    // Onboarding
    // ------------------------------------------------------------------

    /** Returns true if the user has already completed the onboarding survey. */
    fun hasCompletedOnboarding(): Boolean = prefs.getBoolean(KEY_ONBOARDING_DONE, false)

    /**
     * Marks onboarding as completed and persists the user's answers.
     * [answers] is a pipe-separated string of selected answer labels,
     * always the Indonesian labels, whatever the UI language.
     */
    fun setOnboardingCompleted(answers: String = "") {
        prefs.edit().apply {
            putBoolean(KEY_ONBOARDING_DONE, true)
            if (answers.isNotEmpty()) putString(KEY_ONBOARDING_ANSWERS, answers)
            apply()
        }
    }

    // ------------------------------------------------------------------
    // Dashboard walkthrough
    // ------------------------------------------------------------------

    /** Returns true if the user has already seen the one-time Dashboard coach-marks tutorial. */
    fun hasTutorialCompleted(): Boolean = prefs.getBoolean(KEY_TUTORIAL_DONE, false)

    /** Marks the Dashboard tutorial as seen so it is never shown again. */
    fun setTutorialCompleted() {
        prefs.edit().putBoolean(KEY_TUTORIAL_DONE, true).apply()
    }

    fun logout() {
        prefs.edit().clear().apply()
    }
}
