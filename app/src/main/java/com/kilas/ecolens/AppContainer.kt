package com.kilas.ecolens

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.kilas.ecolens.data.auth.GoogleAuthClient
import com.kilas.ecolens.data.local.AppDatabase
import com.kilas.ecolens.data.local.SessionManager
import com.kilas.ecolens.data.repository.AuthRepository
import com.kilas.ecolens.data.repository.EducationRepository
import com.kilas.ecolens.data.repository.FirestoreRepository
import com.kilas.ecolens.data.repository.QuizRepository
import com.kilas.ecolens.data.repository.ScanRepository
import com.kilas.ecolens.ml.ImageClassifierHelper
import com.kilas.ecolens.util.ImageLoader
import java.util.Locale

/**
 * App-wide singletons. Sharing them keeps one TFLite interpreter in memory and lets the
 * quiz question cache survive between screens.
 */
class AppContainer private constructor(private val appContext: Context) {

    private val db by lazy { AppDatabase.getDatabase(appContext) }
    private val sessionManager by lazy { SessionManager(appContext) }
    private val firestoreRepository by lazy { FirestoreRepository() }

    val googleAuthClient by lazy { GoogleAuthClient(appContext) }
    val authRepository by lazy {
        AuthRepository(sessionManager, firestoreRepository, googleAuthClient) { currentLanguage() }
    }
    val scanRepository by lazy { ScanRepository(firestoreRepository, db.scanFeedbackDao()) }
    val quizRepository by lazy { QuizRepository(firestoreRepository) { currentLanguage() } }
    val educationRepository by lazy { EducationRepository() }
    val imageClassifierHelper by lazy { ImageClassifierHelper(appContext) }
    val imageLoader by lazy { ImageLoader(appContext) }

    private fun currentLanguage(): String {
        val locale = AppCompatDelegate.getApplicationLocales().get(0) ?: Locale.getDefault()
        return locale.language
    }

    companion object {
        @Volatile
        private var instance: AppContainer? = null

        fun get(context: Context): AppContainer =
            instance ?: synchronized(this) {
                instance ?: AppContainer(context.applicationContext).also { instance = it }
            }
    }
}
