package io.github.raam989.wallpaperchanger

/**
 * Countdown that only runs while the device is in use. The clock is passed in
 * so the logic can be tested without waiting.
 */
class PausableTimer(private val clock: () -> Long) {
    private var remaining = 0L
    private var startedAt: Long? = null

    /** Restarts the countdown, keeping the running or paused state. */
    fun reset(duration: Long) {
        remaining = duration
        if (startedAt != null) startedAt = clock()
    }

    fun resume() {
        if (startedAt == null) startedAt = clock()
    }

    fun pause() {
        remaining = left()
        startedAt = null
    }

    fun left(): Long = (remaining - (startedAt?.let { clock() - it } ?: 0L)).coerceAtLeast(0L)
}
