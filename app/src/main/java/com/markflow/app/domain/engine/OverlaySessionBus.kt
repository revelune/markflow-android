package com.markflow.app.domain.engine

import com.markflow.app.domain.model.AppearanceConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object OverlaySessionBus {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _isAnnotating = MutableStateFlow(false)
    val isAnnotating: StateFlow<Boolean> = _isAnnotating.asStateFlow()

    private val _appearance = MutableStateFlow(AppearanceConfig())
    val appearance: StateFlow<AppearanceConfig> = _appearance.asStateFlow()

    fun setRunning(running: Boolean) {
        _isRunning.value = running
        if (!running) {
            _isAnnotating.value = false
        }
    }

    fun setAnnotating(annotating: Boolean) {
        _isAnnotating.value = annotating
    }

    fun updateAppearance(config: AppearanceConfig) {
        _appearance.value = config
    }
}
