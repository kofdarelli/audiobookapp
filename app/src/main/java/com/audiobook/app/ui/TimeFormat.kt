package com.audiobook.app.ui

import java.util.Locale

fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

fun formatRemaining(positionMs: Long, durationMs: Long): String {
    val remaining = (durationMs - positionMs).coerceAtLeast(0)
    val totalMinutes = remaining / 60_000
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        durationMs <= 0 -> ""
        hours > 0 -> "${hours}h ${minutes}m left"
        totalMinutes > 0 -> "${minutes}m left"
        else -> "<1m left"
    }
}
