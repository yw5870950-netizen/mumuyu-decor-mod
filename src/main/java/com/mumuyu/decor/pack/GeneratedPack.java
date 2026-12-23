package com.mumuyu.decor.pack;

import com.mumuyu.decor.MumuyuDecor;
import com.mumuyu.decor.cook.Cooker;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraftforge.event.AddPackFindersEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** 把生成的资源/数据包挂进 PackRepository。 */
public final class GeneratedPack {
    private static final Logger LOG = LogManager.getLogger("mumuyu_decor");

    private GeneratedPack() {}

    public static void addPackFinders(AddPackFindersEvent event) {
        try {
            if (PackRepo.INSTANCE.packs().isEmpty()) return;
            var path = Cooker.generatedDir();
            if (!java.nio.file.Files.isDirectory(path)) return;
            if (!java.nio.file.Files.isRegularFile(path.resolve("pack.mcmeta"))) return;
            var description = Component.literal("Mumuyu's Decor (generated)");
            var info = new Pack.Info(description, 15, FeatureFlagSet.of());
            event.addRepositorySource(packConsumer -> {
                Pack.ResourcesSupplier supplier = id -> new PathPackResources(id, path, false);
                Pack pack = Pack.create(
                        MumuyuDecor.MOD_ID + "_generated",
                        description,
                        true,
                        supplier,
                        info,
                        event.getPackType(),
                        Pack.Position.TOP,
                        false,
                        PackSource.BUILT_IN);
                packConsumer.accept(pack);
            });
        } catch (Throwable t) {
            LOG.warn("[mumuyu_decor] 挂载生成包失败（忽略）：{}", t.toString());
        }
    }
}
