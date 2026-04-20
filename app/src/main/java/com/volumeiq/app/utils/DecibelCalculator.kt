package com.volumeiq.app.utils

import kotlin.math.log10
import kotlin.math.sqrt

object DecibelCalculator {
    fun calculateDb(buffer: ShortArray, readSize: Int): Float {
        if (readSize <= 0) return 0f
        var sum = 0.0
        for (i in 0 until readSize) {
            sum += buffer[i].toDouble() * buffer[i].toDouble()
        }
        val rms = sqrt(sum / readSize)
        if (rms <= 0) return 0f
        
        // Using 32767.0 as reference for 16-bit PCM
        val db = 20 * log10(rms / 32767.0) + 90 // Adjusted offset for ambient sound
        return db.toFloat().coerceAtLeast(0f)
    }
}
