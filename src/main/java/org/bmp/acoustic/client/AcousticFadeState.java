package org.bmp.acoustic.client;

public final class AcousticFadeState {
    private final int startTick;
    private final int durationTicks;
    private final float startFactor;

    public AcousticFadeState(int startTick, int durationTicks) {
        this(startTick, durationTicks, 1.0F);
    }

    private AcousticFadeState(int startTick, int durationTicks, float startFactor) {
        this.startTick = startTick;
        this.durationTicks = durationTicks;
        this.startFactor = startFactor;
    }

    public boolean isCompleteAt(int currentTick) {
        return elapsedTicksAt(currentTick) >= durationTicks;
    }

    public float factorAt(int currentTick) {
        if (durationTicks <= 0) {
            return 0.0F;
        }
        float progress = elapsedTicksAt(currentTick) / (float) durationTicks;
        return startFactor * (1.0F - Math.min(progress, 1.0F));
    }

    public AcousticFadeState shortenedTo(int currentTick, int requestedDurationTicks) {
        int remainingTicks = Math.max(durationTicks - elapsedTicksAt(currentTick), 0);
        if (requestedDurationTicks >= remainingTicks) {
            return this;
        }
        return new AcousticFadeState(currentTick, requestedDurationTicks, factorAt(currentTick));
    }

    private int elapsedTicksAt(int currentTick) {
        return Math.max(currentTick - startTick, 0);
    }
}
