package com.mumuyu.decor;

import com.mumuyu.decor.block.DecorRegistration;
import com.mumuyu.decor.command.DecorCommandEvents;
import com.mumuyu.decor.cook.Cooker;
import com.mumuyu.decor.pack.GeneratedPack;
import com.mumuyu.decor.pack.PackRepo;
import com.mojang.logging.LogUtils;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(MumuyuDecor.MOD_ID)
public class MumuyuDecorMod {
    /** 构建标记：每次改动几何/烘焙代码就换一个值，方便在日志里确认对方装的是哪个 jar */
    public static final String BUILD_TAG = "geo-20261224-1";
    private static final Logger LOGGER = LogUtils.getLogger();

    public MumuyuDecorMod() {
        LOGGER.info("[mumuyu_decor] 模组 1.0.0，构建标记 {}（几何管线：GeckoLib 旋转约定 + 静止 pivot 链）", BUILD_TAG);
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
