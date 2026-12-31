package com.kilas.ecolens.data.repository

import com.kilas.ecolens.data.model.EcoActivity
import com.kilas.ecolens.data.model.Question
import com.kilas.ecolens.data.model.QuizLevel
import com.kilas.ecolens.data.model.QuizScore
import com.kilas.ecolens.data.model.ScanRecord
import com.kilas.ecolens.data.model.UserProfile
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await

/**
 * Central repository for ALL Firestore read/write operations.
 *
 * Full Firestore structure managed here:
 *   users/{uid}                          ← UserProfile
 *   users/{uid}/scanHistory/{docId}      ← ScanRecord
 *   users/{uid}/quizScores/{levelId}     ← QuizScore  (docId = levelId.toString())
 *   users/{uid}/activities/{actId}       ← EcoActivity (eco-friendly activities)
 *
 * All functions are suspend — call from viewModelScope or another suspend context.
 */
class FirestoreRepository {

    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()

    // -----------------------------------------------------------------------
    // User Profile
    // -----------------------------------------------------------------------

    /**
     * Creates users/{uid} on the first login; later logins leave it unchanged.
     *
     * @return true if this user has already completed the onboarding survey.
     * @throws Exception if Firestore cannot be reached.
     */
    suspend fun ensureUser(uid: String, name: String): Boolean {
        val userRef = db.collection("users").document(uid)
        val snapshot = userRef.get().await()
        if (snapshot.exists()) {
            return snapshot.getBoolean("onboardingCompleted") == true
        }
        userRef.set(
            hashMapOf(
                "ownerUid" to uid, // Missing on accounts of the old name-only login
                "name" to name,
                "totalPoints" to 0,
                "unlockedLevel" to 1,
                "createdAt" to Timestamp.now()
            )
        ).await()
        return false
    }

    /**
     * Adds the progress of the old name-only account [legacyId] to [uid].
     *
     * The old documents are kept. The old account is marked with `migratedTo`, in the same batch
     * that adds its points, so it can only be moved once. If anything fails before that batch,
     * calling this again is safe: scans keep their document ID and are simply overwritten.
     *
     * @return true if progress was moved, false if there was nothing left to move.
     */
    suspend fun migrateLegacyUser(legacyId: String, uid: String): Boolean {
        val legacyRef = db.collection("users").document(legacyId)
        val legacy = legacyRef.get().await()
        if (!legacy.exists() || legacy.contains("migratedTo") || legacy.contains("ownerUid")) return false

        val userRef = db.collection("users").document(uid)
        val scans = legacyRef.collection("scanHistory").get().await().documents
        scans.chunked(400).forEach { chunk ->
            db.runBatch { batch ->
                chunk.forEach { scan ->
                    scan.data?.let { batch.set(userRef.collection("scanHistory").document(scan.id), it) }
                }
            }.await()
        }

        val legacyScores = legacyRef.collection("quizScores").get().await().documents
        val currentScores = userRef.collection("quizScores").get().await().documents.associateBy { it.id }
        val currentLevel = userRef.get().await().getLong("unlockedLevel") ?: 1L

        db.runBatch { batch ->
            legacyScores.forEach { old ->
                val currentScore = currentScores[old.id]?.getLong("score") ?: -1L
                if ((old.getLong("score") ?: 0L) > currentScore) {
                    old.data?.let { batch.set(userRef.collection("quizScores").document(old.id), it) }
                }
            }
            batch.set(
                userRef,
                mapOf(
                    "totalPoints" to FieldValue.increment(legacy.getLong("totalPoints") ?: 0L),
                    "unlockedLevel" to maxOf(currentLevel, legacy.getLong("unlockedLevel") ?: 1L),
                    "onboardingCompleted" to true
                ),
                SetOptions.merge()
            )
            batch.set(legacyRef, mapOf("migratedTo" to uid), SetOptions.merge())
        }.await()
        return true
    }

    suspend fun saveOnboardingResult(uid: String, answers: List<String>, bonusPoints: Int) {
        val userRef = db.collection("users").document(uid)
        userRef.set(
            mapOf(
                "onboardingAnswers" to answers,
                "onboardingCompleted" to true,
                "totalPoints" to FieldValue.increment(bonusPoints.toLong())
            ),
            SetOptions.merge()
        ).await()
    }
    /**
     * One-shot fetch of the user profile. Returns null if the document
     * doesn't exist or an error occurs.
     */
    suspend fun getUserProfile(uid: String): UserProfile? {
        return try {
            val snapshot = db.collection("users").document(uid).get().await()
            snapshot.toObject(UserProfile::class.java)
        } catch (e: Exception) {
            null
        }
    }


    // -----------------------------------------------------------------------
    // Scan History
    // -----------------------------------------------------------------------

    /**
     * Saves a new scan result to users/{uid}/scanHistory **and** atomically
     * increments the user's totalPoints by [pointsPerScan].
     * Uses a Firestore batch to guarantee both writes succeed together.
     */
    suspend fun saveScan(uid: String, category: String, confidence: Float,
                         imageUri: String? = null, pointsPerScan: Int = 10) {
        val userRef = db.collection("users").document(uid)
        val scanRef  = userRef.collection("scanHistory").document()

        val data = hashMapOf(
            "category"   to category,
            "confidence" to confidence,
            "imageUri"   to imageUri,
            "timestamp"  to Timestamp.now()
        )

        db.runBatch { batch ->
            batch.set(scanRef, data)
            batch.set(
                userRef,
                mapOf("totalPoints" to FieldValue.increment(pointsPerScan.toLong())),
                SetOptions.merge()
            )
        }.await()
    }

    /**
     * Saves a user-submitted incorrect-prediction feedback report to the global
     * `scanFeedback` collection. Stored at the top level (not per-user) so that
     * all reports are easily accessible for model improvement analysis.
     *
     * Structure: scanFeedback/{auto-id}
     *   - uid              : reporter's UID (for traceability, not displayed publicly)
     *   - predictedCategory: label the AI returned
     *   - correctCategory  : label the user selected (nullable)
     *   - note             : optional free-text from the user
     *   - imageUri         : optional URI of the scanned image
     *   - timestamp        : server timestamp
     */
    suspend fun saveScanFeedback(
        uid: String,
        predictedCategory: String,
        correctCategory: String?,
        note: String?,
        imageUri: String?
    ) {
        val data = hashMapOf(
            "uid" to uid,
            "predictedCategory" to predictedCategory,
            "correctCategory" to correctCategory,
            "note" to note,
            "imageUri" to imageUri,
            "timestamp" to Timestamp.now()
        )
        db.collection("scanFeedback")
            .add(data)
            .await()
    }

    /**
     * Fetches the full scan history for [uid], ordered by most recent first.
     * Returns an empty list on error.
     */
    suspend fun getScanHistory(uid: String): List<ScanRecord> {
        return try {
            val snapshot = db.collection("users").document(uid)
                .collection("scanHistory")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .get()
                .await()
            snapshot.toObjects(ScanRecord::class.java)
        } catch (e: Exception) {
            emptyList()
        }
    }

    // -----------------------------------------------------------------------
    // Quiz Scores
    // -----------------------------------------------------------------------

    /**
     * Saves or updates the quiz score for a given [levelId].
     * Document ID = levelId.toString() so each level has exactly one record.
     *
     * Logic:
     * - Keeps the BEST attempt (highest [correctCount]) across multiple tries.
     * - [stars] is written as the same value as [correctCount] for backward-compat.
     * - Atomically increments totalPoints by [pointsEarned].
     * - Unlocks level [levelId] + 1 simply by completing (no score threshold needed).
     *   Replaying a level that was already completed does not unlock anything further.
     */
    suspend fun saveQuizScore(
        uid: String,
        levelId: Int,
        score: Int,
        correctCount: Int,
        totalQuestions: Int,
        pointsEarned: Int,
        totalLevels: Int
    ) {
        val userRef = db.collection("users").document(uid)
        val scoreRef = userRef.collection("quizScores").document(levelId.toString())

        // Read existing best score to keep the highest correctCount
        val existing = try {
            scoreRef.get().await().toObject(QuizScore::class.java)
        } catch (e: Exception) {
            null
        }

        // Null when it cannot be read; then the unlock state is left untouched
        val unlockedLevel = try {
            userRef.get().await().getLong("unlockedLevel") ?: 1L
        } catch (e: Exception) {
            null
        }

        val bestScore = maxOf(existing?.score ?: 0, score)
        // Old documents only have "stars"
        val previousCorrect = maxOf(existing?.correctCount ?: 0, existing?.stars ?: 0)
        val bestCorrectCount = maxOf(previousCorrect, correctCount)
        val bestTotalQuestions = if (bestCorrectCount == correctCount) totalQuestions
                                 else maxOf(existing?.totalQuestions ?: 0, bestCorrectCount)

        val scoreData = hashMapOf(
            "levelId" to levelId,
            "score" to bestScore,
            "stars" to bestCorrectCount,          // backward-compat alias
            "correctCount" to bestCorrectCount,
            "totalQuestions" to bestTotalQuestions,
            "completedAt" to Timestamp.now()
        )

        val userUpdates = hashMapOf<String, Any>(
            "totalPoints" to FieldValue.increment(pointsEarned.toLong())
        )
        val nextLevel = levelId + 1
        if (nextLevel <= totalLevels && unlockedLevel != null && unlockedLevel < nextLevel) {
            userUpdates["unlockedLevel"] = nextLevel
        }

        // Batch: upsert score + user doc changes succeed or fail together
        db.runBatch { batch ->
            batch.set(scoreRef, scoreData)
            batch.set(userRef, userUpdates, SetOptions.merge())
        }.await()
    }

    /**
     * Fetches all quiz scores for [uid]. Returns empty list on error.
     */
    suspend fun getQuizScores(uid: String): List<QuizScore> {
        return try {
            val snapshot = db.collection("users").document(uid)
                .collection("quizScores")
                .get()
                .await()
            snapshot.toObjects(QuizScore::class.java)
        } catch (e: Exception) {
            emptyList()
        }
    }

    // -----------------------------------------------------------------------
    // Eco Activities (general eco-friendly actions, separate from quiz/scan)
    // -----------------------------------------------------------------------

    /**
     * Logs an eco-friendly activity and atomically increments totalPoints.
     * Uses [FieldValue.increment] to prevent race conditions.
     */
    suspend fun addActivity(uid: String, type: String, points: Int) {
        val userRef = db.collection("users").document(uid)
        val activitiesRef = userRef.collection("activities")

        val activityData = hashMapOf(
            "type" to type,
            "points" to points,
            "timestamp" to Timestamp.now()
        )

        db.runBatch { batch ->
            batch.set(activitiesRef.document(), activityData)
            batch.set(
                userRef,
                mapOf("totalPoints" to FieldValue.increment(points.toLong())),
                SetOptions.merge()
            )
        }.await()
    }

    /**
     * Fetches all eco activities for [uid], ordered most recent first.
     */
    suspend fun getActivities(uid: String): List<EcoActivity> {
        return try {
            val snapshot = db.collection("users").document(uid)
                .collection("activities")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .get()
                .await()
            snapshot.toObjects(EcoActivity::class.java)
        } catch (e: Exception) {
            emptyList()
        }
    }

    // -----------------------------------------------------------------------
    // Leaderboard
    // -----------------------------------------------------------------------

    /**
     * Fetches top 10 users ordered by totalPoints descending.
     * Returns a list of [UserProfile] with the document UID accessible
     * via the wrapped [LeaderboardEntry].
     *
     * ⚠️ IMPORTANT — Auth deletion does NOT cascade to Firestore:
     * Deleting a user from Firebase Authentication (via the Console, Admin SDK, or
     * FirebaseAuth.currentUser.delete()) removes the Auth account ONLY. The
     * corresponding `users/{uid}` Firestore document (and its `quizScores`
     * subcollection) is a completely separate system and is NOT automatically
     * cleaned up. Orphaned Firestore documents will continue to appear in this
     * leaderboard query even after the Auth account is gone.
     *
     * Fix options (choose one):
     *  1. Cloud Function trigger (recommended for production): deploy a
     *     `functions.auth.user().onDelete()` handler that deletes `users/{uid}`
     *     and its `quizScores` subcollection whenever an Auth account is removed.
     *  2. Admin SDK script: run a Node.js/Python script with the Firebase Admin SDK
     *     that cross-checks existing Auth users against Firestore docs and removes
     *     any orphaned documents.
     *  3. One-time cleanup: call [deleteAllUsersData] from a debug menu or migration
     *     script to wipe the entire `users` collection (use only when ALL accounts
     *     have been deleted and you want a clean slate).
     *
     * See docs/AdminCleanupNote.md for details.
     */
    suspend fun getLeaderboard(): List<LeaderboardEntry> {
        return try {
            val snapshot = db.collection("users")
                .orderBy("totalPoints", Query.Direction.DESCENDING)
                .limit(50) // Some may be old accounts whose points were moved
                .get()
                .await()
            snapshot.documents.filterNot { it.contains("migratedTo") }.take(10).map { doc ->
                val profile = doc.toObject(UserProfile::class.java) ?: UserProfile()
                LeaderboardEntry(uid = doc.id, profile = profile)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    // -----------------------------------------------------------------------
    // Account deletion
    // -----------------------------------------------------------------------

    /**
     * Deletes everything stored about [uid]: the profile, its subcollections and the user's
     * feedback reports. The profile and feedback go in the first batch, so if the security rules
     * reject deleting them, nothing is deleted at all. Safe to call again after a failure.
     *
     * @throws Exception if Firestore cannot be reached or refuses.
     */
    suspend fun deleteUserData(uid: String) {
        val userRef = db.collection("users").document(uid)
        val refs = mutableListOf(userRef)
        db.collection("scanFeedback").whereEqualTo("uid", uid)
            .get(Source.SERVER).await().documents.mapTo(refs) { it.reference }
        for (name in listOf("scanHistory", "quizScores", "activities")) {
            userRef.collection(name).get(Source.SERVER).await().documents.mapTo(refs) { it.reference }
        }
        refs.chunked(400).forEach { chunk ->
            db.runBatch { batch -> chunk.forEach { batch.delete(it) } }.await()
        }
    }

    // -----------------------------------------------------------------------
    // Admin / Debug Utilities
    // -----------------------------------------------------------------------

    /**
     * ONE-TIME CLEANUP UTILITY — call this only from a debug/admin menu.
     *
     * Deletes ALL documents in the `users` collection along with each user's
     * `quizScores` subcollection. Use this when all Firebase Auth accounts have
     * already been deleted and you need to remove orphaned Firestore data.
     *
     * Firestore does not support recursive deletes natively on the client SDK, so
     * this function:
     *  1. Fetches every document in `users`.
     *  2. For each user document, fetches and batch-deletes all docs in their
     *     `quizScores` subcollection.
     *  3. Batch-deletes all `users` documents (in chunks of 500 — Firestore limit).
     *
     * ⚠️ This is irreversible. Do NOT call in production flows.
     *
     * @throws Exception if any Firestore operation fails; partial deletes may occur.
     */
    suspend fun deleteAllUsersData() {
        val usersSnapshot = db.collection("users").get().await()

        // Step 1: delete each user's quizScores subcollection
        for (userDoc in usersSnapshot.documents) {
            val scoresSnapshot = userDoc.reference
                .collection("quizScores")
                .get()
                .await()

            // Batch-delete subcollection docs in chunks of 500
            scoresSnapshot.documents.chunked(500).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        }

        // Step 2: batch-delete all users documents in chunks of 500
        usersSnapshot.documents.chunked(500).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.delete(it.reference) }
            batch.commit().await()
        }
    }

    // -----------------------------------------------------------------------
    // Quiz Level Bank (question content from Firestore)
    // -----------------------------------------------------------------------

    /**
     * Fetches all quiz levels and their questions from the `quiz_levels` collection.
     *
     * Structure expected in Firestore:
     *   quiz_levels/{levelId}               ← level metadata
     *   quiz_levels/{levelId}/questions/{q} ← question documents
     *
     * The base fields are in Indonesian. Optional translated fields carry a language suffix
     * (e.g. `title_en`, `options_es`); the lookup order is [language] → English → base field.
     *
     * Does NOT apply per-user unlock/star state — that is layered on in [QuizRepository.getLevels].
     * Exceptions propagate to the caller.
     */
    suspend fun getQuizLevelsFromFirestore(language: String): List<QuizLevel> = coroutineScope {
        val languages = when (language) {
            "id", "in" -> emptyList()
            "en" -> listOf("en")
            else -> listOf(language, "en")
        }

        val levelsSnapshot = db.collection("quiz_levels")
            .orderBy("levelId", Query.Direction.ASCENDING)
            .get()
            .await()

        levelsSnapshot.documents.map { levelDoc ->
            async {
                val questionsSnapshot = levelDoc.reference
                    .collection("questions")
                    .orderBy("order", Query.Direction.ASCENDING)
                    .get()
                    .await()

                QuizLevel(
                    levelId = (levelDoc.getLong("levelId") ?: 0L).toInt(),
                    title = levelDoc.localizedString("title", languages),
                    subtitle = levelDoc.localizedString("subtitle", languages),
                    questions = questionsSnapshot.documents.mapNotNull { it.toQuestion(languages) }
                )
            }
        }.awaitAll()
    }

    private fun DocumentSnapshot.toQuestion(languages: List<String>): Question? {
        val base = toObject(Question::class.java) ?: return null
        return base.copy(
            questionText = localizedString("questionText", languages),
            options = localizedOptions(base.options, languages),
            explanation = localizedString("explanation", languages)
        )
    }

    private fun DocumentSnapshot.localizedString(field: String, languages: List<String>): String {
        for (lang in languages) {
            val text = getString("${field}_$lang")
            if (!text.isNullOrBlank()) return text
        }
        return getString(field).orEmpty()
    }

    /** A translation is only used if it is complete, so correctAnswerIndex stays valid. */
    private fun DocumentSnapshot.localizedOptions(base: List<String>, languages: List<String>): List<String> {
        for (lang in languages) {
            val options = (get("options_$lang") as? List<*>)?.filterIsInstance<String>()
            if (options != null && options.size == base.size) return options
        }
        return base
    }
}

/** Wrapper pairing a Firebase UID with its UserProfile for leaderboard display. */
data class LeaderboardEntry(
    val uid: String,
    val profile: UserProfile
)
