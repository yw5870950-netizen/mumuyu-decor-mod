package com.mumuyu.decor.item;

import com.mumuyu.decor.block.DecorBlock;
import com.mumuyu.decor.client.ClientScreens;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 魔法法棍：管理装饰方块的小道具。
 *  蹲下 + 右键装饰方块 -> 打开「变换」界面（只影响这一个方块）
 *  蹲下 + 右键空气   -> 打开「管理」界面
 */
public class DecorWandItem extends Item {
    public DecorWandItem(Properties p) { super(p); }

    /** 附魔光效 */
    @Override
    public boolean isFoil(ItemStack stack) { return true; }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player player = ctx.getPlayer();
        if (player == null || !player.isShiftKeyDown()) return InteractionResult.PASS;
        Level level = ctx.getLevel();
        BlockState state = level.getBlockState(ctx.getClickedPos());
        if (!(state.getBlock() instanceof DecorBlock)) return InteractionResult.PASS;
        if (level.isClientSide) {
            ClientScreens.openTransform(ctx.getClickedPos());
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (level.isClientSide) ClientScreens.openManager();
            return InteractionResultHolder.success(stack);
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.mumuyu_decor.magic_baguette.tip1").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.mumuyu_decor.magic_baguette.tip2").withStyle(ChatFormatting.GRAY));
    }
}
