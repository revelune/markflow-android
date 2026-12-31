package com.markflow.app.ui.home

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.markflow.app.data.ExportHelper
import com.markflow.app.data.ExportResult
import com.markflow.app.domain.engine.AnnotationController
import com.markflow.app.domain.handwriting.HandwritingAiStatus
import com.markflow.app.domain.handwriting.InferenceBackend
import com.markflow.app.domain.model.CanvasBackground
import com.markflow.app.ml.HandwritingAiCoordinator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class StudioViewModel : ViewModel() {

    val controller = AnnotationController()

    private val _backdropBitmap = MutableStateFlow<ImageBitmap?>(null)
    val backdropBitmap: StateFlow<ImageBitmap?> = _backdropBitmap.asStateFlow()

    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()

    private var aiCoordinator: HandwritingAiCoordinator? = null
    private val _aiStatus = MutableStateFlow(HandwritingAiStatus())
    val aiStatus: StateFlow<HandwritingAiStatus> = _aiStatus.asStateFlow()

    fun initAi(context: Context) {
        if (aiCoordinator != null) return
        val coordinator = HandwritingAiCoordinator(
            context = context.applicationContext,
            controller = controller,
            scope = viewModelScope
        )
        aiCoordinator = coordinator
        viewModelScope.launch {
            coordinator.status.collect { _aiStatus.value = it }
        }
    }

    fun switchInferenceBackend(backend: InferenceBackend) {
        controller.setInferenceBackend(backend)
        aiCoordinator?.switchInferenceBackend(backend)
    }

    fun startTraining(kaiBlendAlpha: Float) {
        aiCoordinator?.startTraining(kaiBlendAlpha)
    }

    fun stopTraining() {
        aiCoordinator?.stopTraining()
    }

    fun rollbackModel() {
        aiCoordinator?.rollbackModel()
    }

    fun markLastClusterGood() {
        aiCoordinator?.markLastClusterGood()
    }

    fun clearHandwritingSamples() {
        aiCoordinator?.clearSamples()
    }

    fun exportHandwritingSamplesIntent(): Intent? = aiCoordinator?.exportSamplesIntent()

    override fun onCleared() {
        aiCoordinator?.release()
        super.onCleared()
    }

    fun loadBackdropImage(context: Context, uri: Uri) {
        viewModelScope.launch {
            val decoded = ExportHelper.decodeSampledBitmap(context, uri)
            if (decoded != null) {
                _backdropBitmap.value = decoded
                controller.selectBackground(CanvasBackground.IMAGE_BACKDROP)
            }
        }
    }

    fun exportSnapshot(
        context: Context,
        canvasSize: Size,
        density: Float,
        onComplete: (ExportResult) -> Unit
    ) {
        if (_isExporting.value) return
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val result = ExportHelper.exportCanvasSnapshot(
                    context = context,
                    state = controller.state.value,
                    backdropBitmap = _backdropBitmap.value,
                    canvasSize = canvasSize,
                    density = density
                )
                onComplete(result)
            } finally {
                _isExporting.value = false
            }
        }
    }
}
