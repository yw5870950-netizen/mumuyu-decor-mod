package com.mumuyu.decor.client;

import com.mumuyu.decor.pack.LoadIssues;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 装饰包加载报告：先按「包」汇总，点击某包查看该包的逐条详情。 */
public class LoadReportScreen extends Screen {
    private static final int ROW_H = 30, LIST_TOP = 48;

    private final Map<String, List<LoadIssues.Issue>> byPack = new LinkedHashMap<>();
    private String openPack = null;   // null = 包列表视图
    private int scroll = 0;

    public LoadReportScreen(List<LoadIssues.Issue> issues) {
        super(Component.literal("装饰包加载报告"));
        for (LoadIssues.Issue i : issues) {
            byPack.computeIfAbsent(i.packId, k -> new ArrayList<>()).add(i);
        }
    }

    @Override
    protected void init() {
        if (openPack != null) {
            addRenderableWidget(Button.builder(Component.literal("← 返回"), b -> {
                openPack = null; scroll = 0; rebuildWidgets();
            }).bounds(16, this.height - 30, 80, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("知道了"), b -> onClose())
                .bounds(this.width / 2 - 50, this.height - 30, 100, 20).build());
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partial) {
        renderBackground(gg);
        gg.drawCenteredString(this.font, "装饰包加载报告", this.width / 2, 12, 0xFFFFFF);
        if (openPack == null) {
            gg.drawCenteredString(this.font, "以下 " + byPack.size() + " 个装饰包存在问题（点击查看详情）",
                    this.width / 2, 28, 0xAAAAAA);
            renderPackList(gg, mouseY);
        } else {
            gg.drawCenteredString(this.font, openPack, this.width / 2, 28, 0xFFFFFF);
            renderDetail(gg);
        }
        super.render(gg, mouseX, mouseY, partial);
    }

    private void renderPackList(GuiGraphics gg, int mouseY) {
        int i = 0;
        for (Map.Entry<String, List<LoadIssues.Issue>> e : byPack.entrySet()) {
            int top = LIST_TOP + i * ROW_H - scroll;
            if (top > LIST_TOP - ROW_H && top < this.height - 40) {
                boolean hover = mouseY >= top && mouseY < top + ROW_H - 2;
                gg.fill(24, top, this.width - 24, top + ROW_H - 2, hover ? 0x60FFFFFF : 0x36FFFFFF);
                gg.drawString(this.font, e.getKey(), 32, top + 10, 0xFFFFFF);
                gg.drawString(this.font, e.getValue().size() + " 个问题", this.width - 90, top + 10, 0xFF8888);
            }
            i++;
        }
    }

    private void renderDetail(GuiGraphics gg) {
        List<LoadIssues.Issue> list = byPack.get(openPack);
        if (list == null) return;
        int y = LIST_TOP - scroll;
        for (LoadIssues.Issue issue : list) {
            if (y > LIST_TOP - 20 && y < this.height - 40) {
                String id = issue.blockId == null ? "（未知方块）" : issue.blockId;
                gg.drawString(this.font, "· " + id + " — " + issue.reason(), 28, y, 0xFF8888);
                gg.drawString(this.font, "    " + issue.detail, 28, y + 12, 0x808080);
            }
            y += 30;
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && openPack == null) {
            int i = 0;
            for (String packId : byPack.keySet()) {
                int top = LIST_TOP + i * ROW_H - scroll;
                if (mouseY >= top && mouseY < top + ROW_H - 2 && mouseX >= 24 && mouseX <= this.width - 24) {
                    openPack = packId; scroll = 0; rebuildWidgets();
                    return true;
                }
                i++;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        int content = (openPack == null ? byPack.size() : (byPack.getOrDefault(openPack, List.of()).size() * 2)) * 16;
        int view = Math.max(1, this.height - 40 - LIST_TOP);
        int max = Math.max(0, content - view);
        scroll = (int) Math.max(0, Math.min(max, scroll - delta * 18));
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
