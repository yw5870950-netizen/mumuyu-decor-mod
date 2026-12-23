package com.mumuyu.decor.model;

import com.mumuyu.decor.block.DecorBlock;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.geometry.IGeometryBakingContext;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class PackBakedModel implements BakedModel {
    private final List<QuadEntry> full = new ArrayList<>();                 // 物品（北向整模）
    private final List<List<List<QuadEntry>>> rotations = new ArrayList<>(); // 8 个 45° 朝向
    private final TextureAtlasSprite particle;
    private final ItemTransforms transforms;
    private final boolean ao, gui3d, blockLight;

    private static final class QuadEntry {
        final BakedQuad quad; final Direction cull;
        QuadEntry(BakedQuad q, Direction c) { quad = q; cull = c; }
    }

    public PackBakedModel(String pack, String model, Dsm dsm, TextureAtlasSprite[] sprites, IGeometryBakingContext context) {
        this.transforms = context.getTransforms();
        this.ao = context.useAmbientOcclusion();
        this.gui3d = context.isGui3d();
        this.blockLight = context.useBlockLight();
        int partCount = dsm.size[0] * dsm.size[1] * dsm.size[2];

        for (int r = 0; r < 8; r++) {
            List<List<QuadEntry>> cells = new ArrayList<>();
            for (int i = 0; i < partCount; i++) cells.add(new ArrayList<>());
            rotations.add(cells);
        }

        // 绕 footprint 中心旋转（多格方块时不是 0.5,0.5）
        float cx = dsm.size[0] / 2f, cz = dsm.size[2] / 2f;
        for (Dsm.Quad q : dsm.quads) {
            TextureAtlasSprite sprite = sprites[Math.min(q.mat, sprites.length - 1)];
            full.add(new QuadEntry(bakeQuad(q, sprite), cullOf(q)));
            int idx = cellIndex(dsm, q);
            if (idx < 0 || idx >= partCount) idx = 0;
            for (int r = 0; r < 8; r++) {
                // +180 与方块实体渲染器保持一致：正面朝向放置者
                Dsm.Quad rq = FacingRotator.rotateY(q, r * 45f, cx, cz);
                rotations.get(r).get(idx).add(new QuadEntry(bakeQuad(rq, sprite), cullOf(rq)));
            }
        }
        this.particle = sprites.length > 0 ? sprites[0] : null;
    }

    private static int cellIndex(Dsm dsm, Dsm.Quad q) {
        if (q.cell != null) return q.cell[0] + q.cell[1] * dsm.size[0] + q.cell[2] * dsm.size[0] * dsm.size[1];
        return 0;
    }

    private static Direction cullOf(Dsm.Quad q) {
        if (q.cull != null && !"none".equals(q.cull)) {
            switch (q.cull) {
                case "north": return Direction.NORTH;
                case "south": return Direction.SOUTH;
                case "west": return Direction.WEST;
                case "east": return Direction.EAST;
                case "up": return Direction.UP;
                case "down": return Direction.DOWN;
            }
        }
        return null;
    }

    private static Direction nearestDirection(float[] n) {
        float ax = Math.abs(n[0]), ay = Math.abs(n[1]), az = Math.abs(n[2]);
        if (ax >= ay && ax >= az) return n[0] >= 0 ? Direction.EAST : Direction.WEST;
        if (ay >= ax && ay >= az) return n[1] >= 0 ? Direction.UP : Direction.DOWN;
        return n[2] >= 0 ? Direction.SOUTH : Direction.NORTH;
    }

    private static BakedQuad bakeQuad(Dsm.Quad q, TextureAtlasSprite sprite) {
        int[] data = new int[32];
        int light = q.emissive ? 0x00F000F0 : 0;   // 发光 = 全亮 lightmap
        for (int i = 0; i < 4; i++) {
            float[] v = q.verts[i];
            float u = sprite.getU(v[3]);
            float vv = sprite.getV(v[4]);
            packVertex(v[0], v[1], v[2], u, vv, q.normal[0], q.normal[1], q.normal[2], light, data, i);
        }
        return new BakedQuad(data, Math.max(q.tint, -1), nearestDirection(q.normal), sprite, q.shade && !q.emissive);
    }

    private static void packVertex(float x, float y, float z, float u, float v, float nx, float ny, float nz, int light, int[] data, int idx) {
        int b = idx * 8;
        data[b] = Float.floatToRawIntBits(x);
        data[b + 1] = Float.floatToRawIntBits(y);
        data[b + 2] = Float.floatToRawIntBits(z);
        data[b + 3] = 0xFFFFFFFF;
        data[b + 4] = Float.floatToRawIntBits(u);
        data[b + 5] = Float.floatToRawIntBits(v);
        data[b + 6] = light;
        data[b + 7] = (Math.round(nx * 127) + 127) | ((Math.round(ny * 127) + 127) << 8) | ((Math.round(nz * 127) + 127) << 16);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
        if (state == null) return filter(full, side);
        int rot = 0;
        int step = 45;
        boolean multi = false;
        int part = 0;
        if (state.getBlock() instanceof DecorBlock db) {
            if (db.ROTATION != null) rot = state.getValue(db.ROTATION);
            if (db.PART != null) { multi = true; part = state.getValue(db.PART); }
            if (db.def != null) step = db.def.rotationStep;
        }
        // 90° 步长时用每两档 45° 的烘焙结果
        int ri = step == 90 ? Math.floorMod(rot * 2, 8) : Math.floorMod(rot, 8);
        List<List<QuadEntry>> cells = rotations.get(ri);
        int idx = multi ? part : 0;
        if (idx < 0 || idx >= cells.size()) idx = 0;
        return filter(cells.get(idx), side);
    }

    private static List<BakedQuad> filter(List<QuadEntry> src, @Nullable Direction side) {
        List<BakedQuad> out = new ArrayList<>(src.size());
        for (QuadEntry e : src) if (side == null || (e.cull != null && e.cull == side)) out.add(e.quad);
        return out;
    }

    @Override public boolean useAmbientOcclusion() { return ao; }
    @Override public boolean isGui3d() { return gui3d; }
    @Override public boolean usesBlockLight() { return blockLight; }
    @Override public boolean isCustomRenderer() { return false; }
    @Override public TextureAtlasSprite getParticleIcon() { return particle; }
    @Override public ItemTransforms getTransforms() { return transforms; }
    @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
}
