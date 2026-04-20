package com.volumeiq.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class HeadphoneReceiver : BroadcastReceiver() {
    companion object {
        private val _isHeadsetConnected = MutableStateFlow(false)
        val isHeadsetConnected = _isHeadsetConnected.asStateFlow()
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_HEADSET_PLUG) {
            val state = intent.getIntExtra("state", -1)
            _isHeadsetConnected.value = (state == 1)
        }
    }
}
