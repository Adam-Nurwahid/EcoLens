package com.adam.ecolens.ui.auth

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.adam.ecolens.R
import com.adam.ecolens.data.repository.AuthRepository
import com.adam.ecolens.data.repository.AuthResult
import kotlinx.coroutines.launch

class RegisterViewModel(private val authRepository: AuthRepository) : ViewModel() {

    private val _registerState = MutableLiveData<AuthResult?>()
    val registerState: LiveData<AuthResult?> = _registerState

    private val _isLoading = MutableLiveData<Boolean>(false)
    val isLoading: LiveData<Boolean> = _isLoading

    fun register(rawName: String, rawEmail: String, password: String) {
        if (_isLoading.value == true) return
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

        _isLoading.value = true
        viewModelScope.launch {
            val result = authRepository.registerWithEmail(name, email, password)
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
