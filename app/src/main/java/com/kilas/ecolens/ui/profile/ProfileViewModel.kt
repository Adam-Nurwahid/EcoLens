package com.kilas.ecolens.ui.profile

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kilas.ecolens.R
import com.kilas.ecolens.data.model.CategoryStat
import com.kilas.ecolens.data.model.ScanRecord
import com.kilas.ecolens.data.model.UserProfile
import com.kilas.ecolens.data.repository.AuthRepository
import com.kilas.ecolens.data.repository.ScanRepository
import kotlinx.coroutines.launch

/**
 * ViewModel for [ProfileFragment].
 * Fetches user profile, scan history, and category statistics from Firestore.
 */
class ProfileViewModel(
    private val authRepository: AuthRepository,
    private val scanRepository: ScanRepository
) : ViewModel() {

    private val _userProfile = MutableLiveData<UserProfile?>()
    val userProfile: LiveData<UserProfile?> = _userProfile

    private val _scanHistory = MutableLiveData<List<ScanRecord>>(emptyList())
    val scanHistory: LiveData<List<ScanRecord>> = _scanHistory

    private val _categoryStats = MutableLiveData<List<CategoryStat>>(emptyList())
    val categoryStats: LiveData<List<CategoryStat>> = _categoryStats

    private val _isLoading = MutableLiveData<Boolean>(false)
    val isLoading: LiveData<Boolean> = _isLoading

    /** Loads all profile-related data from Firestore in one coroutine. */
    fun loadProfileData() {
        val uid = authRepository.getUid() ?: return
        _isLoading.value = true
        viewModelScope.launch {
            // Fetch profile and scan history concurrently is possible but
            // sequential is simpler and sufficient for this screen
            authRepository.getUserProfile(uid)?.let { _userProfile.value = it }
            val history = scanRepository.getScanHistory(uid)
            _scanHistory.value = history
            _categoryStats.value = scanRepository.computeCategoryStats(history)
            _isLoading.value = false
        }
    }

    fun logout() {
        viewModelScope.launch { authRepository.logout() }
    }

    // ------------------------------------------------------------------
    // Delete account
    // ------------------------------------------------------------------

    private val _isDeleting = MutableLiveData<Boolean>(false)
    val isDeleting: LiveData<Boolean> = _isDeleting

    private val _accountDeleted = MutableLiveData<Boolean>(false)
    val accountDeleted: LiveData<Boolean> = _accountDeleted

    /** String resource to show once; call [clearMessage] after showing it. */
    private val _message = MutableLiveData<Int?>()
    val message: LiveData<Int?> = _message

    fun hasPassword(): Boolean = authRepository.hasPassword()

    fun deleteAccountWithPassword(password: String) {
        if (password.isEmpty()) {
            _message.value = R.string.error_password_empty
            return
        }
        deleteAccount { authRepository.deleteAccountWithPassword(password) }
    }

    fun deleteAccountWithGoogle(idToken: String) =
        deleteAccount { authRepository.deleteAccountWithGoogle(idToken) }

    private fun deleteAccount(delete: suspend () -> Int?) {
        if (_isDeleting.value == true) return
        _isDeleting.value = true
        viewModelScope.launch {
            val error = delete()
            if (error == null) scanRepository.clearLocalFeedback()
            _isDeleting.value = false
            if (error == null) _accountDeleted.value = true else _message.value = error
        }
    }

    fun showMessage(messageResId: Int) {
        _message.value = messageResId
    }

    fun clearMessage() {
        _message.value = null
    }
}
