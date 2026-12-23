package com.mumuyu.decor.client.dh;

import com.google.gson.*;
import com.mumuyu.decor.block.DecorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端缓存「哪里放着装饰方块」。
 * 远处（区块未加载）没有任何方块数据，所以必须在近距离看到过之后记下来，
 * 供 DH 在 LOD 距离用盒子近似渲染。
 */
public final class DecorDhCache {
    private DecorDhCache() {}

    public static final class Entry {
        public int x, y, z;
        public int rgb;
        public int sx, sy, sz;
        public Entry() {}
        public Entry(int x, int y, int z, int rgb, int sx, int sy, int sz) {
            this.x = x; this.y = y; this.z = z; this.rgb = rgb;
            this.sx = sx; this.sy = sy; this.sz = sz;
        }
    }

    private static final Map<Long, Entry> ENTRIES = new ConcurrentHashMap<>();
    public static volatile boolean dirty = true;

    public static Collection<Entry> entries() { return ENTRIES.values(); }
    public static int size() { return ENTRIES.size(); }

    public static void clear() { ENTRIES.clear(); dirty = true; }

    private static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (y & 0xFFF) << 26) | (z & 0x3FFFFFF);
    }

    public static void remove(int x, int y, int z) {
        if (ENTRIES.remove(key(x, y, z)) != null) dirty = true;
    }

    /** 扫一个区块：只处理调色板里真的含装饰方块的 section。 */
    public static void scanChunk(LevelChunk chunk) {
        LevelChunkSection[] secs = chunk.getSections();
        int baseX = chunk.getPos().getMinBlockX(), baseZ = chunk.getPos().getMinBlockZ();
        boolean changed = false;
        for (int si = 0; si < secs.length; si++) {
            LevelChunkSection sec = secs[si];
            if (sec == null || sec.hasOnlyAir()) continue;
            if (!sec.maybeHas(st -> st.getBlock() instanceof DecorBlock)) continue;
            int baseY = chunk.getLevel().getMinBuildHeight() + (si << 4);
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
                BlockState st = sec.getBlockState(x, y, z);
                if (!(st.getBlock() instanceof DecorBlock db)) continue;
                if (db.PART != null && st.hasProperty(db.PART) && st.getValue(db.PART) != 0) continue;
                int wx = baseX + x, wy = baseY + y, wz = baseZ + z;
                int rgb = db.def.avgRgb >= 0 ? db.def.avgRgb : 0x9A9A9A;
                int[] sz = db.def.size;
                Entry old = ENTRIES.get(key(wx, wy, wz));
                if (old == null || old.rgb != rgb) {
                    ENTRIES.put(key(wx, wy, wz), new Entry(wx, wy, wz, rgb, sz[0], sz[1], sz[2]));
                    changed = true;
                }
            }
        }
        if (changed) dirty = true;
    }

    // ---------- 持久化 ----------
    public static void save(Path file) {
        try {
            Files.createDirectories(file.getParent());
            JsonArray arr = new JsonArray();
            for (Entry e : ENTRIES.values()) {
                JsonObject o = new JsonObject();
                o.addProperty("x", e.x); o.addProperty("y", e.y); o.addProperty("z", e.z);
                o.addProperty("rgb", e.rgb);
                o.addProperty("sx", e.sx); o.addProperty("sy", e.sy); o.addProperty("sz", e.sz);
                arr.add(o);
            }
            try (var w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                new GsonBuilder().create().toJson(arr, w);
            }
        } catch (Throwable ignored) {}
    }

    public static void load(Path file) {
        clear();
        if (!Files.isRegularFile(file)) return;
        try {
            JsonArray arr = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonArray();
            for (JsonElement el : arr) {
                JsonObject o = el.getAsJsonObject();
                int x = o.get("x").getAsInt(), y = o.get("y").getAsInt(), z = o.get("z").getAsInt();
                int rgb = o.get("rgb").getAsInt();
                int sx = o.has("sx") ? o.get("sx").getAsInt() : 1;
                int sy = o.has("sy") ? o.get("sy").getAsInt() : 1;
                int sz = o.has("sz") ? o.get("sz").getAsInt() : 1;
                ENTRIES.put(key(x, y, z), new Entry(x, y, z, rgb, sx, sy, sz));
            }
            dirty = true;
        } catch (Throwable ignored) {}
    }
}
