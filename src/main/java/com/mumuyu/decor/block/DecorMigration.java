package com.mumuyu.decor.block;

import com.mumuyu.decor.MumuyuDecor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 续档迁移：旧版本用「实体」渲染装饰，那时方块上并没有方块实体。
 * 升级到方块实体渲染后，这些老方块加载时会没有 BlockEntity → 不显示。
 * 这里在区块加载时补挂一个。
 *
 * 性能：先用 LevelChunkSection.maybeHas 查调色板，只有该 section 真的含装饰方块才逐格扫，
 * 而且找不到 BlockEntity 才创建一次。装饰稀疏的存档几乎零开销。
 */
@Mod.EventBusSubscriber(modid = MumuyuDecor.MOD_ID)
public final class DecorMigration {
    private DecorMigration() {}

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getChunk() instanceof LevelChunk chunk)) return;
        Level level = chunk.getLevel();
        if (level.isClientSide()) return;

        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        LevelChunkSection[] sections = chunk.getSections();

        for (int si = 0; si < sections.length; si++) {
            LevelChunkSection sec = sections[si];
            if (sec == null || sec.hasOnlyAir()) continue;
            // 调色板里没有装饰方块就直接跳过整段
            if (!sec.maybeHas(st -> st.getBlock() instanceof DecorBlock)) continue;

            int baseY = level.getMinBuildHeight() + (si << 4);
            for (int x = 0; x < 16; x++) {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        BlockPos pos = new BlockPos(baseX + x, baseY + y, baseZ + z);
                        BlockState st = chunk.getBlockState(pos);
                        if (!(st.getBlock() instanceof DecorBlock db)) continue;
                        // 多格方块只在 0 号格挂
                        if (db.PART != null && st.hasProperty(db.PART) && st.getValue(db.PART) != 0) continue;
                        if (chunk.getBlockEntity(pos) != null) continue;
                        BlockEntity be = db.newBlockEntity(pos, st);
                        if (be != null) chunk.addAndRegisterBlockEntity(be);
                    }
                }
            }
        }
    }
}
