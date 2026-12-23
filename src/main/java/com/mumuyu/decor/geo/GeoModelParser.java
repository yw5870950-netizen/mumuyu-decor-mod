package com.mumuyu.decor.geo;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mumuyu.decor.pack.JsonUtil;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** 解析 bedrock 几何 .geo.json（Blockbench「基岩版实体/方块」导出）。 */
public final class GeoModelParser {
    private GeoModelParser() {}

    public static GeoModel parse(Path file) throws Exception {
        JsonObject root = JsonUtil.GSON.fromJson(Files.readString(file), JsonObject.class);
        JsonArray geoms = root.has("minecraft:geometry") ? root.getAsJsonArray("minecraft:geometry") : new JsonArray();
        if (geoms.size() == 0) throw new IllegalArgumentException("空的 bedrock 几何");
        JsonObject g = geoms.get(0).getAsJsonObject();

        GeoModel m = new GeoModel();
        JsonObject desc = g.has("description") ? g.getAsJsonObject("description") : new JsonObject();
        m.identifier = JsonUtil.str(desc, "identifier", "geometry.decor");
        m.texW = desc.has("texture_width") ? desc.get("texture_width").getAsInt() : 64;
        m.texH = desc.has("texture_height") ? desc.get("texture_height").getAsInt() : 64;
        if (g.has("bones")) for (JsonElement e : g.getAsJsonArray("bones")) m.bones.add(parseBone(e.getAsJsonObject()));
        return m;
    }

    private static GeoModel.Bone parseBone(JsonObject o) {
        GeoModel.Bone b = new GeoModel.Bone();
        b.name = JsonUtil.str(o, "name", "");
        b.parent = JsonUtil.str(o, "parent", "");
        if (o.has("pivot") && o.get("pivot").isJsonArray()) b.pivot = arr(o.getAsJsonArray("pivot"), 3);
        if (o.has("rotation") && o.get("rotation").isJsonArray()) b.rotation = arr(o.getAsJsonArray("rotation"), 3);
        if (o.has("cubes") && o.get("cubes").isJsonArray()) for (JsonElement e : o.getAsJsonArray("cubes")) b.cubes.add(parseCube(e.getAsJsonObject()));
        if (o.has("children") && o.get("children").isJsonArray()) for (JsonElement e : o.getAsJsonArray("children")) b.children.add(parseBone(e.getAsJsonObject()));
        return b;
    }

    private static GeoModel.Cube parseCube(JsonObject o) {
        GeoModel.Cube c = new GeoModel.Cube();
        if (o.has("origin") && o.get("origin").isJsonArray()) c.origin = arr(o.getAsJsonArray("origin"), 3);
        if (o.has("size") && o.get("size").isJsonArray()) c.size = arr(o.getAsJsonArray("size"), 3);
        if (o.has("rotation") && o.get("rotation").isJsonArray()) c.rotation = arr(o.getAsJsonArray("rotation"), 3);
        if (o.has("pivot") && o.get("pivot").isJsonArray()) c.pivot = arr(o.getAsJsonArray("pivot"), 3);
        c.inflate = o.has("inflate") ? o.get("inflate").getAsFloat() : 0;
        c.mirror = o.has("mirror") && o.get("mirror").getAsBoolean();
        if (o.has("uv")) {
            JsonElement uv = o.get("uv");
            if (uv.isJsonArray()) {
                c.boxUv = arr(uv.getAsJsonArray(), 2);
            } else if (uv.isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : uv.getAsJsonObject().entrySet()) {
                    if (!e.getValue().isJsonObject()) continue;
                    JsonObject fo = e.getValue().getAsJsonObject();
                    GeoModel.FaceUv f = new GeoModel.FaceUv();
                    if (fo.has("uv") && fo.get("uv").isJsonArray()) f.uv = arr(fo.getAsJsonArray("uv"), 2);
                    if (fo.has("uv_size") && fo.get("uv_size").isJsonArray()) f.uvSize = arr(fo.getAsJsonArray("uv_size"), 2);
                    c.faces.put(e.getKey(), f);
                }
            }
        }
        return c;
    }

    private static float[] arr(JsonArray a, int n) {
        float[] f = new float[n];
        for (int i = 0; i < n && i < a.size(); i++) f[i] = a.get(i).getAsFloat();
        return f;
    }
}
