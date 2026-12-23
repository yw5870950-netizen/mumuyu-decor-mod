package com.mumuyu.decor.block;

import com.mumuyu.decor.pack.BlockDefinition;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

public class DecorBlockItem extends BlockItem {
    private final BlockDefinition def;

    public DecorBlockItem(DecorBlock block, BlockDefinition def) {
        super(block, new Properties().rarity(rarity(def.rarity)));
        this.def = def;
    }

    @Override
    public boolean isFoil(ItemStack stack) { return def.glint; }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        List<String> tips = !def.tooltipZh.isEmpty() ? def.tooltipZh : def.tooltipEn;
        for (String t : tips) tooltip.add(Component.literal(t));
    }

    private static Rarity rarity(String s) {
        switch (s) {
            case "uncommon": return Rarity.UNCOMMON;
            case "rare": return Rarity.RARE;
            case "epic": return Rarity.EPIC;
            default: return Rarity.COMMON;
        }
    }
}
