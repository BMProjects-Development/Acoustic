package org.bmp.acoustic;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class AcousticJavaApiTest {
    private static final ResourceLocation TEST_SOUND = ResourceLocation.fromNamespaceAndPath("acoustic", "test");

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
            .execute();
    }

    @Test
    void stopBuilderCanBeConfiguredFromJava() {
        AcousticApi.stop("java-api", List.of())
            .fadeOut(0.5F)
            .execute();
    }
}
