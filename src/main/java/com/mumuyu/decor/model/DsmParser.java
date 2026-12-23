package com.mumuyu.decor.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class DsmParser {
    private DsmParser() {}

    public static Dsm parse(Path file) throws Exception {
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return parse(JsonParser.parseReader(r).getAsJsonObject());
        }
    }

    public static Dsm parse(JsonObject o) {
        Dsm d = new Dsm();
        JsonArray sz = o.has("size") && o.get("size").isJsonArray() ? o.getAsJsonArray("size") : null;
        if (sz != null && sz.size() >= 3) d.size = new int[]{ sz.get(0).getAsInt(), sz.get(1).getAsInt(), sz.get(2).getAsInt() };

        List<Dsm.Material> mats = new ArrayList<>();
        if (o.has("materials")) for (JsonElement e : o.getAsJsonArray("materials")) {
            JsonObject m = e.getAsJsonObject();
            Dsm.Material mm = new Dsm.Material();
            mm.name = m.has("name") ? m.get("name").getAsString() : "m";
            mm.albedo = m.has("albedo") ? m.get("albedo").getAsString() : "minecraft:block/stone";
            mm.render = m.has("render") ? m.get("render").getAsString() : "cutout";
            mm.shade = !m.has("shade") || m.get("shade").getAsBoolean();
            mats.add(mm);
        }
        d.materials = mats;

        List<Dsm.Quad> quads = new ArrayList<>();
        if (o.has("quads")) for (JsonElement e : o.getAsJsonArray("quads")) {
            JsonObject q = e.getAsJsonObject();
            Dsm.Quad qq = new Dsm.Quad();
            qq.mat = q.has("mat") ? q.get("mat").getAsInt() : 0;
            JsonArray verts = q.getAsJsonArray("verts");
            for (int i = 0; i < 4 && i < verts.size(); i++) {
                JsonArray v = verts.get(i).getAsJsonArray();
                for (int j = 0; j < 5 && j < v.size(); j++) qq.verts[i][j] = v.get(j).getAsFloat();
            }
            if (q.has("normal")) { JsonArray n = q.getAsJsonArray("normal"); qq.normal = new float[]{ n.get(0).getAsFloat(), n.get(1).getAsFloat(), n.get(2).getAsFloat() }; }
            qq.cull = q.has("cull") ? q.get("cull").getAsString() : "none";
            qq.shade = !q.has("shade") || q.get("shade").getAsBoolean();
            qq.tint = q.has("tint") ? q.get("tint").getAsInt() : -1;
            if (q.has("cell") && q.get("cell").isJsonArray()) { JsonArray c = q.getAsJsonArray("cell"); qq.cell = new int[]{ c.get(0).getAsInt(), c.get(1).getAsInt(), c.get(2).getAsInt() }; }
            quads.add(qq);
        }
        d.quads = quads;

        if (o.has("bounds")) {
            JsonObject bb = o.getAsJsonObject("bounds");
            JsonArray mn = bb.getAsJsonArray("min"), mx = bb.getAsJsonArray("max");
            d.boundsMin = new double[]{ mn.get(0).getAsDouble(), mn.get(1).getAsDouble(), mn.get(2).getAsDouble() };
            d.boundsMax = new double[]{ mx.get(0).getAsDouble(), mx.get(1).getAsDouble(), mx.get(2).getAsDouble() };
        }
        return d;
    }
}
