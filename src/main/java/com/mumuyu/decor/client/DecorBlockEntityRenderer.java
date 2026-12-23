package com.mumuyu.decor.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mumuyu.decor.block.DecorBlock;
import com.mumuyu.decor.block.DecorBlockEntity;
import com.mumuyu.decor.geo.GeoModelRegistry;
import com.mumuyu.decor.geo.GeoQuadBaker;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** 方块实体渲染器：把烘好的 bedrock 模型画在方块位置上（普通层 + 发光层）。 */
public class DecorBlockEntityRenderer implements BlockEntityRenderer<DecorBlockEntity> {

    public DecorBlockEntityRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(DecorBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffer, int light, int overlay) {
        if (db0UseBlockModel(be)) return;   // 这个方块用方块模型渲染，不归 BER 管
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof DecorBlock db)) return;
        List<GeoQuadBaker.Quad> quads = GeoModelRegistry.quads(db.pack.manifest.namespace, db.def.id);
        if (quads == null) return;

        ResourceLocation tex = new ResourceLocation(db.pack.manifest.namespace, "textures/decor/" + db.def.id + ".png");
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(tex));
        VertexConsumer ev = buffer.getBuffer(RenderType.entityTranslucentEmissive(tex));

        int steps = 0;
        if (db.ROTATION != null && state.hasProperty(db.ROTATION)) steps = state.getValue(db.ROTATION);

        pose.pushPose();
        int[] sz = db.def.size;
        pose.translate(sz[0] / 2.0, 0.0, sz[2] / 2.0);
        pose.mulPose(Axis.YP.rotationDegrees(db.def.rotationStep * steps + be.extraYaw));
        if (be.scale != 1f) pose.scale(be.scale, be.scale, be.scale);

        for (GeoQuadBaker.Quad q : quads) {
            if (q.hidden) continue;
            if (q.emissive) drawQuad(ev, pose, q, LightTexture.FULL_BRIGHT, overlay);
            else drawQuad(vc, pose, q, light, overlay);
        }
        pose.popPose();
    }

    private static void drawQuad(VertexConsumer vc, PoseStack pose, GeoQuadBaker.Quad q, int light, int overlay) {
        for (int i = 0; i < 4; i++) {
            float[] v = q.verts[i];
            vc.vertex(pose.last().pose(), v[0], v[1], v[2])
                    .color(255, 255, 255, 255)
                    .uv(v[3], v[4])
                    .overlayCoords(overlay)
                    .uv2(light)
                    .normal(pose.last().normal(), q.normal[0], q.normal[1], q.normal[2])
                    .endVertex();
        }
    }

    private static boolean db0UseBlockModel(DecorBlockEntity be) {
        BlockState st = be.getBlockState();
        if (!(st.getBlock() instanceof DecorBlock db)) return false;
        return db.def != null && db.def.useBlockModel;
    }

    /** 默认 64 格太近，放开到 256（真正的上限还是客户端渲染距离）。 */
    @Override
    public int getViewDistance() { return 256; }
}
