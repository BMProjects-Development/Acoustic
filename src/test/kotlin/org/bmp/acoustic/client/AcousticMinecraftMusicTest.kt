package org.bmp.acoustic.client

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AcousticMinecraftMusicTest {
    @Test
    fun `minecraft music id is treated as background music`() {
        assertTrue(AcousticMinecraftMusic.isMinecraftMusicId("minecraft", "music.creative"))
    }

    @Test
    fun `music discs are not treated as background music by id`() {
        assertFalse(AcousticMinecraftMusic.isMinecraftMusicId("minecraft", "music_disc.cat"))
    }

    @Test
    fun `ordinary master sound is not treated as music`() {
        assertFalse(AcousticMinecraftMusic.isMinecraftMusicId("minecraft", "entity.experience_orb.pickup"))
    }

    @Test
    fun `modded music-like id is not treated as minecraft background music by id`() {
        assertFalse(AcousticMinecraftMusic.isMinecraftMusicId("example", "music.creative"))
    }
}
