package com.kilas.ecolens.ui.quiz

import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kilas.ecolens.R
import com.kilas.ecolens.data.model.Question
import com.kilas.ecolens.data.model.QuizLevel
import com.kilas.ecolens.data.repository.AuthRepository
import com.kilas.ecolens.data.repository.QuizRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class QuestionProgress(val current: Int, val total: Int)

data class QuizCompletedState(
    val score: Int,
    val correctCount: Int,
    val totalQuestions: Int,
    val isLevelUnlocked: Boolean
)

/**
 * ViewModel for the active quiz play screen.
 *
 * [loadLevel] is now async — it fetches the level from the Firestore-backed cache
 * (via [QuizRepository.getLevelById]) and exposes loading / error states so the
 * Fragment can show a spinner or a retry panel while the data arrives.
 *
 * Once loaded, quiz progression (question display, answer selection, scoring) runs
 * entirely in-memory with no additional network calls.
 *
 * Results are saved to Firestore via [QuizRepository.saveQuizResult].
 */
class QuizPlayViewModel(
    private val authRepository: AuthRepository,
    private val quizRepository: QuizRepository
) : ViewModel() {

    private var currentLevel: QuizLevel? = null
    private var currentQuestionIndex = 0
    private var correctAnswersCount = 0
    private var isFinished = false

    private val _currentQuestion = MutableLiveData<Question>()
    val currentQuestion: LiveData<Question> = _currentQuestion

    private val _questionProgress = MutableLiveData<QuestionProgress>()
    val questionProgress: LiveData<QuestionProgress> = _questionProgress

    private val _selectedAnswerIndex = MutableLiveData<Int?>()
    val selectedAnswerIndex: LiveData<Int?> = _selectedAnswerIndex

    private val _isAnswerSubmitted = MutableLiveData<Boolean>(false)
    val isAnswerSubmitted: LiveData<Boolean> = _isAnswerSubmitted

    private val _quizCompletedState = MutableLiveData<QuizCompletedState?>()
    val quizCompletedState: LiveData<QuizCompletedState?> = _quizCompletedState

    /** True while the level is being loaded from Firestore (or cache). */
    private val _isLoading = MutableLiveData<Boolean>(false)
    val isLoading: LiveData<Boolean> = _isLoading

    /** True while the result is being saved, before the result dialog appears. */
    private val _isSaving = MutableLiveData<Boolean>(false)
    val isSaving: LiveData<Boolean> = _isSaving

    /**
     * String resource, non-null when the level could not be loaded (e.g. no internet on first visit).
     * Null while loading or when data is successfully loaded.
     */
    private val _errorMessage = MutableLiveData<Int?>(null)
    val errorMessage: LiveData<Int?> = _errorMessage

    /**
     * Loads the quiz level with [levelId] from the in-memory cache or Firestore.
     * Call again to retry after an error. Does nothing if the level is already being played,
     * so rotating the phone does not restart the quiz.
     */
    fun loadLevel(levelId: Int) {
        if (currentLevel?.levelId == levelId || _isLoading.value == true) return
        _isLoading.value = true
        _errorMessage.value = null
        viewModelScope.launch {
            try {
                val level = quizRepository.getLevelById(levelId)
                if (level == null || level.questions.isEmpty()) {
                    _errorMessage.value = R.string.error_question_load
                } else {
                    currentLevel = level
                    currentQuestionIndex = 0
                    correctAnswersCount = 0
                    isFinished = false
                    showCurrentQuestion()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Could not load level $levelId", e)
                _errorMessage.value = R.string.error_question_load
            } finally {
                _isLoading.value = false
            }
        }
    }

    /** XP for one correct answer; all correct answers together give 100. */
    fun pointsPerQuestion(): Int = 100 / (currentLevel?.questions?.size ?: 1).coerceAtLeast(1)

    private fun showCurrentQuestion() {
        val level = currentLevel ?: return
        if (currentQuestionIndex < level.questions.size) {
            // Reset before publishing the question, so the screen never sees the new question
            // combined with the previous answer
            _isAnswerSubmitted.value = false
            _selectedAnswerIndex.value = null
            _questionProgress.value = QuestionProgress(currentQuestionIndex + 1, level.questions.size)
            _currentQuestion.value = level.questions[currentQuestionIndex]
        } else {
            finishQuiz()
        }
    }

    fun selectAnswer(index: Int) {
        if (_isAnswerSubmitted.value == true) return
        _selectedAnswerIndex.value = index
    }

    fun submitAnswer() {
        if (_isAnswerSubmitted.value == true) return
        val q = _currentQuestion.value ?: return
        val selected = _selectedAnswerIndex.value ?: return
        if (selected == q.correctAnswerIndex) correctAnswersCount++
        _isAnswerSubmitted.value = true
    }

    fun nextQuestion() {
        // The timer and a tap can arrive together; without this check a question would be
        // skipped, or the result saved (and points awarded) twice.
        if (isFinished || _isAnswerSubmitted.value != true) return
        currentQuestionIndex++
        showCurrentQuestion()
    }

    private fun finishQuiz() {
        val level = currentLevel ?: return
        isFinished = true
        val total = level.questions.size
        val finalScore = if (total > 0) correctAnswersCount * 100 / total else 0

        viewModelScope.launch {
            _isSaving.value = true
            val saveJob = saveResult(level.levelId, finalScore, total)
            // Offline the save only completes once the connection is back (Firestore keeps it
            // queued), so wait briefly and then show the result anyway.
            withTimeoutOrNull(SAVE_WAIT_MS) { saveJob.join() }
            _isSaving.value = false

            _quizCompletedState.value = QuizCompletedState(
                score = finalScore,
                correctCount = correctAnswersCount,
                totalQuestions = total,
                isLevelUnlocked = true
            )
        }
    }

    private fun saveResult(levelId: Int, score: Int, total: Int): Job {
        val correct = correctAnswersCount
        return viewModelScope.launch {
            val uid = authRepository.getUid() ?: return@launch
            // Must finish even if the user leaves the screen right away
            withContext(NonCancellable) {
                try {
                    quizRepository.saveQuizResult(uid, levelId, score, correct, total)
                } catch (e: Exception) {
                    Log.w(TAG, "Could not save quiz result", e)
                }
            }
        }
    }

    private companion object {
        const val TAG = "QuizPlayViewModel"
        const val SAVE_WAIT_MS = 4_000L
    }
}
