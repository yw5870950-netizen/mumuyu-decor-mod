package com.mumuyu.decor.client.dh;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiBlockMaterial;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiCustomRenderRegister;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderableBoxGroup;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3d;
import com.seibel.distanthorizons.api.objects.render.DhApiRenderableBox;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.fml.loading.FMLPaths;

import java.awt.Color;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 真正的 DH 集成（本类引用了 DH 的类，所以只会在确认 DH 已加载后才被触碰）。
 * 远处用「纯色盒子」近似装饰 —— DH 的 LOD 本身就是颜色，没有贴图概念。
 */
public final class DecorDhBridge {
    private DecorDhBridge() {}

    private static IDhApiCustomRenderRegister register;
    private static IDhApiRenderableBoxGroup group;
    private static String dimKey;
    private static int lastBuildTick = -1000;
    private static double lastX = Double.NaN, lastZ = Double.NaN;
    private static int saveCounter = 0;

    /** 远处 LOD 的最大半径（格） */
    private static final int RADIUS = 512;
    /** 单个 group 的盒子上限，防止 DH 那边爆 */
    private static final int MAX_BOXES = 3000;

    public static void onLevelChanged(ClientLevel level) {
        try {
            dimKey = level.dimension().location().toString();
            DecorDhCache.load(cacheFile(dimKey));
            group = null;
            register = null;
        } catch (Throwable ignored) {}
    }

    public static void reset() {
        try {
            if (register != null && group != null) register.remove(group.getId());
        } catch (Throwable ignored) {}
        group = null;
        register = null;
        dimKey = null;
    }

    public static void tick(ClientLevel level) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (dimKey == null) onLevelChanged(level);

        int now = (int) (level.getGameTime() & 0x7FFFFFFF);
        // 定期把玩家所在区块重新扫一遍（新放的装饰要能进缓存）
        if (now % 200 == 0) {
            LevelChunk c = level.getChunkSource().getChunk(mc.player.getBlockX() >> 4, mc.player.getBlockZ() >> 4, false);
            if (c != null) DecorDhCache.scanChunk(c);
        }
        // 定期存盘
        if (++saveCounter % 600 == 0 && dimKey != null) DecorDhCache.save(cacheFile(dimKey));

        boolean moved = Double.isNaN(lastX) || Math.abs(mc.player.getX() - lastX) + Math.abs(mc.player.getZ() - lastZ) > 16;
        if (now - lastBuildTick < 20 || (!moved && !DecorDhCache.dirty)) return;
        lastBuildTick = now;
        lastX = mc.player.getX();
        lastZ = mc.player.getZ();
        DecorDhCache.dirty = false;
        rebuild(level, mc);
    }

    private static boolean ensureRegister(Minecraft mc, ClientLevel level) {
        if (register != null) return true;
        if (DhApi.Delayed.worldProxy == null) return false;
        if (!DhApi.Delayed.worldProxy.worldLoaded()) return false;
        String want = level.dimension().location().toString();
        IDhApiLevelWrapper fallback = null;
        for (IDhApiLevelWrapper w : DhApi.Delayed.worldProxy.getAllLoadedLevelWrappers()) {
            if (w == null) continue;
            if (fallback == null) fallback = w;
            String n = w.getDimensionName();
            if (n != null && n.equals(want)) { fallback = w; break; }
        }
        if (fallback == null) return false;
        register = fallback.getRenderRegister();
        return register != null;
    }

    private static void rebuild(ClientLevel level, Minecraft mc) {
        try {
            if (!ensureRegister(mc, level)) return;
            if (DhApi.Delayed.customRenderObjectFactory == null) return;

            int mcDist = mc.options.renderDistance().get() * 16;
            double skipInside = Math.max(16, mcDist - 24);          // 真实区块内部交给方块渲染
            double camX = mc.player.getX(), camZ = mc.player.getZ();

            List<DhApiRenderableBox> boxes = new ArrayList<>();
            for (DecorDhCache.Entry e : DecorDhCache.entries()) {
                double dx = e.x + 0.5 - camX, dz = e.z + 0.5 - camZ;
                double d2 = dx * dx + dz * dz;
                if (d2 > (double) RADIUS * RADIUS) continue;
                if (d2 < skipInside * skipInside) continue;
                Color c = new Color((e.rgb >> 16) & 0xFF, (e.rgb >> 8) & 0xFF, e.rgb & 0xFF);
                boxes.add(new DhApiRenderableBox(
                        new DhApiVec3d(e.x, e.y, e.z),
                        new DhApiVec3d(e.x + Math.max(1, e.sx), e.y + Math.max(1, e.sy), e.z + Math.max(1, e.sz)),
                        c, EDhApiBlockMaterial.WOOD));
                if (boxes.size() >= MAX_BOXES) break;
            }

            if (group == null) {
                if (boxes.isEmpty()) return;
                group = DhApi.Delayed.customRenderObjectFactory.createAbsolutePositionedGroup("mumuyu_decor", boxes);
                group.setSkyLight(15);
                group.setBlockLight(0);
                group.setSsaoEnabled(false);
                register.add(group);
            } else {
                group.clear();
                group.addAll(boxes);
                group.triggerBoxChange();
            }
        } catch (Throwable ignored) {
            // DH 内部状态异常时静默，绝不影响游戏
        }
    }

    private static Path cacheFile(String dim) {
        String safe = dim.replace(':', '_').replace('/', '_');
        return FMLPaths.CONFIGDIR.get().resolve("mumuyu_decor").resolve("dh_cache").resolve(safe + ".json");
    }
}
