package com.kilas.ecolens.ui.auth

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kilas.ecolens.R
import com.kilas.ecolens.data.repository.AuthRepository
import com.kilas.ecolens.data.repository.AuthResult
import kotlinx.coroutines.launch

class RegisterViewModel(private val authRepository: AuthRepository) : ViewModel() {

    private val _registerState = MutableLiveData<AuthResult?>()
    val registerState: LiveData<AuthResult?> = _registerState

    private val _isLoading = MutableLiveData<Boolean>(false)
    val isLoading: LiveData<Boolean> = _isLoading

    fun register(rawName: String, rawEmail: String, password: String) {
        val name = rawName.trim()
        val email = rawEmail.trim()
        val error = when {
            name.isEmpty() -> R.string.error_name_empty
            !isValidEmail(email) -> R.string.error_email_invalid
            password.length < MIN_PASSWORD_LENGTH -> R.string.error_password_short
            else -> null
        }
        if (error != null) {
            _registerState.value = AuthResult.Error(error)
            return
        }

        authenticate { authRepository.registerWithEmail(name, email, password) }
    }

    /** Firebase creates the account on the first Google sign-in. */
    fun signInWithGoogle(idToken: String, name: String) =
        authenticate { authRepository.signInWithGoogle(idToken, name) }

    private fun authenticate(signIn: suspend () -> AuthResult) {
        if (_isLoading.value == true) return
        _isLoading.value = true
        viewModelScope.launch {
            val result = signIn()
            _isLoading.value = false
            _registerState.value = result
        }
    }

    fun resetState() {
        _registerState.value = null
    }

    private companion object {
        /** Mentioned in the string error_password_short. */
        const val MIN_PASSWORD_LENGTH = 8
    }
}
