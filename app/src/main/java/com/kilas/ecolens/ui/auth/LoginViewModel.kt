package com.kilas.ecolens.ui.auth

import android.util.Patterns
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kilas.ecolens.R
import com.kilas.ecolens.data.repository.AuthRepository
import com.kilas.ecolens.data.repository.AuthResult
import kotlinx.coroutines.launch

/** ViewModel for [LoginFragment]: Google sign-in, email sign-in and password reset. */
class LoginViewModel(private val authRepository: AuthRepository) : ViewModel() {

    private val _loginState = MutableLiveData<AuthResult?>()
    val loginState: LiveData<AuthResult?> = _loginState

    /** String resource to show once; call [clearMessage] after showing it. */
    private val _message = MutableLiveData<Int?>()
    val message: LiveData<Int?> = _message

    private val _isLoading = MutableLiveData<Boolean>(false)
    val isLoading: LiveData<Boolean> = _isLoading

    fun signInWithEmail(rawEmail: String, password: String) {
        val email = rawEmail.trim()
        when {
            !isValidEmail(email) -> _message.value = R.string.error_email_invalid
            password.isEmpty() -> _message.value = R.string.error_password_empty
            else -> authenticate { authRepository.signInWithEmail(email, password) }
        }
    }

    fun signInWithGoogle(idToken: String, name: String) =
        authenticate { authRepository.signInWithGoogle(idToken, name) }

    private fun authenticate(signIn: suspend () -> AuthResult) {
        if (_isLoading.value == true) return
        _isLoading.value = true
        viewModelScope.launch {
            val result = signIn()
            _isLoading.value = false
            _loginState.value = result
        }
    }

    fun sendPasswordReset(rawEmail: String) {
        val email = rawEmail.trim()
        if (!isValidEmail(email)) {
            _message.value = R.string.error_email_for_reset
            return
        }
        if (_isLoading.value == true) return
        _isLoading.value = true
        viewModelScope.launch {
            val error = authRepository.sendPasswordReset(email)
            _isLoading.value = false
            _message.value = error ?: R.string.password_reset_sent
        }
    }

    fun showMessage(messageResId: Int) {
        _message.value = messageResId
    }

    fun clearMessage() {
        _message.value = null
    }

    fun resetState() {
        _loginState.value = null
    }
}

internal fun isValidEmail(email: String): Boolean = Patterns.EMAIL_ADDRESS.matcher(email).matches()
