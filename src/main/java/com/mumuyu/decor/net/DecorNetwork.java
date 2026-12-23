package com.mumuyu.decor.net;

import com.mumuyu.decor.MumuyuDecor;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/** 唯一的网络通道：只用于「设置方块变换」。 */
public final class DecorNetwork {
    private static final String PROTOCOL = "1";
    public static SimpleChannel CHANNEL;

    private DecorNetwork() {}

    public static void register() {
        CHANNEL = NetworkRegistry.newSimpleChannel(
                new ResourceLocation(MumuyuDecor.MOD_ID, "main"),
                () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);
        int id = 0;
        CHANNEL.messageBuilder(C2SSetTransform.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(C2SSetTransform::encode)
                .decoder(C2SSetTransform::decode)
                .consumerMainThread(C2SSetTransform::handle)
                .add();
    }
}
