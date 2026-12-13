package dev.pvpmacro.engine;

/** An isolated test run. No references to Minecraft, the network, or actual key state. */
public final class Preview implements MacroPlatform {
    public final MacroEngine engine;
    private float pitch, yaw;
    private int slot = 1;
    public boolean using, attacking;
    public int uses, attacks;
    public String notice = "";

    public Preview(ControllerConfig config) { engine = new MacroEngine(this, config); }
    public Object player() { return this; }
    public Object world() { return this; }
    public boolean ready() { return true; }
    public int slot() { return slot; }
    public void select(int slot) { this.slot = slot; }
    public float pitch() { return pitch; }
    public float yaw() { return yaw; }
    public void pitch(float value) { pitch = value; }
    public void yaw(float value) { yaw = value; }
    public void click(boolean use, boolean hold) {
        if (use) { uses++; using |= hold; }
        else { attacks++; attacking |= hold; }
    }
    public void release(boolean use) { if (use) using = false; else attacking = false; }
    public void notifyPlayer(String message) { notice = message; }
}