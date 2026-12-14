package dev.pvpmacro.engine;

/** Incremental deltas leave intervening touch input intact and never write the other axis. */
public final class CameraController {
    private final MacroPlatform platform;
    private float originalPitch, originalYaw;
    private boolean movedPitch, movedYaw;
    private float appliedPitch, appliedYaw;

    CameraController(MacroPlatform platform) { this.platform = platform; }

    void capture() {
        movedPitch = movedYaw = false;
        appliedPitch = appliedYaw = 0;
        originalPitch = platform.pitch();
        originalYaw = platform.yaw();
    }

    void begin() { appliedPitch = appliedYaw = 0; }

    void advance(MacroAction turn, float progress) {
        advanceDeltas(turn.vertical() * progress, turn.horizontal() * progress);
    }

    /** Apply one coordinated camera update for orthogonal turns in a parallel group. */
    void advanceDeltas(float vertical, float horizontal) {
        if (vertical != appliedPitch) {
            movedPitch = true;
            platform.pitch(Math.clamp(platform.pitch() + (vertical - appliedPitch), -90f, 90f));
        }
        if (horizontal != appliedYaw) {
            movedYaw = true;
            platform.yaw(platform.yaw() + (horizontal - appliedYaw));
        }
        appliedPitch = vertical;
        appliedYaw = horizontal;
    }

    void restore() {
        if (movedPitch) platform.pitch(originalPitch);
        if (movedYaw) platform.yaw(originalYaw);
        movedPitch = movedYaw = false;
    }
}