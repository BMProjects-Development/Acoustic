package org.bmp.acoustic.client;

public final class AcousticFadeState {
    private final int startTick;
    private final int durationTicks;

    public AcousticFadeState(int startTick, int durationTicks) {
        this.startTick = startTick;
        this.durationTicks = durationTicks;
    }

    public int startTick() {
        return startTick;
    }

    public int durationTicks() {
        return durationTicks;
    }
}
