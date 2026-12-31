package com.kilas.ecolens.ml

import android.content.Context
import android.graphics.Bitmap
import com.kilas.ecolens.TFLiteClassifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Lives as long as the app, so the model is loaded once, on first use, off the main thread. */
class ImageClassifierHelper(context: Context) {

    private val classifier by lazy { TFLiteClassifier(context.applicationContext) }

    suspend fun classifyImage(bitmap: Bitmap): TFLiteClassifier.Result = withContext(Dispatchers.Default) {
        classifier.classify(bitmap)
    }
}
