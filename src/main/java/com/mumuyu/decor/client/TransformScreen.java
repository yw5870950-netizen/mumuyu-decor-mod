package com.mumuyu.decor.client;

import com.mumuyu.decor.block.DecorBlock;
import com.mumuyu.decor.block.DecorBlockEntity;
import com.mumuyu.decor.net.C2SSetTransform;
import com.mumuyu.decor.net.DecorNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.DoubleConsumer;

/** 单方块变换界面（只影响被右键的那一个方块）。 */
public class TransformScreen extends Screen {
    private final BlockPos pos;
    private float yaw;
    private float scale;
    private boolean entityRendered = true;

    public TransformScreen(BlockPos pos) {
        super(Component.literal("装饰变换"));
        this.pos = pos;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            BlockEntity be = mc.level.getBlockEntity(pos);
            if (be instanceof DecorBlockEntity dbe) { yaw = dbe.extraYaw; scale = dbe.scale; }
            BlockState st = mc.level.getBlockState(pos);
            if (st.getBlock() instanceof DecorBlock db && db.def != null) entityRendered = !db.def.useBlockModel;
        }
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = this.height / 2 - 46;
        addRenderableWidget(new Slider(cx - 110, y, 220, 20, "朝向", -180, 180,
                Math.round(yaw), "%.0f°", v -> yaw = (float) v));
        Slider s2 = new Slider(cx - 110, y + 26, 220, 20, "缩放", 0.2, 3.0,
                scale, "%.2fx", v -> scale = (float) v);
        s2.active = entityRendered;
        addRenderableWidget(s2);
        addRenderableWidget(Button.builder(Component.literal("确定"), b -> {
            DecorNetwork.CHANNEL.sendToServer(new C2SSetTransform(pos, yaw, scale));
            onClose();
        }).bounds(cx - 104, y + 62, 66, 20).build());
        addRenderableWidget(Button.builder(Component.literal("重置"), b -> {
            yaw = 0; scale = 1;
            Minecraft.getInstance().setScreen(new TransformScreen(pos));
        }).bounds(cx - 33, y + 62, 66, 20).build());
        addRenderableWidget(Button.builder(Component.literal("取消"), b -> onClose())
                .bounds(cx + 38, y + 62, 66, 20).build());
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partial) {
        renderBackground(gg);
        gg.drawCenteredString(this.font, "装饰变换", this.width / 2, this.height / 2 - 92, 0xFFFFFF);
        gg.drawCenteredString(this.font, "只作用于这一个方块（同类其他方块不受影响）",
                this.width / 2, this.height / 2 - 78, 0xAAAAAA);
        gg.drawCenteredString(this.font, "坐标 " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ(),
                this.width / 2, this.height / 2 + 92, 0x888888);
        if (!entityRendered) {
            gg.drawCenteredString(this.font, "该方块使用方块模型渲染，只能调朝向（缩放不可用）",
                    this.width / 2, this.height / 2 + 106, 0xFFAA55);
        }
        super.render(gg, mouseX, mouseY, partial);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    /** 通用滑条。 */
    static class Slider extends AbstractSliderButton {
        private final String label;
        private final double min, max;
        private final String fmt;
        private final DoubleConsumer onChange;

        Slider(int x, int y, int w, int h, String label, double min, double max,
               double value, String fmt, DoubleConsumer onChange) {
            super(x, y, w, h, Component.empty(), (Math.max(min, Math.min(max, value)) - min) / (max - min));
            this.label = label; this.min = min; this.max = max; this.fmt = fmt; this.onChange = onChange;
            updateMessage();
        }

        private double real() { return min + (max - min) * this.value; }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(label + ": " + String.format(fmt, real())));
        }

        @Override
        protected void applyValue() { onChange.accept(real()); }
    }
}
