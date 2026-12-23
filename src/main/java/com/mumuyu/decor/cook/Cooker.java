package com.mumuyu.decor.cook;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mumuyu.decor.geo.GeoModel;
import com.mumuyu.decor.geo.GeoModelParser;
import com.mumuyu.decor.geo.GeoEffects;
import com.mumuyu.decor.geo.GeoModelRegistry;
import com.mumuyu.decor.geo.GeoQuadBaker;
import com.mumuyu.decor.DecorConfig;
import com.mumuyu.decor.model.Dsm;
import com.mumuyu.decor.model.DsmParser;
import com.mumuyu.decor.model.DsmRegistry;
import com.mumuyu.decor.pack.BlockDefinition;
import com.mumuyu.decor.pack.DecorPack;
import com.mumuyu.decor.pack.JsonUtil;
import com.mumuyu.decor.pack.PackRepo;
import net.minecraft.resources.ResourceLocation;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

/** 启动期把每个包的模型烘成 DSM，并生成资源文件。单个方块失败只跳过。 */
public final class Cooker {
    private static final Logger LOG = LogManager.getLogger("mumuyu_decor");

    public static Path generatedDir() {
        return com.mumuyu.decor.pack.PackScanner.baseDir().resolve("generated");
    }

    public static void cookAll() {
        DsmRegistry.INSTANCE.clear();
        Path gen = generatedDir();
        try {
            if (Files.isDirectory(gen)) deleteRecursively(gen);
            Files.createDirectories(gen);
        } catch (Exception e) { LOG.error("[mumuyu_decor] 无法创建 generated 目录: {}", e.getMessage()); return; }

        com.mumuyu.decor.pack.AtlasSprites.clear();
        Map<String, JsonArray> atlasSprites = new TreeMap<>();   // ns -> sprites
        for (DecorPack pack : PackRepo.INSTANCE.packs()) {
            for (BlockDefinition def : pack.blocks) {
                try { cookBlock(pack, def, gen, atlasSprites); }
                catch (Exception e) { pack.errors.add(def.id + " cook 失败: " + e.getMessage()); LOG.error("[mumuyu_decor] cook 失败 {}: {}", def.id, e.toString(), e); }
            }
        }
        com.mumuyu.decor.pack.LoadIssues.collect(PackRepo.INSTANCE.packs());
        // 写 atlas：必须放在 assets/minecraft/atlases/blocks.json，Forge 才会和其他包合并。
        // 放到自己命名空间（assets/<ns>/atlases/）是无效的 —— 那会变成一个独立图集。
        {
            JsonArray sources = new JsonArray();
            int count = 0;
            for (Map.Entry<String, JsonArray> e : atlasSprites.entrySet()) {
                for (var el : e.getValue()) {
                    JsonObject s = new JsonObject();
                    s.addProperty("type", "single");
                    s.addProperty("resource", el.getAsString());
                    sources.add(s);
                    count++;
                }
            }
            if (count > 0) {
                JsonObject atl = new JsonObject();
                atl.add("sources", sources);
                writeJson(gen.resolve("assets").resolve("minecraft").resolve("atlases").resolve("blocks.json"), atl);
                LOG.info("[mumuyu_decor] 图集清单写入 {} 张贴图", count);
            }
        }
        writeText(gen.resolve("assets").resolve("minecraft").resolve("texture.properties"), "format=lab-pbr/1.3\n");
        JsonObject mcmeta = new JsonObject();
        JsonObject packObj = new JsonObject();
        packObj.addProperty("pack_format", 15);
        packObj.addProperty("description", "Mumuyu's Decor generated");
        mcmeta.add("pack", packObj);
        writeJson(gen.resolve("pack.mcmeta"), mcmeta);
    }

    /** 有些 .geo.json 被导出成 main.json 之类的名字：按内容嗅探（含 minecraft:geometry 即按 geo 处理）。 */
    private static boolean isGeo(DecorPack pack, BlockDefinition def, String modelLower) {
        if (modelLower.endsWith(".geo.json")) return true;
        if (!modelLower.endsWith(".json")) return false;
        Path f = pack.root.resolve(def.model);
        if (!Files.isRegularFile(f)) return false;
        try (java.io.Reader r = Files.newBufferedReader(f, java.nio.charset.StandardCharsets.UTF_8)) {
            char[] buf = new char[8192];
            int n = r.read(buf);
            if (n <= 0) return false;
            return new String(buf, 0, n).contains("minecraft:geometry");
        } catch (Exception e) { return false; }
    }

    private static void cookBlock(DecorPack pack, BlockDefinition def, Path gen, Map<String, JsonArray> atlasSprites) throws Exception {
        String ns = pack.manifest.namespace;
        String modelName = def.id;
        // 非 geo 模型（bbmodel/blend/dsm/原版 json）本来就是方块模型渲染；geo 由描述文件决定
        def.useBlockModel = true;

        Dsm dsm;
        boolean skipSlice = false;   // bedrock 几何整体挂在 0 号格，不切片（避免截断模型）
        String model = def.model.toLowerCase();
        if (model.startsWith("models/") && model.endsWith(".dsm.json")) {
            dsm = DsmParser.parse(pack.root.resolve(def.model));
            dsm.size = def.size;
            for (Dsm.Material m : dsm.materials) addSprite(atlasSprites, ns, m.albedo);
        } else if (model.endsWith(".bbmodel")) {
            RawModel raw = BbModelParser.parse(pack.root.resolve(def.model));
            dsm = buildDsm(raw, pack, def, gen, atlasSprites);
        } else if (isGeo(pack, def, model)) {
            boolean geoBlockModel = DecorConfig.resolveBlockModel(def.render);
            def.useBlockModel = geoBlockModel;
            if (geoBlockModel) {
                // 实验路径：烘成方块模型（自定义 loader + 任意 BakedQuad）
                LOG.info("[mumuyu_decor] geo {}:{} -> block_model（来源：{}）", ns, def.id,
                        def.render == null || def.render.isEmpty() ? "全局配置" : "描述文件");
                dsm = buildGeoDsm(pack, def, gen, atlasSprites);
                skipSlice = true;
            } else {
                // 方块实体渲染
                LOG.info("[mumuyu_decor] geo {}:{} -> block_entity（来源：{}）", ns, def.id,
                        def.render == null || def.render.isEmpty() ? "全局配置" : "描述文件");
                cookGeoBlock(pack, def, gen, atlasSprites);
                return;
            }
        } else if (model.endsWith(".json")) {
            // 原版方块模型：直接透传给原版 ModelBakery/FaceBakery 加载，不经过自定义 UV 代码
            cookJsonBlock(pack, def, gen, atlasSprites);
            return;
        } else if (model.endsWith(".blend")) {
            RawModel raw = BlenderBridge.export(pack, def);
            dsm = buildDsm(raw, pack, def, gen, atlasSprites);
        } else {
            throw new IllegalArgumentException("不支持的模型格式: " + def.model);
        }

        // 切片（把整模切到各格）——若 quads 还没 cell 标记
        if (!skipSlice) dsm = slice(dsm, def.size);
        dsm.size = def.size;

        DsmRegistry.INSTANCE.put(pack.manifest.id, modelName, dsm);
        // 写 DSM 供调试
        writeJson(gen.resolve("dsm").resolve(ns).resolve(modelName + ".json"), toJson(dsm));

        ResourceGenerator.generate(pack, def, dsm, gen);
        def.cooked = true;
    }

    /** 允许模型超出 footprint 的最大距离（格）。 */
    private static final double OVERSHOOT = 0.5;

    /** 按质心把每个面归到某一格；顶点保留真实位置（可微微超出格子，不裁掉）。 */
    private static Dsm slice(Dsm dsm, int[] size) {
        double[] lo = { -OVERSHOOT, -OVERSHOOT, -OVERSHOOT };
        double[] hi = { size[0] + OVERSHOOT, size[1] + OVERSHOOT, size[2] + OVERSHOOT };
        List<Dsm.Quad> out = new ArrayList<>();
        for (Dsm.Quad q : dsm.quads) {
            for (float[][] piece : Slicer.clipToBox(q.verts, lo, hi)) {
                double cx = 0, cy = 0, cz = 0;
                for (float[] v : piece) { cx += v[0]; cy += v[1]; cz += v[2]; }
                int n = piece.length;
                int ci = clamp((int) Math.floor(cx / n), 0, size[0] - 1);
                int cj = clamp((int) Math.floor(cy / n), 0, size[1] - 1);
                int ck = clamp((int) Math.floor(cz / n), 0, size[2] - 1);
                for (float[] v : piece) { v[0] -= ci; v[1] -= cj; v[2] -= ck; }
                Dsm.Quad nq = new Dsm.Quad();
                nq.mat = q.mat; nq.normal = q.normal; nq.shade = q.shade; nq.tint = q.tint; nq.cull = q.cull;
                nq.verts = piece; nq.cell = new int[]{ ci, cj, ck };
                out.add(nq);
            }
        }
        dsm.quads = out;
        return dsm;
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    private static Dsm buildDsm(RawModel raw, DecorPack pack, BlockDefinition def, Path gen, Map<String, JsonArray> atlasSprites) throws Exception {
        String ns = pack.manifest.namespace;
        Dsm dsm = new Dsm();
        dsm.size = def.size;

        // 材质：贴图索引 → 精灵 id，并写贴图文件
        List<Integer> indices = new ArrayList<>(raw.textures.keySet());
        Collections.sort(indices);
        Map<Integer, Integer> idxToMat = new HashMap<>();
        java.util.Set<String> usedNames = new java.util.HashSet<>();
        for (int i = 0; i < indices.size(); i++) {
            int texIdx = indices.get(i);
            RawModel.Texture t = raw.textures.get(texIdx);
            String base = JsonUtil.sanitizeId(stripExt(t.name));
            String matName = base;
            int dup = 1;
            while (usedNames.contains(matName)) matName = base + "_" + (++dup);
            usedNames.add(matName);
            String sprite = ns + ":block/" + matName;
            Dsm.Material m = new Dsm.Material();
            m.name = matName; m.albedo = sprite; m.render = def.layer; m.shade = true;
            dsm.materials.add(m);
            idxToMat.put(texIdx, i);
            writeTexture(pack, def, matName, t, gen.resolve("assets").resolve(ns).resolve("textures").resolve("block"));
            addSprite(atlasSprites, ns, sprite);
        }
        // quads
        for (RawModel.Quad q : raw.quads) {
            Dsm.Quad dq = new Dsm.Quad();
            dq.mat = idxToMat.getOrDefault(q.mat, 0);
            dq.verts = q.verts; dq.normal = q.normal; dq.cull = "none"; dq.shade = true; dq.tint = -1; dq.cell = q.cell;
            dsm.quads.add(dq);
        }
        // bounds
        double[] mn = { Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE }, mx = { -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE };
        for (Dsm.Quad q : dsm.quads) for (float[] v : q.verts) for (int a = 0; a < 3; a++) { mn[a] = Math.min(mn[a], v[a]); mx[a] = Math.max(mx[a], v[a]); }
        // 归一化：水平居中到方块 footprint，底部贴 y=0
        double cx = (mn[0] + mx[0]) / 2.0, cz = (mn[2] + mx[2]) / 2.0;
        float dx = (float) (def.size[0] / 2.0 - cx);
        float dz = (float) (def.size[2] / 2.0 - cz);
        float dy = (float) (-mn[1]);
        if (dx != 0 || dy != 0 || dz != 0) {
            for (Dsm.Quad q : dsm.quads) for (float[] v : q.verts) { v[0] += dx; v[1] += dy; v[2] += dz; }
            mn[0] += dx; mx[0] += dx; mn[1] += dy; mx[1] += dy; mn[2] += dz; mx[2] += dz;
        }
        dsm.boundsMin = mn; dsm.boundsMax = mx;
        if (mx[0] > def.size[0] + OVERSHOOT + 0.01 || mx[1] > def.size[1] + OVERSHOOT + 0.01 || mx[2] > def.size[2] + OVERSHOOT + 0.01 || mn[0] < -OVERSHOOT - 0.01 || mn[1] < -0.01 || mn[2] < -OVERSHOOT - 0.01) {
            LOG.warn("[mumuyu_decor] {} 模型范围 x{}..{} y{}..{} z{}..{} 超出 size {}，超出部分会被裁掉（请调大 size）",
                    def.id, mn[0], mx[0], mn[1], mx[1], mn[2], mx[2], java.util.Arrays.toString(def.size));
        }
        LOG.info("[mumuyu_decor] cook {}: {} quads, bounds x{}..{} y{}..{} z{}..{}", def.id, dsm.quads.size(), mn[0], mx[0], mn[1], mx[1], mn[2], mx[2]);
        return dsm;
    }

    /** bedrock 几何（.geo.json）：解析并存入 GeoModelRegistry，贴图复制到 textures/decor/。 */
    /** 解析 + 注册 geo 模型（含命名前缀效果分析）。 */
    private static void registerGeoModel(DecorPack pack, BlockDefinition def, GeoModel gm) {
        boolean glow = "bones".equals(def.glow);
        boolean sit = "bones".equals(def.sit);
        boolean col = !"none".equals(def.collision);
        String ns = pack.manifest.namespace;
        GeoModelRegistry.put(ns, def.id, gm, def.flipX, def.flipU, glow, col, sit, def.size, def.voxel);
        GeoEffects.ModelData md = GeoModelRegistry.data(ns, def.id);
        if (md != null && (md.hasCollision || md.hasSit)) {
            LOG.info("[mumuyu_decor] geo {}:{} 骨骼效果：碰撞盒 {} 个，座位 {} 个",
                    ns, def.id, md.collision.size(), md.seats.size());
        }
    }

    /** 把 geo 模型的贴图规范化复制到 textures/decor/<id>.png。 */
    private static boolean copyGeoTexture(DecorPack pack, BlockDefinition def, Path dst) throws Exception {
        boolean ok = false;
        for (String dir : new String[]{ "source", "textures/block" }) {
            for (String ext : new String[]{ ".png", ".jpg", ".jpeg" }) {
                Path guess = pack.root.resolve(dir + "/" + def.id + ext);
                if (Files.isRegularFile(guess)) { try { if (ImageUtil.normalize(guess, dst)) { ok = true; break; } } catch (Exception ignored) {} }
            }
            if (ok) break;
        }
        if (!ok) {
            for (String dir : new String[]{ "source", "textures/block" }) {
                Path d = pack.root.resolve(dir);
                if (!Files.isDirectory(d)) continue;
                try (var stream = Files.list(d)) {
                    var png = stream.filter(p -> p.toString().toLowerCase().endsWith(".png")).findFirst();
                    if (png.isPresent()) { try { ok = ImageUtil.normalize(png.get(), dst); } catch (Exception ignored) {} }
                }
                if (ok) break;
            }
        }
        return ok;
    }

    /**
     * 实验路径：把 bedrock 几何烘成 Dsm（供 PackModelLoader/PackBakedModel 以方块模型渲染）。
     * geo 的四边形直接就能进 Dsm —— 它本来就是任意朝向的四边形，正好绕过原版模型的限制。
     * 整模挂在 0 号格（不切片），所以模型超出 footprint 也不会被截断。
     */
    private static Dsm buildGeoDsm(DecorPack pack, BlockDefinition def, Path gen, Map<String, JsonArray> atlasSprites) throws Exception {
        String ns = pack.manifest.namespace;
        GeoModel gm = GeoModelParser.parse(pack.root.resolve(def.model));
        registerGeoModel(pack, def, gm);

        Path texDir = gen.resolve("assets").resolve(ns).resolve("textures").resolve("decor");
        Files.createDirectories(texDir);
        Path dst = texDir.resolve(def.id + ".png");
        if (!copyGeoTexture(pack, def, dst)) throw new IllegalStateException("找不到贴图（source/<id>.png 或 textures/block/<id>.png）");
        int avg = computeAvgColor(dst);
        if (avg >= 0) def.avgRgb = avg;

        String sprite = ns + ":decor/" + def.id;
        addSprite(atlasSprites, ns, sprite);

        Dsm dsm = new Dsm();
        dsm.size = def.size;
        Dsm.Material m = new Dsm.Material();
        m.name = def.id; m.albedo = sprite; m.render = def.layer; m.shade = true;
        dsm.materials.add(m);

        GeoEffects.ModelData md = GeoModelRegistry.data(ns, def.id);
        java.util.List<GeoQuadBaker.Quad> quads = md != null ? md.quads : java.util.Collections.emptyList();
        double[] mn = { Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE };
        double[] mx = { -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE };
        for (GeoQuadBaker.Quad q : quads) {
            if (q.hidden) continue;   // 碰撞/座位标记骨骼不渲染
            Dsm.Quad dq = new Dsm.Quad();
            dq.mat = 0; dq.cull = "none"; dq.shade = true; dq.tint = -1;
            dq.emissive = q.emissive;
            dq.normal = new float[]{ q.normal[0], q.normal[1], q.normal[2] };
            for (int i = 0; i < 4; i++) {
                // geo 的 x/z 以模型中心为原点，方块模型需要以方块最小角为原点
                float vx = q.verts[i][0] + 0.5f;
                float vy = q.verts[i][1];
                float vz = q.verts[i][2] + 0.5f;
                dq.verts[i][0] = vx; dq.verts[i][1] = vy; dq.verts[i][2] = vz;
                dq.verts[i][3] = q.verts[i][3]; dq.verts[i][4] = q.verts[i][4];
                mn[0] = Math.min(mn[0], vx); mx[0] = Math.max(mx[0], vx);
                mn[1] = Math.min(mn[1], vy); mx[1] = Math.max(mx[1], vy);
                mn[2] = Math.min(mn[2], vz); mx[2] = Math.max(mx[2], vz);
            }
            dsm.quads.add(dq);
        }
        dsm.boundsMin = mn; dsm.boundsMax = mx;
        LOG.info("[mumuyu_decor] geo {}:{} -> 方块模型，quads={} bounds y {}..{}",
                ns, def.id, dsm.quads.size(), String.format("%.2f", mn[1]), String.format("%.2f", mx[1]));
        return dsm;
    }

    private static void cookGeoBlock(DecorPack pack, BlockDefinition def, Path gen, Map<String, JsonArray> atlasSprites) throws Exception {
        String ns = pack.manifest.namespace;
        GeoModel gm = GeoModelParser.parse(pack.root.resolve(def.model));
        registerGeoModel(pack, def, gm);

        Path texDir = gen.resolve("assets").resolve(ns).resolve("textures").resolve("decor");
        Files.createDirectories(texDir);
        Path dst = texDir.resolve(def.id + ".png");

        boolean ok = false;
        for (String dir : new String[]{ "source", "textures/block" }) {
            for (String ext : new String[]{ ".png", ".jpg", ".jpeg" }) {
                Path guess = pack.root.resolve(dir + "/" + def.id + ext);
                if (Files.isRegularFile(guess)) { try { if (ImageUtil.normalize(guess, dst)) { ok = true; break; } } catch (Exception ignored) {} }
            }
            if (ok) break;
        }
        if (!ok) {
            for (String dir : new String[]{ "source", "textures/block" }) {
                Path d = pack.root.resolve(dir);
                if (!Files.isDirectory(d)) continue;
                try (var stream = Files.list(d)) {
                    var png = stream.filter(p -> p.toString().toLowerCase().endsWith(".png")).findFirst();
                    if (png.isPresent()) { try { ok = ImageUtil.normalize(png.get(), dst); } catch (Exception ignored) {} }
                }
                if (ok) break;
            }
        }
        if (!ok) throw new IllegalStateException("找不到贴图（source/<id>.png 或 textures/block/<id>.png）");
        int avg = computeAvgColor(dst);
        if (avg >= 0) def.avgRgb = avg;
        LOG.info("[mumuyu_decor] cook geo {}:{} bones={} tex={}", ns, def.id, gm.bones.size(), dst.getFileName());

        // 方块不可见（空模型 + 空 blockstate），物品用平面图标
        Path assets = gen.resolve("assets").resolve(ns);
        JsonObject empty = new JsonObject(); empty.add("elements", new JsonArray());
        writeJson(assets.resolve("models").resolve("block").resolve(def.id + "_empty.json"), empty);

        JsonObject variants = new JsonObject();
        int parts = def.partCount();
        boolean multi = parts > 1;
        boolean rot = !"none".equals(def.rotation);
        for (int p = 0; p < (multi ? parts : 1); p++) {
            for (int rr = 0; rr < (rot ? (def.rotationStep == 90 ? 4 : 8) : 1); rr++) {
                StringBuilder key = new StringBuilder();
                if (multi) key.append("part=").append(p);
                if (rot) { if (key.length() > 0) key.append(","); key.append("rotation=").append(rr); }
                JsonObject v = new JsonObject(); v.addProperty("model", ns + ":block/" + def.id + "_empty");
                variants.add(key.toString(), v);
            }
        }
        JsonObject bs = new JsonObject(); bs.add("variants", variants);
        writeJson(assets.resolve("blockstates").resolve(def.id + ".json"), bs);

        // 物品栏：3D 预览（走自定义 loader，和方块渲染方式无关）
        String spriteId = ns + ":decor/" + def.id;
        addSprite(atlasSprites, ns, spriteId);
        GeoEffects.ModelData md = GeoModelRegistry.data(ns, def.id);
        Dsm itemDsm = buildItemDsm(def, md != null ? md.quads : java.util.Collections.emptyList(), spriteId);
        String itemModelName = def.id + "_item";
        DsmRegistry.INSTANCE.put(pack.manifest.id, itemModelName, itemDsm);
        double spanX = itemDsm.boundsMax[0] - itemDsm.boundsMin[0];
        double spanY = itemDsm.boundsMax[1] - itemDsm.boundsMin[1];
        double spanZ = itemDsm.boundsMax[2] - itemDsm.boundsMin[2];
        double maxSpan = Math.max(0.05, Math.max(spanX, Math.max(spanY, spanZ)));
        JsonObject im = new JsonObject();
        im.addProperty("loader", "mumuyu_decor:pack_model");
        im.addProperty("pack", pack.manifest.id);
        im.addProperty("model", itemModelName);
        im.addProperty("scale", (float) (0.85 / maxSpan));   // 缩放到能装进物品格
        JsonArray irot = new JsonArray();
        irot.add((float) def.itemRotation[0]);
        irot.add((float) def.itemRotation[1] + 180f);        // 和世界内一致：正面朝向观察者
        irot.add((float) def.itemRotation[2]);
        im.add("rotation", irot);
        JsonObject itex = new JsonObject(); itex.addProperty("0", spriteId);
        im.add("textures", itex);
        im.add("display", blockItemDisplay());   // 原版 block/block 标准显示变换
        writeJson(assets.resolve("models").resolve("item").resolve(def.id + ".json"), im);

        JsonObject en = new JsonObject(), zh = new JsonObject();
        en.addProperty("block." + ns + "." + def.id, def.nameEn);
        zh.addProperty("block." + ns + "." + def.id, def.nameZh);
        writeJson(assets.resolve("lang").resolve("en_us.json"), en);
        writeJson(assets.resolve("lang").resolve("zh_cn.json"), zh);

        def.cooked = true;
    }

    /** 原版 block/block 的 display 变换，让 3D 物品在手里/地上/栏里都正常。 */
    private static JsonObject blockItemDisplay() {
        JsonObject d = new JsonObject();
        d.add("gui", transform(new float[]{ 30, 225, 0 }, new float[]{ 0, 0, 0 }, new float[]{ 0.625f, 0.625f, 0.625f }));
        d.add("ground", transform(new float[]{ 0, 0, 0 }, new float[]{ 0, 3, 0 }, new float[]{ 0.25f, 0.25f, 0.25f }));
        d.add("fixed", transform(new float[]{ 0, 0, 0 }, new float[]{ 0, 0, 0 }, new float[]{ 0.5f, 0.5f, 0.5f }));
        d.add("thirdperson_righthand", transform(new float[]{ 75, 45, 0 }, new float[]{ 0, 2.5f, 0 }, new float[]{ 0.375f, 0.375f, 0.375f }));
        d.add("thirdperson_lefthand", transform(new float[]{ 75, 45, 0 }, new float[]{ 0, 2.5f, 0 }, new float[]{ 0.375f, 0.375f, 0.375f }));
        d.add("firstperson_righthand", transform(new float[]{ 0, 45, 0 }, new float[]{ 0, 0, 0 }, new float[]{ 0.4f, 0.4f, 0.4f }));
        d.add("firstperson_lefthand", transform(new float[]{ 0, 45, 0 }, new float[]{ 0, 0, 0 }, new float[]{ 0.4f, 0.4f, 0.4f }));
        return d;
    }

    private static JsonObject transform(float[] rot, float[] trans, float[] scale) {
        JsonObject o = new JsonObject();
        JsonArray r = new JsonArray(); for (float v : rot) r.add(v); o.add("rotation", r);
        JsonArray t = new JsonArray(); for (float v : trans) t.add(v); o.add("translation", t);
        JsonArray s = new JsonArray(); for (float v : scale) s.add(v); o.add("scale", s);
        return o;
    }

    /** 物品栏用的模型：把整个模型居中到 (0.5,0.5,0.5)，方便 GUI 缩放显示。 */
    private static Dsm buildItemDsm(BlockDefinition def, java.util.List<GeoQuadBaker.Quad> quads, String sprite) {
        Dsm dsm = new Dsm();
        dsm.size = new int[]{ 1, 1, 1 };
        Dsm.Material m = new Dsm.Material();
        m.name = def.id; m.albedo = sprite; m.render = def.layer; m.shade = true;
        dsm.materials.add(m);

        double mnx = Double.MAX_VALUE, mny = Double.MAX_VALUE, mnz = Double.MAX_VALUE;
        double mxx = -Double.MAX_VALUE, mxy = -Double.MAX_VALUE, mxz = -Double.MAX_VALUE;
        java.util.List<Dsm.Quad> list = new java.util.ArrayList<>();
        for (GeoQuadBaker.Quad q : quads) {
            if (q.hidden) continue;   // 碰撞/座位标记不显示在物品里
            Dsm.Quad dq = new Dsm.Quad();
            dq.mat = 0; dq.cull = "none"; dq.shade = true; dq.tint = -1;
            dq.normal = new float[]{ q.normal[0], q.normal[1], q.normal[2] };
            for (int i = 0; i < 4; i++) {
                float vx = q.verts[i][0] + 0.5f, vy = q.verts[i][1], vz = q.verts[i][2] + 0.5f;
                dq.verts[i][0] = vx; dq.verts[i][1] = vy; dq.verts[i][2] = vz;
                dq.verts[i][3] = q.verts[i][3]; dq.verts[i][4] = q.verts[i][4];
                mnx = Math.min(mnx, vx); mxx = Math.max(mxx, vx);
                mny = Math.min(mny, vy); mxy = Math.max(mxy, vy);
                mnz = Math.min(mnz, vz); mxz = Math.max(mxz, vz);
            }
            list.add(dq);
        }
        if (!list.isEmpty()) {
            float dx = (float) (0.5 - (mnx + mxx) / 2.0);
            float dy = (float) (0.5 - (mny + mxy) / 2.0);
            float dz = (float) (0.5 - (mnz + mxz) / 2.0);
            for (Dsm.Quad dq : list) for (float[] v : dq.verts) { v[0] += dx; v[1] += dy; v[2] += dz; }
            mnx += dx; mxx += dx; mny += dy; mxy += dy; mnz += dz; mxz += dz;
        }
        dsm.quads = list;
        dsm.boundsMin = new double[]{ mnx, mny, mnz };
        dsm.boundsMax = new double[]{ mxx, mxy, mxz };
        return dsm;
    }

    /** 从贴图算平均色（忽略透明像素），给 DH 的 LOD 色块用。 */
    private static int computeAvgColor(java.nio.file.Path png) {
        try {
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(png.toFile());
            if (img == null) return -1;
            long r = 0, g = 0, bl = 0, n = 0;
            int stepX = Math.max(1, img.getWidth() / 64), stepY = Math.max(1, img.getHeight() / 64);
            for (int y = 0; y < img.getHeight(); y += stepY)
                for (int x = 0; x < img.getWidth(); x += stepX) {
                    int argb = img.getRGB(x, y);
                    if (((argb >>> 24) & 0xFF) < 128) continue;
                    r += (argb >> 16) & 0xFF; g += (argb >> 8) & 0xFF; bl += argb & 0xFF; n++;
                }
            if (n == 0) return -1;
            return (int) ((r / n) << 16 | (g / n) << 8 | (bl / n));
        } catch (Throwable t) { return -1; }
    }

    /** 原版方块模型（.json）：透传加载。重映射贴图进图集，其余交给原版。 */
    private static void cookJsonBlock(DecorPack pack, BlockDefinition def, Path gen, Map<String, JsonArray> atlasSprites) throws Exception {
        String ns = pack.manifest.namespace;
        String id = def.id;
        Path src = pack.root.resolve(def.model);
        JsonObject model = JsonUtil.GSON.fromJson(Files.readString(src), JsonObject.class);

        // 1) 重映射 textures：本地贴图 -> ns:block/<材质名>
        if (model.has("textures") && model.get("textures").isJsonObject()) {
            JsonObject texObj = model.getAsJsonObject("textures");
            for (Map.Entry<String, JsonElement> e : new ArrayList<>(texObj.entrySet())) {
                if (!e.getValue().isJsonPrimitive()) continue;
                String v = e.getValue().getAsString();
                if (v.startsWith("#") || v.startsWith("minecraft:")) continue;
                String mat = materialName(v);
                String sprite = ns + ":block/" + mat;
                addSprite(atlasSprites, ns, sprite);
                writeJsonTexture(pack, mat, gen.resolve("assets").resolve(ns).resolve("textures").resolve("block"));
                e.setValue(new JsonPrimitive(ns + ":block/" + mat));
            }
        }

        Path assets = gen.resolve("assets").resolve(ns);
        // 2) 模型：直接写为原版模型文件
        writeJson(assets.resolve("models").resolve("block").resolve(id + ".json"), model);

        // 3) blockstate：枚举 part × rotation 全部组合；多格时 model 只在 part=0，其余空模型
        JsonObject variants = new JsonObject();
        int parts = def.partCount();
        boolean multi = parts > 1;
        boolean rot = !"none".equals(def.rotation);
        for (int p = 0; p < (multi ? parts : 1); p++) {
            for (int r = 0; r < (rot ? (def.rotationStep == 90 ? 4 : 8) : 1); r++) {
                StringBuilder key = new StringBuilder();
                if (multi) key.append("part=").append(p);
                if (rot) { if (key.length() > 0) key.append(","); key.append("rotation=").append(r); }
                JsonObject v = new JsonObject();
                v.addProperty("model", (multi && p != 0) ? (ns + ":block/" + id + "_empty") : (ns + ":block/" + id));
                if (rot) { int y = (def.rotationStep == 90 ? r : r / 2) * 90; if (y != 0) v.addProperty("y", y); }
                variants.add(key.toString(), v);
            }
        }
        if (multi) {
            JsonObject empty = new JsonObject(); empty.add("elements", new JsonArray());
            writeJson(assets.resolve("models").resolve("block").resolve(id + "_empty.json"), empty);
        }
        JsonObject bs = new JsonObject(); bs.add("variants", variants);
        writeJson(assets.resolve("blockstates").resolve(id + ".json"), bs);

        // 4) 物品模型
        JsonObject im = new JsonObject(); im.addProperty("parent", ns + ":block/" + id);
        writeJson(assets.resolve("models").resolve("item").resolve(id + ".json"), im);

        // 5) lang
        JsonObject en = new JsonObject(), zh = new JsonObject();
        en.addProperty("block." + ns + "." + id, def.nameEn);
        zh.addProperty("block." + ns + "." + id, def.nameZh);
        writeJson(assets.resolve("lang").resolve("en_us.json"), en);
        writeJson(assets.resolve("lang").resolve("zh_cn.json"), zh);

        def.cooked = true;
    }

    /** 纹理位置 "ns:path" -> 材质名（path 最后一段，去掉目录/扩展名） */
    private static String materialName(String loc) {
        String p = loc.contains(":") ? loc.substring(loc.indexOf(':') + 1) : loc;
        int slash = p.lastIndexOf('/');
        if (slash >= 0) p = p.substring(slash + 1);
        int dot = p.lastIndexOf('.');
        if (dot > 0) p = p.substring(0, dot);
        return JsonUtil.sanitizeId(p);
    }

    private static void writeJsonTexture(DecorPack pack, String mat, Path texDir) {
        try { Files.createDirectories(texDir); } catch (Exception ignored) {}
        Path dst = texDir.resolve(mat + ".png");
        for (String dir : new String[]{ "textures/block", "source" }) {
            for (String ext : new String[]{ ".png", ".jpg", ".jpeg" }) {
                Path guess = pack.root.resolve(dir + "/" + mat + ext);
                if (Files.isRegularFile(guess)) {
                    try { ImageUtil.normalize(guess, dst); return; } catch (Exception ignored) {}
                }
            }
        }
        throw new IllegalStateException("贴图无法解析: " + mat);
    }

    private static void writeTexture(DecorPack pack, BlockDefinition def, String matName, RawModel.Texture t, Path texDir) {
        try { java.nio.file.Files.createDirectories(texDir); } catch (Exception ignored) {}
        Path dst = texDir.resolve(matName + ".png");
        BlockDefinition.TexRef ref = def.textures.get(matName);
        // 材质名对不上时：若物品描述里只声明了一个贴图，直接用它
        if (ref == null && def.textures.size() == 1) ref = def.textures.values().iterator().next();
        boolean ok = false;
        try {
            // 优先使用模型内嵌贴图（它和模型 UV 是配套的），描述文件里的 textures 作为后备/覆盖
            if (t != null && t.png != null) {
                ok = ImageUtil.writeBase64Png("data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(t.png), dst);
            }
            if (!ok && ref != null && !ref.albedo.isEmpty()) ok = ImageUtil.normalize(pack.root.resolve(ref.albedo), dst);
            if (!ok && t != null && !t.sourcePath.isEmpty()) ok = ImageUtil.normalize(pack.root.resolve(t.sourcePath), dst);
            else {
                for (String dir : new String[]{ "textures/block", "source" }) {
                    for (String ext : new String[]{ ".png", ".jpg", ".jpeg" }) {
                        Path guess = pack.root.resolve(dir + "/" + matName + ext);
                        if (Files.isRegularFile(guess)) { ok = ImageUtil.normalize(guess, dst); break; }
                    }
                    if (ok) break;
                }
            }
        } catch (Exception ignored) {}
        if (!ok) throw new IllegalStateException("贴图无法解析: " + matName);
        // PBR 同伴
        try {
            if (ref != null) {
                if (!ref.normal.isEmpty()) ImageUtil.normalize(pack.root.resolve(ref.normal), texDir.resolve(matName + "_n.png"));
                if (!ref.specular.isEmpty()) ImageUtil.normalize(pack.root.resolve(ref.specular), texDir.resolve(matName + "_s.png"));
            } else if (!t.sourcePath.isEmpty()) {
                Path base = pack.root.resolve(t.sourcePath);
                copyIfExists(Paths.get(base.toString().replaceFirst("\\.(png|jpe?g)$", "_n.png")), texDir.resolve(matName + "_n.png"));
                copyIfExists(Paths.get(base.toString().replaceFirst("\\.(png|jpe?g)$", "_s.png")), texDir.resolve(matName + "_s.png"));
            }
        } catch (Exception ignored) {}
    }

    private static void copyIfExists(Path src, Path dst) {
        try { if (Files.isRegularFile(src)) ImageUtil.normalize(src, dst); } catch (Exception ignored) {}
    }

    private static void addSprite(Map<String, JsonArray> atlas, String ns, String sprite) {
        atlas.computeIfAbsent(ns, k -> new JsonArray()).add(sprite);
        // 同时登记到拼接事件用的注册表（真正生效的是这个）
        com.mumuyu.decor.pack.AtlasSprites.add(sprite);
    }

    private static String stripExt(String n) { int i = n.lastIndexOf('.'); return i > 0 ? n.substring(0, i) : n; }

    private static JsonObject toJson(Dsm dsm) {
        JsonObject o = new JsonObject();
        o.addProperty("dsm", 1);
        JsonArray sz = new JsonArray(); for (int s : dsm.size) sz.add(s); o.add("size", sz);
        JsonArray mats = new JsonArray();
        for (Dsm.Material m : dsm.materials) { JsonObject mo = new JsonObject(); mo.addProperty("name", m.name); mo.addProperty("albedo", m.albedo); mo.addProperty("render", m.render); mo.addProperty("shade", m.shade); mats.add(mo); }
        o.add("materials", mats);
        JsonArray qs = new JsonArray();
        for (Dsm.Quad q : dsm.quads) {
            JsonObject qo = new JsonObject();
            qo.addProperty("mat", q.mat);
            JsonArray vs = new JsonArray(); for (float[] v : q.verts) { JsonArray vv = new JsonArray(); for (float f : v) vv.add(f); vs.add(vv); } qo.add("verts", vs);
            JsonArray n = new JsonArray(); for (float f : q.normal) n.add(f); qo.add("normal", n);
            qo.addProperty("cull", q.cull); qo.addProperty("shade", q.shade); qo.addProperty("tint", q.tint);
            if (q.cell != null) { JsonArray c = new JsonArray(); for (int f : q.cell) c.add(f); qo.add("cell", c); }
            qs.add(qo);
        }
        o.add("quads", qs);
        return o;
    }

    static void writeJson(Path p, JsonObject o) {
        try { Files.createDirectories(p.getParent()); try (Writer w = Files.newBufferedWriter(p, StandardCharsets.UTF_8)) { JsonUtil.GSON.toJson(o, w); } } catch (Exception e) { LOG.warn("[mumuyu_decor] 写文件失败 {}: {}", p, e.getMessage()); }
    }
    static void writeText(Path p, String s) {
        try { Files.createDirectories(p.getParent()); Files.write(p, s.getBytes(StandardCharsets.UTF_8)); } catch (Exception e) { LOG.warn("[mumuyu_decor] 写文件失败 {}: {}", p, e.getMessage()); }
    }
    static void deleteRecursively(Path dir) throws Exception {
        try (var s = Files.walk(dir)) { s.sorted(Comparator.reverseOrder()).forEach(p -> { try { Files.deleteIfExists(p); } catch (Exception ignored) {} }); }
    }
}
