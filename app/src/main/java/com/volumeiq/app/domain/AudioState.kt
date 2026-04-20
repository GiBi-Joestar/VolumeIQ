package com.volumeiq.app.domain

enum class AudioState(val minDb: Float, val maxDb: Float, val volumePercent: Float) {
    QUIET(0f, 45f, 0.3f),
    NORMAL(45f, 70f, 0.55f),
    LOUD(70f, 90f, 0.8f),
    MAX(90f, 200f, 0.95f);

    companion object {
        fun fromDb(db: Float, currentState: AudioState, hysteresis: Float = 3f): AudioState {
            // Apply hysteresis when moving down
            if (currentState == NORMAL && db < QUIET.maxDb - hysteresis) return QUIET
            if (currentState == LOUD && db < NORMAL.maxDb - hysteresis) return NORMAL
            if (currentState == MAX && db < LOUD.maxDb - hysteresis) return LOUD

            // Moving up
            return when {
                db < QUIET.maxDb -> QUIET
                db < NORMAL.maxDb -> NORMAL
                db < LOUD.maxDb -> LOUD
                else -> MAX
            }
        }
    }
}
