package com.mumuyu.decor.model;

import net.minecraft.resources.ResourceLocation;

import java.util.concurrent.ConcurrentHashMap;

/** 启动期 cook 好的模型注册表，供 geometry loader 在烘焙期读取。 */
public final class DsmRegistry {
    public static final DsmRegistry INSTANCE = new DsmRegistry();
    private final ConcurrentHashMap<ResourceLocation, Dsm> models = new ConcurrentHashMap<>();

    private DsmRegistry() {}

    public void put(String pack, String model, Dsm dsm) { models.put(new ResourceLocation(pack, model), dsm); }
    public Dsm get(String pack, String model) { return models.get(new ResourceLocation(pack, model)); }
    public void clear() { models.clear(); }
    public int size() { return models.size(); }
}
