package com.mumuyu.decor.client.dh;

import com.mumuyu.decor.MumuyuDecor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 客户端事件挂载（不引用 DH 类型）。 */
@Mod.EventBusSubscriber(modid = MumuyuDecor.MOD_ID, value = Dist.CLIENT)
public final class DecorClientDhEvents {
    private DecorClientDhEvents() {}

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getChunk() instanceof LevelChunk chunk)) return;
        if (!chunk.getLevel().isClientSide) return;
        DecorDhHooks.onChunkLoad(chunk);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        DecorDhHooks.onClientTick(Minecraft.getInstance());
    }

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ClientLevel level) DecorDhHooks.onLevelLoad(level);
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel) DecorDhHooks.onLevelUnload();
    }
}
