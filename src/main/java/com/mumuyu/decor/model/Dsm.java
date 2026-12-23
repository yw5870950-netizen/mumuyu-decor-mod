package com.mumuyu.decor.model;

import java.util.List;

/** 烘焙后的模型数据。 */
public final class Dsm {
    public int[] size = { 1, 1, 1 };
    public List<Material> materials = new java.util.ArrayList<>();
    public List<Quad> quads = new java.util.ArrayList<>();   // 所有 quad，含 cell 标记
    public double[] boundsMin = { 0, 0, 0 };
    public double[] boundsMax = { 1, 1, 1 };

    public static final class Material {
        public String name;
        public String albedo;   // 精灵 id，如 "demo:block/lantern"
        public String render;
        public boolean shade = true;
    }

    public static final class Quad {
        public int mat;
        public float[][] verts = new float[4][5]; // [x,y,z,u,v]
        public float[] normal = { 0, 1, 0 };
        public String cull;      // north/east/south/west/up/down/none
        public boolean shade = true;
        public int tint = -1;
        /** 发光（全亮 + 无阴影），block_model 模式下用。 */
        public boolean emissive = false;
        public int[] cell = null; // [i,j,k]
    }
}
