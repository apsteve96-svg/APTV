package com.aptv.app.player

data class PlayerStatus(
    val state: String = "IDLE",
    val isPlaying: Boolean = false,
    val position: Long = 0L,
    val duration: Long = 0L,
    val bufferedPosition: Long = 0L,
    val error: String? = null
)
