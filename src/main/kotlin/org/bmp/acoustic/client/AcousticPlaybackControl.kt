package org.bmp.acoustic.client

/** Client tick state. The streaming thread also checks paused when the channel opens. */
internal class AcousticPlaybackControl(private val startAtTick: Long?) {
    @Volatile
    var paused = false
        private set
    private var pauseDirty = false

    fun waiting(gameTime: Long?): Boolean =
        paused || (startAtTick != null && (gameTime == null || gameTime < startAtTick))

    fun setPaused(value: Boolean) {
        if (value != paused) {
            paused = value
            pauseDirty = true
        }
    }

    fun consumePauseChange(): Boolean {
        if (!pauseDirty) return false
        pauseDirty = false
        return true
    }
}
