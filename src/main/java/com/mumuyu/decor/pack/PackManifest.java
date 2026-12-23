package com.mumuyu.decor.pack;

import com.google.gson.JsonObject;

/** mumuyu_decor.json —— 只描述包的身份。 */
public final class PackManifest {
    public final int spec;
    public final String id;
    public final String namespace;
    public final String name;
    public final String version;
    public final int loadOrder;
    public final String authors;

    public PackManifest(JsonObject o) {
        this.spec = JsonUtil.integer(o, "spec", 1);
        String id0 = JsonUtil.sanitizeId(JsonUtil.str(o, "id", "pack"));
        if (id0.isEmpty()) id0 = "pack";
        this.id = id0;
        String ns0 = JsonUtil.sanitizeId(JsonUtil.str(o, "namespace", this.id));
        if (ns0.isEmpty()) ns0 = this.id;
        this.namespace = ns0;
        this.name = JsonUtil.str(o, "name", this.id);
        this.version = JsonUtil.str(o, "version", "1.0.0");
        this.loadOrder = JsonUtil.integer(o, "load_order", 100);
        StringBuilder sb = new StringBuilder();
        if (o.has("authors") && o.get("authors").isJsonArray()) {
            for (var el : o.getAsJsonArray("authors")) {
                try {
                    String n = el.isJsonObject() ? JsonUtil.str(el.getAsJsonObject(), "name", "") : el.getAsString();
                    if (n != null && !n.isEmpty()) { if (sb.length() > 0) sb.append(", "); sb.append(n); }
                } catch (Throwable ignored) {}
            }
        }
        this.authors = sb.toString();
    }

    public static PackManifest defaults(String id) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        return new PackManifest(o);
    }
}
