package org.bmp.acoustic.client

data class AcousticMusicState(
    val instanceId: String,
    val blocksMinecraftMusic: Boolean,
    val priority: Int,
)

data class AcousticMusicDecision(
    val shouldPlay: Boolean,
    val fadeOutInstanceIds: Set<String>,
)

object AcousticMusicArbitration {
    fun shouldBlockMinecraftMusic(activeSounds: Iterable<AcousticMusicState>): Boolean =
        activeSounds.any { it.blocksMinecraftMusic }

    fun planIncoming(
        activeSounds: Iterable<AcousticMusicState>,
        exclusive: Boolean,
        priority: Int,
    ): AcousticMusicDecision = planCandidate(
        activeSounds = activeSounds,
        managedMusic = exclusive || priority > 0,
        priority = priority,
    )

    fun planUpdate(
        activeSounds: Iterable<AcousticMusicState>,
        updatedSound: AcousticMusicState,
    ): AcousticMusicDecision = planCandidate(
        activeSounds = activeSounds.filterNot { it.instanceId == updatedSound.instanceId },
        managedMusic = updatedSound.blocksMinecraftMusic,
        priority = updatedSound.priority,
    )

    private fun planCandidate(
        activeSounds: Iterable<AcousticMusicState>,
        managedMusic: Boolean,
        priority: Int,
    ): AcousticMusicDecision {
        val normalizedPriority = priority.coerceAtLeast(0)
        if (!managedMusic) return AcousticMusicDecision(shouldPlay = true, fadeOutInstanceIds = emptySet())

        if (activeSounds.any { it.blocksMinecraftMusic && it.normalizedPriority >= normalizedPriority }) {
            return AcousticMusicDecision(shouldPlay = false, fadeOutInstanceIds = emptySet())
        }

        val fadeOutIds = activeSounds
            .filter { it.blocksMinecraftMusic && it.normalizedPriority < normalizedPriority }
            .mapTo(linkedSetOf()) { it.instanceId }

        return AcousticMusicDecision(shouldPlay = true, fadeOutInstanceIds = fadeOutIds)
    }

    private val AcousticMusicState.normalizedPriority: Int
        get() = priority.coerceAtLeast(0)
}
