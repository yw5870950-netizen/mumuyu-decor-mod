package com.mumuyu.decor.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mumuyu.decor.entity.SeatEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/** 座椅不可见，渲染器为空。 */
public class SeatEntityRenderer extends EntityRenderer<SeatEntity> {
    public SeatEntityRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

    @Override
    public void render(SeatEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buf, int light) {}

    @Override
    public ResourceLocation getTextureLocation(SeatEntity e) { return null; }
}
