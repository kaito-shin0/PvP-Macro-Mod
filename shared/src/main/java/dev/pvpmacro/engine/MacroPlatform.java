package dev.pvpmacro.engine;

/** Operations are confined to the client thread. Identity, not just the dimension, matters on reconnect. */
public interface MacroPlatform {
    Object world();
    Object player();
    boolean ready();
    float pitch();
    float yaw();
    void pitch(float value);
    void yaw(float value);
    int slot();
    void select(int slot);
    void click(boolean use, boolean hold);
    void release(boolean use);
    void notifyPlayer(String message);
}