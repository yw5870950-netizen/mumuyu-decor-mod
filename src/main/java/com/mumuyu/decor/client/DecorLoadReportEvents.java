package com.mumuyu.decor.client;

import com.mumuyu.decor.MumuyuDecor;
import com.mumuyu.decor.pack.LoadIssues;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;

/** 标题页弹出装饰包加载报告（每次启动只弹一次，压在标题页之上，不替换它）。 */
@Mod.EventBusSubscriber(modid = MumuyuDecor.MOD_ID, value = Dist.CLIENT)
public final class DecorLoadReportEvents {
    private static boolean shown = false;

    private DecorLoadReportEvents() {}

    @SubscribeEvent
    public static void onOpen(ScreenEvent.Opening event) {
        if (shown) return;
        if (!(event.getScreen() instanceof TitleScreen)) return;
        if (LoadIssues.isEmpty()) return;
        shown = true;
        // 等标题页真正显示后再把报告压上去，避免替换标题页导致它二次打开/重载
        Minecraft mc = Minecraft.getInstance();
        mc.tell(() -> {
            if (mc.screen instanceof TitleScreen) {
                mc.setScreen(new LoadReportScreen(new ArrayList<>(LoadIssues.issues())));
            }
        });
    }
}
