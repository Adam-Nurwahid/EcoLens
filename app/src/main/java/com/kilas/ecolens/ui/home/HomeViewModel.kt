package com.kilas.ecolens.ui.home

import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kilas.ecolens.data.model.UserProfile
import com.kilas.ecolens.data.repository.AuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** ViewModel for [HomeFragment]. Loads the user profile from Firestore. */
class HomeViewModel(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _userProfile = MutableLiveData<UserProfile?>()
    val userProfile: LiveData<UserProfile?> = _userProfile

    fun loadData() {
        viewModelScope.launch { loadProfile() }
        viewModelScope.launch {
            try {
                if (authRepository.migrateLegacyAccount()) loadProfile()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("HomeViewModel", "Could not move old progress; will retry", e)
            }
        }
    }

    private suspend fun loadProfile() {
        val uid = authRepository.getUid() ?: return
        // Keep showing the previous data if the refresh fails
        authRepository.getUserProfile(uid)?.let { _userProfile.value = it }
    }
}
