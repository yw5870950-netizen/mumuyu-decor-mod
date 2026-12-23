package com.mumuyu.decor.geo;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 存储已解析并烘好的 bedrock 几何 + 效果元数据（按 namespace:blockId）。 */
public final class GeoModelRegistry {
    private static final Map<String, GeoModel> MODELS = new ConcurrentHashMap<>();
    private static final Map<String, GeoEffects.ModelData> DATA = new ConcurrentHashMap<>();

    private GeoModelRegistry() {}

    public static void put(String ns, String blockId, GeoModel m, boolean flipX, boolean flipU,
                           boolean glow, boolean collision, boolean sit, int[] size, int voxel) {
        String key = ns + ":" + blockId;
        MODELS.put(key, m);
        DATA.put(key, GeoEffects.analyze(m, size, flipX, flipU, glow, collision, sit, voxel));
    }

    public static GeoEffects.ModelData data(String ns, String blockId) {
        return DATA.get(ns + ":" + blockId);
    }

    public static List<GeoQuadBaker.Quad> quads(String ns, String blockId) {
        GeoEffects.ModelData d = DATA.get(ns + ":" + blockId);
        return d == null ? null : d.quads;
    }

    public static void clear() { MODELS.clear(); DATA.clear(); }
}
