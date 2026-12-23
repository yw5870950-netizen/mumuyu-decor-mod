package com.mumuyu.decor.pack;

import com.google.gson.*;

import java.io.Reader;
import java.util.Locale;

public final class JsonUtil {
    public static final Gson GSON = new GsonBuilder().setLenient().disableHtmlEscaping().create();

    private JsonUtil() {}

    public static JsonObject obj(JsonElement e) { return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject(); }

    public static String str(JsonObject o, String k, String def) {
        if (o == null || !o.has(k) || o.get(k).isJsonNull()) return def;
        JsonElement e = o.get(k);
        return e.isJsonPrimitive() ? e.getAsString() : def;
    }

    public static int integer(JsonObject o, String k, int def) {
        if (o == null || !o.has(k) || o.get(k).isJsonNull()) return def;
        try { return o.get(k).getAsInt(); } catch (Exception e) { return def; }
    }

    public static double number(JsonObject o, String k, double def) {
        if (o == null || !o.has(k) || o.get(k).isJsonNull()) return def;
        try { return o.get(k).getAsDouble(); } catch (Exception e) { return def; }
    }

    public static boolean bool(JsonObject o, String k, boolean def) {
        if (o == null || !o.has(k) || o.get(k).isJsonNull()) return def;
        try { return o.get(k).getAsBoolean(); } catch (Exception e) { return def; }
    }

    public static String sanitizeId(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : raw.toLowerCase(Locale.ROOT).toCharArray()) {
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '.' || c == '-' || c == '/') sb.append(c);
            else sb.append('_');
        }
        String s = sb.toString().replaceAll("_+", "_");
        while (s.startsWith("_")) s = s.substring(1);
        while (s.endsWith("_")) s = s.substring(0, Math.max(0, s.length() - 1));
        return s;
    }
}
