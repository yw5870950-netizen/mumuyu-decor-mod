package com.mumuyu.decor.pack;

import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 需要进方块图集的精灵 id。
 * Cooker 烘焙时填充，客户端在 TextureStitchEvent.Pre 里把它们加进 minecraft:blocks 图集。
 * （不依赖生成包里的 atlases/blocks.json —— 那条路在 Forge 上没生效）
 */
public final class AtlasSprites {
    private static final Set<ResourceLocation> SPRITES = ConcurrentHashMap.newKeySet();

    private AtlasSprites() {}

    /** @param fullId 形如 "mumuyu97_decor:decor/mumuyu97" */
    public static void add(String fullId) {
        try {
            ResourceLocation rl = ResourceLocation.tryParse(fullId);
            if (rl != null) SPRITES.add(rl);
        } catch (Throwable ignored) {}
    }

    public static Set<ResourceLocation> all() { return Collections.unmodifiableSet(SPRITES); }

    public static void clear() { SPRITES.clear(); }
}
