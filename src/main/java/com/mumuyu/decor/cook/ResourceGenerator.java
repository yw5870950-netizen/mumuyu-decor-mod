package com.mumuyu.decor.cook;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mumuyu.decor.model.Dsm;
import com.mumuyu.decor.pack.BlockDefinition;
import com.mumuyu.decor.pack.DecorPack;

import java.nio.file.Path;

/** 生成 blockstate / block model / item model / lang / recipe。 */
public final class ResourceGenerator {
    private ResourceGenerator() {}

    public static void generate(DecorPack pack, BlockDefinition def, Dsm dsm, Path gen) {
        String ns = pack.manifest.namespace;
        String id = def.id;
        Path assets = gen.resolve("assets").resolve(ns);

        // blockstate
        JsonObject variants = new JsonObject();
        JsonObject variant = new JsonObject();
        variant.addProperty("model", ns + ":block/" + id);
        variants.add("", variant);
        JsonObject bs = new JsonObject(); bs.add("variants", variants);
        Cooker.writeJson(assets.resolve("blockstates").resolve(id + ".json"), bs);

        // block model（带 textures 映射）
        JsonObject bm = new JsonObject();
        bm.addProperty("loader", "mumuyu_decor:pack_model");
        bm.addProperty("pack", pack.manifest.id);
        bm.addProperty("model", id);
        JsonObject tex = new JsonObject();
        for (int i = 0; i < dsm.materials.size(); i++) tex.addProperty(String.valueOf(i), dsm.materials.get(i).albedo);
        bm.add("textures", tex);
        Cooker.writeJson(assets.resolve("models").resolve("block").resolve(id + ".json"), bm);

        // item model
        JsonObject im = new JsonObject();
        im.addProperty("loader", "mumuyu_decor:pack_model");
        im.addProperty("pack", pack.manifest.id);
        im.addProperty("model", id);
        im.add("textures", tex);
        if (def.itemScale != 1.0) im.addProperty("scale", (float) def.itemScale);
        JsonArray rot = new JsonArray(); for (double d : def.itemRotation) rot.add((float) d); im.add("rotation", rot);
        Cooker.writeJson(assets.resolve("models").resolve("item").resolve(id + ".json"), im);

        // lang
        JsonObject en = new JsonObject(), zh = new JsonObject();
        en.addProperty("block." + ns + "." + id, def.nameEn);
        zh.addProperty("block." + ns + "." + id, def.nameZh);
        Cooker.writeJson(assets.resolve("lang").resolve("en_us.json"), en);
        Cooker.writeJson(assets.resolve("lang").resolve("zh_cn.json"), zh);

        // recipe
        if (def.recipe != null && !(def.recipe.isJsonPrimitive() && "none".equals(def.recipe.getAsString()))) {
            Path recDir = gen.resolve("data").resolve(ns).resolve("recipes");
            if (def.recipe.isJsonArray()) {
                int i = 0;
                for (JsonElement e : def.recipe.getAsJsonArray()) {
                    if (e.isJsonObject()) writeRecipe(recDir.resolve(id + (i == 0 ? "" : "_" + i) + ".json"), e.getAsJsonObject());
                    i++;
                }
            } else if (def.recipe.isJsonObject()) {
                writeRecipe(recDir.resolve(id + ".json"), def.recipe.getAsJsonObject());
            }
        }
    }

    private static void writeRecipe(Path p, JsonObject o) {
        try {
            java.nio.file.Files.createDirectories(p.getParent());
            try (java.io.Writer w = java.nio.file.Files.newBufferedWriter(p, java.nio.charset.StandardCharsets.UTF_8)) {
                com.mumuyu.decor.pack.JsonUtil.GSON.toJson(o, w);
            }
        } catch (Exception ignored) {}
    }
}
