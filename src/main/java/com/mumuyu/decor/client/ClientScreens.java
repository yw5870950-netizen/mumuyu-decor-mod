package com.mumuyu.decor.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** 客户端界面入口。服务端不会触碰本类。 */
public final class ClientScreens {
    private ClientScreens() {}

    public static void openTransform(BlockPos pos) {
        Minecraft.getInstance().setScreen(new TransformScreen(pos));
    }

    public static void openManager() {
        Minecraft.getInstance().setScreen(new ManagerScreen());
    }
}
