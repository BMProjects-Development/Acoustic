package org.bmp.acoustic.client.source;

/**
 * Runtime source owned by one sound instance.
 *
 * <p>{@link #sample()} runs on the client thread: immediately when a source is
 * attached, once per game tick while the sound is waiting, and once per
 * rendered listener update after playback starts. Replacements may trigger an
 * additional immediate sample. Implementations must be non-blocking and
 * idempotent; state must not depend on an exact number of calls.</p>
 */
@FunctionalInterface
public interface AcousticEmitterTracker extends AutoCloseable {
    AcousticEmitterState sample();

    @Override
    default void close() {}
}
