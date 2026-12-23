package com.mumuyu.decor.cook;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mumuyu.decor.pack.JsonUtil;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 原版 Minecraft 方块模型（.json）解析器。UV 严格按原版 FaceInfo / BlockFaceUV 顺序。 */
public final class VanillaModelParser {
    private VanillaModelParser() {}

    public static RawModel parse(Path file) throws Exception {
        JsonObject root = JsonUtil.GSON.fromJson(Files.readString(file), JsonObject.class);
        RawModel out = new RawModel();

        JsonObject texObj = root.has("textures") ? root.getAsJsonObject("textures") : new JsonObject();

        // 收集本地材质（跳过 minecraft: 与 #指针）
        Map<String, String> matByName = new LinkedHashMap<>();  // 材质名 -> 材质名（去重）
        for (Map.Entry<String, JsonElement> e : texObj.entrySet()) {
            String resolved = resolve(e.getValue().getAsString(), texObj);
            if (resolved.startsWith("#") || resolved.startsWith("minecraft:")) continue;
            String mat = materialName(resolved);
            matByName.putIfAbsent(mat, mat);
        }
        List<String> matList = new ArrayList<>(matByName.keySet());
        Map<String, Integer> matIndex = new LinkedHashMap<>();
        for (int i = 0; i < matList.size(); i++) {
            matIndex.put(matList.get(i), i);
            RawModel.Texture t = new RawModel.Texture();
            t.name = matList.get(i) + ".png";
            t.sourcePath = ""; // 靠 writeTexture 的 source/textures 兜底查找
            out.textures.put(i, t);
        }

        JsonArray elements = root.has("elements") ? root.getAsJsonArray("elements") : new JsonArray();
        for (JsonElement el : elements) {
            if (!el.isJsonObject()) continue;
            JsonObject o = el.getAsJsonObject();
            float[] from = arr(o.getAsJsonArray("from"), 3);
            float[] to = arr(o.getAsJsonArray("to"), 3);

            float ox = 0, oy = 0, oz = 0; String axis = "y"; float angle = 0;
            if (o.has("rotation") && o.get("rotation").isJsonObject()) {
                JsonObject r = o.getAsJsonObject("rotation");
                if (r.has("origin") && r.get("origin").isJsonArray()) { float[] org = arr(r.getAsJsonArray("origin"), 3); ox = org[0]; oy = org[1]; oz = org[2]; }
                if (r.has("axis")) axis = r.get("axis").getAsString();
                if (r.has("angle")) angle = r.get("angle").getAsFloat();
            }

            JsonObject faces = o.has("faces") ? o.getAsJsonObject("faces") : new JsonObject();
            for (String fn : new String[]{"down","up","north","south","west","east"}) {
                if (!faces.has(fn)) continue;
                JsonObject f = faces.getAsJsonObject(fn);
                float[] uv = f.has("uv") && f.get("uv").isJsonArray() ? arr(f.getAsJsonArray("uv"), 4) : new float[]{0,0,16,16};
                int rot = f.has("rotation") ? f.get("rotation").getAsInt() : 0;
                String texRef = f.has("texture") ? f.get("texture").getAsString() : "#0";
                String resolved = resolve(texRef, texObj);
                if (resolved.startsWith("#") || resolved.startsWith("minecraft:")) continue;
                String mat = materialName(resolved);
                int mi = matIndex.getOrDefault(mat, 0);

                float[][] corners = corners(fn, from, to);
                float u0 = uv[0] / 16f, v0 = uv[1] / 16f, u1 = uv[2] / 16f, v1 = uv[3] / 16f;
                float[][] base = {{u0, v0}, {u0, v1}, {u1, v1}, {u1, v0}};
                int shift = rot / 90;

                RawModel.Quad q = new RawModel.Quad();
                q.mat = mi;
                q.normal = normal(fn);
                for (int i = 0; i < 4; i++) {
                    float[] c = rotate(corners[i], ox, oy, oz, axis, angle);
                    q.verts[i][0] = c[0] / 16f;
                    q.verts[i][1] = c[1] / 16f;
                    q.verts[i][2] = c[2] / 16f;
                    float[] uvc = base[(i + shift) % 4];
                    q.verts[i][3] = uvc[0];
                    q.verts[i][4] = uvc[1];
                }
                out.quads.add(q);
            }
        }
        return out;
    }

    /** 解析 #ref 指针（最多 4 层） */
    private static String resolve(String ref, JsonObject texObj) {
        String cur = ref;
        for (int i = 0; i < 4 && cur.startsWith("#"); i++) {
            JsonElement e = texObj.get(cur.substring(1));
            if (e == null) break;
            cur = e.getAsString();
        }
        return cur;
    }

    /** 纹理位置 "ns:path" -> 材质名（取 path 最后一段，去掉目录/扩展名） */
    private static String materialName(String loc) {
        String p = loc.contains(":") ? loc.substring(loc.indexOf(':') + 1) : loc;
        int slash = p.lastIndexOf('/');
        if (slash >= 0) p = p.substring(slash + 1);
        int dot = p.lastIndexOf('.');
        if (dot > 0) p = p.substring(0, dot);
        return com.mumuyu.decor.pack.JsonUtil.sanitizeId(p);
    }

    private static float[] arr(JsonArray a, int n) {
        float[] f = new float[n];
        for (int i = 0; i < n && i < a.size(); i++) f[i] = a.get(i).getAsFloat();
        return f;
    }

    /** 原版 FaceInfo 顶点顺序（4 角） */
    private static float[][] corners(String face, float[] from, float[] to) {
        float fx = from[0], fy = from[1], fz = from[2];
        float tx = to[0], ty = to[1], tz = to[2];
        switch (face) {
            case "down":  return new float[][]{{fx,fy,tz},{fx,fy,fz},{tx,fy,fz},{tx,fy,tz}};
            case "up":    return new float[][]{{fx,ty,fz},{fx,ty,tz},{tx,ty,tz},{tx,ty,fz}};
            case "north": return new float[][]{{tx,ty,fz},{tx,fy,fz},{fx,fy,fz},{fx,ty,fz}};
            case "south": return new float[][]{{fx,ty,tz},{fx,fy,tz},{tx,fy,tz},{tx,ty,tz}};
            case "west":  return new float[][]{{fx,ty,fz},{fx,fy,fz},{fx,fy,tz},{fx,ty,tz}};
            case "east":  return new float[][]{{tx,ty,tz},{tx,fy,tz},{tx,fy,fz},{tx,ty,fz}};
        }
        return new float[][]{{fx,fy,fz},{tx,fy,fz},{tx,fy,tz},{fx,fy,tz}};
    }

    private static float[] normal(String face) {
        switch (face) {
            case "down": return new float[]{0,-1,0};
            case "up": return new float[]{0,1,0};
            case "north": return new float[]{0,0,-1};
            case "south": return new float[]{0,0,1};
            case "west": return new float[]{-1,0,0};
            case "east": return new float[]{1,0,0};
        }
        return new float[]{0,1,0};
    }

    /** 单轴元素旋转（与原版 BlockElementRotation 一致） */
    private static float[] rotate(float[] p, float ox, float oy, float oz, String axis, float angleDeg) {
        double a = Math.toRadians(angleDeg);
        double c = Math.cos(a), s = Math.sin(a);
        float x = p[0] - ox, y = p[1] - oy, z = p[2] - oz;
        switch (axis) {
            case "x": { float ny = (float)(y*c - z*s), nz = (float)(y*s + z*c); y = ny; z = nz; break; }
            case "y": { float nx = (float)(x*c + z*s), nz = (float)(-x*s + z*c); x = nx; z = nz; break; }
            case "z": { float nx = (float)(x*c - y*s), ny = (float)(x*s + y*c); x = nx; y = ny; break; }
        }
        return new float[]{ x + ox, y + oy, z + oz };
    }
}
