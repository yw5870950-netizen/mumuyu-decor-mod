package com.mumuyu.decor;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

public final class DecorConfig {
    public static final ForgeConfigSpec COMMON;
    public static final ForgeConfigSpec.ConfigValue<String> PACKS_DIR;
    public static final ForgeConfigSpec.ConfigValue<Boolean> MISSING_PACKS_ALLOW_AIR;
    public static final ForgeConfigSpec.ConfigValue<String> BLENDER_PATH;
    public static final ForgeConfigSpec.IntValue ENTITY_TRACKING_CHUNKS;
    public static final ForgeConfigSpec.ConfigValue<String> RENDER_MODE;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        PACKS_DIR = b.comment("装饰包根目录（相对 config 目录，默认 config/mumuyu_decor）").define("packs_dir", "mumuyu_decor");
        MISSING_PACKS_ALLOW_AIR = b.comment("客户端缺包时是否允许进入（否则显示缺失材质方块）").define("missing_packs_allow_air", false);
        BLENDER_PATH = b.comment("Blender 可执行文件路径（处理 .blend 时使用）").define("blender_path", "");
        ENTITY_TRACKING_CHUNKS = b.comment(
                "【已废弃】装饰改用方块实体渲染，不再有实体追踪，可见距离跟随客户端渲染距离。",
                "此项保留仅为兼容旧配置文件。")
                .defineInRange("entity_tracking_chunks", 12, 3, 64);
        RENDER_MODE = b.comment(
                "装饰的渲染方式（改完要重启，Cooker 在启动期按此生成资源）：",
                "  block_entity = 方块实体渲染（默认，支持动画、模型不截断）",
                "  block_model  = 方块模型渲染（进区块网格，省 draw call，但无法做动画）")
                .define("render_mode", "block_entity");
        COMMON = b.build();
    }

    public static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, COMMON);
    }

    public static String packsDir() { return PACKS_DIR.get(); }

    public static String renderMode() {
        try { return RENDER_MODE.get(); } catch (Exception e) { return "block_entity"; }
    }

    /** 全局缺省是否用方块模型渲染 */
    public static boolean isBlockModel() {
        return "block_model".equalsIgnoreCase(renderMode());
    }

    /**
     * 解析单个方块用哪种渲染方式：
     * 描述文件的 "render" 优先（block_model / block_entity），没写才回落到全局配置。
     */
    public static boolean resolveBlockModel(String perBlock) {
        if (perBlock != null && !perBlock.isEmpty()) {
            if ("block_model".equalsIgnoreCase(perBlock)) return true;
            if ("block_entity".equalsIgnoreCase(perBlock)) return false;
        }
        return isBlockModel();
    }

    public static int entityTrackingChunks() {
        try { return ENTITY_TRACKING_CHUNKS.get(); } catch (Exception e) { return 12; }
    }
}
