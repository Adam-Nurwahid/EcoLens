package com.kilas.ecolens.ui.scan

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kilas.ecolens.R
import com.kilas.ecolens.TFLiteClassifier
import com.kilas.ecolens.data.model.WasteCategory
import com.kilas.ecolens.data.repository.AuthRepository
import com.kilas.ecolens.data.repository.ScanRepository
import com.kilas.ecolens.ml.ImageClassifierHelper
import com.kilas.ecolens.util.ImageLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

data class ScanResultUiState(
    val bitmap: Bitmap,
    val result: TFLiteClassifier.Result,
    val wasteCategory: WasteCategory
)

/**
 * ViewModel for [ScanFragment].
 * Saves scan results to Firestore via [ScanRepository] using Firebase UID.
 */
class ScanViewModel(
    private val authRepository: AuthRepository,
    private val scanRepository: ScanRepository,
    private val imageClassifierHelper: ImageClassifierHelper,
    private val imageLoader: ImageLoader
) : ViewModel() {

    private val _scanResultState = MutableLiveData<ScanResultUiState?>()
    val scanResultState: LiveData<ScanResultUiState?> = _scanResultState

    private val _isClassifying = MutableLiveData<Boolean>(false)
    val isClassifying: LiveData<Boolean> = _isClassifying

    /** The photo shown in the preview box, or null for the placeholder. */
    private val _preview = MutableLiveData<Bitmap?>()
    val preview: LiveData<Bitmap?> = _preview

    /** String resource of an error to show once; call [clearError] after showing it. */
    private val _errorMessage = MutableLiveData<Int?>()
    val errorMessage: LiveData<Int?> = _errorMessage

    fun processImage(uri: Uri) {
        if (_isClassifying.value == true) return
        _isClassifying.value = true
        _errorMessage.value = null

        viewModelScope.launch {
            try {
                val bitmap = imageLoader.load(uri)
                _preview.value = bitmap
                val result = imageClassifierHelper.classifyImage(bitmap)
                _scanResultState.value = ScanResultUiState(
                    bitmap = bitmap,
                    result = result,
                    wasteCategory = WasteCategory.fromLabel(result.label)
                )
                saveScan(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Could not process image", e)
                _errorMessage.value = R.string.error_process_image
            } finally {
                _isClassifying.value = false
            }
        }
    }

    /**
     * Runs separately from classification: while offline Firestore only completes the write
     * once the connection is back, and the result must not wait for that.
     */
    private fun saveScan(result: TFLiteClassifier.Result) {
        val uid = authRepository.getUid() ?: return
        viewModelScope.launch {
            try {
                scanRepository.saveScan(
                    uid = uid,
                    categoryLabel = result.label,
                    confidence = result.confidence
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Could not save scan", e)
            }
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun clearPreview() {
        _preview.value = null
    }

    fun resetResult() {
        _scanResultState.value = null
    }

    /**
     * Persists a user-submitted incorrect-prediction report via [ScanRepository].
     * Writes to both Room (local) and Firestore (cloud) in a background coroutine.
     * The caller shows a Toast/Snackbar for user feedback directly.
     */
    fun saveFeedback(
        predictedCategory: String,
        correctCategory: String?,
        note: String?,
        imageUri: String?
    ) {
        viewModelScope.launch {
            try {
                val uid = authRepository.getUid() ?: return@launch
                scanRepository.saveFeedback(
                    uid = uid,
                    predictedCategory = predictedCategory,
                    correctCategory = correctCategory,
                    note = note,
                    imageUri = imageUri
                )
            } catch (e: Exception) {
                // Silently ignore; feedback is best-effort
            }
        }
    }

    private companion object {
        const val TAG = "ScanViewModel"
    }
}
