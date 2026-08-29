package org.bmp.acoustic;

import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.bmp.acoustic.client.source.AcousticClientEmitters;
import org.bmp.acoustic.client.source.AcousticEmitterState;
import org.bmp.acoustic.source.AcousticAttachments;
import org.bmp.acoustic.source.AcousticEmitterType;
import org.bmp.acoustic.source.AcousticEmitters;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class AcousticJavaApiTest {
    private static final ResourceLocation TEST_SOUND = ResourceLocation.fromNamespaceAndPath("acoustic", "test");
    private static final ResourceLocation TEST_ATTACHMENT =
        ResourceLocation.fromNamespaceAndPath("acoustic", "test/model/bone");

    @Test
    void exposesSoundManagerWithoutKotlinCompanion() {
        assertNotNull(Acoustic.getSoundManager());
        assertNotNull(AcousticApi.soundManager());
    }

    @Test
    void playBuilderCanBeConfiguredFromJava() {
        String id = AcousticApi.play(TEST_SOUND, List.of())
            .loop()
            .loop(2)
            .once()
            .start(1.0F)
            .end(3.0F)
            .volume(1.2F)
            .pitch(0.9F)
            .fadeIn(0.25F)
            .fadeIn(0.25F, false)
            .fadeOut(0.5F)
            .fadeOut(0.5F, false)
            .exclusive()
            .exclusive(false)
            .priority(2)
            .priorityFadeOut(1.0F)
            .listener()
            .at(new Vec3(1.0, 2.0, 3.0))
            .at(2.0, 3.0, 4.0)
            .attachTo(TEST_ATTACHMENT)
            .attachTo(AcousticAttachments.named(TEST_ATTACHMENT))
            .source(AcousticEmitters.custom(
                new AcousticEmitterType<>(TEST_ATTACHMENT, Codec.STRING),
                "custom-model"
            ))
            .range(48.0F)
            .sourceTimeout(5.0F)
            .withId("java-api")
            .condition(player -> true)
            .execute();

        assertEquals("java-api", id);
    }

    @Test
    void updateBuilderCanBeConfiguredFromJava() {
        AcousticApi.update("java-api", List.of())
            .volume(0.8F)
            .volume(0.7F, 0.5F)
            .pitch(1.1F)
            .pitch(1.2F, 0.25F)
            .fadeIn(0.25F)
            .fadeIn(0.25F, false)
            .fadeOut(0.5F)
            .fadeOut(0.5F, false)
            .exclusive()
            .exclusive(false)
            .listener()
            .at(new Vec3(1.0, 2.0, 3.0))
            .at(2.0, 3.0, 4.0)
            .attachTo(TEST_ATTACHMENT)
            .attachTo(AcousticAttachments.named(TEST_ATTACHMENT))
            .range(64.0F)
            .execute();
    }

    @Test
    void stopBuilderCanBeConfiguredFromJava() {
        AcousticApi.stop("java-api", List.of())
            .fadeOut(0.5F)
            .execute();
    }

    @Test
    void customClientEmitterTrackerCanUseJavaLambda() {
        AcousticEmitterType<String> type = new AcousticEmitterType<>(
            ResourceLocation.fromNamespaceAndPath("acoustic", "java-client-emitter"),
            Codec.STRING
        );

        AcousticClientEmitters.register(
            type,
            (data, context) -> () -> AcousticEmitterState.Pending.INSTANCE
        );
    }
}
