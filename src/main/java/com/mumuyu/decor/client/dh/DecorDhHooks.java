package com.mumuyu.decor.client.dh;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.fml.ModList;

/**
 * DH 集成的安全入口：本类不引用任何 DH 类型，
 * 只有在 ModList 确认 "distanthorizons" 存在时才去触碰 DecorDhBridge，
 * 所以没装 DH 时不会触发类加载错误（DH 不是硬前置）。
 */
public final class DecorDhHooks {
    private DecorDhHooks() {}

    public static boolean available = false;

    public static void init() {
        try { available = ModList.get().isLoaded("distanthorizons"); } catch (Throwable t) { available = false; }
    }

    public static void onChunkLoad(LevelChunk chunk) {
        if (!available) return;
        try { DecorDhCache.scanChunk(chunk); } catch (Throwable ignored) {}
    }

    public static void onClientTick(Minecraft mc) {
        if (!available || mc.level == null || mc.player == null) return;
        try { DecorDhBridge.tick(mc.level); } catch (Throwable ignored) {}
    }

    public static void onLevelLoad(ClientLevel level) {
        if (!available) return;
        try { DecorDhBridge.onLevelChanged(level); } catch (Throwable ignored) {}
    }

    public static void onLevelUnload() {
        if (!available) return;
        try { DecorDhBridge.reset(); } catch (Throwable ignored) {}
    }
}
