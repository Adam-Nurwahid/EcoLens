package com.kilas.ecolens.data.repository

import com.kilas.ecolens.data.model.LeaderboardItem
import com.kilas.ecolens.data.model.QuizLevel

/**
 * Repository for quiz-related operations.
 *
 * The question bank comes from Firestore and is cached in memory after the first
 * successful fetch. [languageProvider] returns the current UI language; see
 * docs/QuizLocalization.md for how translated questions are stored.
 */
class QuizRepository(
    private val firestoreRepository: FirestoreRepository,
    private val languageProvider: () -> String
) {

    private var cachedLevels: List<QuizLevel>? = null
    private var cachedLanguage: String? = null
    private var totalLevels = 0

    /** @throws Exception if the question bank cannot be loaded and is not cached. */
    private suspend fun fetchAndCacheLevels(): List<QuizLevel> {
        val language = languageProvider()
        cachedLevels?.let { if (cachedLanguage == language) return it }

        val levels = firestoreRepository.getQuizLevelsFromFirestore(language)
        // Offline without a local cache, Firestore returns an empty list instead of failing.
        // Never cache that, or the quiz would stay empty after the connection is back.
        check(levels.any { it.questions.isNotEmpty() }) { "Quiz question bank is empty" }
        totalLevels = levels.size
        if (levels.all { it.questions.isNotEmpty() }) {
            cachedLevels = levels
            cachedLanguage = language
        }
        return levels
    }

    suspend fun getLevelById(levelId: Int): QuizLevel? =
        fetchAndCacheLevels().find { it.levelId == levelId }

    /** Level definitions merged with the unlock state and best results of [uid]. */
    suspend fun getLevels(uid: String): List<QuizLevel> {
        val baseLevels = fetchAndCacheLevels()
        val scoreMap = firestoreRepository.getQuizScores(uid).associateBy { it.levelId }
        val unlockedLevel = firestoreRepository.getUserProfile(uid)?.unlockedLevel ?: 1

        @Suppress("DEPRECATION")
        return baseLevels.map { level ->
            val userScore = scoreMap[level.levelId]
            // Old documents only have "stars"
            val correct = maxOf(userScore?.correctCount ?: 0, userScore?.stars ?: 0)
            level.copy(
                isUnlocked = level.levelId <= unlockedLevel,
                correctCount = correct,
                totalQuestionsAttempted = userScore?.totalQuestions ?: 0,
                starsAchieved = correct
            )
        }
    }

    /**
     * Saves a finished attempt: keeps the best result, adds [score] to totalPoints and
     * unlocks the following level. Suspends until the server confirms, which can take
     * indefinitely while offline (Firestore queues the write) — do not block the UI on it.
     */
    suspend fun saveQuizResult(
        uid: String,
        levelId: Int,
        score: Int,
        correctCount: Int,
        totalQuestions: Int
    ) {
        firestoreRepository.saveQuizScore(
            uid = uid,
            levelId = levelId,
            score = score,
            correctCount = correctCount,
            totalQuestions = totalQuestions,
            pointsEarned = score,
            totalLevels = totalLevels
        )
    }

    /** Fetches top 10 users from Firestore and maps to [LeaderboardItem]. */
    suspend fun getLeaderboard(): List<LeaderboardItem> {
        return firestoreRepository.getLeaderboard().mapIndexed { index, entry ->
            LeaderboardItem(
                rank = index + 1,
                username = entry.uid,
                fullName = entry.profile.name.ifBlank { entry.uid },
                totalPoints = entry.profile.totalPoints.toInt(),
                currentLevel = entry.profile.unlockedLevel
            )
        }
    }
}
