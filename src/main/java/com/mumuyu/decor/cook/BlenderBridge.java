package com.mumuyu.decor.cook;

import com.mumuyu.decor.pack.BlockDefinition;
import com.mumuyu.decor.pack.DecorPack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** .blend 桥接：调用 Blender 导出中间 JSON。没有 Blender 时抛异常（方块被跳过）。 */
public final class BlenderBridge {
    private BlenderBridge() {}

    public static RawModel export(DecorPack pack, BlockDefinition def) {
        throw new IllegalStateException("本机未安装 Blender，无法导入 .blend（请安装 Blender 3.6+/4.x，或改用 .bbmodel）");
    }

    // 预留：将来实现 blender -b file -P mumuyu_export.py -- --out tmp.json
    private static Path blenderExe() {
        String cfg = com.mumuyu.decor.DecorConfig.BLENDER_PATH.get();
        if (cfg != null && !cfg.isEmpty() && Files.isExecutable(Paths.get(cfg))) return Paths.get(cfg);
        return null;
    }
}
