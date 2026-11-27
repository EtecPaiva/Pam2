package com.tomboseguro.app

data class FallEvent(
    val id: Long,
    val timestampMs: Long,
    val type: String,
    val peakG: Double,
    val freeFallMs: Long
)
