package com.mumuyu.decor.client;

import com.mumuyu.decor.DecorConfig;
import com.mumuyu.decor.pack.BlockDefinition;
import com.mumuyu.decor.pack.DecorPack;
import com.mumuyu.decor.pack.PackRepo;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/** 装饰管理界面：列出所有装饰方块 + 包信息 / 作者 / 配方，并可一键打开 custom 文件夹。 */
public class ManagerScreen extends Screen {
    private static final int ROW_H = 38;
    private static final int LIST_TOP = 46;
    private static final int ICON = 26;

    private final List<Entry> entries = new ArrayList<>();
    private int scroll = 0;

    private static final class Entry {
        String title = "";
        String sub = "";
        ItemStack icon = ItemStack.EMPTY;
    }

    public ManagerScreen() {
        super(Component.literal("装饰管理"));
        for (DecorPack pack : PackRepo.INSTANCE.packs()) {
            for (BlockDefinition def : pack.blocks) {
                if (!def.cooked) continue;
                Entry e = new Entry();
                e.title = def.nameZh + "  (" + def.nameEn + ")";
                String authors = (pack.manifest.authors == null || pack.manifest.authors.isEmpty())
                        ? "未标注" : pack.manifest.authors;
                boolean hasRecipe = def.recipe != null
                        && !(def.recipe.isJsonPrimitive() && "none".equals(def.recipe.getAsString()));
                String rmode = def.useBlockModel ? "方块模型" : "方块实体";
                e.sub = "包 " + pack.manifest.name + " · " + pack.manifest.namespace + ":" + def.id
                        + " · 作者 " + authors + " · " + rmode + (hasRecipe ? " · 有配方" : "");
                try {
                    Item it = ForgeRegistries.ITEMS.getValue(new ResourceLocation(pack.manifest.namespace, def.id));
                    if (it != null) e.icon = new ItemStack(it);
                } catch (Throwable ignored) {}
                entries.add(e);
            }
        }
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        addRenderableWidget(Button.builder(Component.literal("打开 custom 文件夹"), b -> openFolder())
                .bounds(cx - 150, this.height - 30, 140, 20).build());
        addRenderableWidget(Button.builder(Component.literal("关闭"), b -> onClose())
                .bounds(cx + 10, this.height - 30, 140, 20).build());
    }

    private void openFolder() {
        try {
            java.nio.file.Path dir = FMLPaths.CONFIGDIR.get().resolve(DecorConfig.packsDir()).resolve("custom");
            java.nio.file.Files.createDirectories(dir);
            Util.getPlatform().openFile(dir.toFile());
        } catch (Throwable ignored) {}
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partial) {
        renderBackground(gg);
        gg.drawCenteredString(this.font, "装饰管理", this.width / 2, 14, 0xFFFFFF);
        gg.drawCenteredString(this.font, "共 " + entries.size() + " 个装饰方块（滚轮翻页）",
                this.width / 2, 28, 0xAAAAAA);

        int left = 20, right = this.width - 20;
        int listBottom = this.height - 40;
        gg.enableScissor(left, LIST_TOP, right, listBottom);
        int y = LIST_TOP - scroll;
        for (Entry e : entries) {
            if (y + ROW_H > LIST_TOP && y < listBottom) {
                gg.fill(left, y, right, y + ROW_H - 2, 0x40FFFFFF);
                try {
                    if (!e.icon.isEmpty()) {
                        gg.renderItem(e.icon, left + 6, y + 6);
                    }
                } catch (Throwable ignored) {}
                gg.drawString(this.font, e.title, left + ICON + 12, y + 5, 0xFFFFFF);
                gg.drawString(this.font, e.sub, left + ICON + 12, y + 18, 0xA0A0A0);
            }
            y += ROW_H;
        }
        gg.disableScissor();

        if (entries.isEmpty()) {
            gg.drawCenteredString(this.font, "还没有装饰方块 —— 把包放进 custom 文件夹后重启",
                    this.width / 2, LIST_TOP + 20, 0xFF8888);
        }
        super.render(gg, mouseX, mouseY, partial);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        int contentHeight = entries.size() * ROW_H;
        int viewHeight = Math.max(1, this.height - 40 - LIST_TOP);
        int maxScroll = Math.max(0, contentHeight - viewHeight);
        scroll = (int) Math.max(0, Math.min(maxScroll, scroll - delta * 18));
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
