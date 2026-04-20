package com.volumeiq.app.domain

enum class AudioMode(
    val displayName: String,
    val stabilityMs: Long,
    val hysteresis: Float,
    val smoothingAlpha: Float
) {
    LIBRARY("Library Mode", 3000L, 5f, 0.05f),
    COLLEGE("College Mode", 1500L, 3f, 0.15f),
    OUTDOOR("Outdoor Mode", 800L, 2f, 0.3f),
    HEADPHONES("Headphones Mode", 1000L, 2f, 0.2f),
    GAMING("Gaming Mode", 5000L, 10f, 0.02f),
    AUTO("Auto Mode", 1500L, 3f, 0.15f)
}
