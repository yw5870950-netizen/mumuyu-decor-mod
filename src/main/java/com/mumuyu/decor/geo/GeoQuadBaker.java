package com.mumuyu.decor.geo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 把 GeoModel 烘成可渲染的四边形（应用 bone 层级变换 + 计算 UV），并顺便记录每 cube 的世界 AABB。 */
public final class GeoQuadBaker {
    private GeoQuadBaker() {}
    private static final float[] ZERO = { 0, 0, 0 };

    public static final class Quad {
        public float[][] verts = new float[4][5];
        public float[] normal = {0, 1, 0};
        /** 来源骨骼名（用于命名前缀效果：发光/碰撞/座位）。 */
        public String bone = "";
        /** 发光：由 GeoEffects 根据骨骼名前缀打标。 */
        public boolean emissive = false;
        /** 隐藏：碰撞/座位标记骨骼不渲染。 */
        public boolean hidden = false;
    }

    /** 每个 cube 的世界 AABB（模型空间，已 ÷16，已应用骨骼/父骨骼旋转与 flipX）。 */
    public static final class CubeBox {
        public String bone = "";
        public double[] box = new double[6];   // minX,minY,minZ,maxX,maxY,maxZ
        /** 8 个顶点（模型空间，÷16，顺序：000,100,110,010, 001,101,111,011 对应 y 下/上） */
        public double[][] corners = new double[8][3];
    }

    public static final class BakeResult {
        public final List<Quad> quads = new ArrayList<>();
        public final List<CubeBox> cubes = new ArrayList<>();
        /** 每个骨骼的世界 pivot（模型空间，÷16，已应用 flipX），用于无 cube 的定位骨骼。 */
        public final Map<String, float[]> pivots = new HashMap<>();
    }

    public static List<Quad> bake(GeoModel m) { return bakeFull(m, false, false).quads; }
    public static List<Quad> bake(GeoModel m, boolean flipX) { return bakeFull(m, flipX, false).quads; }
    public static List<Quad> bake(GeoModel m, boolean flipX, boolean flipU) { return bakeFull(m, flipX, flipU).quads; }

    public static BakeResult bakeFull(GeoModel m, boolean flipX, boolean flipU) {
        Map<String, GeoModel.Bone> byName = new HashMap<>();
        for (GeoModel.Bone b : m.bones) byName.put(b.name, b);
        BakeResult res = new BakeResult();
        for (GeoModel.Bone b : m.bones) {
            if (b.parent == null || b.parent.isEmpty() || !byName.containsKey(b.parent)) {
                bakeBone(b, byName, new ArrayList<>(), m.texW, m.texH, res, flipX, flipU);
            }
        }
        return res;
    }

    private static void bakeBone(GeoModel.Bone b, Map<String, GeoModel.Bone> byName, List<float[][]> chain,
                                 float tw, float th, BakeResult res, boolean flipX, boolean flipU) {
        // 与 Blockbench 一致：每层骨骼用「静止 pivot」（模型空间），不预先变换；
        // 变换顺序 = 从里到外：cube 自身 → 最内层骨骼 → ... → 根骨骼
        List<float[][]> full = new ArrayList<>(chain);
        full.add(new float[][]{ b.pivot, b.rotation });
        // 世界 pivot（供无 cube 的 mmysit 定位用）：按同样顺序变换一次
        float[] wp = b.pivot.clone();
        for (int t = full.size() - 1; t >= 0; t--) wp = rot(wp, full.get(t)[0], full.get(t)[1]);
        res.pivots.put(b.name, new float[]{ (flipX ? -wp[0] : wp[0]) / 16f, wp[1] / 16f, wp[2] / 16f });
        for (GeoModel.Cube c : b.cubes) bakeCube(c, full, tw, th, b.name, res, flipX, flipU);
        for (GeoModel.Bone ch : byName.values()) if (b.name.equals(ch.parent)) bakeBone(ch, byName, full, tw, th, res, flipX, flipU);
    }

    private static void bakeCube(GeoModel.Cube c, List<float[][]> full, float tw, float th, String boneName,
                                 BakeResult res, boolean flipX, boolean flipU) {
        float sx = c.size[0], sy = c.size[1], sz = c.size[2];
        float inf = c.inflate;
        float fx = c.origin[0] - inf, fy = c.origin[1] - inf, fz = c.origin[2] - inf;
        float tx = c.origin[0] + sx + inf, ty = c.origin[1] + sy + inf, tz = c.origin[2] + sz + inf;

        // 8 个角
        float[][] corner = {
            {fx, fy, fz}, {tx, fy, fz}, {tx, fy, tz}, {fx, fy, tz},
            {fx, ty, fz}, {tx, ty, fz}, {tx, ty, tz}, {fx, ty, tz},
        };
        // 变换 8 角 + 记录 AABB（模型空间，÷16）
        double mnx = Double.MAX_VALUE, mny = Double.MAX_VALUE, mnz = Double.MAX_VALUE;
        double mxx = -Double.MAX_VALUE, mxy = -Double.MAX_VALUE, mxz = -Double.MAX_VALUE;
        double[][] cs = new double[8][3];
        for (int k = 0; k < 8; k++) {
            float[] p = corner[k];
            p = rot(p, c.pivot, c.rotation);
            for (int t = full.size() - 1; t >= 0; t--) p = rot(p, full.get(t)[0], full.get(t)[1]);
            if (flipX) p[0] = -p[0];
            corner[k] = p;
            double vx = p[0] / 16.0, vy = p[1] / 16.0, vz = p[2] / 16.0;
            cs[k][0] = vx; cs[k][1] = vy; cs[k][2] = vz;
            mnx = Math.min(mnx, vx); mxx = Math.max(mxx, vx);
            mny = Math.min(mny, vy); mxy = Math.max(mxy, vy);
            mnz = Math.min(mnz, vz); mxz = Math.max(mxz, vz);
        }
        CubeBox cb = new CubeBox();
        cb.bone = boneName;
        cb.box = new double[]{ mnx, mny, mnz, mxx, mxy, mxz };
        cb.corners = cs;
        res.cubes.add(cb);

        String[] faces = {"down", "up", "north", "south", "west", "east"};
        int[][] cornerIdx = {
            {3, 0, 1, 2}, {4, 7, 6, 5}, {5, 1, 0, 4},
            {7, 3, 2, 6}, {4, 0, 3, 7}, {6, 2, 1, 5},
        };
        float[][] normals = {{0,-1,0},{0,1,0},{0,0,-1},{0,0,1},{-1,0,0},{1,0,0}};

        for (int i = 0; i < 6; i++) {
            float[] uvRect = faceUv(c, faces[i]);
            if (uvRect == null) continue;
            float u0 = uvRect[0] / tw, v0 = uvRect[1] / th, u1 = (uvRect[0] + uvRect[2]) / tw, v1 = (uvRect[1] + uvRect[3]) / th;
            float[][] uvs = flipU
                    ? new float[][]{{u1,v0},{u1,v1},{u0,v1},{u0,v0}}
                    : new float[][]{{u0,v0},{u0,v1},{u1,v1},{u1,v0}};
            Quad q = new Quad();
            q.bone = boneName;
            float[] nrm = { normals[i][0], normals[i][1], normals[i][2] };
            nrm = rot(nrm, ZERO, c.rotation);
            for (int t = full.size() - 1; t >= 0; t--) nrm = rot(nrm, ZERO, full.get(t)[1]);
            if (flipX) nrm[0] = -nrm[0];
            float nl = (float) Math.sqrt(nrm[0] * nrm[0] + nrm[1] * nrm[1] + nrm[2] * nrm[2]);
            if (nl < 1e-6f) nl = 1f;
            q.normal = new float[]{ nrm[0] / nl, nrm[1] / nl, nrm[2] / nl };
            for (int k = 0; k < 4; k++) {
                float[] p = corner[cornerIdx[i][k]];
                q.verts[k][0] = p[0] / 16f;
                q.verts[k][1] = p[1] / 16f;
                q.verts[k][2] = p[2] / 16f;
                q.verts[k][3] = uvs[k][0];
                q.verts[k][4] = uvs[k][1];
            }
            res.quads.add(q);
        }
    }

    private static float[] faceUv(GeoModel.Cube c, String face) {
        if (c.boxUv != null) {
            float x = c.boxUv[0], y = c.boxUv[1];
            float w = c.size[0], h = c.size[1], d = c.size[2];
            switch (face) {
                case "up":    return new float[]{x + d, y, w, d};
                case "down":  return new float[]{x + d + w, y, w, d};
                case "west":  return new float[]{x + d + w, y + d, d, h};
                case "east":  return new float[]{x, y + d, d, h};
                case "north": return new float[]{x + d, y + d, w, h};
                case "south": return new float[]{x + 2*d + w, y + d, w, h};
            }
            return null;
        }
        GeoModel.FaceUv f = c.faces.get(face);
        if (f == null) return null;
        return new float[]{f.uv[0], f.uv[1], f.uvSize[0], f.uvSize[1]};
    }

    /**
     * 与 YSM 所用 GeckoLib 完全一致的旋转换算（YSM 模型标准）。
     * GeckoLib：几何与 pivot 先做 X 镜像，再用欧拉角 (-rx,-ry,+rz) 在镜像空间按 Rz·Ry·Rx 旋转；
     * 等价于我们不镜像几何、最后再镜像 X，但欧拉角换成 (X: -rx, Y: +ry, Z: -rz)，顺序 X→Y→Z。
     */
    private static float[] rot(float[] p, float[] pivot, float[] euler) {
        float x = p[0] - pivot[0], y = p[1] - pivot[1], z = p[2] - pivot[2];
        double c = Math.cos(Math.toRadians(-euler[0])), s = Math.sin(Math.toRadians(-euler[0]));  // X
        double ny = y * c - z * s, nz = y * s + z * c; y = (float) ny; z = (float) nz;
        c = Math.cos(Math.toRadians(euler[1])); s = Math.sin(Math.toRadians(euler[1]));          // Y
        double nx = x * c + z * s; nz = -x * s + z * c; x = (float) nx; z = (float) nz;
        c = Math.cos(Math.toRadians(-euler[2])); s = Math.sin(Math.toRadians(-euler[2]));        // Z
        nx = x * c - y * s; ny = x * s + y * c; x = (float) nx; y = (float) ny;
        return new float[]{ x + pivot[0], y + pivot[1], z + pivot[2] };
    }
}
