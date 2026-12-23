package com.mumuyu.decor.model;

import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.model.geometry.IGeometryBakingContext;
import net.minecraftforge.client.model.geometry.IUnbakedGeometry;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public class PackModelGeometry implements IUnbakedGeometry<PackModelGeometry> {
    private final String pack;
    private final String model;
    private final float scale;
    private final float[] rotation;

    public PackModelGeometry(String pack, String model, float scale, float[] rotation) {
        this.pack = pack;
        this.model = model;
        this.scale = scale;
        this.rotation = rotation;
    }

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> spriteGetter,
                           ModelState modelState, ItemOverrides overrides, ResourceLocation modelLocation) {
        Dsm dsm = DsmRegistry.INSTANCE.get(pack, model);
        if (dsm == null) return new EmptyBakedModel(context);

        TextureAtlasSprite[] sprites = new TextureAtlasSprite[dsm.materials.size()];
        for (int i = 0; i < sprites.length; i++) {
            // 直接用 DSM 里记录的贴图路径取精灵（不依赖模型 JSON 的 textures 映射）
            TextureAtlasSprite sprite = null;
            try {
                String albedo = dsm.materials.get(i).albedo;
                sprite = spriteGetter.apply(new Material(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS, new ResourceLocation(albedo)));
            } catch (Throwable ignored) {}
            if (sprite == null) {
                sprite = spriteGetter.apply(context.getMaterial(String.valueOf(i)));
            }
            sprites[i] = sprite;
        }

        try {
            org.apache.logging.log4j.LogManager.getLogger("mumuyu_decor").info(
                "[mumuyu_decor] bake {}:{} sprite={} u={}..{} v={}..{}", pack, model,
                sprites.length > 0 ? sprites[0].contents().name() : "null",
                sprites.length > 0 ? sprites[0].getU0() : -1, sprites.length > 0 ? sprites[0].getU1() : -1,
                sprites.length > 0 ? sprites[0].getV0() : -1, sprites.length > 0 ? sprites[0].getV1() : -1);
        } catch (Throwable ignored) {}

        if (scale != 1f || (rotation[0] != 0 || rotation[1] != 0 || rotation[2] != 0)) {
            Dsm transformed = transform(dsm);
            return new PackBakedModel(pack, model, transformed, sprites, context);
        }
        return new PackBakedModel(pack, model, dsm, sprites, context);
    }

    private Dsm transform(Dsm src) {
        Dsm out = new Dsm();
        out.size = src.size;
        out.materials = src.materials;
        List<Dsm.Quad> quads = new ArrayList<>();
        for (Dsm.Quad q : src.quads) {
            Dsm.Quad r = new Dsm.Quad();
            r.mat = q.mat; r.tint = q.tint; r.shade = q.shade; r.cull = q.cull; r.cell = q.cell;
            for (int i = 0; i < 4; i++) {
                float[] p = q.verts[i].clone();
                p[0] -= 0.5f; p[1] -= 0.5f; p[2] -= 0.5f;
                p[0] *= scale; p[1] *= scale; p[2] *= scale;
                p = rot(p, rotation[0], 0);
                p = rot(p, rotation[1], 1);
                p = rot(p, rotation[2], 2);
                p[0] += 0.5f; p[1] += 0.5f; p[2] += 0.5f;
                r.verts[i] = p;
            }
            r.normal = rot(q.normal.clone(), rotation[0], 0);
            r.normal = rot(r.normal, rotation[1], 1);
            r.normal = rot(r.normal, rotation[2], 2);
            quads.add(r);
        }
        out.quads = quads;
        out.boundsMin = src.boundsMin; out.boundsMax = src.boundsMax;
        return out;
    }

    private static float[] rot(float[] p, float deg, int axis) {
        if (deg == 0) return p;
        double a = Math.toRadians(deg);
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        float x = p[0], y = p[1], z = p[2];
        switch (axis) {
            case 0: p[1] = y * c - z * s; p[2] = y * s + z * c; break;
            case 1: p[0] = x * c + z * s; p[2] = -x * s + z * c; break;
            default: p[0] = x * c - y * s; p[1] = x * s + y * c; break;
        }
        return p;
    }
}
