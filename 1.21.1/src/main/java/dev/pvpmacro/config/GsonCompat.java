package dev.pvpmacro.config;

import com.google.gson.GsonBuilder;
import com.google.gson.stream.JsonReader;

/** Gson bundled with Minecraft 1.21.1 predates the Strictness API. */
final class GsonCompat {
    private GsonCompat() {
    }

    static GsonBuilder builder() {
        return new GsonBuilder();
    }

    static void strict(JsonReader reader) {
        reader.setLenient(false);
    }
}
