package dev.pvpmacro.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.pvpmacro.engine.ControllerConfig;
import dev.pvpmacro.engine.MacroProfile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/** Disk operations only on initial load and explicit editor commits, never per gameplay tick. */
public final class ConfigStore {
    private static final Logger LOGGER = LoggerFactory.getLogger("pvpmacro");
    private final Path home, profiles, settings, exchange;
    private final Map<Path, String> known = new HashMap<>();
    private final Set<String> pending = new HashSet<>();
    private final ControllerConfig config;
    private String warning = "", failure = "";

    public ConfigStore(Path configDirectory) {
        home = configDirectory.resolve("pvpmacro");
        profiles = home.resolve("profiles");
        settings = home.resolve("settings.json");
        exchange = home.resolve("exchange");
        config = loadSettings();
        try {
            directories();
            for (Path path : files(profiles)) {
                try {
                    String json = read(path);
                    MacroProfile p = ProfileJson.decode(json);
                    if (!path.equals(file(p))) throw new IOException("Profile ID does not match its filename");
                    config.profiles.add(p);
                    known.put(path, fingerprint(json));
                } catch (IOException | RuntimeException ex) {
                    warn("Unreadable profiles skipped. Originals kept in profiles/", ex);
                }
            }
            Path legacy = configDirectory.resolve("pvp-macro-controller.json");
            if (config.profiles.isEmpty() && !Files.exists(settings) && Files.isRegularFile(legacy)) migrate(legacy);
        } catch (IOException | RuntimeException ex) {
            warn("Could not load all profiles. Original files kept.", ex);
        }
        config.activeProfile();
        save();
    }

    public ControllerConfig config() { return config; }
    public String warning() { return warning; }
    public String failure() { return failure; }
    public void acknowledge() { warning = ""; }

    private void directories() throws IOException {
        for (Path dir : List.of(home, profiles, exchange)) {
            if (Files.isSymbolicLink(dir)) throw new IOException("Unsafe config directory");
            Files.createDirectories(dir);
        }
    }

    private ControllerConfig loadSettings() {
        try {
            directories();
            if (Files.exists(settings)) {
                String json = read(settings);
                ControllerConfig loaded = ProfileJson.settings(json);
                known.put(settings, fingerprint(json));
                return loaded;
            }
        } catch (RuntimeException | IOException ex) {
            warn("Invalid settings. Review your configuration.", ex);
            try {
                if (!Files.isSymbolicLink(home) && Files.isRegularFile(settings, LinkOption.NOFOLLOW_LINKS)) {
                    Files.move(settings, home.resolve("invalid-settings-" + UUID.randomUUID() + ".bak"));
                }
            } catch (IOException e) { LOGGER.warn("Preserving unreadable settings", e); }
        }
        return new ControllerConfig();
    }

    private void migrate(Path path) throws IOException {
        JsonObject legacy = ProfileJson.object(read(path));
        if (legacy.get("schema").getAsInt() != 1) throw new IOException("Unsupported old configuration");
        int index = 0;
        for (JsonElement value : legacy.getAsJsonArray("profiles")) {
            try {
                MacroProfile p = ProfileJson.legacy(value.getAsJsonObject());
                if (legacy.has("camera")) {
                    JsonObject camera = legacy.getAsJsonObject("camera");
                    p.restoreOnFinish = camera.get("restoreOnFinish").getAsBoolean();
                    p.defaultPitchOffset = camera.get("defaultPitchOffset").getAsFloat();
                }
                if (legacy.has("delays")) {
                    JsonObject delays = legacy.getAsJsonObject("delays");
                    p.defaultDelayMs = delays.get("defaultDelayMs").getAsInt();
                    p.jitterMs = delays.get("jitterMs").getAsInt();
                }
                if (legacy.has("activeProfile") && index == legacy.get("activeProfile").getAsInt()) {
                    p.key = oldStartKey(path.getParent().resolveSibling("options.txt"));
                    config.selected = p.id;
                }
                ProfileJson.validate(p);
                config.profiles.add(p);
                pending.add(p.id);
            } catch (RuntimeException ex) { warn("Skipped a damaged legacy profile. Original kept.", ex); }
            index++;
        }
        if (warning.isEmpty()) warning = "Profiles migrated. Check keys in Settings before use.";
    }

    private String oldStartKey(Path options) {
        if (Files.isRegularFile(options, LinkOption.NOFOLLOW_LINKS)) {
            try (var lines = Files.lines(options)) {
                return lines.filter(l -> l.startsWith("key_key.pvpmacro.start:"))
                        .map(l -> l.substring(l.indexOf(':') + 1)).map(k -> k.matches("key\\.keyboard\\.[a-z0-9._-]{1,48}") ? k : "")
                        .findFirst().orElse("key.keyboard.v");
            } catch (IOException e) { warn("Check the migrated activation key", e); }
        }
        return "key.keyboard.v";
    }

    private void warn(String text, Exception error) {
        warning = text;
        LOGGER.warn(text, error);
    }

    private static List<Path> files(Path dir) throws IOException {
        try (var all = Files.list(dir)) {
            return all.filter(p -> p.getFileName().toString().endsWith(".json"))
                    .filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)).sorted().toList();
        }
    }

    private Path file(MacroProfile profile) { return profiles.resolve(UUID.fromString(profile.id) + ".json"); }

    private static String read(Path path) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) > ProfileJson.MAX_BYTES) {
            throw new IOException("Expected a regular JSON file up to 4 MiB");
        }
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static String fingerprint(String content) {
        return fingerprint(content.getBytes(StandardCharsets.UTF_8));
    }

    private static String fingerprint(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private void checkOriginal(Path path) throws IOException {
        if (Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            String expected = known.get(path);
            if (expected == null || !fingerprint(read(path)).equals(expected)) {
                throw new IOException("File changed outside the editor. Export a copy first.");
            }
        }
    }

    private void write(Path path, String json) throws IOException {
        byte[] data = json.getBytes(StandardCharsets.UTF_8);
        if (data.length > ProfileJson.MAX_BYTES) throw new IOException("Profile exceeds 4 MiB");
        String current = fingerprint(data);
        if (current.equals(known.get(path)) && Files.exists(path)) return;
        checkOriginal(path);
        Path temp = Files.createTempFile(path.getParent(), ".save-", ".tmp");
        try {
            Files.write(temp, data);
            if (!known.containsKey(path)) Files.move(temp, path);
            else {
                try { Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
                catch (AtomicMoveNotSupportedException ex) { Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING); }
            }
            known.put(path, current);
        } finally { Files.deleteIfExists(temp); }
    }

    public boolean save() {
        pending.add(config.activeProfile().id);
        try {
            directories();
            for (var p : config.profiles) {
                if (!pending.contains(p.id)) continue;
                write(file(p), ProfileJson.encode(p));
                pending.remove(p.id);
            }
            write(settings, ProfileJson.encode(config));
            failure = "";
            return true;
        } catch (RuntimeException | IOException ex) {
            String message = "Not saved: " + ex.getMessage();
            if (!message.equals(failure)) LOGGER.error("Could not save PvP Macro Controller settings", ex);
            failure = message;
            return false;
        }
    }

    public void deleteActive() throws IOException {
        MacroProfile p = config.activeProfile();
        Path path = file(p);
        checkOriginal(path);
        if (Files.exists(path)) Files.move(path, home.resolve("deleted-" + UUID.randomUUID() + ".bak"));
        known.remove(path);
        pending.remove(p.id);
        config.profiles.remove(p);
        save();
    }

    public List<Path> imports() throws IOException { directories(); return files(exchange); }

    public MacroProfile readImport(Path path) throws IOException {
        directories();
        if (!exchange.equals(path.getParent()) || !path.getFileName().toString().endsWith(".json")) {
            throw new IOException("Use config/pvpmacro/exchange");
        }
        return ProfileJson.decode(read(path));
    }

    public String exportActive() throws IOException {
        directories();
        MacroProfile p = config.activeProfile();
        String filename = p.name.replaceAll("[^a-zA-Z0-9_-]", "_") + "-" + UUID.randomUUID().toString().substring(0, 8) + ".json";
        Files.writeString(exchange.resolve(filename), ProfileJson.encode(p), StandardOpenOption.CREATE_NEW);
        return filename;
    }
}