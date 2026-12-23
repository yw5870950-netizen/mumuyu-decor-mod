package com.mumuyu.decor.block;

import com.mumuyu.decor.MumuyuDecor;
import com.mumuyu.decor.entity.SeatEntity;
import com.mumuyu.decor.pack.BlockDefinition;
import com.mumuyu.decor.pack.DecorPack;
import com.mumuyu.decor.pack.PackRepo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.List;

/** 动态注册方块 / 物品 / 创造页。 */
public final class DecorRegistration {
    private static final Logger LOG = LogManager.getLogger("mumuyu_decor");
    public static final List<DecorBlock> BLOCKS = new ArrayList<>();
    public static final List<DecorBlockItem> ITEMS = new ArrayList<>();
    public static Item TAB_ICON = null;
    public static CreativeModeTab TAB;
    public static BlockEntityType<DecorBlockEntity> BE_TYPE = null;
    public static Item WAND = null;
    public static EntityType<SeatEntity> SEAT_TYPE = null;

    private DecorRegistration() {}

    public static void onRegister(RegisterEvent event) {
        var key = event.getRegistryKey().location();
        if (key.equals(new ResourceLocation("minecraft", "block"))) {
            event.register(ForgeRegistries.Keys.BLOCKS, helper -> {
                BLOCKS.clear();
                for (DecorPack pack : PackRepo.INSTANCE.packs()) {
                    for (BlockDefinition def : pack.blocks) {
                        if (!def.cooked) { LOG.warn("[mumuyu_decor] 跳过未成功加载的方块 {}:{}", pack.manifest.namespace, def.id); continue; }
                        try {
                            DecorBlock block = DecorBlock.create(pack, def);
                            BLOCKS.add(block);
                            helper.register(new ResourceLocation(pack.manifest.namespace, def.id), block);
                        } catch (Throwable t) {
                            LOG.error("[mumuyu_decor] 注册方块失败 {}:{}: {}", pack.manifest.namespace, def.id, t.toString());
                        }
                    }
                }
            });
        } else if (key.equals(new ResourceLocation("minecraft", "item"))) {
            event.register(ForgeRegistries.Keys.ITEMS, helper -> {
                ITEMS.clear();
                for (DecorBlock block : BLOCKS) {
                    if (!block.def.itemEnabled) continue;
                    DecorBlockItem item = new DecorBlockItem(block, block.def);
                    ITEMS.add(item);
                    helper.register(new ResourceLocation(block.pack.manifest.namespace, block.def.id), item);
                }
                WAND = new com.mumuyu.decor.item.DecorWandItem(new Item.Properties().stacksTo(1));
                helper.register(new ResourceLocation(MumuyuDecor.MOD_ID, "magic_baguette"), WAND);
                TAB_ICON = new Item(new Item.Properties());
                helper.register(new ResourceLocation(MumuyuDecor.MOD_ID, "tab_icon"), TAB_ICON);
                LOG.info("[mumuyu_decor] 注册了 {} 个装饰物品", ITEMS.size());
            });
        } else if (key.equals(new ResourceLocation("minecraft", "entity_type"))) {
            event.register(ForgeRegistries.Keys.ENTITY_TYPES, helper -> {
                SEAT_TYPE = EntityType.Builder.<SeatEntity>of(SeatEntity::new, MobCategory.MISC)
                        .sized(SeatEntity.HEIGHT, SeatEntity.HEIGHT)
                        .build(MumuyuDecor.MOD_ID + ":seat");
                helper.register(new ResourceLocation(MumuyuDecor.MOD_ID, "seat"), SEAT_TYPE);
            });
        } else if (key.equals(new ResourceLocation("minecraft", "block_entity_type"))) {
            event.register(ForgeRegistries.Keys.BLOCK_ENTITY_TYPES, helper -> {
                BE_TYPE = BlockEntityType.Builder.of(DecorBlockEntity::new, BLOCKS.toArray(new Block[0])).build(null);
                helper.register(new ResourceLocation(MumuyuDecor.MOD_ID, "decor"), BE_TYPE);
                LOG.info("[mumuyu_decor] 注册装饰方块实体类型（{} 个方块）", BLOCKS.size());
            });
        } else if (key.equals(new ResourceLocation("minecraft", "creative_mode_tab"))) {
            event.register(net.minecraft.core.registries.Registries.CREATIVE_MODE_TAB, helper -> {
                TAB = CreativeModeTab.builder()
                        .title(Component.translatable("itemGroup." + MumuyuDecor.MOD_ID + ".decor"))
                        .icon(() -> new ItemStack(TAB_ICON != null ? TAB_ICON : Items.STONE))
                        .displayItems((params, output) -> { if (WAND != null) output.accept(new ItemStack(WAND)); for (Item it : ITEMS) output.accept(new ItemStack(it)); })
                        .build();
                helper.register(new ResourceLocation(MumuyuDecor.MOD_ID, "decor"), TAB);
                LOG.info("[mumuyu_decor] 注册创造页，物品数 = {}", ITEMS.size());
            });
        }
    }
}
