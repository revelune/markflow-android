package com.markflow.app.domain.handwriting.infer

import com.markflow.app.domain.handwriting.CharCluster
import com.markflow.app.domain.handwriting.InferenceBackend
import com.markflow.app.domain.handwriting.RecognitionCandidate

interface StrokeRecognizer {
    val isAvailable: Boolean
    val activeBackend: InferenceBackend

    suspend fun setPreferredBackend(backend: InferenceBackend)

    suspend fun recognize(
        cluster: CharCluster,
        topK: Int = 5
    ): List<RecognitionCandidate>

    fun close() {}
}

object NoOpStrokeRecognizer : StrokeRecognizer {
    override val isAvailable: Boolean = false
    override val activeBackend: InferenceBackend = InferenceBackend.CPU_XNNPACK

    override suspend fun setPreferredBackend(backend: InferenceBackend) = Unit

    override suspend fun recognize(
        cluster: CharCluster,
        topK: Int
    ): List<RecognitionCandidate> = emptyList()
}
