package com.mumuyu.decor.pack;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** blocks/<id>.json —— 一只物品的全部信息。缺失关键字段时由加载器决定跳过。 */
public final class BlockDefinition {
    public final String id;
    public final String nameZh;
    public final String nameEn;
    public final String model;          // source/*.bbmodel|.blend 或 models/*.dsm.json
    public final int[] size;            // [w,h,d]
    public final String layer;
    public final String sound;
    public final int mapColor;
    /** 由 Cooker 从贴图算出的平均色（0xRRGGBB）；-1 表示还没算。用于 DH 的 LOD 色块。 */
    public int avgRgb = -1;
    public final float hardness;
    public final float resistance;
    public final String tool;
    public final boolean requiresTool;
    public final int flammable;
    public final int light;
    public final String pushReaction;
    public final boolean facingHorizontal;
    public final boolean facingAll;
    public final boolean axis;
    public final boolean waterlogged;
    public final List<String> boolStates;
    public final String collision;
    public final String selection;
    public final boolean occlusion;
    public final List<double[]> boxes;
    /** 体素精度（每格细分数 4~128，用于旋转碰撞 cube 的体素化近似） */
    public final int voxel;
    public final String rotation;
    /** 旋转步长：0=无旋转，45 或 90（度） */
    public final int rotationStep;
    /** 模型 X 轴镜像（YSM 系模型的 X 轴与 Minecraft 相反） */
    public final boolean flipX;
    /** 贴图 UV 水平翻转（抵消 flipX 的镜像，不改图片文件） */
    public final boolean flipU;
    /** 描述文件里的 render 字段："block_model" / "block_entity"；空 = 用全局配置 */
    public final String render;
    /** 发光："bones"（按骨骼名 mmydGlow/ysmGlow 识别）/ "none"（关） */
    public final String glow;
    /** 座位："bones"（按骨骼名 mmysit 识别）/ "none"（关） */
    public final String sit;
    /** Cooker 解析后的最终渲染方式（非 geo 模型恒为 true） */
    public boolean useBlockModel = true;
    public final String anchor;
    public final boolean canSurvive;
    public final String support;
    public final String onUseToggle;
    public final String onUseCycle;
    public final String onUseSound;
    public final String redstoneMode;
    public final boolean itemEnabled;
    public final String itemTab;
    public final double itemScale;
    public final double[] itemRotation;
    public final boolean glint;
    public final String rarity;
    public final List<String> tooltipZh;
    public final List<String> tooltipEn;
    public final String drops;
    public final JsonElement recipe;
    public final List<String> tags;
    public final String soundPlace;
    public final String soundBreak;
    public final String soundStep;
    public final java.util.Map<String, TexRef> textures = new java.util.LinkedHashMap<>();
    public final String itemDisplay;
    public final List<String> warnings = new ArrayList<>();

    public static final class TexRef {
        public String albedo = "";
        public String normal = "";
        public String specular = "";
    }

    public BlockDefinition(JsonObject o) {
        String bid = JsonUtil.sanitizeId(JsonUtil.str(o, "id", ""));
        if (bid.isEmpty()) bid = "block";
        this.id = bid;
        JsonObject nm = JsonUtil.obj(o.get("name"));
        this.nameZh = JsonUtil.str(nm, "zh_cn", this.id);
        this.nameEn = JsonUtil.str(nm, "en_us", this.id);
        this.model = JsonUtil.str(o, "model", "");
        JsonArray sz = o.has("size") && o.get("size").isJsonArray() ? o.getAsJsonArray("size") : null;
        int w = sz != null && sz.size() > 0 ? sz.get(0).getAsInt() : 1;
        int h = sz != null && sz.size() > 1 ? sz.get(1).getAsInt() : 1;
        int d = sz != null && sz.size() > 2 ? sz.get(2).getAsInt() : 1;
        this.size = new int[]{ clamp(w, 1, 4), clamp(h, 1, 4), clamp(d, 1, 4) };
        this.layer = JsonUtil.str(o, "layer", "cutout");

        JsonObject m = JsonUtil.obj(o.get("material"));
        this.sound = JsonUtil.str(m, "sound", "wood");
        String mc = JsonUtil.str(m, "map_color", "#ffffff");
        this.mapColor = parseColor(mc);
        this.hardness = (float) JsonUtil.number(m, "hardness", 1.0);
        this.resistance = (float) JsonUtil.number(m, "resistance", 3.0);
        this.tool = JsonUtil.str(m, "tool", "none");
        this.requiresTool = JsonUtil.bool(m, "requires_tool", false);
        this.flammable = JsonUtil.integer(m, "flammable", 0);
        this.light = JsonUtil.integer(m, "light", 0);
        this.pushReaction = JsonUtil.str(m, "push_reaction", "normal");

        JsonObject st = JsonUtil.obj(o.get("states"));
        String facing = JsonUtil.str(st, "facing", "none");
        this.facingHorizontal = "horizontal".equals(facing);
        this.facingAll = "all".equals(facing);
        this.axis = JsonUtil.bool(st, "axis", false);
        this.waterlogged = JsonUtil.bool(st, "waterlogged", false);
        this.boolStates = new ArrayList<>();
        for (String k : new String[]{"lit", "open", "powered"}) {
            if (JsonUtil.bool(st, k, false)) this.boolStates.add(k);
        }

        JsonObject sh = JsonUtil.obj(o.get("shape"));
        this.collision = JsonUtil.str(sh, "collision", "auto");
        this.selection = JsonUtil.str(sh, "selection", "auto");
        int vx = JsonUtil.integer(sh, "voxel", com.mumuyu.decor.geo.GeoEffects.DEFAULT_VOXEL);
        this.voxel = Math.max(com.mumuyu.decor.geo.GeoEffects.MIN_VOXEL, Math.min(com.mumuyu.decor.geo.GeoEffects.MAX_VOXEL, vx));
        this.occlusion = !"none".equals(JsonUtil.str(sh, "occlusion", "none"));
        this.boxes = new ArrayList<>();
        if (sh.has("boxes") && sh.get("boxes").isJsonArray()) {
            for (JsonElement e : sh.getAsJsonArray("boxes")) {
                JsonArray a = e.getAsJsonArray();
                double[] b = new double[6];
                for (int i = 0; i < 6 && i < a.size(); i++) b[i] = a.get(i).getAsDouble();
                this.boxes.add(b);
            }
        }

        JsonObject pl = JsonUtil.obj(o.get("placement"));
        this.rotation = JsonUtil.str(pl, "rotation", "player_facing_45");
        this.rotationStep = "none".equals(this.rotation) ? 0 : "player_facing_90".equals(this.rotation) ? 90 : 45;
        this.flipX = o.has("flipX") && o.get("flipX").getAsBoolean();
        this.flipU = o.has("flipU") && o.get("flipU").getAsBoolean();
        this.render = JsonUtil.str(o, "render", "");
        this.glow = JsonUtil.str(o, "glow", "bones");
        this.sit = JsonUtil.str(o, "sit", "bones");
        this.anchor = JsonUtil.str(pl, "anchor", "min_corner");
        this.canSurvive = !"neighbor_required".equals(JsonUtil.str(pl, "can_survive", "always"));
        this.support = JsonUtil.str(pl, "support", "any");

        JsonObject ix = JsonUtil.obj(o.get("interaction"));
        JsonObject onUse = ix.has("on_use") && ix.get("on_use").isJsonObject() ? ix.getAsJsonObject("on_use") : null;
        this.onUseToggle = onUse != null ? JsonUtil.str(onUse, "toggle_state", "") : "";
        this.onUseCycle = onUse != null ? JsonUtil.str(onUse, "cycle_state", "") : "";
        this.onUseSound = onUse != null ? JsonUtil.str(onUse, "sound", "") : "";
        JsonObject rs = JsonUtil.obj(ix.get("redstone"));
        this.redstoneMode = JsonUtil.str(rs, "mode", "none");

        JsonObject it = JsonUtil.obj(o.get("item"));
        this.itemEnabled = JsonUtil.bool(it, "enabled", true);
        this.itemTab = JsonUtil.str(it, "tab", "mumuyu_decor:decor");
        this.itemScale = JsonUtil.number(it, "scale", 1.0);
        JsonArray rot = it.has("rotation") && it.get("rotation").isJsonArray() ? it.getAsJsonArray("rotation") : null;
        this.itemRotation = new double[]{ rot != null && rot.size() > 0 ? rot.get(0).getAsDouble() : 0, rot != null && rot.size() > 1 ? rot.get(1).getAsDouble() : 0, rot != null && rot.size() > 2 ? rot.get(2).getAsDouble() : 0 };
        this.glint = JsonUtil.bool(it, "glint", false);
        this.rarity = JsonUtil.str(it, "rarity", "common");
        JsonObject tip = JsonUtil.obj(it.get("tooltip"));
        this.tooltipZh = strList(tip, "zh_cn");
        this.tooltipEn = strList(tip, "en_us");

        this.drops = JsonUtil.str(o, "drops", "self");
        this.recipe = o.has("recipe") && !o.get("recipe").isJsonNull() ? o.get("recipe") : null;
        this.tags = new ArrayList<>();
        if (o.has("tags") && o.get("tags").isJsonArray()) for (JsonElement e : o.getAsJsonArray("tags")) this.tags.add(e.getAsString());
        JsonObject snd = JsonUtil.obj(o.get("sounds"));
        this.soundPlace = JsonUtil.str(snd, "place", "");
        this.soundBreak = JsonUtil.str(snd, "break", "");
        this.soundStep = JsonUtil.str(snd, "step", "");

        if (o.has("textures") && o.get("textures").isJsonObject()) {
            for (java.util.Map.Entry<String, JsonElement> e : o.getAsJsonObject("textures").entrySet()) {
                TexRef ref = new TexRef();
                if (e.getValue().isJsonPrimitive()) ref.albedo = e.getValue().getAsString();
                else if (e.getValue().isJsonObject()) {
                    JsonObject to = e.getValue().getAsJsonObject();
                    ref.albedo = JsonUtil.str(to, "albedo", "");
                    ref.normal = JsonUtil.str(to, "normal", "");
                    ref.specular = JsonUtil.str(to, "specular", "");
                }
                this.textures.put(e.getKey(), ref);
            }
        }
        this.itemDisplay = JsonUtil.str(it, "display", "");
    }

    private static List<String> strList(JsonObject o, String k) {
        List<String> r = new ArrayList<>();
        if (o != null && o.has(k) && o.get(k).isJsonArray()) for (JsonElement e : o.getAsJsonArray(k)) r.add(e.getAsString());
        return r;
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    private static int parseColor(String hex) {
        try {
            if (hex.startsWith("#")) hex = hex.substring(1);
            if (hex.length() == 6) hex = "FF" + hex;
            return (int) Long.parseLong(hex, 16);
        } catch (Exception e) { return 0xFFFFFFFF; }
    }

    /** 是否成功 cook（cook 失败则不注册，避免错误方块） */
    public boolean cooked = false;

    public int partCount() { return size[0] * size[1] * size[2]; }
    public boolean isMultiBlock() { return partCount() > 1; }
}
