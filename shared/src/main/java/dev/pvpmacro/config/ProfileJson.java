package dev.pvpmacro.config;

import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import dev.pvpmacro.engine.ControllerConfig;
import dev.pvpmacro.engine.ActionType;
import dev.pvpmacro.engine.MacroAction;
import dev.pvpmacro.engine.MacroProfile;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Closed, data-only exchange format. No expressions, commands, paths or polymorphic adapters. */
public final class ProfileJson {
    public static final int MAX_BYTES = 4 * 1024 * 1024;
    private static final Gson GSON = new GsonBuilder().setStrictness(Strictness.STRICT).setPrettyPrinting().create();
    private static final Set<String> PROFILE = Set.of("schema", "id", "name", "description", "key", "enabled",
            "holdToRun", "restoreOnFinish", "defaultPitchOffset", "defaultCameraMs", "defaultDelayMs",
            "startMs", "betweenMs", "afterUseMs", "jitterMs", "actions");
    private static final Set<String> ACTION = Set.of("type", "enabled", "note", "message", "slot", "pitch", "yaw",
            "durationMs", "delayAfterMs", "groupName", "description", "startDelayMs", "children");

    private ProfileJson() {}

    static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }

    // Check depth and duplicate keys before Gson can construct a tree or silently replace a field.
    private static void scan(JsonReader reader, int depth) throws IOException {
        require(depth < 9, "JSON is nested too deeply");
        switch (reader.peek()) {
            case BEGIN_OBJECT -> {
                Set<String> seen = new HashSet<>();
                reader.beginObject();
                while (reader.hasNext()) {
                    require(seen.add(reader.nextName()), "Duplicate field");
                    scan(reader, depth + 1);
                }
                reader.endObject();
            }
            case BEGIN_ARRAY -> {
                reader.beginArray();
                while (reader.hasNext()) scan(reader, depth + 1);
                reader.endArray();
            }
            case BOOLEAN, STRING, NUMBER -> reader.skipValue();
            default -> throw new IllegalArgumentException("Invalid value");
        }
    }

    static JsonObject object(String json) {
        require(json.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES, "File exceeds 4 MiB");
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            reader.setStrictness(Strictness.STRICT);
            scan(reader, 0);
            require(reader.peek() == JsonToken.END_DOCUMENT, "Extra data after profile");
        } catch (IOException ex) {
            throw new IllegalArgumentException("Invalid JSON", ex);
        }
        return GSON.fromJson(json, JsonObject.class);
    }

    private static void validateTypes(JsonObject obj, Set<String> allowed) {
        for (var field : obj.entrySet()) {
            String name = field.getKey();
            require(allowed.contains(name), "Unknown field: " + name);
            JsonElement value = field.getValue();
            if (name.equals("actions") || name.equals("children")) {
                require(value.isJsonArray(), "Expected a list of actions");
                for (JsonElement step : value.getAsJsonArray()) {
                    require(step.isJsonObject() && step.getAsJsonObject().has("type"), "Missing action type");
                    validateTypes(step.getAsJsonObject(), ACTION);
                }
                continue;
            }
            require(value.isJsonPrimitive(), "Invalid " + name);
            JsonPrimitive primitive = value.getAsJsonPrimitive();
            boolean ok = switch (name) {
                case "id", "name", "description", "groupName", "key", "type", "note", "message", "selected" -> primitive.isString();
                case "holdToRun", "enabled", "restoreOnFinish", "advanced", "notifications", "showHud" -> primitive.isBoolean();
                case "pitch", "yaw", "defaultPitchOffset" -> primitive.isNumber() && Float.isFinite(primitive.getAsFloat());
                default -> primitive.isNumber() && primitive.getAsString().matches("[0-9]{1,6}");
            };
            require(ok, "Invalid " + name);
        }
    }

    public static boolean clean(String value, int max) {
        return value != null && value.length() <= max && value.codePoints().noneMatch(c ->
                Character.isISOControl(c) || c == 167 || Character.getType(c) == Character.FORMAT || Character.getType(c) == Character.SURROGATE);
    }

    public static void validate(MacroProfile p) {
        require(p != null, "Missing profile");
        require(p.schema == 2 && p.id != null, "Invalid profile ID or format");
        try { require(UUID.fromString(p.id).toString().equals(p.id), "Invalid profile ID or format"); }
        catch (IllegalArgumentException error) { throw new IllegalArgumentException("Invalid profile ID or format", error); }
        require(clean(p.name, 60) && !p.name.isBlank(), "Enter a profile name");
        require(clean(p.description, 160), "Invalid description");
        require(p.key != null && (p.key.isEmpty() || p.key.matches("key\\.keyboard\\.[a-z0-9._-]{1,48}")), "Invalid keyboard key");
        require(p.actions != null, "Missing action list");
        require(Math.abs(p.defaultPitchOffset) <= 180, "Invalid camera amount");
        for (int value : new int[]{p.defaultCameraMs, p.defaultDelayMs, p.startMs, p.betweenMs, p.afterUseMs}) {
            require(value >= 0 && value <= 60000, "Time must be 0 to 60000 ms");
        }
        require(p.jitterMs >= 0 && p.jitterMs <= 1000, "Timing variation must be 0 to 1000 ms");
        for (var action : p.actions) validateAction(action, false);
    }

    private static void validateAction(MacroAction action, boolean nested) {
        require(action != null && action.type != null, "Unsupported action");
        require(action.slot >= 1 && action.slot <= 9, "Slot must be 1 to 9");
        require(Math.abs(action.pitch) <= 180 && Math.abs(action.yaw) <= 360, "Invalid camera turn");
        require(action.durationMs >= 0 && action.durationMs <= 60000
                        && action.delayAfterMs >= 0 && action.delayAfterMs <= 60000
                        && action.startDelayMs >= 0 && action.startDelayMs <= 60000,
                "Time must be 0 to 60000 ms");
        require(clean(action.note, 120) && clean(action.message, 120), "Invalid action text");

        if (action.type == ActionType.PARALLEL) {
            require(!nested, "Parallel groups cannot be nested");
            require(clean(action.groupName, 60) && !action.groupName.isBlank(), "Enter a parallel group name");
            require(action.description == null || clean(action.description, 160), "Invalid parallel group description");
            require(action.children != null, "Missing parallel group action list");
            for (MacroAction child : action.children) validateAction(child, true);
        } else {
            require(action.children == null || action.children.isEmpty(), "Only parallel groups can contain actions");
            require(action.startDelayMs == 0, "Only parallel groups can have a start delay");
            require(action.groupName == null || action.groupName.isEmpty(), "Only parallel groups can have a group name");
            require(action.description == null || action.description.isEmpty(), "Only parallel groups can have a group description");
        }
    }

    public static MacroProfile decode(String json) {
        JsonObject root = object(json);
        validateTypes(root, PROFILE);
        require(root.has("schema") && root.has("actions") && root.has("name"), "Expected a v2 macro profile");
        MacroProfile profile = GSON.fromJson(root, MacroProfile.class);
        validate(profile);
        return profile;
    }

    static ControllerConfig settings(String json) {
        JsonObject root = object(json);
        validateTypes(root, Set.of("schema", "selected", "enabled", "advanced", "notifications", "showHud"));
        require(root.has("schema") && root.get("schema").getAsInt() == 2, "Bad settings version");
        return GSON.fromJson(root, ControllerConfig.class);
    }

    static MacroProfile legacy(JsonObject profile) {
        MacroProfile p = new MacroProfile(profile.get("name").getAsString());
        if (profile.has("description")) p.description = profile.get("description").getAsString();
        for (JsonElement element : profile.getAsJsonArray("actions")) {
            MacroAction a = GSON.fromJson(element, MacroAction.class);
            require(a != null && a.type != null, "Invalid legacy action");
            // V1 serialized dummy slot=0 and duration=200 on unrelated actions.
            if (a.type != ActionType.SELECT_SLOT) a.slot = 1;
            if (a.type != ActionType.DELAY) a.durationMs = 0;
            p.actions.add(a);
        }
        return p;
    }

    public static String encode(MacroProfile profile) {
        validate(profile);
        return GSON.toJson(profile);
    }

    static String encode(ControllerConfig config) { return GSON.toJson(config); }
}