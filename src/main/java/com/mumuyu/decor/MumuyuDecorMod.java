package com.mumuyu.decor;

import com.mumuyu.decor.block.DecorRegistration;
import com.mumuyu.decor.command.DecorCommandEvents;
import com.mumuyu.decor.cook.Cooker;
import com.mumuyu.decor.pack.GeneratedPack;
import com.mumuyu.decor.pack.PackRepo;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(MumuyuDecor.MOD_ID)
public class MumuyuDecorMod {
    public MumuyuDecorMod() {
        DecorConfig.register();
        com.mumuyu.decor.net.DecorNetwork.register();
        PackRepo.INSTANCE.load();
        Cooker.cookAll();

        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener(DecorRegistration::onRegister);
        modBus.addListener(GeneratedPack::addPackFinders);
        MinecraftForge.EVENT_BUS.addListener(DecorCommandEvents::onRegisterCommands);
    }
}
