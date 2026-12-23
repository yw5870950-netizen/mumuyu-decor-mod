package com.mumuyu.decor.cook;

import java.util.ArrayList;
import java.util.List;

/** 把四边形按格裁剪（Sutherland–Hodgman），输出退化四边形。 */
public final class Slicer {
    private Slicer() {}

    /** 把 quad（方块空间，0..size）裁进 cell，返回若干 [4][5] 顶点（cell 局部 0..1）。 */
    public static List<float[][]> clip(float[][] quad, int[] cell) {
        List<float[]> poly = new ArrayList<>();
        for (float[] v : quad) poly.add(v.clone());

        for (int axis = 0; axis < 3; axis++) {
            poly = clipPlane(poly, axis, cell[axis], true);
            poly = clipPlane(poly, axis, cell[axis] + 1f, false);
        }
        List<float[][]> out = new ArrayList<>();
        if (poly.size() < 3) return out;
        // 平移成 cell 局部坐标
        for (float[] v : poly) { v[0] -= cell[0]; v[1] -= cell[1]; v[2] -= cell[2]; }
        // 扇形三角化 → 退化四边形
        float[] v0 = poly.get(0);
        for (int i = 1; i < poly.size() - 1; i++) {
            float[] a = poly.get(i), b = poly.get(i + 1);
            out.add(new float[][]{ v0, a, b, b.clone() });
        }
        return out;
    }

    /** 只裁到给定盒子（不转成格子局部坐标），用于"允许模型微微超出 footprint"。 */
    public static List<float[][]> clipToBox(float[][] quad, double[] min, double[] max) {
        List<float[]> poly = new ArrayList<>();
        for (float[] v : quad) poly.add(v.clone());
        for (int axis = 0; axis < 3; axis++) {
            poly = clipPlane(poly, axis, (float) min[axis], true);
            poly = clipPlane(poly, axis, (float) max[axis], false);
        }
        List<float[][]> out = new ArrayList<>();
        if (poly.size() < 3) return out;
        float[] v0 = poly.get(0);
        for (int i = 1; i < poly.size() - 1; i++) {
            out.add(new float[][]{ v0.clone(), poly.get(i).clone(), poly.get(i + 1).clone(), poly.get(i + 1).clone() });
        }
        return out;
    }

    private static List<float[]> clipPlane(List<float[]> poly, int axis, float boundary, boolean keepGreater) {
        List<float[]> out = new ArrayList<>();
        if (poly.isEmpty()) return out;
        for (int i = 0; i < poly.size(); i++) {
            float[] cur = poly.get(i);
            float[] next = poly.get((i + 1) % poly.size());
            boolean curIn = inside(cur[axis], boundary, keepGreater);
            boolean nextIn = inside(next[axis], boundary, keepGreater);
            if (curIn) out.add(cur.clone());
            if (curIn != nextIn) {
                float d = next[axis] - cur[axis];
                float t = Math.abs(d) < 1e-6f ? 0 : (boundary - cur[axis]) / d;
                float[] m = new float[5];
                for (int k = 0; k < 5; k++) m[k] = cur[k] + t * (next[k] - cur[k]);
                out.add(m);
            }
        }
        return out;
    }

    private static boolean inside(float v, float boundary, boolean keepGreater) {
        return keepGreater ? v >= boundary : v <= boundary;
    }
}
