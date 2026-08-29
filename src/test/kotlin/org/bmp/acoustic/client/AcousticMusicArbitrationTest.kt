package org.bmp.acoustic.client

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AcousticMusicArbitrationTest {
    @Test
    fun `unmanaged sounds do not block minecraft music`() {
        val active = listOf(
            AcousticMusicState(
                instanceId = "sfx",
                blocksMinecraftMusic = false,
                priority = 0,
            ),
        )

        val decision = AcousticMusicArbitration.planIncoming(
            activeSounds = active,
            exclusive = false,
            priority = 0,
        )

        assertFalse(AcousticMusicArbitration.shouldBlockMinecraftMusic(active))
        assertTrue(decision.shouldPlay)
        assertEquals(emptySet(), decision.fadeOutInstanceIds)
    }

    @Test
    fun `exclusive sound blocks minecraft music and same priority music`() {
        val active = listOf(
            AcousticMusicState(
                instanceId = "current",
                blocksMinecraftMusic = true,
                priority = 0,
            ),
        )

        val decision = AcousticMusicArbitration.planIncoming(
            activeSounds = active,
            exclusive = true,
            priority = 0,
        )

        assertTrue(AcousticMusicArbitration.shouldBlockMinecraftMusic(active))
        assertFalse(decision.shouldPlay)
        assertEquals(emptySet(), decision.fadeOutInstanceIds)
    }

    @Test
    fun `unmanaged incoming sound can mix with managed music`() {
        val active = listOf(
            AcousticMusicState(
                instanceId = "current",
                blocksMinecraftMusic = true,
                priority = 3,
            ),
        )

        val decision = AcousticMusicArbitration.planIncoming(
            activeSounds = active,
            exclusive = false,
            priority = 0,
        )

        assertTrue(decision.shouldPlay)
        assertEquals(emptySet(), decision.fadeOutInstanceIds)
    }

    @Test
    fun `higher priority fades lower priority music`() {
        val active = listOf(
            AcousticMusicState(
                instanceId = "low",
                blocksMinecraftMusic = true,
                priority = 1,
            ),
            AcousticMusicState(
                instanceId = "ambient",
                blocksMinecraftMusic = false,
                priority = 0,
            ),
        )

        val decision = AcousticMusicArbitration.planIncoming(
            activeSounds = active,
            exclusive = false,
            priority = 5,
        )

        assertTrue(decision.shouldPlay)
        assertEquals(setOf("low"), decision.fadeOutInstanceIds)
    }

    @Test
    fun `same or lower priority music is rejected`() {
        val active = listOf(
            AcousticMusicState(
                instanceId = "boss",
                blocksMinecraftMusic = true,
                priority = 5,
            ),
        )

        val samePriority = AcousticMusicArbitration.planIncoming(
            activeSounds = active,
            exclusive = false,
            priority = 5,
        )
        val lowerPriority = AcousticMusicArbitration.planIncoming(
            activeSounds = active,
            exclusive = true,
            priority = 0,
        )

        assertFalse(samePriority.shouldPlay)
        assertFalse(lowerPriority.shouldPlay)
    }

    @Test
    fun `runtime promotion displaces lower priority sound without comparing itself`() {
        val updated = AcousticMusicState("updated", blocksMinecraftMusic = true, priority = 5)
        val decision = AcousticMusicArbitration.planUpdate(
            activeSounds = listOf(
                updated,
                AcousticMusicState("low", blocksMinecraftMusic = true, priority = 1),
            ),
            updatedSound = updated,
        )

        assertTrue(decision.shouldPlay)
        assertEquals(setOf("low"), decision.fadeOutInstanceIds)
    }

    @Test
    fun `runtime demotion loses to an equal or higher priority sound`() {
        val updated = AcousticMusicState("updated", blocksMinecraftMusic = true, priority = 1)
        val decision = AcousticMusicArbitration.planUpdate(
            activeSounds = listOf(
                updated,
                AcousticMusicState("current", blocksMinecraftMusic = true, priority = 1),
            ),
            updatedSound = updated,
        )

        assertFalse(decision.shouldPlay)
        assertEquals(emptySet(), decision.fadeOutInstanceIds)
    }

    @Test
    fun `disabling runtime music management keeps the sound playing`() {
        val updated = AcousticMusicState("updated", blocksMinecraftMusic = false, priority = 0)
        val decision = AcousticMusicArbitration.planUpdate(
            activeSounds = listOf(
                updated,
                AcousticMusicState("current", blocksMinecraftMusic = true, priority = 10),
            ),
            updatedSound = updated,
        )

        assertTrue(decision.shouldPlay)
        assertEquals(emptySet(), decision.fadeOutInstanceIds)
    }
}
