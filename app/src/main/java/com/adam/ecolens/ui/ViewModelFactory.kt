package com.adam.ecolens.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.adam.ecolens.AppContainer
import com.adam.ecolens.ui.auth.LoginViewModel
import com.adam.ecolens.ui.auth.RegisterViewModel
import com.adam.ecolens.ui.home.HomeViewModel
import com.adam.ecolens.ui.learn.LearnViewModel
import com.adam.ecolens.ui.onboarding.OnboardingViewModel
import com.adam.ecolens.ui.profile.ProfileViewModel
import com.adam.ecolens.ui.quiz.QuizPlayViewModel
import com.adam.ecolens.ui.quiz.QuizViewModel
import com.adam.ecolens.ui.scan.ScanViewModel

/**
 * Single ViewModelProvider.Factory for all ViewModels in EcoLens.
 * Repositories are app-wide singletons held by [AppContainer].
 */
class ViewModelFactory(context: Context) : ViewModelProvider.Factory {

    private val container = AppContainer.get(context)

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(LoginViewModel::class.java) -> {
                LoginViewModel(container.authRepository) as T
            }
            modelClass.isAssignableFrom(RegisterViewModel::class.java) -> {
                RegisterViewModel(container.authRepository) as T
            }
            modelClass.isAssignableFrom(HomeViewModel::class.java) -> {
                HomeViewModel(container.authRepository) as T
            }
            modelClass.isAssignableFrom(LearnViewModel::class.java) -> {
                LearnViewModel(container.educationRepository) as T
            }
            modelClass.isAssignableFrom(ScanViewModel::class.java) -> {
                ScanViewModel(container.authRepository, container.scanRepository, container.imageClassifierHelper, container.imageLoader) as T
            }
            modelClass.isAssignableFrom(QuizViewModel::class.java) -> {
                QuizViewModel(container.authRepository, container.quizRepository) as T
            }
            modelClass.isAssignableFrom(QuizPlayViewModel::class.java) -> {
                QuizPlayViewModel(container.authRepository, container.quizRepository) as T
            }
            modelClass.isAssignableFrom(ProfileViewModel::class.java) -> {
                ProfileViewModel(container.authRepository, container.scanRepository) as T
            }
            modelClass.isAssignableFrom(OnboardingViewModel::class.java) -> {
                OnboardingViewModel(container.authRepository) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
