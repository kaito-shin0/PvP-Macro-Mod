package dev.pvpmacro.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class ControllerConfig {
    public int schema = 2;
    public String selected = "";
    public boolean advanced;
    public boolean notifications = true;
    public boolean enabled = true;
    public boolean showHud = true;
    public transient final List<MacroProfile> profiles = new ArrayList<>();

    public MacroProfile activeProfile() {
        for (MacroProfile p : profiles) if (p.id.equals(selected)) return p;
        if (profiles.isEmpty()) profiles.add(new MacroProfile());
        selected = profiles.getFirst().id;
        return profiles.getFirst();
    }

    public MacroProfile owner(String key, MacroProfile except) {
        if (!key.isEmpty()) {
            for (MacroProfile p : profiles) if (p != except && p.key.equals(key)) return p;
        }
        return null;
    }

    public String unique(String name) {
        String base = name.strip();
        if (base.isEmpty()) base = "New Macro";
        if (base.length() > 60) base = base.substring(0, 60);
        String candidate = base;
        for (int index = 2; containsName(candidate); index++) {
            String suffix = " " + index;
            candidate = base.substring(0, Math.min(base.length(), 60 - suffix.length())) + suffix;
        }
        return candidate;
    }

    private boolean containsName(String name) {
        return profiles.stream().anyMatch(p -> p.name.equalsIgnoreCase(name));
    }

    public MacroProfile add(MacroProfile p) {
        p.name = unique(p.name);
        p.id = UUID.randomUUID().toString();
        if (owner(p.key, null) != null) p.key = "";
        profiles.add(p);
        selected = p.id;
        return p;
    }

    public MacroProfile duplicate(MacroProfile original) {
        MacroProfile copy = original.copy();
        copy.key = "";
        copy.name = copy.name.substring(0, Math.min(55, copy.name.length())) + " copy";
        return add(copy);
    }

    public MacroProfile resetActive() {
        MacroProfile old = activeProfile();
        MacroProfile empty = new MacroProfile(old.name);
        empty.id = old.id;
        profiles.set(profiles.indexOf(old), empty);
        return empty;
    }
}