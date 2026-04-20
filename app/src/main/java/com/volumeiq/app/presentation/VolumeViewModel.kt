package com.volumeiq.app.presentation

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.volumeiq.app.service.AudioForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class VolumeViewModel(application: Application) : AndroidViewModel(application) {

    val isActive: StateFlow<Boolean> = AudioForegroundService.isActive
    val currentDb: StateFlow<Float> = AudioForegroundService.currentDb

    // These would typically be persisted in SharedPreferences
    private val _sensitivity = kotlinx.coroutines.flow.MutableStateFlow(50)
    val sensitivity = _sensitivity.asStateFlow()

    fun toggleService() {
        if (isActive.value) {
            AudioForegroundService.stopService(getApplication())
        } else {
            AudioForegroundService.startService(getApplication())
        }
    }

    fun setSensitivity(value: Int) {
        _sensitivity.value = value
        // TODO: Update service with new sensitivity
    }
}

private fun <T> kotlinx.coroutines.flow.MutableStateFlow<T>.asStateFlow(): StateFlow<T> = this
