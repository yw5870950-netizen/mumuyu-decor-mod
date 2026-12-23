package com.mumuyu.decor.cook;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** 解析 Blockbench .bbmodel → RawModel（只支持 cube 元素，骨骼组拍平）。 */
public final class BbModelParser {
    private BbModelParser() {}

    public static RawModel parse(Path file) throws Exception {
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return parse(JsonParser.parseReader(r).getAsJsonObject());
        }
    }

    public static RawModel parse(JsonObject root) {
        RawModel out = new RawModel();

        // 贴图
        Map<Integer, RawModel.Texture> tex = new LinkedHashMap<>();
        int texPos = 0;
        if (root.has("textures")) for (JsonElement e : root.getAsJsonArray("textures")) {
            JsonObject t = e.getAsJsonObject();
            RawModel.Texture tx = new RawModel.Texture();
            tx.name = t.has("name") ? t.get("name").getAsString() : "texture.png";
            tx.width = t.has("width") ? t.get("width").getAsInt() : 16;
            tx.height = t.has("height") ? t.get("height").getAsInt() : 16;
            tx.uvW = t.has("uv_width") ? t.get("uv_width").getAsInt() : tx.width;
            tx.uvH = t.has("uv_height") ? t.get("uv_height").getAsInt() : tx.height;
            if (t.has("source") && t.get("source").getAsString().startsWith("data:")) {
                try {
                    String b64 = t.get("source").getAsString();
                    b64 = b64.substring(b64.indexOf(',') + 1);
                    tx.png = Base64.getDecoder().decode(b64);
                } catch (Exception ignored) {}
            }
            if (t.has("relative_path")) tx.sourcePath = t.get("relative_path").getAsString();
            else if (t.has("path")) tx.sourcePath = t.get("path").getAsString();
            tex.put(texPos++, tx);   // 面的 texture 索引 = 贴图在数组中的位置
        }
        out.textures.putAll(tex);

        // 元素
        Map<String, JsonObject> elements = new LinkedHashMap<>();
        if (root.has("elements")) for (JsonElement e : root.getAsJsonArray("elements")) {
            JsonObject o = e.getAsJsonObject();
            String uuid = o.has("uuid") ? o.get("uuid").getAsString() : String.valueOf(elements.size());
            elements.put(uuid, o);
        }

        // outliner：递归收集组的变换与 cell 标记
        if (root.has("outliner")) {
            for (JsonElement e : root.getAsJsonArray("outliner")) {
                if (e.isJsonPrimitive()) {
                    // java_block 的 outliner 顶层可能是 UUID 字符串（直接引用元素）
                    JsonObject el = elements.get(e.getAsString());
                    if (el != null) expand(el, new Ctx(), out.textures, out);
                } else if (e.isJsonObject()) {
                    walkGroup(e.getAsJsonObject(), new Ctx(), elements, out);
                }
            }
        } else {
            // 无 outliner：直接展开
            for (JsonObject el : elements.values()) expand(el, new Ctx(), tex, out);
        }
        return out;
    }

    private static final class Ctx {
        float[] origin = {0, 0, 0};
        float[] rot = {0, 0, 0};
        int[] cell = null;
        String part = "";
    }

    private static void walkGroup(JsonObject g, Ctx parent, Map<String, JsonObject> elements, RawModel out) {
        Ctx c = new Ctx();
        c.origin = parent.origin.clone();
        c.rot = parent.rot.clone();
        c.cell = parent.cell;
        c.part = parent.part;
        if (g.has("origin")) { JsonArray o = g.getAsJsonArray("origin"); c.origin = new float[]{ o.get(0).getAsFloat(), o.get(1).getAsFloat(), o.get(2).getAsFloat() }; }
        if (g.has("rotation")) { JsonArray r = g.getAsJsonArray("rotation"); c.rot = new float[]{ r.get(0).getAsFloat(), r.get(1).getAsFloat(), r.get(2).getAsFloat() }; }
        String name = g.has("name") ? g.get("name").getAsString() : "";
        if (name.matches("cell_\\d+_\\d+_\\d+")) {
            String[] p = name.substring(5).split("_");
            c.cell = new int[]{ Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]) };
        } else if (!name.isEmpty()) {
            c.part = name;
        }
        if (g.has("children")) for (JsonElement ch : g.getAsJsonArray("children")) {
            if (ch.isJsonPrimitive()) {
                String uuid = ch.getAsString();
                JsonObject el = elements.get(uuid);
                if (el != null) expand(el, c, out.textures, out);
            } else if (ch.isJsonObject()) {
                walkGroup(ch.getAsJsonObject(), c, elements, out);
            }
        }
    }

    private static void expand(JsonObject el, Ctx ctx, Map<Integer, RawModel.Texture> tex, RawModel out) {
        String type = el.has("type") ? el.get("type").getAsString() : "cube";
        if (!"cube".equals(type)) return; // v1 仅支持 cube
        JsonArray from = el.getAsJsonArray("from"), to = el.getAsJsonArray("to");
        float fx = from.get(0).getAsFloat(), fy = from.get(1).getAsFloat(), fz = from.get(2).getAsFloat();
        float tx = to.get(0).getAsFloat(), ty = to.get(1).getAsFloat(), tz = to.get(2).getAsFloat();
        float ox = 0, oy = 0, oz = 0;
        if (el.has("origin")) { JsonArray o = el.getAsJsonArray("origin"); ox = o.get(0).getAsFloat(); oy = o.get(1).getAsFloat(); oz = o.get(2).getAsFloat(); }
        float rx = 0, ry = 0, rz = 0;
        if (el.has("rotation")) { JsonArray r = el.getAsJsonArray("rotation"); rx = r.get(0).getAsFloat(); ry = r.get(1).getAsFloat(); rz = r.get(2).getAsFloat(); }
        float inflate = el.has("inflate") ? el.get("inflate").getAsFloat() : 0;
        fx -= inflate; fy -= inflate; fz -= inflate; tx += inflate; ty += inflate; tz += inflate;

        JsonObject faces = el.has("faces") ? el.getAsJsonObject("faces") : new JsonObject();
        String[] faceNames = { "north", "south", "west", "east", "up", "down" };
        for (String fn : faceNames) {
            if (!faces.has(fn)) continue;
            JsonObject f = faces.getAsJsonObject(fn);
            int mat = f.has("texture") ? f.get("texture").getAsInt() : 0;
            int rot = f.has("rotation") ? f.get("rotation").getAsInt() : 0;
            if (rot != 0) { /* v1 忽略 per-face UV 旋转 */ }
            JsonArray uv = f.has("uv") ? f.getAsJsonArray("uv") : new JsonArray();
            float u0 = uv.size() > 0 ? uv.get(0).getAsFloat() : 0;
            float v0 = uv.size() > 1 ? uv.get(1).getAsFloat() : 0;
            float u1 = uv.size() > 2 ? uv.get(2).getAsFloat() : 16;
            float v1 = uv.size() > 3 ? uv.get(3).getAsFloat() : 16;
            RawModel.Texture t = tex.get(mat);
            float tw = t != null ? t.uvW : 16, th = t != null ? t.uvH : 16;

            // 面在未旋转前的四个角（px），CCW 从外侧看
            float[][] corners;
            float[] normal;
            switch (fn) {
                case "north": corners = new float[][]{{tx,ty,fz},{fx,ty,fz},{fx,fy,fz},{tx,fy,fz}}; normal = new float[]{0,0,-1}; break;
                case "south": corners = new float[][]{{fx,ty,tz},{tx,ty,tz},{tx,fy,tz},{fx,fy,tz}}; normal = new float[]{0,0,1}; break;
                case "west":  corners = new float[][]{{fx,ty,fz},{fx,ty,tz},{fx,fy,tz},{fx,fy,fz}}; normal = new float[]{-1,0,0}; break;
                case "east":  corners = new float[][]{{tx,ty,tz},{tx,ty,fz},{tx,fy,fz},{tx,fy,tz}}; normal = new float[]{1,0,0}; break;
                case "up":    corners = new float[][]{{fx,ty,fz},{fx,ty,tz},{tx,ty,tz},{tx,ty,fz}}; normal = new float[]{0,1,0}; break;
                default:      corners = new float[][]{{fx,fy,tz},{fx,fy,fz},{tx,fy,fz},{tx,fy,tz}}; normal = new float[]{0,-1,0}; break;
            }
            // UV 四角（纹理像素 → 归一化 0..1）；顶/底面按原版 FaceInfo 顺序 (u0,v0)->(u0,v1)->(u1,v1)->(u1,v0)
            float[][] uvs = (fn.equals("up") || fn.equals("down"))
                    ? new float[][]{{u0/tw, v0/th}, {u0/tw, v1/th}, {u1/tw, v1/th}, {u1/tw, v0/th}}
                    : new float[][]{{u0/tw, v0/th}, {u1/tw, v0/th}, {u1/tw, v1/th}, {u0/tw, v1/th}};

            RawModel.Quad q = new RawModel.Quad();
            q.mat = mat;
            q.normal = normal;
            q.cell = ctx.cell;
            q.part = ctx.part;
            for (int i = 0; i < 4; i++) {
                float[] p = rotate(corners[i], ox, oy, oz, rx, ry, rz);
                // 组变换
                p = rotate(p, ctx.origin[0], ctx.origin[1], ctx.origin[2], ctx.rot[0], ctx.rot[1], ctx.rot[2]);
                q.verts[i][0] = p[0] / 16f;
                q.verts[i][1] = p[1] / 16f;
                q.verts[i][2] = p[2] / 16f;
                q.verts[i][3] = uvs[i][0];
                q.verts[i][4] = uvs[i][1];
            }
            out.quads.add(q);
        }
    }

    private static float[] rotate(float[] p, float ox, float oy, float oz, float rx, float ry, float rz) {
        float x = p[0] - ox, y = p[1] - oy, z = p[2] - oz;
        if (rx != 0) { double a = Math.toRadians(rx); double c = Math.cos(a), s = Math.sin(a); float ny = (float)(y*c - z*s); float nz = (float)(y*s + z*c); y = ny; z = nz; }
        if (ry != 0) { double a = Math.toRadians(ry); double c = Math.cos(a), s = Math.sin(a); float nx = (float)(x*c + z*s); float nz = (float)(-x*s + z*c); x = nx; z = nz; }
        if (rz != 0) { double a = Math.toRadians(rz); double c = Math.cos(a), s = Math.sin(a); float nx = (float)(x*c - y*s); float ny = (float)(x*s + y*c); x = nx; y = ny; }
        return new float[]{ x + ox, y + oy, z + oz };
    }

    private static int parseInt(String s) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return 0; } }
}
