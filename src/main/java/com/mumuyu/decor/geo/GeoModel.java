package com.mumuyu.decor.geo;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** bedrock 几何模型（.geo.json）数据。 */
public final class GeoModel {
    public String identifier = "geometry.decor";
    public int texW = 64, texH = 64;
    public final List<Bone> bones = new ArrayList<>();

    public static final class Bone {
        public String name = "";
        public String parent = "";
        public float[] pivot = {0, 0, 0};
        public float[] rotation = {0, 0, 0};   // 绕 pivot 的欧拉角（度）
        public final List<Cube> cubes = new ArrayList<>();
        public final List<Bone> children = new ArrayList<>();
    }

    public static final class Cube {
        public float[] origin = {0, 0, 0};
        public float[] size = {0, 0, 0};
        public float[] rotation = {0, 0, 0};   // 绕 cube.pivot 的欧拉角
        public float[] pivot = {0, 0, 0};
        public float inflate = 0;
        public boolean mirror = false;
        /** 盒 UV 左上角 [x, y]；若为 null 则用 per-face UV */
        public float[] boxUv = null;
        public final LinkedHashMap<String, FaceUv> faces = new LinkedHashMap<>();
    }

    public static final class FaceUv {
        public float[] uv = {0, 0};        // 左上角
        public float[] uvSize = {0, 0};    // 宽高
    }
}
