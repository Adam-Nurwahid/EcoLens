package com.kilas.ecolens.ui.quiz

import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kilas.ecolens.R
import com.kilas.ecolens.data.model.LeaderboardItem
import com.kilas.ecolens.data.model.QuizLevel
import com.kilas.ecolens.data.repository.AuthRepository
import com.kilas.ecolens.data.repository.QuizRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * ViewModel for the Quiz list screen.
 * Loads the Firestore question bank, applies per-user unlock/star state,
 * and fetches the leaderboard. Exposes loading and error states via LiveData.
 */
class QuizViewModel(
    private val authRepository: AuthRepository,
    private val quizRepository: QuizRepository
) : ViewModel() {

    private val _levels = MutableLiveData<List<QuizLevel>>(emptyList())
    val levels: LiveData<List<QuizLevel>> = _levels

    private val _leaderboard = MutableLiveData<List<LeaderboardItem>>(emptyList())
    val leaderboard: LiveData<List<LeaderboardItem>> = _leaderboard

    private val _isLoading = MutableLiveData<Boolean>(false)
    val isLoading: LiveData<Boolean> = _isLoading

    /** String resource, non-null when an error has occurred; null when data is loading or successfully loaded. */
    private val _errorMessage = MutableLiveData<Int?>(null)
    val errorMessage: LiveData<Int?> = _errorMessage

    private var loadJob: Job? = null
    private var loadedUid: String? = null

    /** Called whenever the screen becomes visible. Existing data stays on screen while refreshing. */
    fun loadData() {
        val uid = authRepository.getUid() ?: return
        if (uid != loadedUid) {
            _levels.value = emptyList()
            _leaderboard.value = emptyList()
        }
        val hasContent = !_levels.value.isNullOrEmpty()
        _isLoading.value = !hasContent
        _errorMessage.value = null

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                _levels.value = quizRepository.getLevels(uid)
                loadedUid = uid
                _isLoading.value = false
                _leaderboard.value = quizRepository.getLeaderboard()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("QuizViewModel", "Could not load quiz levels", e)
                _isLoading.value = false
                if (!hasContent) _errorMessage.value = R.string.error_quiz_load
            }
        }
    }
}
