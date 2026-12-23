package com.mumuyu.decor.block;

import com.mumuyu.decor.pack.BlockDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/** 多格摆件的放置 / 拆除 / 锚点推算。 */
public final class MultiblockHelper {
    private static final ThreadLocal<Boolean> CASCADING = ThreadLocal.withInitial(() -> false);

    private MultiblockHelper() {}

    public static boolean isCascading() { return CASCADING.get(); }

    public static int[] cellOf(BlockDefinition def, int part) {
        int i = part % def.size[0];
        int j = (part / def.size[0]) % def.size[1];
        int k = part / (def.size[0] * def.size[1]);
        return new int[]{ i, j, k };
    }

    public static int partOf(BlockDefinition def, int i, int j, int k) {
        return i + j * def.size[0] + k * def.size[0] * def.size[1];
    }

    private static Direction facingOf(BlockState state, DecorBlock block) {
        return block.FACING != null ? state.getValue(block.FACING) : Direction.NORTH;
    }

    /** 局部 (i,j,k) → 世界偏移（以朝向为 +k 方向）。 */
    public static BlockPos offset(int i, int j, int k, Direction facing) {
        switch (facing) {
            case NORTH: return new BlockPos(i, j, -k);
            case SOUTH: return new BlockPos(-i, j, k);
            case WEST:  return new BlockPos(-k, j, -i);
            case EAST:  return new BlockPos(k, j, i);
            default:    return new BlockPos(i, j, k);
        }
    }

    /** 锚点格（part 0）的世界坐标。 */
    public static BlockPos anchorOf(DecorBlock block, BlockState state, BlockPos anyCell) {
        int part = block.PART != null && state.hasProperty(block.PART) ? state.getValue(block.PART) : 0;
        int[] c = cellOf(block.def, part);
        Direction facing = facingOf(state, block);
        return anyCell.subtract(offset(c[0], c[1], c[2], facing));
    }

    /** 相对锚点的全部格子偏移（含锚点本身）。 */
    public static List<BlockPos> offsets(DecorBlock block, Direction facing) {
        List<BlockPos> r = new ArrayList<>();
        int[] s = block.def.size;
        for (int k = 0; k < s[2]; k++) for (int j = 0; j < s[1]; j++) for (int i = 0; i < s[0]; i++) r.add(offset(i, j, k, facing));
        return r;
    }

    /** 整组格子世界坐标（含锚点）。 */
    public static List<BlockPos> cellPositions(DecorBlock block, BlockPos anchor, BlockState state) {
        List<BlockPos> r = new ArrayList<>();
        Direction facing = facingOf(state, block);
        for (BlockPos o : offsets(block, facing)) r.add(anchor.offset(o));
        return r;
    }

    /** 放置其余格子。 */
    public static void placeRemaining(DecorBlock block, Level level, BlockPos anchor, BlockState state) {
        Direction facing = facingOf(state, block);
        int[] s = block.def.size;
        CASCADING.set(true);
        try {
            for (int k = 0; k < s[2]; k++) for (int j = 0; j < s[1]; j++) for (int i = 0; i < s[0]; i++) {
                if (i == 0 && j == 0 && k == 0) continue;
                BlockPos p = anchor.offset(offset(i, j, k, facing));
                BlockState part = state.setValue(block.PART, partOf(block.def, i, j, k));
                level.setBlock(p, part, 3);
            }
        } finally { CASCADING.set(false); }
    }

    /** 拆除整组：破坏任意格 → 整组消失，只掉 1 个物品（掉在锚点）。 */
    public static void removeGroup(DecorBlock block, Level level, BlockPos pos, BlockState state) {
        BlockPos anchor = anchorOf(block, state, pos);
        CASCADING.set(true);
        try {
            for (BlockPos p : cellPositions(block, anchor, state)) {
                if (p.equals(pos)) continue;
                BlockState st = level.getBlockState(p);
                if (st.is(block)) level.removeBlock(p, false);
            }
            if (!pos.equals(anchor)) {
                // 破坏的是非锚点格：锚点被 removeBlock(不掉落) 移除，这里手动补一个
                Block.popResource(level, anchor, new net.minecraft.world.item.ItemStack(block.asItem()));
            }
        } finally { CASCADING.set(false); }
    }
}
