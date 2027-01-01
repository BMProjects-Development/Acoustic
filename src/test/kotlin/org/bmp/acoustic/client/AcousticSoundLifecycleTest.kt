package org.bmp.acoustic.client

import com.mojang.serialization.Codec
import com.mojang.serialization.DataResult
import net.minecraft.nbt.NbtOps
import net.minecraft.resources.ResourceLocation
import net.neoforged.fml.loading.LoadingModList
import org.bmp.acoustic.AcousticEffects
import org.bmp.acoustic.PlayAcousticSoundPayload
import org.bmp.acoustic.UpdateAcousticSoundPayload
import org.bmp.acoustic.client.source.AcousticClientEmitters
import org.bmp.acoustic.client.source.AcousticEmitterState
import org.bmp.acoustic.client.source.AcousticEmitterTracker
import org.bmp.acoustic.source.AcousticEmitterType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AcousticSoundLifecycleTest {
    init {
        if (LoadingModList.get() == null) {
            LoadingModList.of(emptyList(), emptyList(), emptyList(), emptyList(), emptyMap())
        }
        net.minecraft.SharedConstants.tryDetectVersion()
        net.minecraft.server.Bootstrap.bootStrap()
    }

    private val id = ResourceLocation.fromNamespaceAndPath("test", "music")
    private val play = PlayAcousticSoundPayload("music", id, 1, 0f, -1f, 1f, 1f, 0f, 0f, false, 5, 0f)
    private val update = UpdateAcousticSoundPayload("music", null, null, null, null, null, null, null, null, null, null)
    private val left = AcousticEffects.NONE.balance(-1f)

    private fun open(sound: AcousticSoundInstance) = OpenALAcousticStream(
        requireNotNull(javaClass.getResourceAsStream("/assets/acoustic/sounds/test.ogg")), sound,
    )

    @Test
    fun `only explicit seek or rewind replaces a pending seek before attach`() {
        for ((packet, position) in listOf(
            update.copy(effects = left) to 12f,
            update.copy(effects = AcousticEffects.NONE) to 12f,
            update.copy(seekSeconds = 3f) to 3f,
            update.copy(seekSeconds = 0f) to 0f,
        )) {
            val sound = AcousticSoundInstance(play) { AcousticEmitterState.Relative }
            sound.applyUpdate(update.copy(seekSeconds = 12f, effects = left))
            sound.applyUpdate(packet)
            open(sound).use { expected ->
                expected.updateProcessing(packet.effects ?: left, position)
                open(sound).use { actual ->
                    assertTrue(sound.attachStream(actual))
                    val pcm = actual.read(4096)
                    assertTrue(pcm.hasRemaining())
                    assertEquals(expected.read(4096), pcm)
                }
                open(sound).use { next ->
                    assertTrue(sound.attachStream(next))
                    expected.updateProcessing(packet.effects ?: left, 0f)
                    assertEquals(expected.read(4096), next.read(4096))
                }
            }
            sound.dispose()
        }
    }

    @Test
    fun `empty segments at attach cannot displace playing music`() {
        // Round up to the test OGG's last granule without crossing another sample.
        val duration = 1355072.0 / 44100
        val eof = duration.toFloat().let { if (it < duration) Math.nextUp(it) else it }
        for ((start, end) in listOf(eof to -1f, 99999f to -1f, 1f to Math.nextUp(1f))) {
            val sound = AcousticSoundInstance(play) { AcousticEmitterState.Relative }
            sound.markStarted()
            open(sound).use { stream ->
                sound.applyUpdate(update.copy(startOffset = start, endOffset = end))
                assertFalse(sound.attachStream(stream))
                assertFalse(sound.isReadyForMusicArbitration)
                assertFalse(stream.read(4096).hasRemaining())
            }
            sound.dispose()
        }
    }

    // Seed the manager without launching the Minecraft sound engine or exposing its map in production.
    @Suppress("UNCHECKED_CAST")
    private fun withManager(block: (MutableMap<String, AcousticSoundInstance>) -> Unit) {
        val field = AcousticClientManager::class.java.getDeclaredField("activeSounds")
        field.isAccessible = true
        val sounds = field.get(AcousticClientManager) as MutableMap<String, AcousticSoundInstance>
        check(sounds.isEmpty())
        try {
            block(sounds)
        } finally {
            AcousticClientManager.handleSoundEngineReset()
        }
    }

    private fun started(payload: PlayAcousticSoundPayload): AcousticSoundInstance {
        val sound = AcousticSoundInstance(payload) { AcousticEmitterState.Relative }
        sound.markStarted()
        sound.attachStream(open(sound))
        return sound
    }

    @Test
    fun `stream ready callback ignores empty high priority music`() = withManager { sounds ->
        sounds["old"] = started(play.copy(instanceId = "old", priority = 1))
        val empty = started(play.copy(startOffset = 99999f))
        sounds[play.instanceId] = empty
        AcousticClientManager.handleStreamReady(empty)
        assertTrue(AcousticClientManager.isPlaying("old"))
        empty.tick()
        assertFalse(AcousticClientManager.isPlaying(play.instanceId))
    }

    @Test
    fun `group resume arbitrates all resumed tracks together`() = withManager { sounds ->
        val group = update.copy(instanceId = id.toString(), targetGroup = true)
        for (name in listOf("b", "a")) {
            sounds[name] = started(play.copy(instanceId = name, group = id))
        }
        AcousticClientManager.handleUpdateSound(group.copy(paused = true))
        assertTrue(AcousticClientManager.isPaused("a") && AcousticClientManager.isPaused("b"))
        sounds["old"] = started(play.copy(instanceId = "old", priority = 1))
        AcousticClientManager.handleUpdateSound(group.copy(paused = false))
        assertEquals(setOf("a"), sounds.keys)
        assertTrue(AcousticClientManager.isPlaying("a"))
    }

    @Test
    fun `valid attach settings recover an initially empty segment`() {
        val sound = AcousticSoundInstance(play.copy(startOffset = 99999f)) { AcousticEmitterState.Relative }
        sound.markStarted()
        open(sound).use { stream ->
            sound.applyUpdate(update.copy(startOffset = 1f))
            assertTrue(sound.attachStream(stream))
            assertTrue(sound.isReadyForMusicArbitration)
            assertTrue(stream.read(4096).hasRemaining())
        }
        sound.dispose()
    }

    @Test
    fun `decode errors and plugin exceptions preserve the previous tracker`() {
        val codecs = listOf(
            Codec.STRING.comapFlatMap<String>({ DataResult.error({ "invalid" }, it) }, { it }),
            Codec.STRING.xmap<String>({ error("parse") }, { it }),
            Codec.STRING,
        )
        for ((index, codec) in codecs.withIndex()) {
            val type = AcousticEmitterType(ResourceLocation.fromNamespaceAndPath("test", "broken_$index"), codec)
            var factoryCalled = false
            AcousticClientEmitters.registerIndependent(type) {
                factoryCalled = true
                error("factory")
            }
            var closed = false
            val sound = AcousticSoundInstance(play, object : AcousticEmitterTracker {
                override fun sample() = AcousticEmitterState.Relative
                override fun close() { closed = true }
            })
            sound.applyUpdate(update.copy(emitter = type.emitter("value").serialize(NbtOps.INSTANCE)))
            assertEquals(index == 2, factoryCalled)
            assertFalse(closed)
            assertEquals(AcousticSoundStartState.READY, sound.resolveStartState())
            sound.dispose()
            assertTrue(closed)
        }
    }
}
