package dev.pvpmacro.engine;

public enum ActionType {
    SELECT_SLOT(Group.HOTBAR, "Select hotbar slot", "Choose a slot from 1 to 9."),
    NEXT_SLOT(Group.HOTBAR, "Next hotbar slot", "After slot 9, go back to slot 1."),
    PREVIOUS_SLOT(Group.HOTBAR, "Previous hotbar slot", "Before slot 1, go to slot 9."),
    ATTACK(Group.MOUSE, "Left-click / Attack", "Send one normal attack click at your crosshair."),
    USE_ITEM(Group.MOUSE, "Right-click / Use", "Use the selected item or interact once."),
    HOLD_ATTACK(Group.MOUSE, "Hold attack", "Hold like a mouse button, not an auto-clicker. Use Hold, not Toggle, in Controls."),
    RELEASE_ATTACK(Group.MOUSE, "Release attack", "Let go of attack if this macro is holding it."),
    HOLD_USE(Group.MOUSE, "Hold use", "Keep using an item. Use Hold, not Toggle, in Controls."),
    RELEASE_USE(Group.MOUSE, "Release use", "Let go of use if this macro is holding it."),
    MOVE_UP(Group.CAMERA, "Move camera up", "Look up from your current view without turning sideways."),
    MOVE_DOWN(Group.CAMERA, "Move camera down", "Look down from your current view without turning sideways."),
    MOVE_LEFT(Group.CAMERA, "Move camera left", "Turn left without changing how far up or down you look."),
    MOVE_RIGHT(Group.CAMERA, "Move camera right", "Turn right without changing how far up or down you look."),
    ROTATE_PITCH(Group.CAMERA, "Custom camera turn", "Turn from where you are looking. Positive values go down and right."),
    RESTORE_CAMERA(Group.CAMERA, "Restore camera", "Return only the directions this macro moved to their starting values."),
    DELAY(Group.TIMING, "Wait", "Wait before continuing. 1000 milliseconds is one second."),
    FINISH(Group.UTILITY, "Stop macro", "End here and release any held controls. Later steps will not run."),
    NOTIFY(Group.UTILITY, "Show notification", "Show a private reminder. It is never sent to chat or the server."),
    PARALLEL(Group.UTILITY, "Parallel Action Group", "Run compatible actions together during the same client tick.");

    public enum Group {
        HOTBAR("Hotbar"), MOUSE("Mouse"), CAMERA("Camera"), TIMING("Timing"), UTILITY("Utility");
        public final String title;
        Group(String title) { this.title = title; }
    }

    public final Group group;
    public final String title;
    public final String help;

    ActionType(Group group, String title, String help) {
        this.group = group;
        this.title = title;
        this.help = help;
    }

    public boolean hold() { return this == HOLD_ATTACK || this == HOLD_USE; }
    public boolean turn() { return group == Group.CAMERA && this != RESTORE_CAMERA; }
    public boolean timed() { return hold() || turn() || this == DELAY; }
}