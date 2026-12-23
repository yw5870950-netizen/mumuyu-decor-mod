package com.mumuyu.decor.cook;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** bbmodel 解析出的中间模型。 */
public final class RawModel {
    public final List<Quad> quads = new ArrayList<>();
    public final Map<Integer, Texture> textures = new LinkedHashMap<>();

    public static final class Quad {
        public int mat;
        public float[][] verts = new float[4][5];
        public float[] normal = { 0, 1, 0 };
        public int[] cell = null;
        public String part = "";
    }

    public static final class Texture {
        public String name;
        public int width = 16, height = 16;
        public int uvW = 16, uvH = 16;   // UV 所在的空间（Blockbench 的 uv_width/uv_height）
        public byte[] png = null;      // 内嵌
        public String sourcePath = ""; // 外部相对路径
    }
}
