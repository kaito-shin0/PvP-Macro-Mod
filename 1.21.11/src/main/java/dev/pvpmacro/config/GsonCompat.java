package dev.pvpmacro.config;

import com.google.gson.GsonBuilder;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;

/** Apply Gson's RFC-strict mode through the Minecraft 1.21.11 Gson API. */
final class GsonCompat {
    private GsonCompat() {
    }

    static GsonBuilder builder() {
        return new GsonBuilder().setStrictness(Strictness.STRICT);
    }

    static void strict(JsonReader reader) {
        reader.setStrictness(Strictness.STRICT);
    }
}
