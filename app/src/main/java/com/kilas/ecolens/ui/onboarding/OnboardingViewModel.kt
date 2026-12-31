package com.kilas.ecolens.ui.onboarding

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kilas.ecolens.data.repository.AuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class OnboardingViewModel(private val authRepository: AuthRepository) : ViewModel() {
    fun submitOnboarding(answers: List<String>, bonusPoints: Int) {
        viewModelScope.launch {
            try {
                authRepository.saveOnboardingResult(answers, bonusPoints)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The survey is optional; a failed save must not crash the app
                Log.w("OnboardingViewModel", "Could not save survey", e)
            }
        }
    }
}
