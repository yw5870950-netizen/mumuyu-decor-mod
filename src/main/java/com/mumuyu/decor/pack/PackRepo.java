package com.mumuyu.decor.pack;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 已加载装饰包的仓库。 */
public final class PackRepo {
    public static final PackRepo INSTANCE = new PackRepo();
    private final List<DecorPack> packs = new ArrayList<>();
    private final Map<String, DecorPack> byId = new LinkedHashMap<>();
    private final Map<ResourceLocation, DecorPack> blockOwner = new LinkedHashMap<>();

    private PackRepo() {}

    public void load() {
        packs.clear(); byId.clear(); blockOwner.clear();
        packs.addAll(PackScanner.scan());
        for (DecorPack p : packs) {
            byId.put(p.manifest.id, p);
            for (BlockDefinition b : p.blocks) {
                blockOwner.put(new ResourceLocation(p.manifest.namespace, b.id), p);
            }
        }
    }

    public List<DecorPack> packs() { return packs; }
    public DecorPack byId(String id) { return byId.get(id); }
    public DecorPack ownerOf(ResourceLocation id) { return blockOwner.get(id); }
    public int totalBlocks() { return blockOwner.size(); }
}
