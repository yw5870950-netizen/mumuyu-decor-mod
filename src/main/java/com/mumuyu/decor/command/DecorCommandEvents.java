package com.mumuyu.decor.command;

import com.mumuyu.decor.MumuyuDecor;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = MumuyuDecor.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class DecorCommandEvents {
    private DecorCommandEvents() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        DecorCommand.register(event.getDispatcher());
    }
}
