package com.mumuyu.decor.pack;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraftforge.fml.loading.FMLPaths;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 扫描 config/mumuyu_decor/{custom,import}，加载装饰包。单个包/物品出错只跳过，不抛异常。 */
public final class PackScanner {
    private static final Logger LOG = LogManager.getLogger("mumuyu_decor");

    public static List<DecorPack> scan() {
        Path base = baseDir();
        try {
            java.nio.file.Files.createDirectories(base.resolve("custom"));
            java.nio.file.Files.createDirectories(base.resolve("import"));
        } catch (Exception ignored) {}
        List<DecorPack> packs = new ArrayList<>();
        scanDir(base.resolve("custom"), false, packs);
        scanDir(base.resolve("import"), true, packs);
        packs.sort(Comparator.comparingInt(p -> p.manifest.loadOrder));
        return packs;
    }

    public static Path baseDir() {
        String cfg = com.mumuyu.decor.DecorConfig.packsDir();
        try {
            Path p = Paths.get(cfg);
            if (p.isAbsolute()) return p;
            return FMLPaths.CONFIGDIR.get().resolve(cfg);
        } catch (Exception e) { return FMLPaths.CONFIGDIR.get().resolve("mumuyu_decor"); }
    }

    private static void scanDir(Path dir, boolean importMode, List<DecorPack> out) {
        if (!Files.isDirectory(dir)) return;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
            for (Path p : ds) {
                if (Files.isDirectory(p)) {
                    loadFolder(p, importMode, out);
                } else if (p.getFileName().toString().toLowerCase().endsWith(".zip")) {
                    // 解压到 cache，再当文件夹加载
                    Path cache = dir.resolveSibling("cache").resolve(stripExt(p.getFileName().toString()));
                    try {
                        ZipUtil.extract(p, cache);
                        loadFolder(cache, importMode, out);
                    } catch (Exception e) { LOG.warn("[mumuyu_decor] 解压失败 {}: {}", p.getFileName(), e.getMessage()); }
                }
            }
        } catch (IOException e) { LOG.warn("[mumuyu_decor] 扫描失败 {}: {}", dir, e.getMessage()); }
    }

    private static void loadFolder(Path root, boolean importMode, List<DecorPack> out) {
        try {
            Path manifestFile = root.resolve("mumuyu_decor.json");
            PackManifest manifest;
            if (Files.isRegularFile(manifestFile)) {
                JsonObject mo = parse(manifestFile);
                manifest = new PackManifest(mo);
                String rawId = JsonUtil.str(mo, "id", "pack");
                if (!manifest.id.equals(JsonUtil.sanitizeId(rawId))) {
                    LOG.warn("[mumuyu_decor] 包 \"{}\" 的 id \"{}\" 含非法字符，已按 \"{}\" 处理（id 只能用英文小写/数字/下划线等）",
                            root.getFileName(), rawId, manifest.id);
                }
            } else if (importMode) {
                manifest = PackManifest.defaults(sanitizeDirName(root));
            } else {
                // custom 目录必须有清单，否则跳过（可能是别的文件夹）
                if (!hasBlockDefs(root) && !hasModels(root)) return;
                manifest = PackManifest.defaults(sanitizeDirName(root));
            }
            DecorPack pack = new DecorPack(root, manifest);
            loadBlocks(pack, root.resolve("blocks"), importMode);
            if (pack.blocks.isEmpty()) {
                if (!importMode) return;
                // import 模式：从根目录模型自动生成一个物品
                loadBareImport(pack, root);
            }
            out.add(pack);
            LOG.info("[mumuyu_decor] 加载包 {}：{} 个物品，{} 个错误", pack.manifest.id, pack.blocks.size(), pack.errors.size());
        } catch (Exception e) {
            LOG.error("[mumuyu_decor] 加载包 {} 失败: {}", root.getFileName(), e.toString());
        }
    }

    private static boolean hasBlockDefs(Path root) { return Files.isDirectory(root.resolve("blocks")); }
    private static boolean hasModels(Path root) { return Files.isDirectory(root.resolve("models")) || Files.isDirectory(root.resolve("source")); }

    private static void loadBlocks(DecorPack pack, Path blocksDir, boolean importMode) {
        if (!Files.isDirectory(blocksDir)) return;
        List<Path> files = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(blocksDir, "*.json")) { for (Path p : ds) files.add(p); } catch (IOException ignored) {}
        files.sort(Comparator.comparing(p -> p.getFileName().toString()));
        for (Path f : files) {
            try {
                JsonElement e = parse(f);
                if (e.isJsonArray()) {
                    for (JsonElement el : e.getAsJsonArray()) addBlock(pack, el.getAsJsonObject());
                } else {
                    addBlock(pack, e.getAsJsonObject());
                }
            } catch (Exception ex) {
                pack.errors.add("块定义解析失败 " + f.getFileName() + ": " + ex.getMessage());
            }
        }
    }

    private static void addBlock(DecorPack pack, JsonObject o) {
        BlockDefinition def = new BlockDefinition(o);
        if (def.id.isEmpty()) { pack.errors.add("块缺少 id，已跳过"); return; }
        if (def.model.isEmpty()) { pack.errors.add(def.id + " 缺少 model，已跳过"); return; }
        // 关键文件存在性：模型必须能找到（source/*.bbmodel/.blend 或 models/*.dsm.json）
        if (!def.model.startsWith("models/")) {
            Path modelPath = pack.root.resolve(def.model);
            if (!Files.isRegularFile(modelPath)) { pack.errors.add(def.id + " 模型文件缺失: " + def.model + "，已跳过"); return; }
        }
        pack.blocks.add(def);
    }

    /** import 模式裸目录：目录里放 .bbmodel/.blend + 贴图，自动生成一个物品。 */
    private static void loadBareImport(DecorPack pack, Path root) {
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(root)) {
            Path model = null;
            for (Path p : ds) {
                String n = p.getFileName().toString().toLowerCase();
                if (Files.isRegularFile(p) && (n.endsWith(".bbmodel") || n.endsWith(".blend"))) { model = p; break; }
            }
            if (model == null) { pack.errors.add("import 目录里没有 .bbmodel/.blend，跳过"); return; }
            String base = stripExt(model.getFileName().toString());
            JsonObject o = new JsonObject();
            o.addProperty("id", JsonUtil.sanitizeId(base));
            JsonObject nm = new JsonObject();
            nm.addProperty("zh_cn", base);
            nm.addProperty("en_us", base);
            o.add("name", nm);
            o.addProperty("model", "source/" + model.getFileName().toString());
            // 贴图自动按材质名猜 textures/block/<材质名>.*
            BlockDefinition def = new BlockDefinition(o);
            pack.blocks.add(def);
        } catch (IOException e) { pack.errors.add("扫描 import 目录失败: " + e.getMessage()); }
    }

    private static String sanitizeDirName(Path root) {
        String s = root.getFileName() == null ? "pack" : root.getFileName().toString();
        String id = JsonUtil.sanitizeId(s);
        if (id.isEmpty()) id = "pack";
        return id;
    }

    private static String stripExt(String n) { int i = n.lastIndexOf('.'); return i > 0 ? n.substring(0, i) : n; }

    private static JsonObject parse(Path f) throws IOException {
        try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }
}
