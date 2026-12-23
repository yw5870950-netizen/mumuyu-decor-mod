package com.mumuyu.decor.geo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 骨骼命名前缀 → 效果的注册与解析。
 * 命名约定（前缀匹配，不区分大小写）：
 *   ysmGlow / mmydGlow → 发光
 *   mmydCol            → 碰撞（该骨骼下的 cube 变成碰撞盒，且默认不渲染）
 *   mmysit             → 座位（玩家右键坐上去，默认不渲染）
 * 碰撞盒：不旋转的 cube 精确单盒；旋转过的 cube 用体素化（精度 4~128/格）近似。
 */
public final class GeoEffects {
    private GeoEffects() {}

    public static final String PREFIX_GLOW_1 = "ysmglow";
    public static final String PREFIX_GLOW_2 = "mmydglow";
    public static final String PREFIX_COL = "mmydcol";
    public static final String PREFIX_SIT = "mmysit";

    /** 体素精度：每格细分数（默认 16，范围 4~128） */
    public static final int DEFAULT_VOXEL = 16;
    public static final int MIN_VOXEL = 4;
    public static final int MAX_VOXEL = 128;
    /** 单个斜 cube 体素化上限：格子数 / 输出盒数 */
    private static final int MAX_VOXEL_CELLS = 150000;
    private static final int MAX_VOXEL_BOXES = 512;

    private enum Effect { GLOW, COLLISION, SIT }

    /** 烘焙结果 + 碰撞盒 / 座位点（都在 footprint 空间，即方块锚点最小角为原点，未做朝向旋转）。 */
    public static final class ModelData {
        public final List<GeoQuadBaker.Quad> quads;
        public final List<double[]> collision;   // 碰撞盒（6 值）
        public final List<double[]> seats;       // 座位点（x,y,z）
        public final double[] bounds;            // 整个可见模型的 AABB（footprint 空间，含溢出）
        public final boolean hasCollision;
        public final boolean hasSit;

        ModelData(List<GeoQuadBaker.Quad> quads, List<double[]> collision, List<double[]> seats, double[] bounds) {
            this.quads = quads;
            this.collision = collision;
            this.seats = seats;
            this.bounds = bounds;
            this.hasCollision = !collision.isEmpty();
            this.hasSit = !seats.isEmpty();
        }
    }

    public static ModelData analyze(GeoModel m, int[] size, boolean flipX, boolean flipU,
                                    boolean glowEnabled, boolean collisionEnabled, boolean sitEnabled) {
        return analyze(m, size, flipX, flipU, glowEnabled, collisionEnabled, sitEnabled, DEFAULT_VOXEL);
    }

    public static ModelData analyze(GeoModel m, int[] size, boolean flipX, boolean flipU,
                                    boolean glowEnabled, boolean collisionEnabled, boolean sitEnabled,
                                    int voxelResolution) {
        GeoQuadBaker.BakeResult res = GeoQuadBaker.bakeFull(m, flipX, flipU);
        List<GeoQuadBaker.Quad> quads = res.quads;

        Map<String, EnumSet<Effect>> byBone = new HashMap<>();
        for (GeoModel.Bone b : m.bones) {
            String low = b.name == null ? "" : b.name.toLowerCase(Locale.ROOT);
            EnumSet<Effect> e = EnumSet.noneOf(Effect.class);
            if (glowEnabled && (low.startsWith(PREFIX_GLOW_1) || low.startsWith(PREFIX_GLOW_2))) e.add(Effect.GLOW);
            if (collisionEnabled && low.startsWith(PREFIX_COL)) e.add(Effect.COLLISION);
            if (sitEnabled && low.startsWith(PREFIX_SIT)) e.add(Effect.SIT);
            if (!e.isEmpty()) byBone.put(b.name, e);
        }

        // 给 quad 打标（发光 / 隐藏）
        for (GeoQuadBaker.Quad q : quads) {
            EnumSet<Effect> e = byBone.get(q.bone);
            if (e == null) continue;
            q.emissive = e.contains(Effect.GLOW);
            q.hidden = e.contains(Effect.COLLISION) || e.contains(Effect.SIT);
        }

        double sx2 = size[0] / 2.0, sz2 = size[2] / 2.0;
        List<double[]> col = new ArrayList<>();
        List<double[]> seats = new ArrayList<>();
        for (GeoQuadBaker.CubeBox cb : res.cubes) {
            EnumSet<Effect> e = byBone.get(cb.bone);
            if (e == null) continue;
            if (e.contains(Effect.COLLISION)) addCollisionCube(col, cb, sx2, sz2, voxelResolution);
            if (e.contains(Effect.SIT)) {
                double x = (cb.box[0] + cb.box[3]) / 2.0 + sx2;
                double y = cb.box[4];                 // 顶面
                double z = (cb.box[2] + cb.box[5]) / 2.0 + sz2;
                seats.add(new double[]{ x, y, z });
            }
        }
        // 无 cube 的 SIT 骨骼：用它的世界 pivot 作为座位点（只定位用）
        for (GeoModel.Bone b : m.bones) {
            EnumSet<Effect> e = byBone.get(b.name);
            if (e == null || !e.contains(Effect.SIT)) continue;
            if (b.cubes != null && !b.cubes.isEmpty()) continue;   // 有 cube 的已按顶面处理
            float[] pv = res.pivots.get(b.name);
            if (pv != null) seats.add(new double[]{ pv[0] + sx2, pv[1], pv[2] + sz2 });
        }

        // 整个可见模型的 AABB（供选择框/取景用，含溢出 size 的部分）
        double mnx = Double.MAX_VALUE, mny = Double.MAX_VALUE, mnz = Double.MAX_VALUE;
        double mxx = -Double.MAX_VALUE, mxy = -Double.MAX_VALUE, mxz = -Double.MAX_VALUE;
        for (GeoQuadBaker.Quad q : quads) {
            if (q.hidden) continue;
            for (int i = 0; i < 4; i++) {
                mnx = Math.min(mnx, q.verts[i][0]); mxx = Math.max(mxx, q.verts[i][0]);
                mny = Math.min(mny, q.verts[i][1]); mxy = Math.max(mxy, q.verts[i][1]);
                mnz = Math.min(mnz, q.verts[i][2]); mxz = Math.max(mxz, q.verts[i][2]);
            }
        }
        double[] bounds = (mnx == Double.MAX_VALUE) ? null
                : new double[]{ mnx + sx2, mny, mnz + sz2, mxx + sx2, mxy, mxz + sz2 };

        return new ModelData(quads, col, seats, bounds);
    }

    // ================= 碰撞盒：轴对齐精确 / 旋转 cube 体素化 =================

    private static void addCollisionCube(List<double[]> out, GeoQuadBaker.CubeBox cb, double sx2, double sz2, int res) {
        double[] aabb = {
                cb.box[0] + sx2, cb.box[1], cb.box[2] + sz2,
                cb.box[3] + sx2, cb.box[4], cb.box[5] + sz2 };
        if (res < 2 || cb.corners == null || cb.corners.length < 8) { out.add(aabb); return; }
        double[][] c = new double[8][3];
        for (int k = 0; k < 8; k++) {
            c[k][0] = cb.corners[k][0] + sx2;
            c[k][1] = cb.corners[k][1];
            c[k][2] = cb.corners[k][2] + sz2;
        }
        double[] u = sub(c[1], c[0]);
        double[] v = sub(c[3], c[0]);
        double[] w = sub(c[4], c[0]);
        double volObb = Math.abs(dot(u, cross(v, w)));
        double volAabb = (aabb[3] - aabb[0]) * (aabb[4] - aabb[1]) * (aabb[5] - aabb[2]);
        // 轴对齐（含 90° 旋转 / 镜像）：OBB 体积 == AABB 体积 → 精确单盒
        if (volAabb <= 1e-12 || Math.abs(volObb - volAabb) <= Math.max(1e-6, volAabb * 1e-3)) {
            out.add(aabb);
            return;
        }
        List<double[]> vox = voxelize(c, aabb, u, v, w, res);
        if (vox == null) out.add(aabb);   // 退化或超上限 → 外接盒兜底
        else out.addAll(vox);
    }

    /** 把有向盒近似成 1/r 格的小盒子集合（贪心合并）。返回 null 表示退化/超上限，需用 AABB 兜底。 */
    private static List<double[]> voxelize(double[][] c, double[] aabb, double[] u, double[] v, double[] w, int res) {
        double det = dot(u, cross(v, w));
        if (Math.abs(det) < 1e-9) return null;
        double dx = aabb[3] - aabb[0], dy = aabb[4] - aabb[1], dz = aabb[5] - aabb[2];
        int r = Math.max(2, Math.min(MAX_VOXEL, res));
        // 自适应降精度，保证格子数不爆
        while (r > 2 && dx * dy * dz * r * r * r > MAX_VOXEL_CELLS) r--;
        double g = 1.0 / r;
        int ix0 = (int) Math.floor(aabb[0] / g), ix1 = (int) Math.ceil(aabb[3] / g) - 1;
        int iy0 = (int) Math.floor(aabb[1] / g), iy1 = (int) Math.ceil(aabb[4] / g) - 1;
        int iz0 = (int) Math.floor(aabb[2] / g), iz1 = (int) Math.ceil(aabb[5] / g) - 1;
        if (ix1 < ix0 || iy1 < iy0 || iz1 < iz0) return null;
        double[] c0 = c[0];
        double[] cvw = cross(v, w), cwu = cross(w, u), cuv = cross(u, v);
        HashSet<Long> cells = new HashSet<>();
        for (int i = ix0; i <= ix1; i++) for (int j = iy0; j <= iy1; j++) for (int k = iz0; k <= iz1; k++) {
            double px = (i + 0.5) * g - c0[0], py = (j + 0.5) * g - c0[1], pz = (k + 0.5) * g - c0[2];
            double a = (px * cvw[0] + py * cvw[1] + pz * cvw[2]) / det;
            if (a < 0 || a > 1) continue;
            double bb = (px * cwu[0] + py * cwu[1] + pz * cwu[2]) / det;
            if (bb < 0 || bb > 1) continue;
            double cc = (px * cuv[0] + py * cuv[1] + pz * cuv[2]) / det;
            if (cc < 0 || cc > 1) continue;
            cells.add(pack(i, j, k));
        }
        if (cells.isEmpty()) return null;
        long[] keys = new long[cells.size()];
        int n = 0;
        for (Long key : cells) keys[n++] = key;
        Arrays.sort(keys);
        List<double[]> boxes = new ArrayList<>();
        for (long key : keys) {
            if (!cells.contains(key)) continue;
            int i0 = (int) (key >> 26) - 4096;
            int j0 = (int) ((key >> 13) & 0x1FFF) - 4096;
            int k0 = (int) (key & 0x1FFF) - 4096;
            int i1 = i0;
            while (cells.contains(pack(i1 + 1, j0, k0))) i1++;
            int k1 = k0;
            while (true) {
                boolean ok = true;
                for (int ii = i0; ii <= i1; ii++) if (!cells.contains(pack(ii, j0, k1 + 1))) { ok = false; break; }
                if (!ok) break;
                k1++;
            }
            int j1 = j0;
            outer:
            while (true) {
                for (int kk = k0; kk <= k1; kk++) for (int ii = i0; ii <= i1; ii++) {
                    if (!cells.contains(pack(ii, j1 + 1, kk))) break outer;
                }
                j1++;
            }
            for (int ii = i0; ii <= i1; ii++) for (int jj = j0; jj <= j1; jj++) for (int kk = k0; kk <= k1; kk++)
                cells.remove(pack(ii, jj, kk));
            boxes.add(new double[]{ i0 * g, j0 * g, k0 * g, (i1 + 1) * g, (j1 + 1) * g, (k1 + 1) * g });
            if (boxes.size() > MAX_VOXEL_BOXES) return null;
        }
        return boxes.isEmpty() ? null : boxes;
    }

    private static long pack(int i, int j, int k) {
        return ((long) (i + 4096) << 26) | ((long) (j + 4096) << 13) | (long) (k + 4096);
    }

    private static double[] sub(double[] a, double[] b) {
        return new double[]{ a[0] - b[0], a[1] - b[1], a[2] - b[2] };
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[]{
                a[1] * b[2] - a[2] * b[1],
                a[2] * b[0] - a[0] * b[2],
                a[0] * b[1] - a[1] * b[0] };
    }

    private static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }
}
