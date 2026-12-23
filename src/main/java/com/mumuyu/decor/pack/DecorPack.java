package com.mumuyu.decor.pack;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** 一个装饰包 = 清单 + 若干物品定义。 */
public final class DecorPack {
    public final Path root;
    public final PackManifest manifest;
    public final List<BlockDefinition> blocks = new ArrayList<>();
    public final List<String> errors = new ArrayList<>();

    public DecorPack(Path root, PackManifest manifest) {
        this.root = root;
        this.manifest = manifest;
    }
}
