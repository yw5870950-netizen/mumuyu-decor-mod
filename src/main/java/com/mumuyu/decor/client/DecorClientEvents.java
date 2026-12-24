package com.mumuyu.decor.client;

import com.mumuyu.decor.MumuyuDecor;
import com.mumuyu.decor.block.DecorBlock;
import com.mumuyu.decor.block.DecorRegistration;
import com.mumuyu.decor.model.PackModelLoader;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.RenderType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = MumuyuDecor.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DecorClientEvents {
    private DecorClientEvents() {}

    @SubscribeEvent
    public static void registerGeometryLoaders(ModelEvent.RegisterGeometryLoaders event) {
        event.register("pack_model", new PackModelLoader());
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            for (DecorBlock b : DecorRegistration.BLOCKS) {
                RenderType type = renderType(b.def.layer);
                ItemBlockRenderTypes.setRenderLayer(b, type);
            }
            // DH 集成是可选的：没放 DH API jar 时这个类不存在，用反射安全调用
            try {
                Class.forName("com.mumuyu.decor.client.dh.DecorDhHooks").getMethod("init").invoke(null);
            } catch (Throwable ignored) {}
            if (DecorRegistration.BE_TYPE != null) {
                BlockEntityRenderers.register(DecorRegistration.BE_TYPE, DecorBlockEntityRenderer::new);
            }
            if (DecorRegistration.SEAT_TYPE != null) {
                EntityRenderers.register(DecorRegistration.SEAT_TYPE, SeatEntityRenderer::new);
            }
        });
    }

    private static RenderType renderType(String layer) {
        switch (layer) {
            case "solid": return RenderType.solid();
            case "cutout_mipped": return RenderType.cutoutMipped();
            case "translucent": return RenderType.translucent();
            default: return RenderType.cutout();
        }
    }
}
