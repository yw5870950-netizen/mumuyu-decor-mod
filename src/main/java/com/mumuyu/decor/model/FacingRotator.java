package com.mumuyu.decor.model;

import net.minecraft.core.Direction;

/** 绕方块中心 (0.5,0.5,0.5) 按朝向旋转四边形。 */
public final class FacingRotator {
    private FacingRotator() {}

    public static Dsm.Quad rotate(Dsm.Quad q, Direction facing) {
        float cosX = 1, sinX = 0, cosY = 1, sinY = 0;
        switch (facing) {
            case WEST:  cosY = 0; sinY = 1; break;
            case SOUTH: cosY = -1; sinY = 0; break;
            case EAST:  cosY = 0; sinY = -1; break;
            case UP:    cosX = 0; sinX = 1; break;
            case DOWN:  cosX = 0; sinX = -1; break;
            default: break;
        }
        Dsm.Quad r = new Dsm.Quad();
        r.mat = q.mat; r.tint = q.tint; r.shade = q.shade;
        for (int i = 0; i < 4; i++) {
            float[] p = q.verts[i].clone();
            p[0] -= 0.5f; p[1] -= 0.5f; p[2] -= 0.5f;
            if (cosX != 1 || sinX != 0) rotX(p, cosX, sinX);
            if (cosY != 1 || sinY != 0) rotY(p, cosY, sinY);
            p[0] += 0.5f; p[1] += 0.5f; p[2] += 0.5f;
            r.verts[i] = p;
        }
        float[] n = q.normal.clone();
        if (cosX != 1 || sinX != 0) rotX(n, cosX, sinX);
        if (cosY != 1 || sinY != 0) rotY(n, cosY, sinY);
        r.normal = n;
        r.cull = null;
        r.cell = q.cell;
        return r;
    }

    /** 绕 (0.5,0.5,0.5) 的 y 轴旋转任意角度（度）。 */
    public static Dsm.Quad rotateY(Dsm.Quad q, float degrees) {
        return rotateY(q, degrees, 0.5f, 0.5f);
    }

    /** 绕自定义水平中心 (cx, cz) 的 y 轴旋转任意角度（度）。 */
    public static Dsm.Quad rotateY(Dsm.Quad q, float degrees, float cx, float cz) {
        double a = Math.toRadians(degrees);
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        Dsm.Quad r = new Dsm.Quad();
        r.mat = q.mat; r.tint = q.tint; r.shade = q.shade; r.cell = q.cell; r.cull = null;
        for (int i = 0; i < 4; i++) {
            float[] p = q.verts[i].clone();
            p[0] -= cx; p[2] -= cz;
            float x = p[0] * c + p[2] * s;
            float z = -p[0] * s + p[2] * c;
            p[0] = x + cx; p[2] = z + cz;
            r.verts[i] = p;
        }
        float[] n = q.normal.clone();
        float nx = n[0] * c + n[2] * s, nz = -n[0] * s + n[2] * c;
        r.normal = new float[]{ nx, n[1], nz };
        return r;
    }

    private static void rotX(float[] p, float c, float s) {
        float y = p[1] * c - p[2] * s;
        float z = p[1] * s + p[2] * c;
        p[1] = y; p[2] = z;
    }
    private static void rotY(float[] p, float c, float s) {
        float x = p[0] * c + p[2] * s;
        float z = -p[0] * s + p[2] * c;
        p[0] = x; p[2] = z;
    }
}
