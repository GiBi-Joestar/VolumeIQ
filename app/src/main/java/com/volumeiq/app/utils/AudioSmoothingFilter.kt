package com.volumeiq.app.utils

class AudioSmoothingFilter(private val windowSize: Int = 5) {
    private val buffer = mutableListOf<Float>()

    fun addAndGetAverage(value: Float): Float {
        buffer.add(value)
        if (buffer.size > windowSize) {
            buffer.removeAt(0)
        }
        return buffer.average().toFloat()
    }
    
    fun clear() {
        buffer.clear()
    }
}
