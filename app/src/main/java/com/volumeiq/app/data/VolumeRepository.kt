package com.volumeiq.app.data

import android.content.Context
import android.media.AudioManager

class VolumeRepository(private val context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun getCurrentVolume(): Int {
        return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
    }

    fun getMaxVolume(): Int {
        return audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    }

    fun setVolume(volume: Int) {
        val max = getMaxVolume()
        val clampedVolume = volume.coerceIn(0, max)
        audioManager.setStreamVolume(
            AudioManager.STREAM_MUSIC,
            clampedVolume,
            0 // No flags, we want it silent and smooth
        )
    }
}
